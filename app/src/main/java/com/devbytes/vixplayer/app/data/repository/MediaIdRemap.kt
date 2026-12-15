package com.devbytes.vixplayer.app.data.repository

import androidx.room.withTransaction
import com.devbytes.vixplayer.app.data.db.AppDatabase
import com.tencent.mmkv.MMKV
import java.io.File

/**
 * A file's identity apart from its MediaStore id: media type, folder, name and size. Ids are
 * only valid on the phone that gave them out; these survive a move to another phone.
 */
data class MediaPrint(val type: Int, val folder: String, val name: String, val size: Long) {
    /** `type|size|folderLength|folder+name`: the length keeps any character in a name safe. */
    fun encode(): String = "$type|$size|${folder.length}|$folder$name"

    companion object {
        fun decode(value: String): MediaPrint? {
            val parts = value.split('|', limit = 4)
            if (parts.size != 4) return null
            val type = parts[0].toIntOrNull() ?: return null
            val size = parts[1].toLongOrNull() ?: return null
            val folderLength = parts[2].toIntOrNull()?.takeIf { it in 0..parts[3].length } ?: return null
            return MediaPrint(type, parts[3].take(folderLength), parts[3].drop(folderLength), size)
        }
    }
}

/**
 * Where each old id's file is now: its new id, or null when it isn't on this phone or can't be
 * told apart from another file. Same folder, name and size first; then name and size alone, if
 * only one file matches. A new id is handed out once, so two old entries never merge.
 */
fun planRemap(
    oldIds: Collection<Long>,
    prints: Map<Long, MediaPrint>,
    device: List<Pair<Long, MediaPrint>>,
): Map<Long, Long?> {
    val exact = device.groupBy({ it.second }, { it.first })
    val loose = device.groupBy({ Triple(it.second.type, it.second.name, it.second.size) }, { it.first })
    val used = HashSet<Long>()
    val plan = LinkedHashMap<Long, Long?>()
    // Exact matches claim their ids before loose ones can.
    for (pass in 0..1) {
        for (id in oldIds) {
            if (plan[id] != null) continue
            val print = prints[id]
            val candidate = when {
                print == null -> null
                pass == 0 -> exact[print]?.singleOrNull()
                else -> loose[Triple(print.type, print.name, print.size)]?.singleOrNull()
            }
            if (candidate != null && used.add(candidate)) plan[id] = candidate else if (id !in plan) plan[id] = null
        }
    }
    return plan
}

/** A comma-separated id list (a season's scan marker) with each id moved, or null if one is gone. */
fun remapIdList(value: String, mapping: Map<Long, Long?>): String? {
    if (value.isBlank()) return value
    val ids = value.split(',').map { it.trim().toLongOrNull() ?: return null }
    return ids.map { mapping[it] ?: return null }.sorted().joinToString(",")
}

/** `content://media/external/audio/media/12` → `…/media/<newId>`; anything else unchanged. */
fun replaceTrailingId(uri: String, newId: Long): String {
    val last = uri.substringAfterLast('/', "")
    return if (last.toLongOrNull() != null) uri.substringBeforeLast('/') + "/" + newId else uri
}

/**
 * Everything the app keeps under a MediaStore id — Room rows, MMKV keys, chosen lyrics files —
 * and the move of all of it to new ids. Kept apart from [MediaIdGuard] (which talks to
 * MediaStore and decides when) so it can be tested on its own.
 */
class MediaIdRemapper(
    private val db: AppDatabase,
    private val mmkv: MMKV,
    private val lyricsDir: File,
) {
    /** Every id something is stored under. */
    suspend fun collectRefs(): Set<Long> {
        val ids = HashSet<Long>()
        db.playbackPositionDao().getAll().mapTo(ids) { it.mediaStoreId }
        db.favoriteDao().getAll().mapTo(ids) { it.mediaStoreId }
        db.playlistDao().allItems().mapNotNullTo(ids) { it.mediaStoreId.takeIf { id -> id > 0 } }
        mmkv.allKeys()?.forEach { key ->
            idKeyOf(key)?.let { ids += it.second }
            if (SCAN_PREFIXES.any { key.startsWith(it) }) {
                mmkv.decodeString(key)?.split(',')?.mapNotNullTo(ids) { it.trim().toLongOrNull() }
            }
        }
        lyricsDir.listFiles()?.forEach { file -> lyricsIdOf(file.name)?.let { ids += it } }
        return ids
    }

    /**
     * Moves everything stored under an old id to its new one and drops what maps to null. Ids
     * missing from [mapping] are left alone. Values are read before any key is rewritten, so ids
     * that swap places (old 5 → 9 while old 9 → 5) don't overwrite each other.
     */
    suspend fun apply(mapping: Map<Long, Long?>): RemapResult {
        val moved = mapping.count { (old, new) -> new != null && new != old }
        val dropped = mapping.count { it.value == null }
        if (moved == 0 && dropped == 0) return RemapResult(0, 0)

        db.withTransaction {
            val positions = db.playbackPositionDao().getAll()
            if (positions.any { it.mediaStoreId in mapping }) {
                val kept = positions.mapNotNull { p ->
                    if (p.mediaStoreId !in mapping) p else mapping[p.mediaStoreId]?.let { p.copy(mediaStoreId = it) }
                }
                db.playbackPositionDao().clearAll()
                db.playbackPositionDao().upsertAll(kept)
            }
            val favorites = db.favoriteDao().getAll()
            if (favorites.any { it.mediaStoreId in mapping }) {
                val kept = favorites.mapNotNull { f ->
                    if (f.mediaStoreId !in mapping) f else mapping[f.mediaStoreId]?.let { f.copy(mediaStoreId = it) }
                }
                db.favoriteDao().clearAll()
                db.favoriteDao().insertAll(kept)
            }
            // Playlist entries stay (they keep their title), but one whose file is gone points
            // nowhere rather than at whatever file has its old id here.
            db.playlistDao().allItems().forEach { item ->
                if (item.mediaStoreId !in mapping) return@forEach
                val newId = mapping[item.mediaStoreId]
                if (newId == item.mediaStoreId) return@forEach
                db.playlistDao().relink(
                    itemId = item.id,
                    mediaStoreId = newId ?: -1L,
                    uri = if (newId != null) replaceTrailingId(item.uri, newId) else item.uri,
                )
            }
        }

        // MMKV: read every affected value, remove the old keys, then write the new ones.
        val writes = ArrayList<Pair<String, Any>>()
        val removals = ArrayList<String>()
        mmkv.allKeys()?.forEach { key ->
            val (prefix, id) = idKeyOf(key) ?: run {
                if (SCAN_PREFIXES.any { key.startsWith(it) }) {
                    val value = mmkv.decodeString(key) ?: return@forEach
                    val remapped = remapIdList(value, mapping.withIdentityFor(value))
                    if (remapped == null) removals += key else if (remapped != value) writes += key to remapped
                }
                return@forEach
            }
            if (id !in mapping) return@forEach
            val newId = mapping[id]
            if (newId == id) return@forEach
            removals += key
            if (newId != null) {
                val value: Any? = if (prefix in STRING_PREFIXES) mmkv.decodeString(key) else mmkv.decodeLong(key, 0L)
                if (value != null) writes += (prefix + newId) to value
            }
        }
        removals.forEach { mmkv.removeValueForKey(it) }
        writes.forEach { (key, value) ->
            when (value) {
                is String -> mmkv.encode(key, value)
                is Long -> mmkv.encode(key, value)
            }
        }

        // Chosen lyrics files: rename in two steps for the same reason.
        val staged = lyricsDir.listFiles()?.mapNotNull { file ->
            val id = lyricsIdOf(file.name) ?: return@mapNotNull null
            if (id !in mapping || mapping[id] == id) return@mapNotNull null
            val newId = mapping[id]
            if (newId == null) {
                file.delete()
                null
            } else {
                val temp = File(lyricsDir, "${file.name}.moving")
                if (file.renameTo(temp)) temp to File(lyricsDir, "$newId.lrc") else null
            }
        }.orEmpty()
        staged.forEach { (temp, target) -> temp.renameTo(target) }

        return RemapResult(moved, dropped)
    }

    /** Scan markers also list episodes nothing else refers to; those keep their id. */
    private fun Map<Long, Long?>.withIdentityFor(value: String): Map<Long, Long?> {
        val extra = value.split(',').mapNotNull { it.trim().toLongOrNull() }.filter { it !in this }
        return if (extra.isEmpty()) this else this + extra.associateWith { it }
    }

    data class RemapResult(val moved: Int, val dropped: Int)

    companion object {
        /** MMKV key families that end in a MediaStore id, and which of them hold strings. */
        val LONG_PREFIXES = listOf("pos_", "suboff_", "intro_start_", "intro_end_", "credits_start_", "lyricsoff_")
        val STRING_PREFIXES = listOf("extsubs_", "introauto_v2_", "creditsauto_v1_")

        /** Season scan markers: their value lists the episode ids scanned. */
        val SCAN_PREFIXES = listOf("introscan_v4_", "creditsscan_v1_")

        /** (prefix, id) for a key like `pos_123`, null for anything else. */
        fun idKeyOf(key: String): Pair<String, Long>? {
            val prefix = (LONG_PREFIXES + STRING_PREFIXES).firstOrNull { key.startsWith(it) } ?: return null
            val id = key.removePrefix(prefix).toLongOrNull() ?: return null
            return prefix to id
        }

        fun lyricsIdOf(name: String): Long? =
            name.takeIf { it.endsWith(".lrc") }?.removeSuffix(".lrc")?.toLongOrNull()
    }
}

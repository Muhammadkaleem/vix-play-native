package com.devbytes.vixplayer.app.data.repository

import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.ui.common.AppText
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Log
import com.devbytes.vixplayer.app.BuildConfig
import com.devbytes.vixplayer.app.player.lyrics.EmbeddedCandidate
import com.devbytes.vixplayer.app.player.lyrics.EmbeddedLyrics
import com.devbytes.vixplayer.app.player.lyrics.FoundLyrics
import com.devbytes.vixplayer.app.player.lyrics.Lyrics
import com.devbytes.vixplayer.app.player.lyrics.LyricsMatch
import com.devbytes.vixplayer.app.player.lyrics.LyricsSource
import com.devbytes.vixplayer.app.player.lyrics.LyricsText
import com.devbytes.vixplayer.app.player.lyrics.pickLyrics
import com.tencent.mmkv.MMKV
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/** The song whose lyrics are wanted. [mediaStoreId] is -1 when it isn't a MediaStore item. */
data class LyricsSong(val mediaStoreId: Long, val title: String?, val artist: String?)

enum class ChooseLyricsResult { SAVED, NOT_LYRICS, TOO_BIG, UNREADABLE }

/**
 * Finds a song's lyrics on the device. Nothing is downloaded.
 *
 * Looked for in this order (see [pickLyrics] for which one wins):
 * 1. a file the user chose for the song in the player, copied to `files/lyrics/<id>.lrc`;
 * 2. a `.lrc` (or `.txt`) beside the song, named like it — through MediaStore, then the
 *    file path (which only works where the app may read the folder);
 * 3. the lyrics folder from Settings (a storage-access tree), matched by the song's file
 *    name or "Artist - Title", in any subfolder;
 * 4. lyrics saved in the song's own tags.
 *
 * Per-song timing offsets live in MMKV like the subtitle offsets.
 */
@Singleton
class LyricsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val resolver = context.contentResolver
    private val mmkv: MMKV by lazy { MMKV.defaultMMKV() }
    private val chosenDir: File get() = File(context.filesDir, "lyrics")

    suspend fun find(
        song: LyricsSong,
        embedded: List<EmbeddedCandidate>,
        folderUri: String?,
    ): FoundLyrics? = withContext(Dispatchers.IO) {
        chosen(song.mediaStoreId)?.let { return@withContext FoundLyrics(it, LyricsSource.CHOSEN) }

        val found = ArrayList<FoundLyrics>()
        val file = songFile(song.mediaStoreId)
        val keys = LyricsMatch.keysFor(file?.displayName, song.artist, song.title)

        // A synced result can't be beaten by a later source, so stop at the first one.
        fun done() = found.any { it.lyrics is Lyrics.Synced }

        if (file != null) nextToSong(file, keys)?.let { found += FoundLyrics(it, LyricsSource.NEXT_TO_SONG) }
        coroutineContext.ensureActive()
        if (!done() && folderUri != null) {
            fromFolder(folderUri, keys)?.let { found += FoundLyrics(it, LyricsSource.LYRICS_FOLDER) }
        }
        if (!done()) EmbeddedLyrics.pick(embedded)?.let { found += FoundLyrics(it, LyricsSource.EMBEDDED) }
        pickLyrics(found)
    }

    // ── Chosen file ─────────────────────────────────────────────────────────

    private fun chosenFile(mediaStoreId: Long) = File(chosenDir, "$mediaStoreId.lrc")

    private fun chosen(mediaStoreId: Long): Lyrics? {
        if (mediaStoreId <= 0) return null
        val f = chosenFile(mediaStoreId)
        if (!f.isFile) return null
        return runCatching { LyricsText.parseFile(f.readBytes()) }.getOrNull()
    }

    fun hasChosen(mediaStoreId: Long): Boolean = mediaStoreId > 0 && chosenFile(mediaStoreId).isFile

    /** Copies a picked file into app storage as this song's lyrics, if it reads as lyrics. */
    suspend fun saveChosen(mediaStoreId: Long, uri: Uri): ChooseLyricsResult = withContext(Dispatchers.IO) {
        if (mediaStoreId <= 0) return@withContext ChooseLyricsResult.UNREADABLE
        val bytes = try {
            val stream = resolver.openInputStream(uri) ?: return@withContext ChooseLyricsResult.UNREADABLE
            stream.use { readCapped(it) } ?: return@withContext ChooseLyricsResult.TOO_BIG
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't read the chosen lyrics file", e)
            return@withContext ChooseLyricsResult.UNREADABLE
        }
        val text = LyricsText.decode(bytes)
        if (LyricsText.parseFile(bytes) == null) return@withContext ChooseLyricsResult.NOT_LYRICS
        chosenDir.mkdirs()
        // Stored as UTF-8 so it never needs guessing again.
        chosenFile(mediaStoreId).writeText(text, Charsets.UTF_8)
        ChooseLyricsResult.SAVED
    }

    suspend fun removeChosen(mediaStoreId: Long) = withContext(Dispatchers.IO) {
        if (mediaStoreId > 0) chosenFile(mediaStoreId).delete()
    }

    // ── Beside the song ─────────────────────────────────────────────────────

    private class SongFile(
        val displayName: String,
        val path: String?,
        val relativePath: String?,
        val volume: String?,
    )

    private fun songFile(mediaStoreId: Long): SongFile? {
        if (mediaStoreId <= 0) return null
        val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, mediaStoreId)
        val projection = buildList {
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            @Suppress("DEPRECATION") add(MediaStore.Audio.Media.DATA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.RELATIVE_PATH)
                add(MediaStore.Audio.Media.VOLUME_NAME)
            }
        }.toTypedArray()
        return runCatching {
            resolver.query(uri, projection, null, null, null)?.use { c ->
                if (!c.moveToFirst()) return@use null
                SongFile(
                    displayName = c.getString(0) ?: return@use null,
                    path = c.getString(1),
                    relativePath = if (projection.size > 2) c.getString(2) else null,
                    volume = if (projection.size > 3) c.getString(3) else null,
                )
            }
        }.getOrNull()
    }

    private fun nextToSong(file: SongFile, keys: List<String>): Lyrics? {
        viaMediaStore(file, keys)?.let { return it }
        return viaPath(file, keys)
    }

    /**
     * MediaStore indexes `.lrc` files (as subtitle-type files) — whether this app may see
     * them depends on the Android version and the media permissions it holds.
     */
    private fun viaMediaStore(file: SongFile, keys: List<String>): Lyrics? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val relative = file.relativePath ?: return null
        val volume = file.volume ?: MediaStore.VOLUME_EXTERNAL
        val filesUri = MediaStore.Files.getContentUri(volume)
        val names = HashMap<String, Long>()
        try {
            resolver.query(
                filesUri,
                arrayOf(MediaStore.Files.FileColumns._ID, MediaStore.Files.FileColumns.DISPLAY_NAME),
                "${MediaStore.Files.FileColumns.RELATIVE_PATH} = ? AND " +
                    "(${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.lrc' OR " +
                    "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.txt')",
                arrayOf(relative),
                null,
            )?.use { c -> while (c.moveToNext()) names[c.getString(1) ?: continue] = c.getLong(0) }
        } catch (e: Exception) {
            debug("MediaStore lookup failed: ${e.javaClass.simpleName}")
            return null
        }
        val best = LyricsMatch.best(keys, names.keys)
        debug("MediaStore: ${names.size} lyrics-like files in $relative, match=$best")
        best ?: return null
        val uri = ContentUris.withAppendedId(filesUri, names.getValue(best))
        return readLyrics(uri)
    }

    private fun viaPath(file: SongFile, keys: List<String>): Lyrics? {
        val dir = file.path?.let { File(it).parentFile } ?: return null
        val names = runCatching {
            dir.list()?.filter { LyricsMatch.keyOf(it) != null }
        }.getOrNull().orEmpty()
        val best = LyricsMatch.best(keys, names)
        debug("Path: ${names.size} lyrics-like files listed in ${dir.name}, match=$best")
        best ?: return null
        return runCatching {
            val f = File(dir, best)
            if (f.length() > LyricsText.MAX_BYTES) null else LyricsText.parseFile(f.readBytes())
        }.getOrNull()
    }

    // ── Lyrics folder ───────────────────────────────────────────────────────

    private class FolderIndex(val tree: String, val builtAt: Long, val files: Map<String, Uri>)

    private val folderLock = Mutex()
    @Volatile private var index: FolderIndex? = null

    /** Forget the folder's file list (after the folder changes, or to pick up new files). */
    fun invalidateFolder() {
        index = null
    }

    /** True while the app still holds read access to [treeUri]. */
    fun folderAccessible(treeUri: String): Boolean = runCatching {
        val uri = Uri.parse(treeUri)
        resolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }
    }.getOrDefault(false)

    /** Keeps read access to a folder picked in Settings, and drops the previous one. */
    fun adoptFolder(newUri: Uri, oldUri: String?) {
        runCatching {
            resolver.takePersistableUriPermission(newUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (oldUri != null && oldUri != newUri.toString()) releaseFolder(oldUri)
        invalidateFolder()
    }

    fun releaseFolder(treeUri: String) {
        runCatching {
            resolver.releasePersistableUriPermission(Uri.parse(treeUri), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        invalidateFolder()
    }

    /** The folder's name as the picker shows it. */
    fun folderName(treeUri: Uri): String? = runCatching {
        val doc = DocumentsContract.buildDocumentUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri))
        resolver.query(doc, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull()

    /** How many lyrics files the folder holds (walks it), or null if it can't be read. */
    suspend fun folderFileCount(treeUri: String): Int? = withContext(Dispatchers.IO) {
        if (!folderAccessible(treeUri)) return@withContext null
        folderIndex(treeUri)?.files?.size
    }

    private suspend fun fromFolder(treeUri: String, keys: List<String>): Lyrics? {
        if (!folderAccessible(treeUri)) return null
        val files = folderIndex(treeUri)?.files ?: return null
        for (key in keys) {
            val uri = files[key] ?: continue
            return readLyrics(uri)
        }
        return null
    }

    private suspend fun folderIndex(treeUri: String): FolderIndex? = folderLock.withLock {
        index?.takeIf { it.tree == treeUri && SystemClock.elapsedRealtime() - it.builtAt < INDEX_TTL_MS }
            ?.let { return@withLock it }
        val built = runCatching { walk(Uri.parse(treeUri)) }
            .onFailure { Log.w(TAG, "Couldn't list the lyrics folder", it) }
            .getOrNull() ?: return@withLock null
        FolderIndex(treeUri, SystemClock.elapsedRealtime(), built).also { index = it }
    }

    /** Every lyrics file under the tree by [LyricsMatch.keyOf]; `.lrc` kept over `.txt`. */
    private suspend fun walk(tree: Uri): Map<String, Uri> {
        val files = HashMap<String, Pair<String, Uri>>()
        val pending = ArrayDeque<Pair<String, Int>>()
        pending += DocumentsContract.getTreeDocumentId(tree) to 0
        var seen = 0
        while (pending.isNotEmpty() && seen < MAX_FOLDER_FILES) {
            coroutineContext.ensureActive()
            val (docId, depth) = pending.removeFirst()
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
            resolver.query(
                children,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                ),
                null, null, null,
            )?.use { c ->
                while (c.moveToNext()) {
                    seen++
                    val id = c.getString(0) ?: continue
                    val name = c.getString(1) ?: continue
                    if (c.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR) {
                        if (depth < MAX_FOLDER_DEPTH) pending += id to depth + 1
                        continue
                    }
                    val key = LyricsMatch.keyOf(name) ?: continue
                    val existing = files[key]
                    if (existing == null || LyricsMatch.rank(name) < LyricsMatch.rank(existing.first)) {
                        files[key] = name to DocumentsContract.buildDocumentUriUsingTree(tree, id)
                    }
                }
            }
        }
        debug("Lyrics folder: ${files.size} lyrics files")
        return files.mapValues { it.value.second }
    }

    // ── Timing ──────────────────────────────────────────────────────────────

    fun offsetMs(mediaStoreId: Long): Long =
        if (mediaStoreId > 0) mmkv.decodeLong("lyricsoff_$mediaStoreId", 0L) else 0L

    fun saveOffsetMs(mediaStoreId: Long, offsetMs: Long) {
        if (mediaStoreId <= 0) return
        if (offsetMs == 0L) mmkv.removeValueForKey("lyricsoff_$mediaStoreId")
        else mmkv.encode("lyricsoff_$mediaStoreId", offsetMs)
    }

    // ── Reading ─────────────────────────────────────────────────────────────

    private fun readLyrics(uri: Uri): Lyrics? = try {
        resolver.openInputStream(uri)?.use { readCapped(it) }?.let { LyricsText.parseFile(it) }
    } catch (e: Exception) {
        debug("Couldn't read $uri: ${e.javaClass.simpleName}")
        null
    }

    /** The stream's bytes, or null if it is bigger than a lyrics file can be. */
    private fun readCapped(input: InputStream): ByteArray? {
        val bytes = input.readNBytesCompat(LyricsText.MAX_BYTES + 1)
        return if (bytes.size > LyricsText.MAX_BYTES) null else bytes
    }

    private fun InputStream.readNBytesCompat(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8 * 1024)
        while (out.size() < limit) {
            val n = read(buf, 0, minOf(buf.size, limit - out.size()))
            if (n < 0) break
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun debug(message: String) {
        if (BuildConfig.DEBUG) Log.d(TAG, message)
    }

    private companion object {
        const val TAG = "Lyrics"
        const val INDEX_TTL_MS = 2 * 60_000L
        const val MAX_FOLDER_FILES = 20_000
        const val MAX_FOLDER_DEPTH = 6
    }
}

package com.devbytes.vixplayer.app.data.repository

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import com.devbytes.vixplayer.app.data.db.AppDatabase
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.tencent.mmkv.MMKV
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps history, favourites, playlists and per-file settings attached to the right files when
 * MediaStore ids change under them.
 *
 * Everything is stored under MediaStore ids, which are only valid on the phone that gave them
 * out. A backup restored onto a new phone, or a media index Android rebuilt, brings the old ids
 * back pointing at other files (or none), so Continue Watching could show the wrong video at the
 * wrong time. So for each id in use this keeps a [MediaPrint] (folder, name, size) beside it,
 * and remembers which phone and which media index the ids came from. When either changes, each
 * stored id is looked up again by its print and everything under it moved ([MediaIdRemapper]);
 * what can't be found is dropped.
 *
 * Runs once per process, when Home loads. It needs to see the whole library, so it waits until
 * full video and audio access are granted (a partial "selected photos and videos" grant would
 * make most files look gone).
 */
@Singleton
class MediaIdGuard @Inject constructor(
    @ApplicationContext private val context: Context,
    db: AppDatabase,
) {
    private val mmkv: MMKV by lazy { MMKV.defaultMMKV() }
    private val remapper by lazy { MediaIdRemapper(db, mmkv, File(context.filesDir, "lyrics")) }
    private val mutex = Mutex()
    @Volatile private var checked = false

    suspend fun ensureChecked() {
        if (checked) return
        mutex.withLock {
            if (checked) return
            if (!canSeeWholeLibrary()) return
            runCatching { withContext(Dispatchers.IO) { check() } }
                .onFailure {
                    Log.w(TAG, "media id check failed", it)
                    runCatching { FirebaseCrashlytics.getInstance().recordException(it) }
                }
            checked = true
        }
    }

    private suspend fun check() {
        val current = identity()
        val stored = mmkv.decodeString(IDENTITY_KEY)
        if (stored != null && stored != current) {
            val refs = remapper.collectRefs()
            val prints = refs.mapNotNull { id -> mmkv.decodeString(PRINT_PREFIX + id)?.let(MediaPrint::decode)?.let { id to it } }.toMap()
            val plan = planRemap(refs, prints, queryPrints(null))
            val result = remapper.apply(plan)
            Log.i(TAG, "media ids changed: ${refs.size} in use, ${result.moved} moved, ${result.dropped} not found")
            // The old prints belong to the old ids; fresh ones are written below.
            mmkv.allKeys()?.filter { it.startsWith(PRINT_PREFIX) }?.let { mmkv.removeValuesForKeys(it.toTypedArray()) }
        }
        refreshPrints(remapper.collectRefs())
        mmkv.encode(IDENTITY_KEY, current)
    }

    /** Stores a print for every id in use and forgets prints nothing uses any more. */
    private fun refreshPrints(refs: Set<Long>) {
        val found = queryPrints(refs)
        found.forEach { (id, print) -> mmkv.encode(PRINT_PREFIX + id, print.encode()) }
        mmkv.allKeys()
            ?.filter { it.startsWith(PRINT_PREFIX) && it.removePrefix(PRINT_PREFIX).toLongOrNull() !in refs }
            ?.let { if (it.isNotEmpty()) mmkv.removeValuesForKeys(it.toTypedArray()) }
    }

    /** Prints of the given ids (all videos and songs when [ids] is null). */
    private fun queryPrints(ids: Set<Long>?): List<Pair<Long, MediaPrint>> {
        if (ids != null && ids.isEmpty()) return emptyList()
        val uri = MediaStore.Files.getContentUri("external")
        val folderColumn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.MediaColumns.RELATIVE_PATH
        } else {
            @Suppress("DEPRECATION") MediaStore.MediaColumns.DATA
        }
        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.MEDIA_TYPE,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            folderColumn,
        )
        val typeFilter = "${MediaStore.Files.FileColumns.MEDIA_TYPE} IN (" +
            "${MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO},${MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO})"
        val out = ArrayList<Pair<Long, MediaPrint>>()
        val batches = ids?.chunked(500) ?: listOf(null)
        for (batch in batches) {
            val selection = if (batch == null) typeFilter
            else "$typeFilter AND ${MediaStore.Files.FileColumns._ID} IN (${batch.joinToString(",")})"
            context.contentResolver.query(uri, projection, selection, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val raw = c.getString(4).orEmpty()
                    val folder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        raw.trim('/')
                    } else {
                        relativeFolderOf(raw) ?: raw.substringBeforeLast('/', "")
                    }
                    out += c.getLong(0) to MediaPrint(
                        type = c.getInt(1),
                        folder = folder,
                        name = c.getString(2).orEmpty(),
                        size = c.getLong(3),
                    )
                }
            }
        }
        return out
    }

    /**
     * Which phone and which media index the stored ids belong to. ANDROID_ID differs on another
     * phone (and after a reset); it's hashed and never leaves the device. The media index version
     * changes when Android rebuilds it (Android 10+).
     */
    private fun identity(): String {
        val androidId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID).orEmpty()
        val device = MessageDigest.getInstance("SHA-256").digest(androidId.toByteArray())
            .take(8).joinToString("") { "%02x".format(it) }
        val index = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { MediaStore.getVersion(context) }.getOrNull().orEmpty()
        } else {
            ""
        }
        return "$device|$index"
    }

    private fun canSeeWholeLibrary(): Boolean {
        fun granted(permission: String) =
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            granted(Manifest.permission.READ_MEDIA_VIDEO) && granted(Manifest.permission.READ_MEDIA_AUDIO)
        } else {
            granted(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    private companion object {
        const val TAG = "MediaIdGuard"
        const val IDENTITY_KEY = "media_identity"
        const val PRINT_PREFIX = "fp_"
    }
}

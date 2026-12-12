package com.devbytes.vixplayer.app.data.repository

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Hiding a video copies it into the vault with where it came from; unhiding puts it back in
 * that folder with its type — or in Movies when MediaStore won't take videos where it was.
 */
@RunWith(AndroidJUnit4::class)
class PrivateVaultTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val vault = PrivateVault(context)
    private val tag = "vault-test-${System.currentTimeMillis()}"
    private val created = mutableListOf<Uri>()

    @Before fun setUp() {
        assumeTrue("needs scoped storage", Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
        val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_VIDEO
        else Manifest.permission.READ_EXTERNAL_STORAGE
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .grantRuntimePermission(context.packageName, permission)
    }

    @After fun cleanUp() = runBlocking {
        created.forEach { runCatching { context.contentResolver.delete(it, null, null) } }
        context.contentResolver.query(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Video.Media._ID),
            "${MediaStore.Video.Media.DISPLAY_NAME} LIKE ?", arrayOf("$tag%"), null,
        )?.use { c ->
            while (c.moveToNext()) {
                runCatching {
                    context.contentResolver.delete(
                        Uri.withAppendedPath(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, c.getLong(0).toString()), null, null,
                    )
                }
            }
        }
        vault.list().filter { it.displayName.startsWith(tag) }.forEach { vault.delete(it) }
    }

    @Test fun aVideoComesBackToItsOwnFolder() = runBlocking {
        val video = insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "Movies/VaultTest", "$tag.mkv", "video/x-matroska")
        assertEquals(listOf(video.uri), vault.hide(listOf(video)).copied)

        val item = vault.list().single { it.displayName == "$tag.mkv" }
        assertTrue(vault.unhide(item))

        val restored = restoredRows()
        assertEquals(2, restored.size) // the original (not deleted here) and the restored copy
        assertTrue(restored.all { it.first == "Movies/VaultTest/" && it.second == "video/x-matroska" })
        assertTrue(vault.list().none { it.displayName == "$tag.mkv" })
    }

    @Test fun aVideoFromDownloadComesBackToMovies() = runBlocking {
        val video = insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, "Download/VaultTest", "$tag.mp4", "video/mp4")
        assertEquals(listOf(video.uri), vault.hide(listOf(video)).copied)

        val item = vault.list().single { it.displayName == "$tag.mp4" }
        assertTrue(vault.unhide(item))

        assertTrue(restoredRows().any { it.first == "Movies/" && it.second == "video/mp4" })
    }

    /** (relative path, MIME type) of every video row this test made. */
    private fun restoredRows(): List<Pair<String, String>> {
        val rows = mutableListOf<Pair<String, String>>()
        context.contentResolver.query(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.Video.Media.RELATIVE_PATH, MediaStore.Video.Media.MIME_TYPE),
            "${MediaStore.Video.Media.DISPLAY_NAME} LIKE ?", arrayOf("$tag%"), null,
        )?.use { c -> while (c.moveToNext()) rows += c.getString(0) to c.getString(1) }
        return rows
    }

    private fun insert(collection: Uri, folder: String, name: String, mime: String): VideoFile {
        val resolver = context.contentResolver
        val uri = resolver.insert(collection, ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        })!!
        created += uri
        resolver.openOutputStream(uri)!!.use { it.write(ByteArray(64 * 1024) { i -> i.toByte() }) }
        resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        val path = resolver.query(uri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)!!
            .use { it.moveToFirst(); it.getString(0) }
        return VideoFile(mediaStoreId = uri.lastPathSegment!!.toLong(), uri = uri, name = name, durationMs = 0, path = path, sizeBytes = 64 * 1024)
    }
}

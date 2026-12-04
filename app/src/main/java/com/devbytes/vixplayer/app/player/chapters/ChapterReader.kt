package com.devbytes.vixplayer.app.player.chapters

import android.content.Context
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileInputStream
import java.util.Locale

/**
 * Reads a video's chapters from the file: Matroska / WebM or MP4 / M4V / MOV, told apart by
 * their first bytes rather than the name. Local files only (`content://`, `file://`); a stream
 * or network share has no cheap random access, so it simply has no chapters.
 */
object ChapterReader {

    private const val TAG = "ChapterReader"

    /** The file's chapters, normalised (see [normalizeChapters]); empty when it has none. */
    suspend fun read(context: Context, uri: Uri): List<Chapter> = withContext(Dispatchers.IO) {
        if (uri.scheme != "content" && uri.scheme != "file") return@withContext emptyList()
        try {
            val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return@withContext emptyList()
            val stream = FileInputStream(pfd.fileDescriptor)
            FileChannelSource(stream.channel) { runCatching { stream.close() }; runCatching { pfd.close() } }.use {
                read(it, preferredLanguages())
            }
        } catch (e: Exception) {
            // Unreadable, not seekable (a pipe), revoked permission: no chapters, never a crash.
            Log.d(TAG, "No chapters for $uri: ${e.javaClass.simpleName}")
            emptyList()
        }
    }

    /** The parsing step on its own, for tests: sniff the container, read, normalise. */
    fun read(source: RandomAccessSource, languages: List<String> = emptyList()): List<Chapter> {
        val head = source.readExactly(0, minOf(12L, source.length).toInt()) ?: return emptyList()
        val raw = when {
            MatroskaChapters.matches(head) -> MatroskaChapters.read(source, languages)
            Mp4Chapters.matches(head) -> Mp4Chapters.read(source)
            else -> emptyList()
        }
        return normalizeChapters(raw)
    }

    /** The device language in both the 2-letter and the 3-letter forms chapter titles use. */
    private fun preferredLanguages(): List<String> {
        val locale = Locale.getDefault()
        return listOfNotNull(
            locale.toLanguageTag(),
            locale.language,
            runCatching { locale.isO3Language }.getOrNull(),
        ).filter { it.isNotBlank() }.distinct()
    }
}

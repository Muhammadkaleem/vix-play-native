package com.devbytes.vixplayer.app.player.chapters

import java.io.Closeable
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/**
 * Positional reads over a media file. Chapters can sit anywhere — an MKV's after the clusters,
 * an MP4's `moov` after `mdat` — so the parsers jump around rather than stream, and only ever
 * read the few boxes and elements they need, never the whole file.
 */
interface RandomAccessSource : Closeable {
    /** The file's size in bytes. */
    val length: Long

    /**
     * Reads up to [count] bytes at [position] into [buffer] from [offset]. Returns how many were
     * read, which is less than [count] only at the end of the file.
     */
    fun read(position: Long, buffer: ByteArray, offset: Int, count: Int): Int
}

/** [count] bytes at [position], or null when the file ends first. */
internal fun RandomAccessSource.readExactly(position: Long, count: Int): ByteArray? {
    if (count < 0 || position < 0 || position + count > length) return null
    val buffer = ByteArray(count)
    return if (read(position, buffer, 0, count) == count) buffer else null
}

/** An in-memory file: tests, and nothing else needs it. */
class ByteArraySource(private val bytes: ByteArray) : RandomAccessSource {
    override val length: Long get() = bytes.size.toLong()

    override fun read(position: Long, buffer: ByteArray, offset: Int, count: Int): Int {
        if (position >= bytes.size) return 0
        val n = minOf(count.toLong(), bytes.size - position).toInt()
        System.arraycopy(bytes, position.toInt(), buffer, offset, n)
        return n
    }

    override fun close() = Unit
}

/** A file opened through a file descriptor (a MediaStore `content://` or a `file://` URI). */
class FileChannelSource(
    private val channel: FileChannel,
    private val onClose: () -> Unit = {},
) : RandomAccessSource {
    override val length: Long = channel.size()

    override fun read(position: Long, buffer: ByteArray, offset: Int, count: Int): Int {
        val target = ByteBuffer.wrap(buffer, offset, count)
        var at = position
        while (target.hasRemaining()) {
            val n = channel.read(target, at)
            if (n <= 0) break // -1 at the end; a file channel never returns 0 with room left
            at += n
        }
        return target.position() - offset
    }

    override fun close() {
        try {
            channel.close()
        } catch (_: IOException) {
        } finally {
            onClose()
        }
    }
}

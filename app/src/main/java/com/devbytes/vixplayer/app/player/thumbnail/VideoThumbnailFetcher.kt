package com.devbytes.vixplayer.app.player.thumbnail

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import coil.ImageLoader
import coil.decode.DataSource
import coil.disk.DiskCache
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.request.Options
import coil.request.videoFrameMicros
import coil.request.videoFrameOption
import coil.request.videoFramePercent
import coil.size.Dimension
import java.io.FileOutputStream
import kotlin.math.roundToInt

/**
 * Library thumbnails for MediaStore videos, kept on disk between launches.
 *
 * Coil's VideoFrameDecoder decodes a frame from the video file on every request, and Coil keeps
 * decoded images only in memory, so every cold start decoded every visible card again. This
 * fetcher takes the same frame (the request's `videoFramePercent` / `videoFrameMicros`), stores
 * it as a small JPEG in Coil's disk cache and reads it from there next time. It handles only
 * `content://media/…/video/…` requests that ask for a frame; anything else, or a failure here,
 * falls through to the usual fetcher and decoder.
 *
 * The cache key includes the file's size and modified date, so a file that changes, or an id
 * MediaStore hands to another file after an index rebuild, gets a fresh frame.
 */
class VideoThumbnailFetcher(
    private val uri: Uri,
    private val options: Options,
    private val diskCache: DiskCache?,
) : Fetcher {

    override suspend fun fetch(): FetchResult? {
        val context = options.context
        val stamp = fileStamp(context) ?: return null
        val longEdge = thumbnailLongEdge(requestedLongEdge(options))
        val key = thumbnailCacheKey(
            uri = uri.toString(),
            stamp = stamp,
            percent = options.parameters.videoFramePercent(),
            micros = options.parameters.videoFrameMicros(),
            longEdge = longEdge,
        )

        diskCache?.openSnapshot(key)?.use { snapshot ->
            BitmapFactory.decodeFile(snapshot.data.toFile().path)?.let { cached ->
                return DrawableResult(BitmapDrawable(context.resources, cached), isSampled = true, DataSource.DISK)
            }
        }

        val frame = runCatching { extractFrame(context, longEdge) }.getOrNull() ?: return null
        diskCache?.openEditor(key)?.let { editor ->
            try {
                FileOutputStream(editor.data.toFile()).use { frame.compress(Bitmap.CompressFormat.JPEG, 85, it) }
                editor.commit()
            } catch (_: Exception) {
                editor.abort()
            }
        }
        return DrawableResult(BitmapDrawable(context.resources, frame), isSampled = true, DataSource.DISK)
    }

    /** "size:modified" from MediaStore, or null when the row can't be read (then Coil's usual path runs). */
    private fun fileStamp(context: Context): String? = runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(MediaStore.Video.Media.SIZE, MediaStore.Video.Media.DATE_MODIFIED),
            null, null, null,
        )?.use { c -> if (c.moveToFirst()) "${c.getLong(0)}:${c.getLong(1)}" else null }
    }.getOrNull()

    /** The frame Coil's VideoFrameDecoder would take, scaled so its long edge is [longEdge]. */
    private fun extractFrame(context: Context, longEdge: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val option = options.parameters.videoFrameOption() ?: MediaMetadataRetriever.OPTION_CLOSEST_SYNC
            val percent = options.parameters.videoFramePercent()
            val micros = options.parameters.videoFrameMicros()
            val timeUs = when {
                micros != null -> micros
                percent != null -> {
                    val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    (percent * durationMs).roundToInt().toLong() * 1_000L
                }
                else -> 0L
            }
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            if (width > 0 && height > 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                val (w, h) = fitLongEdge(width, height, longEdge)
                return retriever.getScaledFrameAtTime(timeUs, option, w, h)
            }
            val full = retriever.getFrameAtTime(timeUs, option) ?: return null
            val (w, h) = fitLongEdge(full.width, full.height, longEdge)
            if (w >= full.width) return full
            return Bitmap.createScaledBitmap(full, w, h, true).also { if (it !== full) full.recycle() }
        } finally {
            runCatching { retriever.release() }
        }
    }

    class Factory : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            if (!isMediaStoreVideo(data)) return null
            val params = options.parameters
            if (params.videoFramePercent() == null && params.videoFrameMicros() == null) return null
            return VideoThumbnailFetcher(data, options, imageLoader.diskCache)
        }
    }
}

private fun requestedLongEdge(options: Options): Int? {
    val w = (options.size.width as? Dimension.Pixels)?.px
    val h = (options.size.height as? Dimension.Pixels)?.px
    return listOfNotNull(w, h).maxOrNull()
}

/** Thumbnails are stored at one of three sizes, so a card and a full-width hero don't share a blurry one. */
internal fun thumbnailLongEdge(requested: Int?): Int = when {
    requested == null -> 640
    requested <= 320 -> 320
    requested <= 640 -> 640
    else -> 1280
}

internal fun thumbnailCacheKey(uri: String, stamp: String, percent: Double?, micros: Long?, longEdge: Int): String =
    "vthumb1|$uri|$stamp|${percent ?: ""}|${micros ?: ""}|$longEdge"

/** Width and height scaled down (never up) so the longer side is at most [longEdge]. */
internal fun fitLongEdge(width: Int, height: Int, longEdge: Int): Pair<Int, Int> {
    val long = maxOf(width, height)
    if (long <= longEdge) return width to height
    val scale = longEdge.toDouble() / long
    return (width * scale).roundToInt().coerceAtLeast(1) to (height * scale).roundToInt().coerceAtLeast(1)
}

internal fun isMediaStoreVideo(uri: Uri): Boolean =
    uri.scheme == "content" && uri.authority == MediaStore.AUTHORITY &&
        uri.pathSegments.contains("video") && runCatching { ContentUris.parseId(uri) >= 0 }.getOrDefault(false)

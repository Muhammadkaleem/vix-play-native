package com.devbytes.vixplayer.app.cast

/**
 * How a video reaches the receiver. Pure (no Android types), so the rules are unit-tested in
 * `CastMediaTest`.
 *
 * - A web link (http/https) is handed to the receiver as it is: the TV fetches it itself, so
 *   HLS/DASH keep working (their segment links are relative to the playlist).
 * - Anything only the phone can read (MediaStore `content://`, `file://`, `smb://`, `ftp://`)
 *   is served by [MediaHttpServer] on the phone's Wi-Fi address.
 * - Private-folder videos are never cast: the vault keeps them off other screens.
 * - RTSP isn't something a Cast receiver can open.
 */
sealed interface CastPlan {
    /** The receiver fetches [url] directly. */
    data class Direct(val url: String, val mime: String) : CastPlan

    /** The phone serves [uri] to the receiver. */
    data class Served(val uri: String, val mime: String) : CastPlan

    data class Refused(val reason: Reason) : CastPlan

    enum class Reason { PRIVATE, UNSUPPORTED_SCHEME }
}

object CastMedia {

    /**
     * @param uri the URI the local player plays.
     * @param resolvedMime the type the system reported for it (MediaStore / a content provider),
     *   or null when there is none.
     * @param isPrivate whether the file is in the private folder.
     */
    fun plan(uri: String, resolvedMime: String?, isPrivate: Boolean): CastPlan {
        if (isPrivate) return CastPlan.Refused(CastPlan.Reason.PRIVATE)
        val scheme = uri.substringBefore(':', "").lowercase()
        val mime = mimeFor(uri, resolvedMime)
        return when (scheme) {
            "http", "https" -> CastPlan.Direct(uri, mime)
            "content", "file", "smb", "ftp" -> CastPlan.Served(uri, mime)
            else -> CastPlan.Refused(CastPlan.Reason.UNSUPPORTED_SCHEME)
        }
    }

    /**
     * The content type the receiver is told. A real video type from the system wins; otherwise
     * it comes from the file extension, and falls back to MP4 (by far the most common).
     */
    fun mimeFor(uri: String, resolvedMime: String?): String {
        resolvedMime?.lowercase()?.takeIf {
            (it.startsWith("video/") || it.startsWith("audio/") || it in STREAM_TYPES) && it != "video/*"
        }?.let { return it }
        return EXTENSION_TYPES[extensionOf(uri)] ?: "video/mp4"
    }

    /** Lower-case extension of the URI's last path segment, without query or fragment. */
    fun extensionOf(uri: String): String {
        val path = uri.substringBefore('?').substringBefore('#')
        val name = path.substringAfterLast('/')
        return if ('.' in name) name.substringAfterLast('.').lowercase() else ""
    }

    private val STREAM_TYPES = setOf("application/x-mpegurl", "application/vnd.apple.mpegurl", "application/dash+xml")

    private val EXTENSION_TYPES = mapOf(
        "mp4" to "video/mp4",
        "m4v" to "video/mp4",
        "mov" to "video/quicktime",
        "webm" to "video/webm",
        "mkv" to "video/x-matroska",
        "ts" to "video/mp2t",
        "m2ts" to "video/mp2t",
        "avi" to "video/x-msvideo",
        "wmv" to "video/x-ms-wmv",
        "flv" to "video/x-flv",
        "3gp" to "video/3gpp",
        "m3u8" to "application/x-mpegURL",
        "mpd" to "application/dash+xml",
        "mp3" to "audio/mpeg",
        "m4a" to "audio/mp4",
        "aac" to "audio/aac",
        "flac" to "audio/flac",
        "ogg" to "audio/ogg",
        "opus" to "audio/ogg",
        "wav" to "audio/wav",
    )
}

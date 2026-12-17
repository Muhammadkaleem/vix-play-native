package com.devbytes.vixplayer.app.cast

import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.ui.common.AppText

/**
 * Pre-flight check: what a Chromecast running the Default Media Receiver can decode. There is
 * no transcoding on either side, so this is decided from the local file's track mimes *before*
 * a session is started, giving the user the PRD's "Incompatible media" state up front instead
 * of a black screen on the TV.
 *
 * Pure function — unit-tested in `CastCompatibilityTest`.
 */
enum class CastSupport { OK, WARN, INCOMPATIBLE }

data class CastVerdict(val support: CastSupport, val reason: String? = null)

object CastCompatibility {

    private val VIDEO_OK = setOf("video/avc", "video/x-vnd.on2.vp8", "video/x-vnd.on2.vp9")

    /** Decodable on Chromecast Ultra / Google TV but not the 1st–3rd gen dongles. */
    private val VIDEO_NEWER_ONLY get() = mapOf(
        "video/hevc" to AppText.get(R.string.codec_video, "HEVC"),
        "video/av01" to AppText.get(R.string.codec_video, "AV1"),
        "video/dolby-vision" to AppText.get(R.string.dolby_vision_video),
    )

    private val AUDIO_OK = setOf(
        "audio/mp4a-latm", "audio/mpeg", "audio/opus", "audio/vorbis", "audio/flac", "audio/raw",
    )

    /** Passed through to the TV; plays only if the TV/soundbar decodes Dolby. */
    private val AUDIO_PASSTHROUGH get() = mapOf(
        "audio/ac3" to AppText.get(R.string.codec_audio, "Dolby AC-3"),
        "audio/eac3" to AppText.get(R.string.codec_audio, "Dolby E-AC-3"),
        "audio/eac3-joc" to AppText.get(R.string.dolby_atmos_audio),
    )

    /** Containers no Cast receiver opens, whatever the codecs inside. */
    private val CONTAINER_NO = mapOf(
        "video/x-msvideo" to "AVI",
        "video/avi" to "AVI",
        "video/x-ms-wmv" to "WMV",
        "video/x-ms-asf" to "ASF",
        "video/x-flv" to "FLV",
    )

    /** Opened by Google TV and recent Chromecasts, not reliably by older ones. */
    private val CONTAINER_MAYBE = setOf("video/x-matroska", "video/mkv")

    /**
     * @param videoMime sample mime of the video track (null = audio-only file).
     * @param audioMime sample mime of the selected audio track (null = no audio).
     * @param containerMime the file's own type, as [CastMedia.mimeFor] gives it (null = unknown).
     */
    fun check(videoMime: String?, audioMime: String?, containerMime: String? = null): CastVerdict {
        val v = videoMime?.lowercase()
        val a = audioMime?.lowercase()
        val c = containerMime?.lowercase()

        CONTAINER_NO[c]?.let {
            return CastVerdict(
                CastSupport.INCOMPATIBLE,
                AppText.get(R.string.chromecast_can_t_play, AppText.get(R.string.cast_container_files, it)),
            )
        }

        if (v != null && v !in VIDEO_OK && v !in VIDEO_NEWER_ONLY) {
            return CastVerdict(CastSupport.INCOMPATIBLE, AppText.get(R.string.chromecast_can_t_play, prettyName(v)))
        }
        if (a != null && a !in AUDIO_OK && a !in AUDIO_PASSTHROUGH) {
            return CastVerdict(CastSupport.INCOMPATIBLE, AppText.get(R.string.chromecast_can_t_play, prettyName(a)))
        }
        VIDEO_NEWER_ONLY[v]?.let {
            return CastVerdict(CastSupport.WARN, AppText.get(R.string.needs_a_newer_chromecast_ultra_google_tv, it))
        }
        AUDIO_PASSTHROUGH[a]?.let {
            return CastVerdict(CastSupport.WARN, AppText.get(R.string.plays_only_if_your_tv_decodes_dolby, it))
        }
        if (c in CONTAINER_MAYBE) return CastVerdict(CastSupport.WARN, AppText.get(R.string.cast_mkv_may_not_play))
        return CastVerdict(CastSupport.OK)
    }

    private fun prettyName(mime: String): String = when (mime) {
        "video/mp4v-es" -> AppText.get(R.string.codec_video, "MPEG-4")
        "video/divx" -> AppText.get(R.string.codec_video, "DivX")
        "video/mpeg2" -> AppText.get(R.string.codec_video, "MPEG-2")
        "video/wvc1" -> AppText.get(R.string.codec_video, "VC-1 (WMV)")
        "video/3gpp" -> AppText.get(R.string.codec_video, "H.263")
        "audio/vnd.dts", "audio/vnd.dts.hd" -> AppText.get(R.string.codec_audio, "DTS")
        "audio/true-hd" -> AppText.get(R.string.codec_audio, "Dolby TrueHD")
        "audio/x-ms-wma" -> AppText.get(R.string.codec_audio, "WMA")
        "audio/alac" -> AppText.get(R.string.codec_audio, "ALAC")
        "audio/mpeg-l2" -> AppText.get(R.string.codec_audio, "MP2")
        else -> mime.substringAfter('/').uppercase().let {
            AppText.get(if (mime.startsWith("video/")) R.string.codec_video else R.string.codec_audio, it)
        }
    }
}

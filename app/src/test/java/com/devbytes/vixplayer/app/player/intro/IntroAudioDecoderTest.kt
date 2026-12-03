package com.devbytes.vixplayer.app.player.intro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Where a fingerprint starts, from the first sample MediaExtractor hands back. */
class IntroAudioDecoderTest {

    @Test fun noSampleMeansNoFingerprint() = assertNull(IntroAudioDecoder.startMsOf(-1L))

    // ffmpeg/HandBrake MP4s: the AAC encoder's 1024 priming samples sit before 0 (an edit list
    // trims them) — 64 ms at 16 kHz, ~23 ms at 44.1 kHz. That is still the start of the audio.
    @Test fun primingBeforeZeroCountsAsTheStart() {
        assertEquals(0L, IntroAudioDecoder.startMsOf(-64_000L))
        assertEquals(0L, IntroAudioDecoder.startMsOf(-23_219L))
    }

    @Test fun ordinaryTimesAreKept() {
        assertEquals(0L, IntroAudioDecoder.startMsOf(0L))
        assertEquals(1_515_400L, IntroAudioDecoder.startMsOf(1_515_400_000L))
    }
}

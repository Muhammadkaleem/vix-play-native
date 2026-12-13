package com.devbytes.vixplayer.app.player.chapters

import com.devbytes.vixplayer.app.testing.EnglishStrings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Real files written by ffmpeg (see `src/test/resources/chapters/make-fixtures.sh`) plus
 * hand-built Matroska / MP4 for the cases ffmpeg doesn't produce.
 */
class ChapterReaderTest {
    init {
        EnglishStrings.install()
    }


    private val expected = listOf(
        Chapter(0, "Opening"),
        Chapter(4_000, "The Heist"),
        Chapter(9_500, "Café — ending ✓"),
    )

    private fun fixture(name: String): ByteArray =
        requireNotNull(javaClass.getResourceAsStream("/chapters/$name")) { "missing fixture $name" }
            .use { it.readBytes() }

    private fun read(bytes: ByteArray, languages: List<String> = emptyList()) =
        ChapterReader.read(ByteArraySource(bytes), languages)

    // --- Files from ffmpeg ----------------------------------------------------------------

    @Test fun matroska() = assertEquals(expected, read(fixture("chapters.mkv")))

    @Test fun webm() = assertEquals(expected, read(fixture("chapters.webm")))

    @Test fun mp4WithMoovFirst() = assertEquals(expected, read(fixture("chapters.mp4")))

    @Test fun mp4WithMoovAfterTheMedia() = assertEquals(expected, read(fixture("chapters_moov_end.mp4")))

    @Test fun quickTimeMov() = assertEquals(expected, read(fixture("chapters.mov")))

    @Test fun mp4ChapterTrackWithoutChpl() = assertEquals(expected, read(fixture("chapters_track_only.mp4")))

    @Test fun mp4NeroChplWhenNoTrackPointsAtTheChapterTrack() {
        // Rename every `tref` so no track references the chapter track: only `chpl` is left.
        val bytes = fixture("chapters.mp4")
        val tref = "tref".toByteArray()
        var patched = 0
        for (i in 0..bytes.size - 4) {
            if ((0 until 4).all { bytes[i + it] == tref[it] }) {
                "xref".toByteArray().copyInto(bytes, i)
                patched++
            }
        }
        assertTrue(patched > 0)
        assertEquals(expected, read(bytes))
    }

    @Test fun filesWithoutChapters() {
        assertEquals(emptyList<Chapter>(), read(fixture("nochapters.mp4")))
        assertEquals(emptyList<Chapter>(), read(fixture("nochapters.mkv")))
    }

    @Test fun truncatedAndForeignFilesGiveNothingAndDoNotThrow() {
        for (name in listOf("chapters.mkv", "chapters_moov_end.mp4", "chapters.mov")) {
            val whole = fixture(name)
            for (cut in listOf(4, 40, whole.size / 3, whole.size - 200)) {
                read(whole.copyOf(cut)) // must not throw; what it finds doesn't matter
            }
        }
        assertEquals(emptyList<Chapter>(), read("RIFF....AVI LIST".toByteArray()))
        assertEquals(emptyList<Chapter>(), read(ByteArray(0)))
        assertEquals(emptyList<Chapter>(), read(ByteArray(4096) { 0x1A }))
    }

    // --- Hand-built Matroska --------------------------------------------------------------

    @Test fun matroskaChaptersAfterTheClustersAreFoundThroughTheSeekHead() {
        val chapters = mkvChapters(atom(0, "One"), atom(60_000, "Two"))
        val bytes = mkv(chapters, chaptersAfterClusters = true)
        assertEquals(listOf(Chapter(0, "One"), Chapter(60_000, "Two")), read(bytes))
    }

    @Test fun matroskaSeekHeadChainedToASecondSeekHead() {
        val chapters = mkvChapters(atom(0, "One"), atom(60_000, "Two"))
        val bytes = mkv(chapters, chaptersAfterClusters = true, secondSeekHead = true)
        assertEquals(listOf(Chapter(0, "One"), Chapter(60_000, "Two")), read(bytes))
    }

    @Test fun matroskaUnknownSizeSegment() {
        val bytes = mkv(mkvChapters(atom(0, "One"), atom(5_000, "Two")), unknownSize = true)
        assertEquals(2, read(bytes).size)
    }

    @Test fun matroskaUsesTheDefaultEditionAndSkipsHiddenDisabledAndLinkedChapters() {
        val other = el(ID_EDITION, atom(0, "Wrong edition"), atom(1_000, "Wrong edition 2"))
        val chosen = el(
            ID_EDITION,
            uintEl(ID_EDITION_DEFAULT, 1),
            atom(0, "Intro"),
            atom(10_000, "Hidden", extra = uintEl(ID_FLAG_HIDDEN, 1)),
            atom(20_000, "Disabled", extra = uintEl(ID_FLAG_ENABLED, 0)),
            atom(30_000, "In another file", extra = el(ID_SEGMENT_UID, ByteArray(16) { 7 })),
            atom(40_000, "Main"),
        )
        val bytes = mkv(el(ID_CHAPTERS, other, chosen))
        assertEquals(listOf(Chapter(0, "Intro"), Chapter(40_000, "Main")), read(bytes))
    }

    @Test fun matroskaPicksTheTitleInTheDevicesLanguage() {
        val a = atom(0, displays = listOf("Opening" to "eng", "Anfang" to "ger"))
        val b = atom(30_000, displays = listOf("Ending" to "eng", "Ende" to "ger"))
        val bytes = mkv(mkvChapters(a, b))
        assertEquals(listOf("Anfang", "Ende"), read(bytes, listOf("de-DE", "de", "deu")).map { it.title })
        assertEquals(listOf("Opening", "Ending"), read(bytes, listOf("fr")).map { it.title })
    }

    @Test fun matroskaLoneWrapperChapterUsesItsChildren() {
        val wrapper = atom(0, "Movie", extra = atom(0, "Part 1") + atom(45_000, "Part 2") + atom(90_000, "Part 3"))
        assertEquals(listOf("Part 1", "Part 2", "Part 3"), read(mkv(mkvChapters(wrapper))).map { it.title })
    }

    @Test fun untitledChaptersAreNumbered() {
        val bytes = mkv(mkvChapters(atom(0, displays = emptyList()), atom(5_000, displays = emptyList())))
        assertEquals(listOf("Chapter 1", "Chapter 2"), read(bytes).map { it.title })
    }

    // --- Hand-built MP4 ---------------------------------------------------------------------

    @Test fun neroChplVersionZero() {
        val chpl = box("chpl", byteArrayOf(0, 0, 0, 0) + byteArrayOf(2) +
            u64(0) + byteArrayOf(5) + "Start".toByteArray() +
            u64(75_000L * 10_000) + byteArrayOf(3) + "End".toByteArray())
        val bytes = box("ftyp", "isom".toByteArray() + ByteArray(4)) + box("moov", box("udta", chpl))
        assertEquals(listOf(Chapter(0, "Start"), Chapter(75_000, "End")), read(bytes))
    }

    // --- Helpers on the chapter list --------------------------------------------------------

    @Test fun normalizeSortsDedupesAndNeedsTwoChapters() {
        val raw = listOf(Chapter(9_000, " B "), Chapter(-5, "A"), Chapter(9_000, "dup"), Chapter(20_000, ""))
        assertEquals(listOf(Chapter(0, "A"), Chapter(9_000, "B"), Chapter(20_000, "Chapter 3")), normalizeChapters(raw))
        assertEquals(emptyList<Chapter>(), normalizeChapters(listOf(Chapter(0, "Only one"))))
    }

    @Test fun indexAtFindsTheChapterPlaying() {
        val list = listOf(Chapter(5_000, "a"), Chapter(10_000, "b"), Chapter(20_000, "c"))
        assertEquals(-1, list.indexAt(4_999))
        assertEquals(0, list.indexAt(5_000))
        assertEquals(1, list.indexAt(19_999))
        assertEquals(2, list.indexAt(1_000_000))
        assertEquals(null, list.titleAt(0))
        assertEquals("b", list.titleAt(12_000))
    }

    @Test fun withinDropsChaptersPastTheEnd() {
        val list = listOf(Chapter(0, "a"), Chapter(10_000, "b"), Chapter(20_000, "c"))
        assertEquals(2, list.within(15_000).size)
        assertEquals(3, list.within(0).size) // duration unknown
    }

    @Test fun thumbnailsComeFromJustInsideTheChapter() {
        val list = listOf(Chapter(0, "a"), Chapter(1_000, "b"), Chapter(60_000, "c"))
        assertEquals(999, list.thumbnailTimeMs(0)) // a short chapter: never inside the next one
        assertEquals(4_000, list.thumbnailTimeMs(1))
        assertEquals(63_000, list.thumbnailTimeMs(2))
    }

    // --- EBML / MP4 builders ----------------------------------------------------------------

    private companion object {
        const val ID_EBML = 0x1A45DFA3L
        const val ID_DOCTYPE = 0x4282L
        const val ID_SEGMENT = 0x18538067L
        const val ID_SEEK_HEAD = 0x114D9B74L
        const val ID_SEEK = 0x4DBBL
        const val ID_SEEK_ID = 0x53ABL
        const val ID_SEEK_POSITION = 0x53ACL
        const val ID_INFO = 0x1549A966L
        const val ID_TIMESCALE = 0x2AD7B1L
        const val ID_CLUSTER = 0x1F43B675L
        const val ID_TIMECODE = 0xE7L
        const val ID_CHAPTERS = 0x1043A770L
        const val ID_EDITION = 0x45B9L
        const val ID_EDITION_DEFAULT = 0x45DBL
        const val ID_ATOM = 0xB6L
        const val ID_UID = 0x73C4L
        const val ID_TIME_START = 0x91L
        const val ID_FLAG_HIDDEN = 0x98L
        const val ID_FLAG_ENABLED = 0x4598L
        const val ID_SEGMENT_UID = 0x6E67L
        const val ID_DISPLAY = 0x80L
        const val ID_STRING = 0x85L
        const val ID_LANGUAGE = 0x437CL
    }

    private fun idBytes(id: Long): ByteArray {
        val len = when {
            id > 0xFFFFFF -> 4
            id > 0xFFFF -> 3
            id > 0xFF -> 2
            else -> 1
        }
        return ByteArray(len) { i -> (id shr (8 * (len - 1 - i))).toByte() }
    }

    /** Always a 4-byte size, so an element's length doesn't depend on what it holds. */
    private fun sizeBytes(size: Int) = byteArrayOf(
        (0x10 or (size shr 24)).toByte(), (size shr 16).toByte(), (size shr 8).toByte(), size.toByte(),
    )

    private fun el(id: Long, data: ByteArray) = idBytes(id) + sizeBytes(data.size) + data
    private fun el(id: Long, vararg children: ByteArray) = el(id, children.fold(ByteArray(0)) { a, b -> a + b })
    private fun uintEl(id: Long, v: Long) = el(id, u64(v))
    private fun strEl(id: Long, s: String) = el(id, s.toByteArray())
    private fun u64(v: Long) = ByteArray(8) { i -> (v shr (8 * (7 - i))).toByte() }

    private fun atom(
        startMs: Long,
        title: String? = null,
        displays: List<Pair<String, String>> = listOfNotNull(title?.let { it to "eng" }),
        extra: ByteArray = ByteArray(0),
    ): ByteArray = el(
        ID_ATOM,
        uintEl(ID_UID, startMs + 1),
        uintEl(ID_TIME_START, startMs * 1_000_000),
        *displays.map { (text, lang) -> el(ID_DISPLAY, strEl(ID_STRING, text), strEl(ID_LANGUAGE, lang)) }.toTypedArray(),
        extra,
    )

    private fun mkvChapters(vararg atoms: ByteArray) = el(ID_CHAPTERS, el(ID_EDITION, *atoms))

    /**
     * A minimal Matroska file: EBML header, then a Segment holding a SeekHead, Info, a Cluster
     * and [chapters] — before the cluster, or after it and reachable only through the SeekHead
     * (directly, or via a second SeekHead at the end).
     */
    private fun mkv(
        chapters: ByteArray,
        chaptersAfterClusters: Boolean = false,
        secondSeekHead: Boolean = false,
        unknownSize: Boolean = false,
    ): ByteArray {
        val header = el(ID_EBML, strEl(ID_DOCTYPE, "matroska"))
        val info = el(ID_INFO, uintEl(ID_TIMESCALE, 1_000_000))
        val cluster = el(ID_CLUSTER, uintEl(ID_TIMECODE, 0), el(0xA3L, ByteArray(64)))
        fun seek(id: Long, pos: Long) = el(ID_SEEK, el(ID_SEEK_ID, idBytes(id)), uintEl(ID_SEEK_POSITION, pos))
        val seekLen = el(ID_SEEK_HEAD, seek(ID_INFO, 0)).size

        val body: ByteArray = if (!chaptersAfterClusters) {
            el(ID_SEEK_HEAD, seek(ID_INFO, seekLen.toLong())) + info + chapters + cluster
        } else if (!secondSeekHead) {
            // Positions are fixed-width, so a placeholder SeekHead has the final size.
            val placeholder = el(ID_SEEK_HEAD, seek(ID_INFO, 0), seek(ID_CHAPTERS, 0))
            val infoPos = placeholder.size.toLong()
            val chaptersPos = infoPos + info.size + cluster.size
            el(ID_SEEK_HEAD, seek(ID_INFO, infoPos), seek(ID_CHAPTERS, chaptersPos)) + info + cluster + chapters
        } else {
            val first = el(ID_SEEK_HEAD, seek(ID_INFO, 0), seek(ID_SEEK_HEAD, 0))
            val second = el(ID_SEEK_HEAD, seek(ID_CHAPTERS, 0))
            val secondPos = (first.size + info.size + cluster.size).toLong()
            val chaptersPos = secondPos + second.size
            el(ID_SEEK_HEAD, seek(ID_INFO, first.size.toLong()), seek(ID_SEEK_HEAD, secondPos)) + info + cluster +
                el(ID_SEEK_HEAD, seek(ID_CHAPTERS, chaptersPos)) + chapters
        }
        val segment = if (unknownSize) {
            idBytes(ID_SEGMENT) + byteArrayOf(0x01, -1, -1, -1, -1, -1, -1, -1) + body
        } else {
            el(ID_SEGMENT, body)
        }
        return header + segment
    }

    private fun box(type: String, body: ByteArray): ByteArray {
        val size = body.size + 8
        return byteArrayOf((size shr 24).toByte(), (size shr 16).toByte(), (size shr 8).toByte(), size.toByte()) +
            type.toByteArray(Charsets.ISO_8859_1) + body
    }
}

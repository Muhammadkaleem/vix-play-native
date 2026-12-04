package com.devbytes.vixplayer.app.player.chapters

/**
 * Reads the chapters of a Matroska / WebM file (EBML `Segment` → `Chapters` → `EditionEntry`
 * → `ChapterAtom`).
 *
 * Finding them: muxers usually write `Chapters` before the first `Cluster` (mkvmerge, ffmpeg),
 * so the segment's top-level elements are walked until a cluster; past that point only the
 * `SeekHead` index is followed (some tools append chapters at the end), so a file is never
 * scanned end to end.
 *
 * Which chapters: the default edition (else the first that isn't hidden); its top-level atoms
 * that aren't hidden or disabled. Atoms pointing into another file (`ChapterSegmentUID`, linked
 * "ordered chapters") are dropped: the player plays this file straight through. Nested
 * sub-chapters are only used when the edition holds a single wrapper atom.
 */
object MatroskaChapters {

    private const val ID_EBML = 0x1A45DFA3L
    private const val ID_SEGMENT = 0x18538067L
    private const val ID_SEEK_HEAD = 0x114D9B74L
    private const val ID_SEEK = 0x4DBBL
    private const val ID_SEEK_ID = 0x53ABL
    private const val ID_SEEK_POSITION = 0x53ACL
    private const val ID_CHAPTERS = 0x1043A770L
    private const val ID_CLUSTER = 0x1F43B675L

    private const val ID_EDITION = 0x45B9L
    private const val ID_EDITION_HIDDEN = 0x45BDL
    private const val ID_EDITION_DEFAULT = 0x45DBL

    private const val ID_ATOM = 0xB6L
    private const val ID_TIME_START = 0x91L
    private const val ID_FLAG_HIDDEN = 0x98L
    private const val ID_FLAG_ENABLED = 0x4598L
    private const val ID_SEGMENT_UID = 0x6E67L
    private const val ID_DISPLAY = 0x80L
    private const val ID_STRING = 0x85L
    private const val ID_LANGUAGE = 0x437CL
    private const val ID_LANGUAGE_BCP47 = 0x437DL

    /** A `Chapters` element bigger than this isn't one worth reading. */
    private const val MAX_CHAPTERS_BYTES = 4 * 1024 * 1024
    private const val MAX_SEEK_HEAD_BYTES = 256 * 1024
    /** Top-level elements looked at before the first cluster (Void padding, Tags, …). */
    private const val MAX_TOP_LEVEL = 256

    /** True when the file starts with the EBML magic. */
    fun matches(head: ByteArray): Boolean =
        head.size >= 4 && head[0] == 0x1A.toByte() && head[1] == 0x45.toByte() &&
            head[2] == 0xDF.toByte() && head[3] == 0xA3.toByte()

    /**
     * The chapters in [source], in file order and not yet normalised; empty when there are none
     * or the file isn't readable Matroska. [languages] picks the title when a chapter carries
     * several (ISO 639-2 "eng" or BCP 47 "en", most preferred first).
     */
    fun read(source: RandomAccessSource, languages: List<String> = emptyList()): List<Chapter> {
        val ebml = header(source, 0) ?: return emptyList()
        if (ebml.id != ID_EBML || ebml.size < 0) return emptyList()

        // The Segment follows the EBML header (perhaps after Void padding).
        var pos = ebml.end
        var segment: Header? = null
        for (attempt in 0 until 8) {
            val h = header(source, pos) ?: return emptyList()
            if (h.id == ID_SEGMENT) {
                segment = h
                break
            }
            if (h.size < 0) return emptyList()
            pos = h.end
        }
        val seg = segment ?: return emptyList()
        val segStart = seg.dataStart
        val segEnd = if (seg.size < 0) source.length else minOf(seg.end, source.length)

        val seekHeads = ArrayDeque<Long>()
        val visitedSeekHeads = HashSet<Long>()
        var chaptersAt: Long? = null

        fun indexSeekHead(h: Header) {
            if (!visitedSeekHeads.add(h.start)) return
            val body = body(source, h, MAX_SEEK_HEAD_BYTES) ?: return
            for (seek in children(body, 0, body.size)) {
                if (seek.id != ID_SEEK) continue
                var target = -1L
                var position = -1L
                for (e in children(body, seek.dataStart.toInt(), seek.end.toInt())) {
                    when (e.id) {
                        ID_SEEK_ID -> target = uint(body, e)
                        ID_SEEK_POSITION -> position = uint(body, e)
                    }
                }
                if (position < 0) continue
                when (target) {
                    ID_CHAPTERS -> if (chaptersAt == null) chaptersAt = segStart + position
                    ID_SEEK_HEAD -> seekHeads.addLast(segStart + position)
                }
            }
        }

        // Walk the top level up to the first cluster.
        pos = segStart
        var looked = 0
        while (pos < segEnd && looked++ < MAX_TOP_LEVEL) {
            val h = header(source, pos) ?: break
            when (h.id) {
                ID_CHAPTERS -> return chaptersFrom(source, h, languages)
                ID_SEEK_HEAD -> indexSeekHead(h)
                ID_CLUSTER -> break
            }
            if (h.size < 0) break
            pos = h.end
        }

        // Then follow the index (including a second SeekHead at the end of the file).
        while (chaptersAt == null) {
            val next = seekHeads.removeFirstOrNull() ?: break
            val h = header(source, next) ?: continue
            if (h.id == ID_SEEK_HEAD) indexSeekHead(h)
        }
        val at = chaptersAt ?: return emptyList()
        val h = header(source, at) ?: return emptyList()
        return if (h.id == ID_CHAPTERS) chaptersFrom(source, h, languages) else emptyList()
    }

    private fun chaptersFrom(source: RandomAccessSource, h: Header, languages: List<String>): List<Chapter> {
        val body = body(source, h, MAX_CHAPTERS_BYTES) ?: return emptyList()
        val editions = children(body, 0, body.size)
            .filter { it.id == ID_EDITION }
            .map { edition(body, it) }
            .toList()
        val chosen = editions.firstOrNull { it.isDefault && !it.hidden }
            ?: editions.firstOrNull { !it.hidden }
            ?: editions.firstOrNull()
            ?: return emptyList()
        var atoms = chosen.atoms.filter { it.shown }
        // A lone wrapper ("Movie") whose children are the real chapters.
        if (atoms.size == 1 && atoms[0].children.count { it.shown } >= 2) {
            atoms = atoms[0].children.filter { it.shown }
        }
        return atoms.take(MAX_CHAPTERS).map { Chapter(it.startNs / 1_000_000L, it.title(languages)) }
    }

    private class Edition(val hidden: Boolean, val isDefault: Boolean, val atoms: List<Atom>)

    private class Atom(
        val startNs: Long,
        val hidden: Boolean,
        val enabled: Boolean,
        val linked: Boolean,
        val displays: List<Display>,
        val children: List<Atom>,
    ) {
        val shown get() = !hidden && enabled && !linked

        fun title(preferred: List<String>): String {
            for (lang in preferred) {
                displays.firstOrNull { d -> d.text.isNotBlank() && d.languages.any { sameLanguage(it, lang) } }
                    ?.let { return it.text }
            }
            return displays.firstOrNull { it.text.isNotBlank() }?.text.orEmpty()
        }
    }

    private class Display(val text: String, val languages: List<String>)

    private fun edition(buf: ByteArray, e: Header): Edition {
        var hidden = false
        var isDefault = false
        val atoms = ArrayList<Atom>()
        for (c in children(buf, e.dataStart.toInt(), e.end.toInt())) {
            when (c.id) {
                ID_EDITION_HIDDEN -> hidden = uint(buf, c) == 1L
                ID_EDITION_DEFAULT -> isDefault = uint(buf, c) == 1L
                ID_ATOM -> if (atoms.size < MAX_CHAPTERS) atoms += atom(buf, c, depth = 0)
            }
        }
        return Edition(hidden, isDefault, atoms)
    }

    private fun atom(buf: ByteArray, e: Header, depth: Int): Atom {
        var start = 0L
        var hidden = false
        var enabled = true
        var linked = false
        val displays = ArrayList<Display>()
        val children = ArrayList<Atom>()
        for (c in children(buf, e.dataStart.toInt(), e.end.toInt())) {
            when (c.id) {
                ID_TIME_START -> start = uint(buf, c)
                ID_FLAG_HIDDEN -> hidden = uint(buf, c) == 1L
                ID_FLAG_ENABLED -> enabled = uint(buf, c) != 0L
                ID_SEGMENT_UID -> linked = c.size > 0
                ID_DISPLAY -> displays += display(buf, c)
                ID_ATOM -> if (depth < 4 && children.size < MAX_CHAPTERS) children += atom(buf, c, depth + 1)
            }
        }
        return Atom(start, hidden, enabled, linked, displays, children)
    }

    private fun display(buf: ByteArray, e: Header): Display {
        var text = ""
        val languages = ArrayList<String>()
        for (c in children(buf, e.dataStart.toInt(), e.end.toInt())) {
            when (c.id) {
                ID_STRING -> text = string(buf, c)
                ID_LANGUAGE, ID_LANGUAGE_BCP47 -> languages += string(buf, c)
            }
        }
        // Matroska's default ChapLanguage.
        if (languages.isEmpty()) languages += "eng"
        return Display(text, languages)
    }

    // --- EBML -----------------------------------------------------------------------------

    /** An element header: its ID, where its data starts, and its size (-1 when unknown). */
    private class Header(val id: Long, val start: Long, val dataStart: Long, val size: Long) {
        val end: Long get() = dataStart + size
    }

    /** The element header at [pos] in the file, or null if it isn't valid EBML. */
    private fun header(source: RandomAccessSource, pos: Long): Header? {
        if (pos < 0 || pos >= source.length) return null
        val buf = ByteArray(12)
        val n = source.read(pos, buf, 0, 12)
        return parseHeader(buf, 0, n, pos)
    }

    /** Element headers inside [buf] between [from] and [to]. Stops at the first bad one. */
    private fun children(buf: ByteArray, from: Int, to: Int): Sequence<Header> = sequence {
        var pos = from
        val end = minOf(to, buf.size)
        while (pos < end) {
            val h = parseHeader(buf, pos, end, pos.toLong()) ?: break
            if (h.size < 0 || h.end > end) break
            yield(h)
            pos = h.end.toInt()
        }
    }

    /**
     * Parses an ID and a size from [buf] at [at] (no further than [limit]); positions in the
     * result are offset so that [at] is [absolute].
     */
    private fun parseHeader(buf: ByteArray, at: Int, limit: Int, absolute: Long): Header? {
        if (at >= limit) return null
        val first = buf[at].toInt() and 0xFF
        val idLen = vintLength(first)
        if (idLen == 0 || idLen > 4 || at + idLen > limit) return null
        var id = 0L
        for (i in 0 until idLen) id = (id shl 8) or (buf[at + i].toLong() and 0xFF)

        val sAt = at + idLen
        if (sAt >= limit) return null
        val sFirst = buf[sAt].toInt() and 0xFF
        val sLen = vintLength(sFirst)
        if (sLen == 0 || sAt + sLen > limit) return null
        var size = (sFirst and (0xFF ushr sLen)).toLong()
        var allOnes = size == (0xFF ushr sLen).toLong()
        for (i in 1 until sLen) {
            val b = buf[sAt + i].toLong() and 0xFF
            if (b != 0xFFL) allOnes = false
            size = (size shl 8) or b
        }
        val headerLen = idLen + sLen
        return Header(id, absolute, absolute + headerLen, if (allOnes) -1 else size)
    }

    /** The length of an EBML variable-size integer from its first byte (0 if invalid). */
    private fun vintLength(first: Int): Int {
        if (first == 0) return 0
        var mask = 0x80
        var len = 1
        while (first and mask == 0) {
            mask = mask ushr 1
            len++
        }
        return len
    }

    private fun body(source: RandomAccessSource, h: Header, max: Int): ByteArray? {
        if (h.size < 0 || h.size > max) return null
        return source.readExactly(h.dataStart, h.size.toInt())
    }

    private fun uint(buf: ByteArray, e: Header): Long {
        if (e.size > 8) return 0
        var v = 0L
        for (i in 0 until e.size.toInt()) v = (v shl 8) or (buf[e.dataStart.toInt() + i].toLong() and 0xFF)
        return v
    }

    private fun string(buf: ByteArray, e: Header): String =
        String(buf, e.dataStart.toInt(), e.size.toInt(), Charsets.UTF_8).trimEnd('\u0000').trim()

    /** "eng" ~ "en" ~ "en-US": ISO 639-2 vs BCP 47, compared on the base language. */
    internal fun sameLanguage(a: String, b: String): Boolean {
        val x = baseLanguage(a)
        val y = baseLanguage(b)
        return x.isNotEmpty() && x == y
    }

    private fun baseLanguage(code: String): String {
        val base = code.substringBefore('-').substringBefore('_').lowercase()
        return ISO3_TO_ISO1[base] ?: base
    }

    /** ISO 639-2 (B and T forms) to 639-1 for the languages a chapter title is likely in. */
    private val ISO3_TO_ISO1 = mapOf(
        "eng" to "en", "fre" to "fr", "fra" to "fr", "ger" to "de", "deu" to "de", "spa" to "es",
        "ita" to "it", "por" to "pt", "rus" to "ru", "jpn" to "ja", "chi" to "zh", "zho" to "zh",
        "kor" to "ko", "ara" to "ar", "hin" to "hi", "urd" to "ur", "tur" to "tr", "dut" to "nl",
        "nld" to "nl", "pol" to "pl", "swe" to "sv", "nor" to "no", "dan" to "da", "fin" to "fi",
        "gre" to "el", "ell" to "el", "heb" to "he", "ind" to "id", "may" to "ms", "msa" to "ms",
        "per" to "fa", "fas" to "fa", "tha" to "th", "vie" to "vi", "ukr" to "uk", "cze" to "cs",
        "ces" to "cs", "hun" to "hu", "rum" to "ro", "ron" to "ro", "ben" to "bn", "tam" to "ta",
        "tel" to "te", "pan" to "pa",
    )
}

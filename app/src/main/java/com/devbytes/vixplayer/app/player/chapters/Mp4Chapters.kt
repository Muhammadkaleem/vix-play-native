package com.devbytes.vixplayer.app.player.chapters

/**
 * Reads the chapters of an MP4 / M4V / MOV file. Two forms exist and either may be present:
 *
 *  - a **QuickTime chapter track**: a text track another track points at with `tref/chap`
 *    (HandBrake, Apple, ffmpeg); each sample is one chapter title, its time the chapter start;
 *  - a **Nero `chpl`** box in `moov/udta` (ffmpeg, MP4Box, older tools).
 *
 * The chapter track is preferred (titles aren't limited to 255 bytes and may be UTF-16), with
 * `chpl` as the fallback. Only box headers and the chapter track's small sample tables are
 * read; `mdat` is skipped by its size, so `moov` at the end of a large file costs a few reads.
 */
object Mp4Chapters {

    private const val MAX_SMALL_BOX = 1024 * 1024
    private const val MAX_TITLE_BYTES = 1024
    private const val MAX_TOP_LEVEL = 512
    private const val MAX_CHILDREN = 4096

    private val TOP_LEVEL_TYPES = setOf("ftyp", "moov", "mdat", "free", "skip", "wide", "pnot", "uuid")

    /** True when the file looks like an ISO base-media / QuickTime file. */
    fun matches(head: ByteArray): Boolean =
        head.size >= 8 && String(head, 4, 4, Charsets.ISO_8859_1) in TOP_LEVEL_TYPES

    /** The chapters in [source], not yet normalised; empty when there are none. */
    fun read(source: RandomAccessSource): List<Chapter> {
        val moov = children(source, 0, source.length, MAX_TOP_LEVEL).firstOrNull { it.type == "moov" }
            ?: return emptyList()
        val fromTrack = runCatching { chapterTrack(source, moov) }.getOrDefault(emptyList())
        if (fromTrack.size >= 2) return fromTrack
        val fromChpl = runCatching { nero(source, moov) }.getOrDefault(emptyList())
        return if (fromChpl.size >= 2) fromChpl else fromTrack.ifEmpty { fromChpl }
    }

    // --- Nero chpl ------------------------------------------------------------------------

    private fun nero(source: RandomAccessSource, moov: Box): List<Chapter> {
        val udta = child(source, moov, "udta") ?: return emptyList()
        val chpl = child(source, udta, "chpl") ?: return emptyList()
        val b = body(source, chpl) ?: return emptyList()
        val r = Reader(b)
        val version = r.u8()
        r.skip(3) // flags
        if (version >= 1) r.skip(4) // reserved
        val count = r.u8()
        val out = ArrayList<Chapter>(count)
        repeat(count) {
            if (r.remaining < 9) return out
            val start100ns = r.u64()
            val len = r.u8()
            if (r.remaining < len) return out
            val title = String(b, r.pos, len, Charsets.UTF_8)
            r.skip(len)
            out += Chapter(start100ns / 10_000L, title)
        }
        return out
    }

    // --- QuickTime chapter track ----------------------------------------------------------

    private fun chapterTrack(source: RandomAccessSource, moov: Box): List<Chapter> {
        val traks = children(source, moov.dataStart, moov.end).filter { it.type == "trak" }.toList()
        val ids = HashMap<Long, Box>()
        val chapterIds = LinkedHashSet<Long>()
        for (trak in traks) {
            trackId(source, trak)?.let { ids[it] = trak }
            val tref = child(source, trak, "tref") ?: continue
            for (chap in children(source, tref.dataStart, tref.end).filter { it.type == "chap" }) {
                val b = body(source, chap) ?: continue
                val r = Reader(b)
                while (r.remaining >= 4) chapterIds += r.u32()
            }
        }
        for (id in chapterIds) {
            val trak = ids[id] ?: continue
            val chapters = textSamples(source, trak)
            if (chapters.isNotEmpty()) return chapters
        }
        return emptyList()
    }

    private fun trackId(source: RandomAccessSource, trak: Box): Long? {
        val tkhd = child(source, trak, "tkhd") ?: return null
        val b = body(source, tkhd) ?: return null
        val r = Reader(b)
        val version = r.u8()
        r.skip(3)
        r.skip(if (version == 1) 16 else 8) // creation + modification time
        return if (r.remaining >= 4) r.u32() else null
    }

    private fun textSamples(source: RandomAccessSource, trak: Box): List<Chapter> {
        val mdia = child(source, trak, "mdia") ?: return emptyList()
        val hdlr = child(source, mdia, "hdlr")?.let { body(source, it) } ?: return emptyList()
        val handler = if (hdlr.size >= 12) String(hdlr, 8, 4, Charsets.ISO_8859_1) else ""
        if (handler != "text" && handler != "sbtl") return emptyList()

        val mdhd = child(source, mdia, "mdhd")?.let { body(source, it) } ?: return emptyList()
        val timescale = Reader(mdhd).run {
            val version = u8()
            skip(3)
            skip(if (version == 1) 16 else 8)
            u32()
        }
        if (timescale <= 0) return emptyList()

        val stbl = child(source, mdia, "minf")?.let { child(source, it, "stbl") } ?: return emptyList()
        val tables = children(source, stbl.dataStart, stbl.end).associateBy { it.type }

        // Sample times (stts: count × delta).
        val times = ArrayList<Long>()
        tables["stts"]?.let { body(source, it) }?.let { b ->
            val r = Reader(b)
            r.skip(4)
            var t = 0L
            val entries = r.u32()
            for (e in 0 until entries) {
                if (r.remaining < 8) break
                val count = r.u32()
                val delta = r.u32()
                for (i in 0 until count) {
                    if (times.size >= MAX_CHAPTERS) break
                    times += t
                    t += delta
                }
            }
        } ?: return emptyList()

        // Sample sizes (stsz: one size for all, or a table).
        val sizes = ArrayList<Int>()
        tables["stsz"]?.let { body(source, it) }?.let { b ->
            val r = Reader(b)
            r.skip(4)
            val common = r.u32()
            val count = minOf(r.u32(), MAX_CHAPTERS.toLong()).toInt()
            for (i in 0 until count) {
                sizes += if (common != 0L) common.toInt() else if (r.remaining >= 4) r.u32().toInt() else 0
            }
        } ?: return emptyList()

        // Chunk offsets (stco 32-bit / co64 64-bit) and samples per chunk (stsc).
        val offsets = ArrayList<Long>()
        val co = tables["stco"] ?: tables["co64"] ?: return emptyList()
        body(source, co)?.let { b ->
            val r = Reader(b)
            r.skip(4)
            val count = r.u32()
            for (i in 0 until count) {
                if (offsets.size >= MAX_CHAPTERS) break
                offsets += if (co.type == "co64") r.u64() else r.u32()
            }
        } ?: return emptyList()
        val stsc = ArrayList<Pair<Long, Long>>() // first chunk (1-based) → samples per chunk
        tables["stsc"]?.let { body(source, it) }?.let { b ->
            val r = Reader(b)
            r.skip(4)
            val count = r.u32()
            for (i in 0 until count) {
                if (r.remaining < 12) break
                val first = r.u32()
                val perChunk = r.u32()
                r.skip(4) // sample description index
                stsc += first to perChunk
            }
        }
        if (stsc.isEmpty()) stsc += 1L to 1L

        val count = minOf(times.size, sizes.size)
        val out = ArrayList<Chapter>(count)
        var sample = 0
        for (chunk in offsets.indices) {
            val chunkNo = chunk + 1L
            val perChunk = stsc.lastOrNull { it.first <= chunkNo }?.second ?: 1L
            var at = offsets[chunk]
            for (i in 0 until perChunk) {
                if (sample >= count) break
                val size = sizes[sample]
                val title = sampleText(source, at, size)
                out += Chapter(times[sample] * 1000L / timescale, title)
                at += size
                sample++
            }
            if (sample >= count) break
        }
        return out
    }

    /** A text sample: a 16-bit length, then UTF-8 (or UTF-16 with a byte-order mark). */
    private fun sampleText(source: RandomAccessSource, at: Long, size: Int): String {
        if (size < 2) return ""
        val b = source.readExactly(at, minOf(size, MAX_TITLE_BYTES + 2)) ?: return ""
        val len = minOf(((b[0].toInt() and 0xFF) shl 8) or (b[1].toInt() and 0xFF), b.size - 2)
        if (len <= 0) return ""
        val utf16 = len >= 2 && b[2] == 0xFE.toByte() && b[3] == 0xFF.toByte()
        return if (utf16) String(b, 4, len - 2, Charsets.UTF_16BE) else String(b, 2, len, Charsets.UTF_8)
    }

    // --- Boxes ----------------------------------------------------------------------------

    private class Box(val type: String, val dataStart: Long, val end: Long)

    private fun children(source: RandomAccessSource, from: Long, to: Long, max: Int = MAX_CHILDREN): Sequence<Box> =
        sequence {
            var pos = from
            val end = minOf(to, source.length)
            var n = 0
            while (pos + 8 <= end && n++ < max) {
                val h = source.readExactly(pos, 8) ?: break
                var size = Reader(h).u32()
                val type = String(h, 4, 4, Charsets.ISO_8859_1)
                var headerLen = 8
                if (size == 1L) {
                    val large = source.readExactly(pos + 8, 8) ?: break
                    size = Reader(large).u64()
                    headerLen = 16
                } else if (size == 0L) {
                    size = end - pos // runs to the end of its parent
                }
                if (size < headerLen || pos + size > end) break
                yield(Box(type, pos + headerLen, pos + size))
                pos += size
            }
        }

    private fun child(source: RandomAccessSource, parent: Box, type: String): Box? =
        children(source, parent.dataStart, parent.end).firstOrNull { it.type == type }

    private fun body(source: RandomAccessSource, box: Box): ByteArray? {
        val size = box.end - box.dataStart
        if (size < 0 || size > MAX_SMALL_BOX) return null
        return source.readExactly(box.dataStart, size.toInt())
    }

    /** Big-endian reads over a box body; reads past the end return 0 rather than throwing. */
    private class Reader(private val b: ByteArray) {
        var pos = 0
        val remaining get() = b.size - pos

        fun skip(n: Int) {
            pos = minOf(b.size, pos + n)
        }

        fun u8(): Int = if (pos < b.size) b[pos++].toInt() and 0xFF else 0

        fun u32(): Long {
            var v = 0L
            repeat(4) { v = (v shl 8) or u8().toLong() }
            return v
        }

        fun u64(): Long {
            var v = 0L
            repeat(8) { v = (v shl 8) or u8().toLong() }
            return v
        }
    }
}

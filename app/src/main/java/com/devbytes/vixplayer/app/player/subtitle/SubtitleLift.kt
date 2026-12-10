package com.devbytes.vixplayer.app.player.subtitle

/*
 * Moving subtitles up, clear of the player controls, while the controls show.
 *
 * Pure geometry, no Android types (Media3's Cue is mapped onto [CueSpot] by LiftedSubtitles).
 * Every value is a fraction of the subtitle area's height: 0 is its top and 1 its bottom. The
 * area is the video picture, which is where Media3 draws subtitles.
 */

/** Which edge of a cue sits on its line (Media3's ANCHOR_TYPE_START / MIDDLE / END). */
enum class LineAnchor { START, MIDDLE, END }

/** Where one cue sits, reduced to what a lift needs. The rules follow Media3's SubtitlePainter. */
sealed interface CueSpot {
    /** Media3's default spot: centred, the style's bottom padding above the bottom. */
    data class Default(val height: Float) : CueSpot

    /**
     * Placed at [line], a fraction of the height. Text is kept inside the area, as Media3 does;
     * a bitmap (libass, PGS) isn't ([clamped] = false).
     */
    data class Fraction(
        val line: Float,
        val anchor: LineAnchor,
        val height: Float,
        val clamped: Boolean = true,
    ) : CueSpot

    /** Placed by text line: [line] counts from the top when ≥ 0, from the bottom when < 0 (-1 = last). */
    data class LineNumber(val line: Float, val lineHeight: Float, val height: Float) : CueSpot

    /** Left where it is (vertical text). */
    data object Fixed : CueSpot
}

/** A cue's top and bottom edges. */
data class CueExtent(val top: Float, val bottom: Float) {
    val middle: Float get() = (top + bottom) / 2f
}

/** Where the cue is drawn with [bottomPadding] (the style's) under default-placed text; null if fixed. */
fun CueSpot.extent(bottomPadding: Float): CueExtent? = when (this) {
    is CueSpot.Default -> (1f - bottomPadding).let { bottom -> CueExtent(bottom - height, bottom) }
    is CueSpot.Fraction -> {
        val top = when (anchor) {
            LineAnchor.START -> line
            LineAnchor.MIDDLE -> line - height / 2f
            LineAnchor.END -> line - height
        }
        if (clamped) keptInside(top, height) else CueExtent(top, top + height)
    }
    is CueSpot.LineNumber -> {
        val top = if (line >= 0f) line * lineHeight else 1f + (line + 1f) * lineHeight - height
        keptInside(top, height)
    }
    CueSpot.Fixed -> null
}

private fun keptInside(top: Float, height: Float): CueExtent {
    val placed = when {
        top + height > 1f -> 1f - height
        top < 0f -> 0f
        else -> top
    }
    return CueExtent(placed, placed + height)
}

/**
 * True for cues in the bottom block — those whose middle is in the lower half. The block moves
 * as one, so the lines of a subtitle (and the outline, shadow and fill images libass draws for
 * one line) keep their places against each other. Cues in the upper half (signs, top-placed
 * lines) stay where they are.
 */
fun CueSpot.inBottomBlock(bottomPadding: Float): Boolean =
    extent(bottomPadding)?.let { it.middle > 0.5f } ?: false

/**
 * How far to move the bottom block up so that none of it reaches below `1 - lift`, where [lift]
 * is the part of the area the controls cover (from the bottom). 0 when nothing reaches that far.
 * The block never moves past the top of the area.
 */
fun liftShift(spots: List<CueSpot>, lift: Float, bottomPadding: Float): Float {
    if (lift <= 0f) return 0f
    val block = spots.mapNotNull { spot -> spot.extent(bottomPadding)?.takeIf { it.middle > 0.5f } }
    if (block.isEmpty()) return 0f
    val needed = block.maxOf { it.bottom } - (1f - lift)
    if (needed <= 0f) return 0f
    return needed.coerceAtMost(block.minOf { it.top }.coerceAtLeast(0f))
}

/**
 * The part of the subtitle area the controls cover, from 0 (none) to 1 (all of it).
 *
 * [limitY] is the lowest a subtitle may reach — the top of the controls less a small gap — and
 * [areaTop] / [areaHeight] are the area's top and height, all in the same pixels.
 */
fun coveredFraction(limitY: Float, areaTop: Float, areaHeight: Float): Float {
    if (areaHeight <= 0f) return 0f
    return (1f - (limitY - areaTop) / areaHeight).coerceIn(0f, 1f)
}

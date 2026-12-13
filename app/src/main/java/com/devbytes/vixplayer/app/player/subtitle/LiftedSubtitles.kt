package com.devbytes.vixplayer.app.player.subtitle

import android.view.View
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import com.devbytes.vixplayer.app.data.repository.SubtitleStyle
import com.devbytes.vixplayer.app.ui.player.components.applySubtitleStyle

/**
 * The player's subtitles, drawn so they can move up clear of the controls.
 *
 * PlayerView hands every cue straight to its own [SubtitleView], with no way to change where a
 * cue goes. So that view is hidden and a second one takes its place in the video frame (same
 * size and position — it follows the aspect mode and the picture), fed from the player here.
 * Each cue reaches it either unchanged or, while the controls show, moved up by [liftShift].
 *
 * The user's style is applied as before ([setStyle]). With the controls hidden a cue is passed
 * on untouched unless it would come closer than [restingMargin] to the screen's bottom edge.
 */
@OptIn(UnstableApi::class)
class LiftedSubtitles(
    private val playerView: PlayerView,
    private val player: Player,
) : Player.Listener {

    private val original: SubtitleView? = playerView.subtitleView
    private val frame: ViewGroup? = original?.parent as? ViewGroup

    /** The view the subtitles are drawn in; null if PlayerView's layout isn't the expected one. */
    private val view: SubtitleView? = if (original != null && frame != null) {
        SubtitleView(playerView.context).also { ours ->
            original.visibility = View.GONE
            frame.addView(
                ours,
                frame.indexOfChild(original) + 1,
                ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
            )
        }
    } else {
        null
    }

    private var cues: List<Cue> = emptyList()
    private var style: SubtitleStyle = SubtitleStyle.DEFAULT

    /** Lowest a subtitle may reach, in PlayerView pixels (before any pinch zoom); null = no limit. */
    private var limitY: Float? = null

    /** 0 → controls hidden, 1 → controls shown; in between while they fade. */
    private var progress = 0f

    private val relayout = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> render() }

    init {
        if (view != null) {
            view.addOnLayoutChangeListener(relayout)
            frame?.addOnLayoutChangeListener(relayout)
            player.addListener(this)
            cues = player.currentCues.cues
            render()
        }
    }

    fun setStyle(style: SubtitleStyle) {
        this.style = style
        (view ?: original)?.applySubtitleStyle(style)
        render()
    }

    /** Where the controls start ([limitY], see the field) and how far they've faded in. */
    fun setLift(limitY: Float?, progress: Float) {
        if (limitY == this.limitY && progress == this.progress) return
        this.limitY = limitY
        this.progress = progress
        render()
    }

    override fun onCues(cueGroup: CueGroup) {
        cues = cueGroup.cues
        render()
    }

    /** Detaches from the player and gives the frame back to PlayerView's own subtitle view. */
    fun release() {
        player.removeListener(this)
        view?.removeOnLayoutChangeListener(relayout)
        frame?.removeOnLayoutChangeListener(relayout)
        view?.let { frame?.removeView(it) }
        original?.visibility = View.VISIBLE
    }

    private fun render() {
        val target = view ?: return
        val padding = style.bottomPaddingFraction
        val areaHeight = target.height.toFloat()
        val areaTop = topInPlayerView(target)
        val limit = limitY
        val lift = if (limit == null || progress <= 0f || areaHeight <= 0f) 0f
        else coveredFraction(limit, areaTop, areaHeight)
        // With the controls hidden too, nothing sits closer to the screen's bottom edge than
        // restingMargin: the style's padding is measured from the picture's bottom, which runs
        // off screen when cropping or zooming, and files place their own lines (ASS MarginV).
        val resting = if (areaHeight <= 0f || playerView.height <= 0) 0f
        else coveredFraction(playerView.height - restingMargin(), areaTop, areaHeight)

        val spots = if ((lift > 0f || resting > 0f) && cues.isNotEmpty()) {
            val aspect = target.width / areaHeight
            cues.map { it.spot(style.textSizeFraction, aspect) }
        } else {
            emptyList()
        }
        // The move itself follows the fade, so it eases in and out over the whole of it (easing
        // the covered part instead would hold the text still until the cover reached it).
        val shift = maxOf(liftShift(spots, resting, padding), progress * liftShift(spots, lift, padding))
        if (shift <= 0f) {
            target.setBottomPaddingFraction(padding)
            target.setCues(cues)
            return
        }
        // Default-placed text moves through the bottom padding, the rest by its line.
        val defaultMoves = spots.any { it is CueSpot.Default && it.inBottomBlock(padding) }
        target.setBottomPaddingFraction(if (defaultMoves) padding + shift else padding)
        target.setCues(
            cues.mapIndexed { i, cue ->
                val spot = spots[i]
                if (spot is CueSpot.Default || !spot.inBottomBlock(padding)) cue else cue.lifted(spot, shift)
            },
        )
    }

    /** Smallest gap between a subtitle and the bottom of the screen, in PlayerView pixels. */
    private fun restingMargin(): Float {
        val density = playerView.resources.displayMetrics.density
        return maxOf(MIN_MARGIN_DP * density, MIN_MARGIN_FRACTION * playerView.height)
    }

    /** The view's top within PlayerView (the frame is centred, and runs past the edges when cropping). */
    private fun topInPlayerView(target: View): Float {
        var y = 0f
        var v: View = target
        while (v !== playerView) {
            y += v.top
            v = v.parent as? View ?: break
        }
        return y
    }

    private companion object {
        /** Resting margin: this much of the player's height, and never less than [MIN_MARGIN_DP]. */
        const val MIN_MARGIN_FRACTION = 0.11f
        const val MIN_MARGIN_DP = 48f

        /** A line of subtitle text, in text sizes (font line height with a little to spare). */
        const val LINE_HEIGHT_EM = 1.2f

        /** Media3 pads a text cue's box by this much of the text size, top and bottom. */
        const val INNER_PADDING_EM = 0.125f

        /**
         * Maps a cue onto [CueSpot]. [textSize] is the style's (embedded sizes are always
         * replaced by it, see applySubtitleStyle) and [aspect] the area's width over its height.
         */
        fun Cue.spot(textSize: Float, aspect: Float): CueSpot {
            if (verticalType != Cue.TYPE_UNSET) return CueSpot.Fixed
            val image = bitmap
            if (image != null) {
                if (line == Cue.DIMEN_UNSET) return CueSpot.Fixed
                val height = when {
                    bitmapHeight != Cue.DIMEN_UNSET -> bitmapHeight
                    size != Cue.DIMEN_UNSET && image.width > 0 -> size * image.height / image.width * aspect
                    else -> return CueSpot.Fixed
                }
                return CueSpot.Fraction(line, anchorOf(lineAnchor), height, clamped = false)
            }
            val lineHeight = textSize * LINE_HEIGHT_EM
            val lines = (text?.count { it == '\n' } ?: 0) + 1
            val height = lines * lineHeight + 2 * INNER_PADDING_EM * textSize
            return when {
                line == Cue.DIMEN_UNSET -> CueSpot.Default(height)
                // Media3 treats any other line type (numbered or unset) as a line number.
                lineType == Cue.LINE_TYPE_FRACTION -> CueSpot.Fraction(line, anchorOf(lineAnchor), height)
                else -> CueSpot.LineNumber(line, lineHeight, height)
            }
        }

        fun anchorOf(type: Int): LineAnchor = when (type) {
            Cue.ANCHOR_TYPE_END -> LineAnchor.END
            Cue.ANCHOR_TYPE_MIDDLE -> LineAnchor.MIDDLE
            else -> LineAnchor.START
        }

        fun Cue.lifted(spot: CueSpot, shift: Float): Cue = when (spot) {
            is CueSpot.Fraction -> buildUpon().setLine(line - shift, Cue.LINE_TYPE_FRACTION).build()
            is CueSpot.LineNumber -> buildUpon().setLine(line - shift / spot.lineHeight, lineType).build()
            else -> this
        }
    }
}

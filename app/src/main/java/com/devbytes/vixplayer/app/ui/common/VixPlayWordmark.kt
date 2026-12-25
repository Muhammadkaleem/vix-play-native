package com.devbytes.vixplayer.app.ui.common

import androidx.compose.ui.unit.LayoutDirection
import com.devbytes.vixplayer.app.R
import androidx.compose.ui.res.stringResource
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.devbytes.vixplayer.app.ui.theme.LogoScript
import com.devbytes.vixplayer.app.ui.theme.WordmarkSpectrum
import kotlin.math.PI
import kotlin.math.sin

/**
 * The VixPlay logo: "VixPlay" in brush lettering (Kaushan Script) with the brand colours flowing
 * through it. Each time the header appears a wave runs along the letters and the colours go round
 * once, then it rests; the first time after launch the word is also painted on from left to right
 * ([paintOnce]). With the system's animations off it is drawn still.
 *
 * It must come to rest: while anything on screen moves, every frame is drawn again. Moving all the
 * time, it kept the drawing thread busy for as long as Home was open (~65 % of a core on an
 * emulator, 0 at rest) and every scroll had to share it.
 *
 * Drawn rather than composed: each letter is measured once, then drawn at its place in the word
 * (kerning kept) and lifted by the wave; the gradient is laid over the letters with SrcIn in an
 * offscreen layer, and the paint-on edge cuts it with DstIn. Frames only redraw — no
 * recomposition or layout.
 */
@Composable
fun VixPlayWordmark(
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 30.sp,
    wave: Boolean = true,
    paintOnce: Boolean = false,
) {
    val context = LocalContext.current
    val still = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val style = remember(fontSize) { TextStyle(fontFamily = LogoScript, fontSize = fontSize) }
    val measurer = rememberTextMeasurer()
    // The logo always reads left to right, also when the app is laid out right to left (Urdu).
    val word = remember(style, measurer) { measurer.measure(WORD, style, layoutDirection = LayoutDirection.Ltr) }
    val letters = remember(word) {
        WORD.indices.map { i ->
            Letter(
                measurer.measure(WORD.substring(i, i + 1), style, layoutDirection = LayoutDirection.Ltr),
                word.getHorizontalPosition(i, true),
            )
        }
    }

    val density = LocalDensity.current
    val fontPx = with(density) { fontSize.toPx() }
    val liftPx = if (wave && !still) with(density) { WordmarkMotion.LIFT_DP.dp.toPx() } else 0f
    // The script's line box starts well above its tallest letters; skip that empty band.
    val inkTop = fontPx * INK_TOP_EM
    // Brush strokes overshoot their advance (the V's entry, the y's tail).
    val padX = fontPx * 0.12f
    val padTop = liftPx + with(density) { 2.dp.toPx() }
    val widthPx = word.size.width + 2 * padX
    val heightPx = word.size.height - inkTop + padTop + with(density) { 2.dp.toPx() }

    val clock = remember { Animatable(0f) }
    LaunchedEffect(still) {
        if (!still) {
            clock.animateTo(
                WordmarkMotion.CYCLE_MS.toFloat(),
                tween(WordmarkMotion.CYCLE_MS, easing = LinearEasing),
            )
        }
    }
    // Paint-on: once per launch, wherever the header first appears.
    val paint = remember {
        Animatable(if (paintOnce && !still && !WordmarkIntro.shown) 0f else 1f)
    }
    LaunchedEffect(Unit) {
        if (paint.value < 1f) {
            WordmarkIntro.shown = true
            paint.animateTo(1f, tween(WordmarkMotion.PAINT_MS, easing = FastOutSlowInEasing))
        }
    }

    Spacer(
        modifier
            .semantics {
                contentDescription = WORD
                heading()
            }
            .size(with(density) { widthPx.toDp() }, with(density) { heightPx.toDp() })
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithCache {
                // The spectrum is twice the word's width, so about half of it shows at a time.
                val tile = word.size.width * 2f
                val gradient = Brush.linearGradient(
                    colors = WordmarkSpectrum,
                    start = Offset.Zero,
                    end = Offset(tile, 0f),
                    tileMode = TileMode.Repeated,
                )
                val feather = fontPx * 0.8f
                onDrawBehind {
                    val t = clock.value
                    letters.forEachIndexed { i, letter ->
                        val lift = if (liftPx == 0f) 0f else WordmarkMotion.lift(t, i) * liftPx
                        // Only the alpha matters: the gradient below replaces the colour.
                        drawText(letter.layout, color = Color.Black, topLeft = Offset(padX + letter.x, padTop - inkTop - lift))
                    }
                    val shift = WordmarkMotion.flow(t) * tile
                    // Moves the pattern right, the way the wave travels.
                    translate(left = shift) {
                        drawRect(gradient, topLeft = Offset(-shift, 0f), size = size, blendMode = BlendMode.SrcIn)
                    }
                    val p = paint.value
                    if (p < 1f) {
                        // A soft brush edge sweeps across; everything right of it is still blank.
                        val edge = p * (size.width + feather) - feather
                        drawRect(
                            Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = edge, endX = edge + feather),
                            blendMode = BlendMode.DstIn,
                        )
                    }
                }
            },
    )
}

private const val WORD = "VixPlay"

/** Kaushan Script's line box starts this far (in ems) above its tallest letters. */
private const val INK_TOP_EM = 0.22f

private class Letter(val layout: TextLayoutResult, val x: Float)

/** Whether the header has painted itself on since the app started. */
private object WordmarkIntro {
    var shown = false
}

/** Timing of the logo's motion. Pure, so it can be tested off-device. */
internal object WordmarkMotion {
    /** The whole motion: the wave passes at its start while the colours go round once. */
    const val CYCLE_MS = 2_500
    /** How far a letter rises at the crest. */
    const val LIFT_DP = 5f
    /** How long one letter takes to rise and settle. */
    const val RISE_MS = 560f
    /** Delay between neighbouring letters, which makes it travel along the word. */
    const val STAGGER_MS = 70f
    /** How long the first-launch paint-on takes. */
    const val PAINT_MS = 900

    /**
     * How far round the colours are at [timeMs], in laps: quick at first, slowing to a stop after
     * exactly one lap, where the word looks as it did at the start.
     */
    fun flow(timeMs: Float): Float =
        LinearOutSlowInEasing.transform((timeMs / CYCLE_MS).coerceIn(0f, 1f))

    /** Lift of letter [index] at [timeMs] into the cycle: 0 at rest, 1 at the crest. */
    fun lift(timeMs: Float, index: Int): Float {
        val local = (timeMs - index * STAGGER_MS) / RISE_MS
        return if (local <= 0f || local >= 1f) 0f else sin(PI * local).toFloat()
    }
}

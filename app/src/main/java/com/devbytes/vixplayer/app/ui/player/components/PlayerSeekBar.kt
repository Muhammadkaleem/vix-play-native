package com.devbytes.vixplayer.app.ui.player.components

import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.ui.common.AppText
import android.graphics.Bitmap
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.Canvas
import com.devbytes.vixplayer.app.ui.theme.OnScrim
import androidx.compose.ui.graphics.Color
import com.devbytes.vixplayer.app.ui.theme.ScrimStrong
import com.devbytes.vixplayer.app.ui.theme.TimecodeStyle
import com.devbytes.vixplayer.app.ui.common.LocalIsTv
import com.devbytes.vixplayer.app.player.chapters.Chapter
import com.devbytes.vixplayer.app.player.chapters.titleAt
import com.devbytes.vixplayer.app.player.chapters.within
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow

@Composable
fun PlayerSeekBar(
    positionMs: Long,
    bufferedMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    onScrubbingChange: (Boolean) -> Unit = {},
    frameLoader: (suspend (Long) -> Bitmap?)? = null,
    // Over video by default; a surface host (the audio player) passes its own content color.
    timecodeColor: Color = OnScrim.copy(alpha = 0.8f),
    /**
     * Seeks by a signed amount. When set, the bar takes remote / D-pad focus and ←/→ step it by
     * [KEY_STEP_MS] (held keys repeat).
     */
    onStep: ((Long) -> Unit)? = null,
    /** The ring round the thumb while focused: white over video; a surface host passes its own. */
    focusRingColor: Color = OnScrim,
    /** The file's chapters: cut into the track as gaps, named while scrubbing and beside the time. */
    chapters: List<Chapter> = emptyList(),
    /** Opens the chapter list from the chapter name beside the time; null leaves it plain text. */
    onChaptersClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    if (durationMs <= 0L) return
    val marks = remember(chapters, durationMs) { chapters.within(durationMs) }

    val fraction = (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    val bufferedFraction = (bufferedMs.toFloat() / durationMs).coerceIn(0f, 1f)
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(fraction) }
    val displayFraction = if (isDragging) dragFraction else fraction
    val accent = MaterialTheme.colorScheme.primary
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val active = isDragging || focused

    val previewMs = (dragFraction * durationMs).toLong()
    var previewFrame by remember { mutableStateOf<Bitmap?>(null) }
    // Same 5s bucketing as the surface scrub; cancellation gives latest-wins.
    LaunchedEffect(isDragging, previewMs / 5_000L, frameLoader) {
        previewFrame = if (isDragging && frameLoader != null) frameLoader(previewMs) else null
    }

    Column(modifier = modifier) {
        // Preview rides above the thumb, clamped so it never runs off either edge. It takes no
        // room in the layout (drawn above the bar instead), so the controls — and the subtitles
        // kept clear of them — don't move while scrubbing.
        if (isDragging && frameLoader != null) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .layout { measurable, constraints ->
                        val preview = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
                        layout(preview.width, 0) { preview.place(0, -preview.height) }
                    },
            ) {
                val cardWidth = 172.dp
                val maxOffset = (maxWidth - cardWidth).coerceAtLeast(0.dp)
                val offset = (maxWidth * displayFraction - cardWidth / 2)
                    .coerceIn(0.dp, maxOffset)
                ScrubPreview(
                    frame = previewFrame,
                    targetMs = previewMs,
                    chapterTitle = marks.titleAt(previewMs),
                    modifier = Modifier
                        .offset(x = offset)
                        .padding(bottom = 8.dp),
                )
            }
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                // Comfortable scrub target; the drawn track stays 4dp, centered.
                .height(32.dp)
                // Chapter gaps are cut out of the drawn track (BlendMode.Clear), which needs a layer.
                .then(if (marks.isEmpty()) Modifier else Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen })
                .then(
                    if (onStep == null) Modifier
                    else Modifier
                        .onKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                            when (event.key) {
                                Key.DirectionLeft -> { onStep(-KEY_STEP_MS); true }
                                Key.DirectionRight -> { onStep(KEY_STEP_MS); true }
                                else -> false
                            }
                        }
                        .focusable(interactionSource = interaction),
                )
                // One handler for both tap and drag: on press we jump to the touch's
                // absolute x (so a tap seeks to that point), track the finger while held,
                // and commit the seek on release. Absolute-position (not accumulated
                // delta) is what makes tap-to-seek land where you tapped.
                .pointerInput(durationMs) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        isDragging = true
                        onScrubbingChange(true)
                        dragFraction = (down.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        down.consume()
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            dragFraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                            change.consume()
                            if (!change.pressed) break
                        }
                        isDragging = false
                        onScrubbingChange(false)
                        onSeek((dragFraction * durationMs).toLong())
                    }
                },
        ) {
            val trackY = size.height / 2f
            // Slight capsule at rest; thickens while actively seeking or focused.
            val trackH = (if (active) 9.dp else 5.dp).toPx()
            val r = CornerRadius(trackH / 2f)

            // Background capsule track (dark, like the gesture pill track)
            drawRoundRect(
                color = ScrimStrong,
                topLeft = Offset(0f, trackY - trackH / 2f),
                size = Size(size.width, trackH),
                cornerRadius = r,
            )
            // Buffered
            drawRoundRect(
                color = OnScrim.copy(alpha = 0.3f),
                topLeft = Offset(0f, trackY - trackH / 2f),
                size = Size(size.width * bufferedFraction, trackH),
                cornerRadius = r,
            )
            // Progress — white fill, matching the pill sliders
            drawRoundRect(
                color = OnScrim,
                topLeft = Offset(0f, trackY - trackH / 2f),
                size = Size(size.width * displayFraction, trackH),
                cornerRadius = r,
            )
            // Chapter boundaries: thin gaps through every layer of the track (not at 0:00, and
            // never closer together than a few dp, so a file with hundreds of marks stays a bar).
            if (marks.isNotEmpty()) {
                val gapW = (if (active) 3.dp else 2.dp).toPx()
                val minSpacing = 4.dp.toPx()
                var lastX = Float.NEGATIVE_INFINITY
                for (chapter in marks) {
                    if (chapter.startMs <= 0L) continue
                    val x = size.width * (chapter.startMs.toFloat() / durationMs)
                    if (x - lastX < minSpacing) continue
                    lastX = x
                    drawRect(
                        color = Color.Black,
                        topLeft = Offset(x - gapW / 2f, trackY - trackH / 2f - 1f),
                        size = Size(gapW, trackH + 2f),
                        blendMode = BlendMode.Clear,
                    )
                }
            }
            // Thumb — accent, legible on both the white fill and the dark track
            val thumb = Offset(size.width * displayFraction, trackY)
            // Focused: a white ring marks the thumb as the remote's target.
            if (focused) drawCircle(color = focusRingColor, radius = 11.dp.toPx(), center = thumb)
            drawCircle(
                color = accent,
                radius = if (active) 8.dp.toPx() else 6.dp.toPx(),
                center = thumb,
            )
        }

        Spacer(Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val shownMs = if (isDragging) (dragFraction * durationMs).toLong() else positionMs
            Text(
                text = formatTimeMs(shownMs),
                style = TimecodeStyle,
                color = timecodeColor,
            )
            val chapterTitle = marks.titleAt(shownMs)
            if (chapterTitle != null) {
                ChapterLabel(
                    title = chapterTitle,
                    color = timecodeColor,
                    onClick = onChaptersClick,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            Text(
                text = formatTimeMs(durationMs),
                style = TimecodeStyle,
                color = timecodeColor,
            )
        }
    }
}

/**
 * "· The Heist ›" beside the playing time. A tap opens the chapter list. On a TV it stays out of
 * the remote's path (the list is in the options panel there): a focus stop between the seek bar
 * and Play would change how ↑/↓ move through the controls.
 */
@Composable
private fun ChapterLabel(
    title: String,
    color: Color,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val isTv = LocalIsTv.current
    // The row's free space is the Box's; only the words are the tap target, so a touch in the
    // empty stretch beside them still reaches the video's gestures.
    Box(modifier = modifier.padding(start = 4.dp, end = 8.dp)) {
        Text(
            text = if (onClick != null) "·  $title  ›" else "·  $title",
            style = MaterialTheme.typography.labelMedium,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .then(
                    if (onClick == null) Modifier
                    else Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .focusProperties { canFocus = !isTv }
                        .clickable(onClickLabel = AppText.get(R.string.chapters), onClick = onClick),
                )
                .padding(horizontal = 4.dp, vertical = 4.dp),
        )
    }
}

/** How far one ←/→ press moves a focused seek bar. */
const val KEY_STEP_MS = 10_000L

internal fun formatTimeMs(ms: Long): String {
    val s = ms / 1000
    val m = s / 60
    val h = m / 60
    return if (h > 0) "%d:%02d:%02d".format(h, m % 60, s % 60)
    else "%d:%02d".format(m, s % 60)
}

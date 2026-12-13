package com.devbytes.vixplayer.app.ui.audio

import com.devbytes.vixplayer.app.ui.common.AppText
import androidx.compose.ui.res.stringResource
import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.player.lyrics.LYRICS_OFFSET_STEP_COARSE_MS
import com.devbytes.vixplayer.app.player.lyrics.LYRICS_OFFSET_STEP_MS
import com.devbytes.vixplayer.app.player.lyrics.Lyrics
import com.devbytes.vixplayer.app.player.lyrics.LyricsTextSize
import com.devbytes.vixplayer.app.player.lyrics.formatLyricsOffset
import com.devbytes.vixplayer.app.ui.common.LocalIsTv
import com.devbytes.vixplayer.app.ui.library.components.LibraryEmptyState
import kotlinx.coroutines.delay

/** After the user scrolls the lyrics, they're left alone this long before following again. */
private const val FOLLOW_PAUSE_MS = 3_000L

/**
 * The lyrics area of the music player: synced lines that follow the song, a page of plain
 * lyrics, or what to do when the song has none.
 */
@Composable
fun LyricsPane(
    state: LyricsState,
    positionMs: Long,
    textSize: LyricsTextSize,
    onSeek: (Long) -> Unit,
    onChooseFile: (() -> Unit)?,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        when (state) {
            LyricsState.Off, LyricsState.Loading -> Unit
            is LyricsState.None -> LibraryEmptyState(
                iconRes = R.drawable.ic_lyrics,
                title = stringResource(R.string.no_lyrics_for_this_song),
                body = stringResource(R.string.put_a_lrc_file_named_like_the_song_in_the_same_f),
                primaryLabel = onChooseFile?.let { AppText.get(R.string.choose_a_file) },
                onPrimary = onChooseFile,
                secondaryLabel = AppText.get(R.string.lyrics_settings),
                onSecondary = onOpenSettings,
            )
            is LyricsState.Ready -> when (val lyrics = state.found.lyrics) {
                is Lyrics.Synced -> SyncedLyrics(
                    lyrics = lyrics,
                    positionMs = positionMs,
                    offsetMs = state.offsetMs,
                    textSize = textSize,
                    onSeek = onSeek,
                )
                is Lyrics.Plain -> PlainLyrics(text = lyrics.text, textSize = textSize)
            }
        }
    }
}

@Composable
private fun SyncedLyrics(
    lyrics: Lyrics.Synced,
    positionMs: Long,
    offsetMs: Long,
    textSize: LyricsTextSize,
    onSeek: (Long) -> Unit,
) {
    val current = lyrics.indexAt(positionMs, offsetMs)
    val listState = rememberLazyListState()
    val dragged by listState.interactionSource.collectIsDraggedAsState()
    // While the finger is on the list, and a moment after, the user reads where they like.
    var followAfter by remember { mutableLongStateOf(0L) }
    LaunchedEffect(dragged) {
        followAfter = if (dragged) Long.MAX_VALUE else SystemClock.uptimeMillis() + FOLLOW_PAUSE_MS
    }
    LaunchedEffect(current, followAfter, lyrics) {
        if (followAfter == Long.MAX_VALUE) return@LaunchedEffect
        val wait = followAfter - SystemClock.uptimeMillis()
        if (wait > 0) delay(wait)
        listState.animateScrollToItem(current.coerceAtLeast(0))
    }

    val isTv = LocalIsTv.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // The playing line sits a third of the way down; padding lets the first and last get there.
        val anchor = maxHeight * 0.3f
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = anchor, bottom = maxHeight - anchor),
            modifier = Modifier
                .fillMaxSize()
                .fadingEdges(),
        ) {
            itemsIndexed(lyrics.lines) { i, line ->
                LyricLineText(
                    text = line.text.ifEmpty { "♪" },
                    state = when {
                        i == current -> LineState.CURRENT
                        i < current -> LineState.PAST
                        else -> LineState.UPCOMING
                    },
                    textSize = textSize,
                    // Touch only: on a TV the remote would have to step through every line.
                    onClick = if (isTv) null else ({ onSeek((line.timeMs + offsetMs).coerceAtLeast(0L)) }),
                )
            }
        }
    }
}

private enum class LineState { PAST, CURRENT, UPCOMING }

/** Lines fade out at the top and bottom instead of being cut off. The colours are an alpha mask only. */
private fun Modifier.fadingEdges(): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.Transparent,
                0.08f to Color.Black,
                0.9f to Color.Black,
                1f to Color.Transparent,
            ),
            blendMode = BlendMode.DstIn,
        )
    }

@Composable
private fun LyricLineText(
    text: String,
    state: LineState,
    textSize: LyricsTextSize,
    onClick: (() -> Unit)?,
) {
    val scheme = MaterialTheme.colorScheme
    val color by animateColorAsState(
        targetValue = when (state) {
            LineState.CURRENT -> scheme.onSurface
            LineState.PAST -> scheme.onSurfaceVariant.copy(alpha = 0.45f)
            LineState.UPCOMING -> scheme.onSurfaceVariant.copy(alpha = 0.85f)
        },
        animationSpec = tween(250),
        label = "lyricColor",
    )
    val scale by animateFloatAsState(
        targetValue = if (state == LineState.CURRENT) 1f else 0.94f,
        animationSpec = tween(250),
        label = "lyricScale",
    )
    val size = textSize.sp
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge.copy(
            fontSize = size.sp,
            lineHeight = (size * 1.3f).sp,
            fontWeight = FontWeight.SemiBold,
        ),
        color = color,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
            .clip(RoundedCornerShape(12.dp))
            .then(
                if (onClick != null) {
                    Modifier.clickable(onClickLabel = AppText.get(R.string.play_from_this_line), onClick = onClick)
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

@Composable
private fun PlainLyrics(text: String, textSize: LyricsTextSize) {
    val size = (textSize.sp * 0.8f)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 16.dp),
    ) {
        Text(
            text = stringResource(R.string.these_lyrics_have_no_timings_so_they_don_t_follo),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = size.sp,
                lineHeight = (size * 1.45f).sp,
            ),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * Moves the lyrics' timing for this song while it plays: −/+ a tenth of a second, or a
 * whole second. Positive shows the lines later.
 */
@Composable
fun LyricsTimingBar(
    offsetMs: Long,
    onStep: (Long) -> Unit,
    onReset: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.lyrics_timing, formatLyricsOffset(offsetMs)),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onReset, enabled = offsetMs != 0L) { Text(stringResource(R.string.reset)) }
                TextButton(onClick = onDone) { Text(stringResource(R.string.done)) }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                StepButton("−1 s", Modifier.weight(1f)) { onStep(-LYRICS_OFFSET_STEP_COARSE_MS) }
                StepButton("−0.1 s", Modifier.weight(1f)) { onStep(-LYRICS_OFFSET_STEP_MS) }
                StepButton("+0.1 s", Modifier.weight(1f)) { onStep(LYRICS_OFFSET_STEP_MS) }
                StepButton("+1 s", Modifier.weight(1f)) { onStep(LYRICS_OFFSET_STEP_COARSE_MS) }
            }
            Text(
                text = stringResource(R.string.minus_shows_each_line_sooner_plus_later),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun StepButton(label: String, modifier: Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
        modifier = modifier,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

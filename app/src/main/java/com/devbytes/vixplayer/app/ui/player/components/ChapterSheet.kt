package com.devbytes.vixplayer.app.ui.player.components

import com.devbytes.vixplayer.app.ui.common.joinMeta
import androidx.compose.ui.res.pluralStringResource
import com.devbytes.vixplayer.app.ui.common.AppText
import com.devbytes.vixplayer.app.R
import androidx.compose.ui.res.stringResource
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.devbytes.vixplayer.app.player.chapters.Chapter
import com.devbytes.vixplayer.app.player.chapters.ChapterReader
import com.devbytes.vixplayer.app.player.chapters.thumbnailTimeMs
import com.devbytes.vixplayer.app.ui.common.LocalIsTv
import com.devbytes.vixplayer.app.ui.theme.TimecodeStyle
import kotlinx.coroutines.delay

/**
 * The chapters of the video at [uri], read from the file once per file (off the main thread);
 * empty until they're read, and for files without any.
 */
@Composable
fun rememberChapters(uri: String): List<Chapter> {
    val context = LocalContext.current.applicationContext
    var chapters by remember(uri) { mutableStateOf(emptyList<Chapter>()) }
    LaunchedEffect(uri) { chapters = ChapterReader.read(context, Uri.parse(uri)) }
    return chapters
}

/**
 * The chapter list: a frame from each chapter, its title, where it starts and how long it runs.
 * The chapter playing is marked and scrolled into view; a tap jumps to a chapter's start.
 * On a TV the remote starts on the chapter playing.
 */
@Composable
fun ChapterSheet(
    chapters: List<Chapter>,
    currentIndex: Int,
    durationMs: Long,
    frameLoader: suspend (Long) -> Bitmap?,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isTv = LocalIsTv.current
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (currentIndex - 1).coerceAtLeast(0))
    val currentFocus = remember { FocusRequester() }
    LaunchedEffect(isTv) {
        if (isTv && currentIndex >= 0) {
            delay(150)
            runCatching { currentFocus.requestFocus() }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.chapters),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp),
        )
        Text(
            text = pluralStringResource(R.plurals.n_chapters, chapters.size, chapters.size),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
        )
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = 16.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
        ) {
            itemsIndexed(chapters, key = { _, c -> c.startMs }) { index, chapter ->
                val end = chapters.getOrNull(index + 1)?.startMs ?: durationMs
                ChapterRow(
                    chapter = chapter,
                    lengthMs = if (end > chapter.startMs) end - chapter.startMs else null,
                    current = index == currentIndex,
                    thumbnailAtMs = chapters.thumbnailTimeMs(index),
                    frameLoader = frameLoader,
                    onClick = { onSelect(index) },
                    modifier = if (index == currentIndex) Modifier.focusRequester(currentFocus) else Modifier,
                )
            }
        }
    }
}

@Composable
private fun ChapterRow(
    chapter: Chapter,
    lengthMs: Long?,
    current: Boolean,
    thumbnailAtMs: Long,
    frameLoader: suspend (Long) -> Bitmap?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    var frame by remember(thumbnailAtMs) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(thumbnailAtMs) { frame = frameLoader(thumbnailAtMs) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (current) Modifier.background(colors.primary.copy(alpha = 0.12f)) else Modifier)
            .semantics { selected = current }
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(width = 96.dp, height = 54.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(colors.surfaceVariant),
        ) {
            frame?.let {
                Image(
                    bitmap = it.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(width = 96.dp, height = 54.dp),
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = chapter.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (current) FontWeight.SemiBold else FontWeight.Medium,
                color = if (current) colors.primary else colors.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = formatTimeMs(chapter.startMs),
                    style = TimecodeStyle,
                    color = colors.onSurfaceVariant,
                )
                val details = listOfNotNull(
                    lengthMs?.let { formatChapterLength(it) },
                    AppText.get(R.string.playing).takeIf { current },
                ).joinMeta("  ·  ")
                if (details.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.text_3, details),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (current) colors.primary else colors.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** "45 sec", "12 min", "1 h 5 min" — how long a chapter runs. */
internal fun formatChapterLength(ms: Long): String {
    val totalSec = ms / 1000
    return when {
        totalSec < 60 -> AppText.get(R.string.sec, totalSec)
        totalSec < 3600 -> AppText.get(R.string.min, (totalSec + 30) / 60)
        else -> {
            val minutes = (totalSec + 30) / 60
            if (minutes % 60 == 0L) "${minutes / 60} h" else AppText.get(R.string.h_min, minutes / 60, minutes % 60)
        }
    }
}

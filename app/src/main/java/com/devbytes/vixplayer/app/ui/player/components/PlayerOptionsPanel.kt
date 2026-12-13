package com.devbytes.vixplayer.app.ui.player.components

import com.devbytes.vixplayer.app.ui.common.AppText
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.res.Configuration
import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.ui.common.LocalIsTv
import com.devbytes.vixplayer.app.ui.common.TvSafeHorizontal

/** Live values shown on the option tiles (sub-labels, toggle/visibility state). */
data class PlayerOptionsValues(
    val speedLabel: String,
    val audioLabel: String?,   // null hides the Audio tile (mono source)
    val subtitlesLabel: String,
    val aspectLabel: String,
    val repeatLabel: String,
    val sleepLabel: String,
    val orientationLabel: String,
    val backgroundOn: Boolean,
    val isFavorite: Boolean,
    val canFavorite: Boolean,
    val hasNext: Boolean,
    val supportsPip: Boolean,
    /** The marked intro ("0:42–1:52" / "Not set"); null hides the tile — not a show's episode. */
    val introLabel: String? = null,
    /** End credits value ("From 45:10", "Not set"); null hides the tile — only a show's episodes have one. */
    val creditsLabel: String? = null,
    /** Lock and Orientation only make sense on a touch device; a TV hides them. */
    val touchControls: Boolean = true,
    /** "3 of 12" — the chapter playing; null hides the tile (the file has no chapters). */
    val chaptersLabel: String? = null,
    /** A–B repeat's state: "Off", "A 1:23 · tap for B", "1:23–1:45". */
    val abRepeatLabel: String = "",
)

// Reference palette: bright white content over a frosted, translucent dark panel.
private val HeaderColor = Color(0xE6FFFFFF)   // 90% white — section titles
private val IconColor = Color(0xF2FFFFFF)     // 95% white — tile icons/labels
private val LabelColor = Color(0xF2FFFFFF)
private val ValueColor = Color(0x8CFFFFFF)    // 55% white — value sub-label
private val HandleColor = Color(0x59FFFFFF)

/**
 * Slide-out player options panel, matched to the reference design: a right-anchored
 * frosted-glass sheet (a blurred frame of the current video under a translucent dark tint),
 * grouped icon tiles five-per-row. Tiles that pick a value open the existing bottom sheets;
 * cycle/toggle tiles act in place; the rest trigger + close. Only real actions are shown.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayerOptionsPanel(
    visible: Boolean,
    values: PlayerOptionsValues,
    onDismiss: () -> Unit,
    onSpeed: () -> Unit,
    onAudio: () -> Unit,
    onSubtitles: () -> Unit,
    onAspect: () -> Unit,
    onRepeat: () -> Unit,
    onAbRepeat: () -> Unit = {},
    onSleepTimer: () -> Unit,
    onLock: () -> Unit,
    onBackgroundPlay: () -> Unit,
    onOrientation: () -> Unit,
    onScreenshot: () -> Unit,
    onVideoInfo: () -> Unit,
    onEqualizer: () -> Unit,
    onPip: () -> Unit,
    onFavorite: () -> Unit,
    onPlayNext: () -> Unit,
    onShare: () -> Unit,
    onIntro: () -> Unit = {},
    onCredits: () -> Unit = {},
    onChapters: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val isPortrait = LocalConfiguration.current.orientation == Configuration.ORIENTATION_PORTRAIT
    val isTv = LocalIsTv.current
    // The panel composable persists across open/close, so reset the scroll to the top (handle)
    // each time it opens rather than reopening wherever it was last left.
    val scrollState = rememberScrollState()
    LaunchedEffect(visible) { if (visible) scrollState.scrollTo(0) }

    Box(modifier = modifier.fillMaxSize()) {
        // Light tap-catcher — the reference keeps the video at full brightness, so barely dim.
        AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.12f))
                    // Touch only: a remote must land on the tiles, not on this tap-catcher.
                    .focusProperties { canFocus = false }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
            )
        }

        BoxWithConstraints(Modifier.align(Alignment.CenterEnd)) {
            // Narrow right sheet in landscape (as in the reference), wider in portrait.
            val panelWidth = if (isPortrait) (maxWidth * 0.88f).coerceAtMost(460.dp)
            else (maxWidth * 0.42f).coerceIn(300.dp, 470.dp)
            val hPad = 12.dp
            val gap = 4.dp
            // TV overscan: tiles keep clear of the right edge; the panel's shade still reaches it.
            val safeEnd = if (isTv) TvSafeHorizontal else 0.dp
            val tileWidth = (panelWidth - hPad * 2 - safeEnd - gap * 4) / 5

            AnimatedVisibility(
                visible = visible,
                // Wipe: reveal/hide from the right edge (width grows/shrinks, content clipped)
                // rather than sliding the whole sheet in as a block.
                enter = expandHorizontally(tween(280), expandFrom = Alignment.End) + fadeIn(tween(220)),
                exit = shrinkHorizontally(tween(220), shrinkTowards = Alignment.End) + fadeOut(tween(180)),
            ) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .width(panelWidth),
                ) {
                    // Soft cinematic shadow (no blur, no box): a horizontal gradient that fades
                    // from transparent at the left edge (blending into the video) to a semi-dark
                    // backing toward the right screen edge — no hard border or rounded container.
                    Box(
                        Modifier.matchParentSize().background(
                            Brush.horizontalGradient(
                                colorStops = arrayOf(
                                    0.0f to Color(0x0008090C), // left edge — fully transparent
                                    0.40f to Color(0x2E08090C), // rgba(8,9,12,0.18)
                                    0.70f to Color(0x6608090C), // rgba(8,9,12,0.40)
                                    1.0f to Color(0xA608090C), // right edge — rgba(8,9,12,0.65)
                                ),
                            ),
                        ),
                    )

                    Column(
                        Modifier
                            .fillMaxHeight()
                            .safeDrawingPadding()
                            .verticalScroll(scrollState)
                            .padding(start = hPad, end = hPad + safeEnd, top = 8.dp, bottom = 8.dp),
                    ) {
                        Box(
                            Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(bottom = 6.dp)
                                .width(40.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(HandleColor),
                        )

                        Section(AppText.get(R.string.playback), gap) {
                            Tile(R.drawable.ic_speed, AppText.get(R.string.speed), values.speedLabel, tileWidth) { close(onDismiss, onSpeed) }
                            if (values.audioLabel != null) {
                                Tile(R.drawable.ic_audio_track, AppText.get(R.string.audio), values.audioLabel, tileWidth) { close(onDismiss, onAudio) }
                            }
                            Tile(R.drawable.ic_subtitles, AppText.get(R.string.subtitles), values.subtitlesLabel, tileWidth) { close(onDismiss, onSubtitles) }
                            Tile(R.drawable.ic_aspect, AppText.get(R.string.aspect_ratio), values.aspectLabel, tileWidth, onClick = onAspect)
                            if (values.chaptersLabel != null) {
                                Tile(R.drawable.ic_chapters, AppText.get(R.string.chapters), values.chaptersLabel, tileWidth) { close(onDismiss, onChapters) }
                            }
                        }

                        Section(AppText.get(R.string.playback_options), gap) {
                            Tile(R.drawable.ic_repeat, AppText.get(R.string.repeat_mode), values.repeatLabel, tileWidth, onClick = onRepeat)
                            Tile(R.drawable.ic_ab_repeat, AppText.get(R.string.a_b_repeat), values.abRepeatLabel, tileWidth, onClick = onAbRepeat)
                            Tile(R.drawable.ic_timer, AppText.get(R.string.sleep_timer_3), values.sleepLabel, tileWidth) { close(onDismiss, onSleepTimer) }
                            if (values.introLabel != null) {
                                Tile(R.drawable.ic_skip_next, AppText.get(R.string.skip_intro_2), values.introLabel, tileWidth) { close(onDismiss, onIntro) }
                            }
                            if (values.creditsLabel != null) {
                                Tile(R.drawable.ic_list, AppText.get(R.string.end_credits), values.creditsLabel, tileWidth) { close(onDismiss, onCredits) }
                            }
                            if (values.touchControls) {
                                Tile(R.drawable.ic_lock, AppText.get(R.string.lock_screen), tileWidth = tileWidth) { close(onDismiss, onLock) }
                            }
                            Tile(R.drawable.ic_background, AppText.get(R.string.background_play), if (values.backgroundOn) AppText.get(R.string.on) else AppText.get(R.string.off), tileWidth, onClick = onBackgroundPlay)
                            if (values.touchControls) {
                                Tile(R.drawable.ic_rotate, AppText.get(R.string.orientation), values.orientationLabel, tileWidth, onClick = onOrientation)
                            }
                        }

                        Section(AppText.get(R.string.tools), gap) {
                            Tile(R.drawable.ic_screenshot, AppText.get(R.string.screenshot), tileWidth = tileWidth) { close(onDismiss, onScreenshot) }
                            Tile(R.drawable.ic_info, AppText.get(R.string.video_info), tileWidth = tileWidth) { close(onDismiss, onVideoInfo) }
                            Tile(R.drawable.ic_equalizer, AppText.get(R.string.equalizer), tileWidth = tileWidth, iconTint = accent) { close(onDismiss, onEqualizer) }
                            if (values.supportsPip) {
                                // Spaces, not hyphens: the line breaker split "Picture-in-Pictu/re" mid-word in a narrow tile.
                                Tile(R.drawable.ic_pip, AppText.get(R.string.picture_in_picture_2), tileWidth = tileWidth) { close(onDismiss, onPip) }
                            }
                        }

                        Section(AppText.get(R.string.playlist_share), gap) {
                            if (values.canFavorite) {
                                Tile(R.drawable.ic_favorite, AppText.get(R.string.add_to_favorites_2), tileWidth = tileWidth, onClick = onFavorite)
                            }
                            Tile(R.drawable.ic_skip_next, AppText.get(R.string.play_next_2), tileWidth = tileWidth, enabled = values.hasNext) { close(onDismiss, onPlayNext) }
                            Tile(R.drawable.ic_share, AppText.get(R.string.share), tileWidth = tileWidth) { close(onDismiss, onShare) }
                        }

                        Spacer(Modifier.height(10.dp))
                    }
                }
            }
        }
    }
}

private fun close(onDismiss: () -> Unit, action: () -> Unit) {
    onDismiss()
    action()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Section(title: String, gap: Dp, content: @Composable FlowRowScope.() -> Unit) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        color = HeaderColor,
        modifier = Modifier.padding(start = 2.dp, top = 12.dp, bottom = 6.dp),
    )
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        maxItemsInEachRow = 5,
        content = content,
    )
}

@Composable
private fun Tile(
    @DrawableRes iconRes: Int,
    label: String,
    value: String? = null,
    tileWidth: Dp,
    enabled: Boolean = true,
    iconTint: Color = IconColor,
    onClick: () -> Unit,
) {
    val a = if (enabled) 1f else 0.35f
    val labelStyle = fittedLabelStyle(label, tileWidth - 4.dp)
    Column(
        modifier = Modifier
            .width(tileWidth)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = label,
            tint = iconTint.copy(alpha = iconTint.alpha * a),
            modifier = Modifier.size(26.dp),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = label,
            style = labelStyle,
            color = LabelColor.copy(alpha = LabelColor.alpha * a),
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (value != null) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 11.sp,
                color = ValueColor.copy(alpha = ValueColor.alpha * a),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * The tile label's style, shrunk just enough that its longest word fits [available] (never below
 * 70 %). Otherwise Compose breaks inside the word: "Backgroun / d Play" on a 1080p TV, where the
 * overscan margin narrows the tiles, and the same on phones with a large system font.
 */
@Composable
private fun fittedLabelStyle(label: String, available: Dp): TextStyle {
    val base = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 13.sp)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(label, available, base, density) {
        // A little headroom: a word measured a pixel under the width still broke on the TV.
        val availablePx = with(density) { available.toPx() } * 0.96f
        val widest = label.split(' ').filter { it.isNotEmpty() }.maxOfOrNull {
            measurer.measure(it, base, softWrap = false, maxLines = 1).size.width
        } ?: 0
        if (widest <= availablePx) base
        else {
            val k = (availablePx / widest).coerceAtLeast(0.7f)
            base.copy(fontSize = base.fontSize * k, lineHeight = base.lineHeight * k)
        }
    }
}

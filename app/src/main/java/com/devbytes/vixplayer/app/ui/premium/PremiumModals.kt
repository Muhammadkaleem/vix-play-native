package com.devbytes.vixplayer.app.ui.premium

import com.devbytes.vixplayer.app.ui.common.DurationText
import com.devbytes.vixplayer.app.ui.common.AppText
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.devbytes.vixplayer.app.ui.dashboard.cardEdge
import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.ui.theme.BrandEnd
import com.devbytes.vixplayer.app.ui.theme.BrandStart
import com.devbytes.vixplayer.app.ui.theme.OnScrim
import com.devbytes.vixplayer.app.ui.theme.ProGold
import com.devbytes.vixplayer.app.ui.theme.Success

/** A single Pro perk with its neon icon + one-line description. */
private data class ProFeature(val icon: Int, val title: String, val subtitle: String)

/**
 * What Pro actually changes — only ads. Every player feature (background play, equalizer, speed,
 * sleep timer, every format) is free for everyone, so it is listed as such rather than sold as a
 * Pro perk.
 */
private val proFeatures get() = listOf(
    ProFeature(R.drawable.ic_pro_noads, AppText.get(R.string.no_banner_or_inline_ads), AppText.get(R.string.a_clean_home_folders_search_and_history)),
    ProFeature(R.drawable.ic_pro_noads, AppText.get(R.string.no_full_screen_ads), AppText.get(R.string.nothing_between_you_and_the_next_video)),
    ProFeature(R.drawable.ic_pro_formats, AppText.get(R.string.everything_else_stays_free), AppText.get(R.string.background_play_equalizer_speed_sleep_timer_and)),
)

/**
 * Home's Pro card: the corners and edge of the cards around it, on black with a gold glow from the
 * top-left corner ([ProGold]) so it stands out. One row, with what Pro does highlighted under it.
 * The glow is still: a moving shine here kept the whole of Home redrawing.
 * Offer: a crown, "8 hours without ads" and what it takes. Active: the crown's ring shows how much
 * of the bank is left and the title counts down. Tapping anywhere starts the rewarded ad.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PremiumCard(
    isProActive: Boolean,
    proUntil: Long,
    loading: Boolean,
    onWatchAd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(isProActive, proUntil) {
        while (isProActive && System.currentTimeMillis() < proUntil) {
            now = System.currentTimeMillis()
            kotlinx.coroutines.delay(1000)
        }
        now = System.currentTimeMillis()
    }
    val remaining = (proUntil - now).coerceAtLeast(0)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ProGold.Surface)
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(ProGold.Glow.copy(alpha = 0.30f), ProGold.Glow.copy(alpha = 0f)),
                        center = Offset.Zero,
                        radius = size.width * 0.85f,
                    ),
                )
            }
            .cardEdge(16.dp, ProGold.Accent.copy(alpha = 0.22f))
            .clickable(
                onClickLabel = if (isProActive) AppText.get(R.string.extend, RewardConfig.perAdShort)
                else AppText.get(R.string.watch_ad_go_ad_free),
                onClick = onWatchAd,
            )
            .padding(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CrownBadge(
                progress = if (isProActive) {
                    (remaining.toFloat() / RewardConfig.MAX_BANK_MS).coerceIn(0f, 1f)
                } else null,
            )
            Column(Modifier.weight(1f)) {
                Text(
                    AppText.get(R.string.time_without_ads, if (isProActive) formatHm(remaining) else RewardConfig.label()),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = OnScrim,
                )
                Text(
                    if (isProActive) AppText.get(R.string.pro_card_active_body, RewardConfig.bankShort)
                    else AppText.get(R.string.pro_card_offer_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = OnScrim.copy(alpha = 0.7f),
                )
            }
            RewardPill(loading)
        }
        // What Pro changes: it removes ads, nothing else is gated. Wraps in longer languages.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BenefitChip(AppText.get(R.string.no_banners))
            BenefitChip(AppText.get(R.string.no_full_screen_ads))
        }
    }
}

@Composable
private fun BenefitChip(label: String) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(OnScrim.copy(alpha = 0.08f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(painterResource(R.drawable.ic_no_ads), null, tint = ProGold.Accent, modifier = Modifier.size(14.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = OnScrim)
    }
}

/** A crown on the gold gradient; with Pro active, a ring filled by [progress] around it. */
@Composable
private fun CrownBadge(progress: Float?) {
    Box(
        Modifier
            .size(40.dp)
            .then(
                if (progress == null) {
                    Modifier.background(Brush.linearGradient(listOf(ProGold.ButtonStart, ProGold.ButtonEnd)), CircleShape)
                } else {
                    Modifier.drawBehind {
                        val sw = 3.dp.toPx()
                        val d = size.minDimension - sw
                        drawCircle(OnScrim.copy(alpha = 0.14f), radius = d / 2, style = Stroke(width = sw))
                        drawArc(
                            color = ProGold.Accent,
                            startAngle = -90f,
                            sweepAngle = 360f * progress,
                            useCenter = false,
                            style = Stroke(width = sw, cap = StrokeCap.Round),
                            topLeft = Offset(sw / 2, sw / 2),
                            size = Size(d, d),
                        )
                    }
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(R.drawable.ic_crown_outline),
            contentDescription = null,
            tint = if (progress == null) ProGold.OnButton else ProGold.Accent,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** What one ad earns ("▶ +8h"). Drawn, not a button of its own: the whole card is the button. */
@Composable
private fun RewardPill(loading: Boolean) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(Brush.horizontalGradient(listOf(ProGold.ButtonStart, ProGold.ButtonEnd)))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp).semantics { contentDescription = AppText.get(R.string.loading_ad) },
                color = ProGold.OnButton,
                strokeWidth = 2.dp,
            )
        } else {
            Icon(painterResource(R.drawable.ic_play), null, tint = ProGold.OnButton, modifier = Modifier.size(16.dp))
        }
        Text(
            RewardConfig.perAdShort,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = ProGold.OnButton,
        )
    }
}

private fun formatHm(ms: Long): String {
    val h = ms / 3_600_000
    val m = (ms % 3_600_000) / 60_000
    return if (h > 0) DurationText.hoursMinutes(h, "%02d".format(m)) else DurationText.minutes(m)
}

/** The Pro details modal — crown header, the full perk list, and the "watch ad" CTA. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProDetailsSheet(onDismiss: () -> Unit, loading: Boolean, onWatchAd: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.size(64.dp).clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(BrandStart, BrandEnd))),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ic_sparkle),
                    contentDescription = null,
                    tint = OnScrim,
                    modifier = Modifier.size(32.dp),
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                AppText.get(R.string.vix_play_pro),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                AppText.get(R.string.watch_a_short_ad_earn_ad_free_stack_up_to, RewardConfig.label(), RewardConfig.bankShort),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))
            proFeatures.forEach { FeatureRow(it) }
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = onWatchAd,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
            ) {
                Icon(painterResource(R.drawable.ic_play), null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    if (loading) AppText.get(R.string.loading_ad) else AppText.get(R.string.watch_ad_earn, RewardConfig.label()),
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                AppText.get(R.string.one_short_ad_no_payment_no_account),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The Pro perk list, reused by the details modal and the dedicated rewards screen. */
@Composable
fun ProBenefits(modifier: Modifier = Modifier) {
    Column(modifier) { proFeatures.forEach { FeatureRow(it) } }
}

@Composable
private fun FeatureRow(f: ProFeature) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            painterResource(f.icon),
            contentDescription = null,
            tint = Color.Unspecified, // the neon icons carry their own colour
            modifier = Modifier.size(30.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(
                f.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                f.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Success modal shown after a completed watch — Pro is now active for 24h. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProSuccessSheet(onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.size(84.dp).clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(BrandStart, BrandEnd)))
                    .border(3.dp, OnScrim.copy(alpha = 0.25f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ic_pro_noads),
                    contentDescription = null,
                    tint = OnScrim,
                    modifier = Modifier.size(42.dp),
                )
            }
            Spacer(Modifier.height(18.dp))
            Text(
                AppText.get(R.string.pro_unlocked),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                AppText.get(R.string.you_earned_ad_free_watch_more_anytime_to_stack_u, RewardConfig.label(), RewardConfig.bankShort),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
            ) {
                Text(stringResource(R.string.start_watching), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

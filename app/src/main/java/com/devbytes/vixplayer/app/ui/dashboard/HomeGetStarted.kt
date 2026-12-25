package com.devbytes.vixplayer.app.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.analytics.Analytics
import com.devbytes.vixplayer.app.ui.common.AccessBenefits
import com.devbytes.vixplayer.app.defaultplayer.rememberSetDefaultPlayer
import com.devbytes.vixplayer.app.ui.common.MediaKind
import com.devbytes.vixplayer.app.ui.common.VideoAccess
import com.devbytes.vixplayer.app.ui.common.rememberRequestOpensSettings

/**
 * Home's first card when there's nothing else to show, so a new user never lands on a page that
 * only holds an ad. Says why it's empty and offers the next step:
 * - no access → what access gets you, then allow it (or play a link without it). Once Android
 *   won't show its dialog any more, the button opens settings and the card says where to tap;
 * - a limited grant with none of its videos here → pick more;
 * - access but no videos → how to open one from another app, with a shortcut to making VixPlay
 *   the default player, or play a link.
 */
@Composable
internal fun HomeGetStarted(
    access: VideoAccess,
    onAllow: () -> Unit,
    onPlayLink: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (icon, title, body) = when (access) {
        VideoAccess.NONE -> Triple(R.drawable.ic_lock, R.string.home_access_title, R.string.home_access_body)
        VideoAccess.LIMITED -> Triple(R.drawable.ic_folder, R.string.home_limited_title, R.string.home_limited_body)
        VideoAccess.FULL -> Triple(R.drawable.ic_nav_video, R.string.home_no_videos_title, R.string.home_no_videos_body)
    }
    val context = LocalContext.current
    val setDefaultPlayer = rememberSetDefaultPlayer(from = "home_card")
    val requestOpensSettings = rememberRequestOpensSettings(MediaKind.VIDEO, key = access)
    val opensSettings = access == VideoAccess.NONE && requestOpensSettings
    val reason = when (access) {
        VideoAccess.NONE -> "no_access"
        VideoAccess.LIMITED -> "limited"
        VideoAccess.FULL -> "no_videos"
    }
    val tapped: (String) -> Unit = { action ->
        Analytics.log(context, Analytics.HOME_GET_STARTED, "reason" to reason, "action" to action)
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(20.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (access == VideoAccess.NONE) {
                Spacer(Modifier.height(20.dp))
                AccessBenefits(
                    textColor = MaterialTheme.colorScheme.onSurface,
                    mutedColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    accentColor = MaterialTheme.colorScheme.primary,
                )
                if (opensSettings) {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.home_access_settings_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            when (access) {
                VideoAccess.NONE -> {
                    Button(
                        onClick = { tapped(if (opensSettings) "settings" else "allow"); onAllow() },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(if (opensSettings) R.string.open_settings else R.string.allow_access))
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { tapped("play_link"); onPlayLink() }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.stream_by_url))
                    }
                }
                VideoAccess.LIMITED -> {
                    Button(onClick = { tapped("allow"); onAllow() }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.choose_videos))
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { tapped("play_link"); onPlayLink() }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.stream_by_url))
                    }
                }
                VideoAccess.FULL -> {
                    Button(
                        onClick = { tapped("default_player"); setDefaultPlayer() },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.set_as_default_player))
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { tapped("play_link"); onPlayLink() }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.stream_by_url))
                    }
                }
            }
        }
    }
}

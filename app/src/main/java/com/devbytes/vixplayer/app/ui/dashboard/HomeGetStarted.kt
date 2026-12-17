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
import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.ui.common.VideoAccess

/**
 * Home's first card when there's nothing else to show, so a new user never lands on a page that
 * only holds an ad. Says why it's empty and offers the next step:
 * - no access → allow it (or play a link without it);
 * - a limited grant with none of its videos here → pick more;
 * - access but no videos → open one from another app, or play a link.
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
            Spacer(Modifier.height(20.dp))
            when (access) {
                VideoAccess.NONE -> {
                    Button(onClick = onAllow, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.allow_access))
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = onPlayLink, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.stream_by_url))
                    }
                }
                VideoAccess.LIMITED -> {
                    Button(onClick = onAllow, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.choose_videos))
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = onPlayLink, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.stream_by_url))
                    }
                }
                VideoAccess.FULL -> {
                    Button(onClick = onPlayLink, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.stream_by_url))
                    }
                }
            }
        }
    }
}

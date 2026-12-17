package com.devbytes.vixplayer.app.ui.settings

import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import com.devbytes.vixplayer.app.ui.common.AskForNotifications
import com.devbytes.vixplayer.app.ui.common.AppText
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.ui.common.screenInsets

/**
 * Playback defaults. Only settings with a real consuming feature appear here — an inert
 * toggle would be dead UI, so decoder/resume/autoplay stay out until they exist.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaybackDefaultsScreen(
    onBack: () -> Unit = {},
    viewModel: PlaybackDefaultsViewModel = hiltViewModel(),
) {
    val backgroundPlayback by viewModel.backgroundPlayback.collectAsState()
    // Background playback is controlled from its notification: ask when it's switched on while
    // notifications are off (not every time this screen opens with it already on).
    var switchedOn by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    AskForNotifications(enabled = switchedOn > 0, from = "background_setting", always = true, key = switchedOn)
    val autoplayNext by viewModel.autoplayNext.collectAsState()
    val askBeforePlayingNext by viewModel.askBeforePlayingNext.collectAsState()

    Scaffold(
        contentWindowInsets = screenInsets(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.playback_defaults)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_back),
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding)) {
            SectionHeader(AppText.get(R.string.playback_autoplay))
            ListItem(
                headlineContent = { Text(stringResource(R.string.autoplay_next_video)) },
                supportingContent = {
                    Text(stringResource(R.string.when_one_finishes_play_the_next_episode_of_the_s))
                },
                leadingContent = {
                    Icon(
                        painter = painterResource(R.drawable.ic_skip_next),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                },
                trailingContent = {
                    Switch(
                        checked = autoplayNext,
                        onCheckedChange = { viewModel.setAutoplayNext(it) },
                    )
                },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.ask_before_playing_next)) },
                supportingContent = {
                    Text(stringResource(R.string.when_autoplay_is_off_show_a_play_next_prompt_at))
                },
                leadingContent = {
                    Icon(
                        painter = painterResource(R.drawable.ic_play),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                },
                trailingContent = {
                    Switch(
                        checked = askBeforePlayingNext,
                        onCheckedChange = { viewModel.setAskBeforePlayingNext(it) },
                    )
                },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
            )
            ListItem(
                modifier = Modifier.clickable { viewModel.resetPlaybackPrompts() },
                headlineContent = { Text(stringResource(R.string.reset_playback_prompts)) },
                supportingContent = { Text(stringResource(R.string.restore_the_play_next_prompt_clears_don_t_ask_ag)) },
                leadingContent = {
                    Icon(
                        painter = painterResource(R.drawable.ic_repeat),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
            )

            SectionHeader(AppText.get(R.string.audio))
            ListItem(
                headlineContent = { Text(stringResource(R.string.background_playback)) },
                supportingContent = {
                    Text(stringResource(R.string.keep_playing_audio_when_you_leave_the_app_or_tur))
                },
                leadingContent = {
                    Icon(
                        painter = painterResource(R.drawable.ic_nav_audio),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                },
                trailingContent = {
                    Switch(
                        checked = backgroundPlayback,
                        onCheckedChange = {
                            viewModel.setBackgroundPlayback(it)
                            if (it) switchedOn++
                        },
                    )
                },
                colors = ListItemDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

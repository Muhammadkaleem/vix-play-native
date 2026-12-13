package com.devbytes.vixplayer.app.ui.settings

import com.devbytes.vixplayer.app.ui.common.AppText
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.hilt.navigation.compose.hiltViewModel
import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.ui.common.screenInsets

/**
 * Library Pulse controls: a master switch plus per-trigger toggles. All local, opt-out any
 * time, frequency-capped by the worker. When notifications are off at the system level the
 * screen says so rather than pretending the toggles do anything.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    onBack: () -> Unit = {},
    viewModel: NotificationsViewModel = hiltViewModel(),
) {
    val settings by viewModel.pulseSettings.collectAsState()
    val systemEnabled = viewModel.systemNotificationsEnabled()

    Scaffold(
        contentWindowInsets = screenInsets(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.notifications)) },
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
            if (!systemEnabled) {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.notifications_are_off)) },
                    supportingContent = {
                        Text(stringResource(R.string.turn_them_on_in_system_settings_to_receive_libra))
                    },
                    leadingContent = {
                        Icon(
                            painter = painterResource(R.drawable.ic_info),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    },
                    colors = ListItemDefaults.colors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            }

            ListItem(
                headlineContent = { Text(stringResource(R.string.library_reminders)) },
                supportingContent = {
                    Text(stringResource(R.string.occasional_on_device_reminders_never_more_than_a))
                },
                leadingContent = {
                    Icon(
                        painter = painterResource(R.drawable.ic_timer),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                },
                trailingContent = {
                    Switch(
                        checked = settings.master,
                        onCheckedChange = { viewModel.setMaster(it) },
                    )
                },
                colors = ListItemDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))

            PulseToggleRow(
                title = stringResource(R.string.resume_reminders),
                description = AppText.get(R.string.nudge_to_finish_a_video_you_started),
                checked = settings.resume,
                enabled = settings.master,
                onChange = { viewModel.setResume(it) },
            )
            PulseToggleRow(
                title = stringResource(R.string.new_videos),
                description = AppText.get(R.string.let_you_know_when_new_videos_are_added),
                checked = settings.newVideos,
                enabled = settings.master,
                onChange = { viewModel.setNewVideos(it) },
            )
            PulseToggleRow(
                title = stringResource(R.string.weekly_recap),
                description = AppText.get(R.string.a_quiet_weekly_summary_of_what_you_watched),
                checked = settings.digest,
                enabled = settings.master,
                onChange = { viewModel.setDigest(it) },
            )
        }
    }
}

@Composable
private fun PulseToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = {
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingContent = {
            Switch(checked = checked && enabled, enabled = enabled, onCheckedChange = onChange)
        },
        colors = ListItemDefaults.colors(
            containerColor = MaterialTheme.colorScheme.background,
        ),
    )
}

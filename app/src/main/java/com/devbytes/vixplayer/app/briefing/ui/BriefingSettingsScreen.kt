package com.devbytes.vixplayer.app.briefing.ui

import com.devbytes.vixplayer.app.ui.common.AppText
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.navigation.compose.hiltViewModel
import com.devbytes.vixplayer.app.R
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import com.devbytes.vixplayer.app.ui.common.screenInsets

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BriefingSettingsScreen(
    onBack: () -> Unit = {},
    onSetup: () -> Unit = {},
    onViewBrief: () -> Unit = {},
    viewModel: BriefingSettingsViewModel = hiltViewModel(),
) {
    val config by viewModel.config.collectAsState()
    var confirmOff by remember { mutableStateOf(false) }

    Scaffold(
        contentWindowInsets = screenInsets(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.daily_briefing)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_back), contentDescription = stringResource(R.string.back)) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            if (config.sampleApprovedAt == 0L) {
                // Not set up yet.
                ListItem(
                    headlineContent = { Text(stringResource(R.string.set_up_daily_briefing), fontWeight = FontWeight.Bold) },
                    supportingContent = { Text(stringResource(R.string.a_short_brief_of_your_day_each_morning_from_your)) },
                    leadingContent = { Icon(painterResource(R.drawable.ic_timer), null, tint = MaterialTheme.colorScheme.primary) },
                    trailingContent = { Icon(painterResource(R.drawable.ic_chevron_right), null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
                    modifier = Modifier.clickableRow(onSetup),
                )
            } else {
                if (!viewModel.systemNotificationsEnabled()) {
                    HintRow(AppText.get(R.string.notifications_are_off), AppText.get(R.string.turn_them_on_in_system_settings_to_receive_your))
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                }
                ListItem(
                    headlineContent = { Text(stringResource(R.string.daily_briefing_2)) },
                    supportingContent = {
                        val time = DateTimeFormatter.ofPattern("h:mm a").format(config.deliveryTime)
                        val days = config.days.sortedBy { it.value }.joinToString("") { it.getDisplayName(TextStyle.NARROW, Locale.getDefault()) }
                        Text(if (config.enabled) AppText.get(R.string.on_2, time, days) else AppText.get(R.string.paused))
                    },
                    leadingContent = { Icon(painterResource(R.drawable.ic_timer), null, tint = MaterialTheme.colorScheme.primary) },
                    trailingContent = { Switch(checked = config.enabled, onCheckedChange = { viewModel.setEnabled(it) }) },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
                )
                if (!viewModel.canDeliverExactly()) {
                    HintRow(AppText.get(R.string.delivery_may_vary_by_a_few_minutes), AppText.get(R.string.allow_exact_alarms_in_system_settings_for_precis))
                }
                ListItem(
                    headlineContent = { Text(stringResource(R.string.view_today_s_brief)) },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
                    modifier = Modifier.clickableRow(onViewBrief),
                )
                ListItem(
                    headlineContent = { Text(stringResource(R.string.reconfigure)) },
                    supportingContent = { Text(stringResource(R.string.change_sources_time_or_days)) },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
                    modifier = Modifier.clickableRow(onSetup),
                )
                ListItem(
                    headlineContent = { Text(stringResource(R.string.show_details_on_lock_screen)) },
                    trailingContent = { Switch(checked = config.lockScreenDetail, onCheckedChange = { viewModel.setLockScreenDetail(it) }) },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ListItem(
                    headlineContent = { Text(stringResource(R.string.turn_off), color = MaterialTheme.colorScheme.error) },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
                    modifier = Modifier.clickableRow { confirmOff = true },
                )
            }
        }
    }

    if (confirmOff) {
        AlertDialog(
            onDismissRequest = { confirmOff = false },
            title = { Text(stringResource(R.string.turn_off_daily_briefing)) },
            text = { Text(stringResource(R.string.this_cancels_the_schedule_and_clears_your_setup)) },
            confirmButton = { TextButton(onClick = { confirmOff = false; viewModel.turnOff() }) { Text(stringResource(R.string.turn_off)) } },
            dismissButton = { TextButton(onClick = { confirmOff = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun HintRow(title: String, body: String) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) },
        leadingContent = { Icon(painterResource(R.drawable.ic_info), null, tint = MaterialTheme.colorScheme.primary) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
    )
}

private fun Modifier.clickableRow(onClick: () -> Unit): Modifier = this.clickable(onClick = onClick)

package com.devbytes.vixplayer.app.briefing.ui

import com.devbytes.vixplayer.app.ui.common.AppText
import androidx.compose.ui.res.stringResource
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.briefing.ZoneMode
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import com.devbytes.vixplayer.app.ui.common.screenInsets

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupWizardScreen(
    onExit: () -> Unit = {},
    onFinished: () -> Unit = {},
    viewModel: SetupViewModel = hiltViewModel(),
) {
    val ui by viewModel.ui.collectAsState()
    val step = ui.step

    val calendarPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { viewModel.refreshConnection() }

    Scaffold(
        contentWindowInsets = screenInsets(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.set_up_briefing)) },
                navigationIcon = {
                    IconButton(onClick = { if (step == SetupViewModel.Step.INTENT) onExit() else viewModel.back() }) {
                        Icon(painterResource(R.drawable.ic_back), contentDescription = stringResource(R.string.back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            // The Sample step hosts BriefingContent (a LazyColumn), which can't live inside a
            // verticalScroll parent (infinite-height constraint crash) — it scrolls itself.
            val scrollable = step != SetupViewModel.Step.SAMPLE
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (step) {
                    SetupViewModel.Step.INTENT -> {
                        Text(stringResource(R.string.every_morning_before_you_start), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.vixplay_can_put_together_a_short_brief_of_your_d), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    SetupViewModel.Step.SOURCES -> {
                        Text(stringResource(R.string.what_should_your_briefing_include), style = MaterialTheme.typography.titleLarge)
                        SourceRow(AppText.get(R.string.today_s_calendar), AppText.get(R.string.events_conflicts_and_gaps_read_only), enabled = true, checked = true)
                        SourceRow(AppText.get(R.string.urgent_email), AppText.get(R.string.coming_soon_2), enabled = false, checked = false)
                        SourceRow(AppText.get(R.string.mentions_tags), AppText.get(R.string.coming_soon_2), enabled = false, checked = false)
                        SourceRow(AppText.get(R.string.news_you_follow), AppText.get(R.string.coming_soon_2), enabled = false, checked = false)
                    }
                    SetupViewModel.Step.SCHEDULE -> {
                        Text(stringResource(R.string.when_should_it_reach_you), style = MaterialTheme.typography.titleLarge)
                        TimeStepper(ui.deliveryMinute, viewModel::setTime)
                        Spacer(Modifier.height(4.dp))
                        Text(stringResource(R.string.on_these_days), style = MaterialTheme.typography.titleMedium)
                        DaySelector(ui.daysMask, viewModel::toggleDay)
                        Spacer(Modifier.height(4.dp))
                        Text(stringResource(R.string.time_zone), style = MaterialTheme.typography.titleMedium)
                        ZoneChoice(AppText.get(R.string.follow_my_phone), ui.zoneMode == ZoneMode.FOLLOW_DEVICE) { viewModel.setZoneMode(ZoneMode.FOLLOW_DEVICE) }
                        ZoneChoice(AppText.get(R.string.stay_fixed_to, ui.zoneId), ui.zoneMode == ZoneMode.FIXED_ZONE) { viewModel.setZoneMode(ZoneMode.FIXED_ZONE) }
                        if (!ui.canDeliverExactly) {
                            Text(stringResource(R.string.exact_alarms_are_off_so_delivery_may_vary_by_a_f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    SetupViewModel.Step.CONNECT -> {
                        Text(stringResource(R.string.connect_your_calendar), style = MaterialTheme.typography.titleLarge)
                        Text(stringResource(R.string.vixplay_needs_permission_to_read_today_s_events), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (ui.calendarConnected) {
                            Text(stringResource(R.string.calendar_connected), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        } else {
                            Button(onClick = { calendarPermission.launch(Manifest.permission.READ_CALENDAR) }) { Text(stringResource(R.string.grant_calendar_access)) }
                        }
                    }
                    SetupViewModel.Step.SAMPLE -> {
                        Text(stringResource(R.string.here_s_a_sample_from_your_real_calendar), style = MaterialTheme.typography.titleLarge)
                        when {
                            ui.sampleLoading -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                            ui.sampleBrief != null -> {
                                val dateLine = DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault()).format(LocalDate.now())
                                BriefingContent(ui.sampleBrief!!, sample = true, dateLine = dateLine)
                            }
                            else -> Text(stringResource(R.string.couldn_t_read_your_calendar_go_back_and_connect), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    SetupViewModel.Step.CONFIRM -> {
                        Text(stringResource(R.string.you_re_all_set), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        val t = LocalTime.of(ui.deliveryMinute / 60, ui.deliveryMinute % 60)
                        Text(stringResource(R.string.briefing_goes_live_at, DateTimeFormatter.ofPattern("h:mm a").format(t)), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // Bottom action bar.
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (step) {
                    SetupViewModel.Step.INTENT -> PrimaryButton(AppText.get(R.string.get_started), onClick = viewModel::next)
                    SetupViewModel.Step.SOURCES -> PrimaryButton(AppText.get(R.string.continue_text), onClick = viewModel::next)
                    SetupViewModel.Step.SCHEDULE -> PrimaryButton(AppText.get(R.string.continue_text), enabled = ui.daysMask != 0, onClick = viewModel::next)
                    SetupViewModel.Step.CONNECT -> PrimaryButton(AppText.get(R.string.continue_text), enabled = ui.calendarConnected, onClick = viewModel::next)
                    SetupViewModel.Step.SAMPLE -> {
                        PrimaryButton(AppText.get(R.string.go_live), enabled = ui.sampleBrief != null) { viewModel.goLive { viewModel.next() } }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = viewModel::back, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.adjust_time)) }
                        }
                    }
                    SetupViewModel.Step.CONFIRM -> PrimaryButton(AppText.get(R.string.done), onClick = onFinished)
                }
            }
        }
    }
}

@Composable
private fun PrimaryButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth()) { Text(label) }
}

@Composable
private fun SourceRow(title: String, subtitle: String, enabled: Boolean, checked: Boolean) {
    ListItem(
        headlineContent = { Text(title, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant) },
        supportingContent = { Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) },
        trailingContent = { Switch(checked = checked, enabled = enabled, onCheckedChange = null) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
    )
}

@Composable
private fun TimeStepper(minuteOfDay: Int, onChange: (Int) -> Unit) {
    val t = LocalTime.of(minuteOfDay / 60, minuteOfDay % 60)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = { onChange((minuteOfDay - 30 + 1440) % 1440) }) { Text("−30m") }
        Text(DateTimeFormatter.ofPattern("h:mm a").format(t), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        OutlinedButton(onClick = { onChange((minuteOfDay + 30) % 1440) }) { Text("+30m") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DaySelector(mask: Int, onToggle: (DayOfWeek) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        DayOfWeek.entries.forEach { day ->
            val on = (mask shr (day.value - 1)) and 1 == 1
            FilterChip(
                selected = on,
                onClick = { onToggle(day) },
                label = { Text(day.getDisplayName(TextStyle.NARROW, Locale.getDefault())) },
                colors = FilterChipDefaults.filterChipColors(),
            )
        }
    }
}

@Composable
private fun ZoneChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

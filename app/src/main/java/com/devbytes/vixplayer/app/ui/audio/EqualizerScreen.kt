package com.devbytes.vixplayer.app.ui.audio

import com.devbytes.vixplayer.app.ui.common.AppText
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.data.db.entity.AudioOutput
import com.devbytes.vixplayer.app.ui.library.components.LibraryEmptyState
import com.devbytes.vixplayer.app.ui.common.screenInsets
import com.devbytes.vixplayer.app.ui.common.focusRow

/**
 * Multiband EQ plus bass boost, virtualizer and preamp.
 *
 * Band count, frequencies, level range and preset names are all read from the hardware
 * rather than assumed — they differ across devices. On ROMs that refuse `audiofx` the
 * controls are not rendered at all, only an explanation, so nothing looks broken.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerScreen(
    onBack: () -> Unit = {},
    viewModel: EqualizerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val output by viewModel.output.collectAsState()
    val presets by viewModel.presets.collectAsState()
    var showSaveDialog by remember { mutableStateOf(false) }

    Scaffold(
        contentWindowInsets = screenInsets(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.equalizer)) },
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
        val caps = state.capabilities
        if (!state.supported || caps == null) {
            LibraryEmptyState(
                iconRes = R.drawable.ic_equalizer,
                title = stringResource(R.string.equalizer_unavailable),
                body = stringResource(R.string.this_device_doesn_t_allow_apps_to_apply_audio_ef),
                modifier = Modifier.padding(padding),
            )
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.equalizer),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.applies_to, output.label()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = state.enabled,
                    onCheckedChange = { viewModel.setEnabled(it) },
                )
            }

            SectionLabel(AppText.get(R.string.preset))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    // Preset rows can exceed the width on small screens.
                    .focusRow()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                caps.presetNames.forEachIndexed { index, name ->
                    FilterChip(
                        selected = state.presetName == name,
                        onClick = { viewModel.applyDevicePreset(index, name) },
                        label = { Text(name) },
                    )
                }
            }

            if (presets.isNotEmpty()) {
                SectionLabel(AppText.get(R.string.saved))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRow()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    presets.forEach { preset ->
                        AssistChip(
                            onClick = { viewModel.applySavedPreset(preset) },
                            label = { Text(preset.name) },
                            trailingIcon = {
                                IconButton(onClick = { viewModel.deletePreset(preset) }) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_delete),
                                        contentDescription = stringResource(R.string.delete_2, preset.name),
                                    )
                                }
                            },
                        )
                    }
                }
            }

            SectionLabel(AppText.get(R.string.bands))
            caps.bandFrequencies.forEachIndexed { index, freq ->
                val level = state.bandLevels.getOrElse(index) { 0 }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = formatFrequency(freq),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(56.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Slider(
                        value = level.toFloat(),
                        onValueChange = { viewModel.setBand(index, it.toInt()) },
                        valueRange = caps.minLevelMb.toFloat()..caps.maxLevelMb.toFloat(),
                        enabled = state.enabled,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.db, level / 100),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(48.dp),
                    )
                }
            }

            if (caps.hasBassBoost) {
                SectionLabel(AppText.get(R.string.bass_boost))
                Slider(
                    value = state.bassBoost.toFloat(),
                    onValueChange = { viewModel.setBassBoost(it.toInt()) },
                    valueRange = 0f..1000f,
                    enabled = state.enabled,
                )
            }

            if (caps.hasVirtualizer) {
                SectionLabel(AppText.get(R.string.virtualizer))
                Slider(
                    value = state.virtualizer.toFloat(),
                    onValueChange = { viewModel.setVirtualizer(it.toInt()) },
                    valueRange = 0f..1000f,
                    enabled = state.enabled,
                )
            }

            if (caps.hasPreamp) {
                SectionLabel(AppText.get(R.string.preamp))
                Text(
                    text = stringResource(R.string.extra_gain_high_values_can_distort),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Slider(
                    value = state.preampMb.toFloat(),
                    onValueChange = { viewModel.setPreamp(it.toInt()) },
                    valueRange = 0f..1500f,
                    enabled = state.enabled,
                )
            }

            Spacer(Modifier.height(16.dp))
            TextButton(onClick = { showSaveDialog = true }, enabled = state.enabled) {
                Text(stringResource(R.string.save_as_preset))
            }
        }
    }

    if (showSaveDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text(stringResource(R.string.save_preset)) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.name)) },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.savePreset(name.trim())
                        showSaveDialog = false
                    },
                    enabled = name.isNotBlank(),
                ) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 20.dp, bottom = 6.dp),
    )
}

private fun AudioOutput.label(): String = when (this) {
    AudioOutput.SPEAKER -> "speaker"
    AudioOutput.HEADSET -> "headphones"
    AudioOutput.BLUETOOTH -> AppText.get(R.string.bluetooth)
}

private fun formatFrequency(hz: Int): String =
    if (hz >= 1000) "${hz / 1000}kHz" else "${hz}Hz"


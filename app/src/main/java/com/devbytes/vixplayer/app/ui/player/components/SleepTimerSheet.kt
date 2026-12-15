package com.devbytes.vixplayer.app.ui.player.components

import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.player.SLEEP_TIMER_MINUTES
import com.devbytes.vixplayer.app.player.SleepTimerMode
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun SleepTimerSheet(
    activeMode: SleepTimerMode,
    onSelect: (SleepTimerMode) -> Unit,
    modifier: Modifier = Modifier,
    /** The last option's name: "End of video" or, in the music player, "End of track". */
    endLabel: String = stringResource(R.string.end_of_video),
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(bottom = 16.dp),
    ) {
        Text(
            text = stringResource(R.string.sleep_timer),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )

        SleepTimerRow(
            label = stringResource(R.string.off),
            selected = activeMode is SleepTimerMode.Off,
            onClick = { onSelect(SleepTimerMode.Off) },
        )
        SLEEP_TIMER_MINUTES.forEach { minutes ->
            SleepTimerRow(
                label = stringResource(R.string.min, minutes),
                selected = activeMode is SleepTimerMode.Minutes && activeMode.value == minutes,
                onClick = { onSelect(SleepTimerMode.Minutes(minutes)) },
            )
        }
        SleepTimerRow(
            label = endLabel,
            selected = activeMode is SleepTimerMode.EndOfItem,
            onClick = { onSelect(SleepTimerMode.EndOfItem) },
        )
    }
}

@Composable
private fun SleepTimerRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

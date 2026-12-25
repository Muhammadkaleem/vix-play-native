package com.devbytes.vixplayer.app.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.devbytes.vixplayer.app.R

/**
 * What allowing video access gets you, and that nothing leaves the phone. Shown where VixPlay asks
 * for access (the first-run screen and Home's empty card): in December 2026 about three in ten new
 * users turned access down and then uninstalled, after seeing only "allow access" with no reason.
 * Colours come from the caller: the splash is dark in every theme, Home follows the theme.
 */
@Composable
fun AccessBenefits(
    textColor: Color,
    mutedColor: Color,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Benefit(R.drawable.ic_skip_next, R.string.access_benefit_skip, textColor, accentColor)
        Benefit(R.drawable.ic_list, R.string.access_benefit_shows, textColor, accentColor)
        Benefit(R.drawable.ic_subtitles, R.string.access_benefit_formats, textColor, accentColor)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(R.drawable.ic_lock),
                contentDescription = null,
                tint = mutedColor,
                // Same width as the benefit icons, so the text lines up.
                modifier = Modifier.size(18.dp).padding(1.dp),
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.access_privacy),
                style = MaterialTheme.typography.bodySmall,
                color = mutedColor,
            )
        }
    }
}

@Composable
private fun Benefit(icon: Int, text: Int, textColor: Color, accentColor: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = stringResource(text),
            style = MaterialTheme.typography.bodyMedium,
            color = textColor,
        )
    }
}

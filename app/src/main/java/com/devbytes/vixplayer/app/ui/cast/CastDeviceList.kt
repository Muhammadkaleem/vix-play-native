package com.devbytes.vixplayer.app.ui.cast

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.cast.CastController
import kotlinx.coroutines.delay

/** How long the list says "Looking for devices…" before it says none were found. */
private const val SEARCH_GRACE_MS = 8_000L

/** Searches actively for Cast devices while [CastDeviceList] is on screen. */
@Composable
fun CastDiscovery(controller: CastController) {
    DisposableEffect(controller) {
        controller.startDiscovery()
        onDispose { controller.stopDiscovery() }
    }
}

/**
 * The Cast devices nearby, and the one connected. Used by the player's Cast sheet and the
 * Network tab's Cast screen. Colours come from the surface it sits on (a sheet or a screen).
 */
@Composable
fun CastDeviceList(
    state: CastController.State,
    devices: List<CastController.Device>,
    onConnect: (String) -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var searchedLong by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(SEARCH_GRACE_MS)
        searchedLong = true
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (state == CastController.State.Unavailable) {
            Message(
                title = stringResource(R.string.cast_unavailable_title),
                body = stringResource(R.string.cast_unavailable_body),
            )
            return@Column
        }

        val connected = state as? CastController.State.Connected
        if (connected != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.cast_connected_to, connected.device),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(onClick = onDisconnect) {
                    Text(stringResource(R.string.cast_stop))
                }
            }
        }

        devices.forEach { device ->
            ListItem(
                modifier = Modifier.clickable(enabled = !device.selected && !device.connecting) {
                    onConnect(device.id)
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = {
                    Icon(
                        painter = painterResource(R.drawable.ic_cast),
                        contentDescription = null,
                        tint = if (device.selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                },
                headlineContent = { Text(device.name) },
                supportingContent = device.description?.let { { Text(it) } },
                trailingContent = when {
                    device.connecting -> {
                        { CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp) }
                    }
                    device.selected -> {
                        {
                            Icon(
                                painter = painterResource(R.drawable.ic_check),
                                contentDescription = stringResource(R.string.cast_connected),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    else -> null
                },
            )
        }

        if (devices.isEmpty()) {
            if (!searchedLong) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Start,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(16.dp))
                    Text(
                        text = stringResource(R.string.cast_searching),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Message(
                    title = stringResource(R.string.cast_no_devices_title),
                    body = stringResource(R.string.cast_no_devices_body),
                )
            }
        }
    }
}

@Composable
private fun Message(title: String, body: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The player's Cast sheet: devices nearby, and the one connected. */
@Composable
fun CastSheet(controller: CastController) {
    val state by controller.state.collectAsState()
    val devices by controller.devices.collectAsState()
    CastDiscovery(controller)
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
        Text(
            text = stringResource(R.string.cast_to),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        CastDeviceList(
            state = state,
            devices = devices,
            onConnect = controller::connect,
            onDisconnect = controller::disconnect,
        )
    }
}

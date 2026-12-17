package com.devbytes.vixplayer.app.ui.network

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.cast.CastController
import com.devbytes.vixplayer.app.ui.cast.CastDeviceList
import com.devbytes.vixplayer.app.ui.cast.CastDiscovery
import com.devbytes.vixplayer.app.ui.cast.CastViewModel
import com.devbytes.vixplayer.app.ui.common.bottomOnly
import com.devbytes.vixplayer.app.ui.common.screenInsets
import com.devbytes.vixplayer.app.ui.common.withoutBottom

/**
 * Network → Cast to device: connect to a Chromecast or Google TV. Playing happens from the
 * video player, which sends its file to the TV while a session is connected.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CastScreen(
    onBack: () -> Unit = {},
    viewModel: CastViewModel = hiltViewModel(),
) {
    val controller = viewModel.controller
    val state by controller.state.collectAsState()
    val devices by controller.devices.collectAsState()
    val context = LocalContext.current
    CastDiscovery(controller)
    LaunchedEffect(controller) {
        controller.errors.collect { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    }

    Scaffold(
        contentWindowInsets = screenInsets(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.cast_to_device)) },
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding.withoutBottom())
                .verticalScroll(rememberScrollState())
                .padding(padding.bottomOnly()),
        ) {
            if (state != CastController.State.Unavailable) {
                Text(
                    text = stringResource(
                        if (state is CastController.State.Connected) R.string.cast_open_a_video
                        else R.string.cast_screen_intro,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            CastDeviceList(
                state = state,
                devices = devices,
                onConnect = controller::connect,
                onDisconnect = controller::disconnect,
            )
        }
    }
}

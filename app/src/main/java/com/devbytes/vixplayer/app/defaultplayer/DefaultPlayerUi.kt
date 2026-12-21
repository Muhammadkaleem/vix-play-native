package com.devbytes.vixplayer.app.defaultplayer

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.analytics.Analytics
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface DefaultPlayerEntryPoint {
    fun prompter(): DefaultPlayerPrompter
}

@Composable
internal fun rememberDefaultPlayerPrompter(): DefaultPlayerPrompter {
    val context = LocalContext.current
    return remember {
        EntryPointAccessors.fromApplication(context.applicationContext, DefaultPlayerEntryPoint::class.java).prompter()
    }
}

/**
 * Returns the "Set as default player" action for a button. [from] names the button in analytics
 * (prompt, settings, home_card, video_tab).
 * - Already VixPlay → a toast.
 * - No default → Android's chooser on a tiny clip, with a hint to pick VixPlay and "Always".
 * - Another player is the default → a dialog naming it and how to clear its default, with a
 *   button to its App info page (Android opens the default directly, so no chooser would show).
 *
 * When the screen comes back, `default_player_result` is logged: default / other_app / not_set.
 */
@Composable
fun rememberSetDefaultPlayer(from: String): () -> Unit {
    val context = LocalContext.current
    val prompter = rememberDefaultPlayerPrompter()
    var otherApp by remember { mutableStateOf<String?>(null) }

    // The user is back from the chooser or the other app's settings: log what happened.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event != Lifecycle.Event.ON_RESUME) return@LifecycleEventObserver
            val pending = prompter.pendingFrom ?: return@LifecycleEventObserver
            if (pending != from) return@LifecycleEventObserver
            prompter.takePending()
            val result = when (DefaultPlayer.state(context)) {
                DefaultPlayerState.VIXPLAY -> "default"
                DefaultPlayerState.OTHER -> "other_app"
                DefaultPlayerState.NONE -> "not_set"
            }
            Analytics.log(context, Analytics.DEFAULT_PLAYER_RESULT, "result" to result, "from" to from)
            DefaultPlayer.reportState(context)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    otherApp?.let { label ->
        AlertDialog(
            onDismissRequest = { otherApp = null },
            title = { Text(stringResource(R.string.default_player_other_title, label)) },
            text = { Text(stringResource(R.string.default_player_other_body, label)) },
            confirmButton = {
                Button(onClick = {
                    otherApp = null
                    prompter.markPending(from)
                    Analytics.log(context, Analytics.DEFAULT_PLAYER_RESULT, "result" to "other_app_settings", "from" to from)
                    DefaultPlayer.openOtherAppSettings(context)
                }) { Text(stringResource(R.string.open_settings)) }
            },
            dismissButton = {
                TextButton(onClick = { otherApp = null }) { Text(stringResource(R.string.not_now)) }
            },
        )
    }

    return {
        when (DefaultPlayer.state(context)) {
            DefaultPlayerState.VIXPLAY -> {
                Analytics.log(context, Analytics.DEFAULT_PLAYER_RESULT, "result" to "already_default", "from" to from)
                Toast.makeText(context, R.string.default_player_already, Toast.LENGTH_SHORT).show()
            }
            DefaultPlayerState.OTHER -> {
                otherApp = DefaultPlayer.otherAppLabel(context) ?: context.getString(R.string.default_player_another_app)
            }
            DefaultPlayerState.NONE -> {
                prompter.markPending(from)
                if (DefaultPlayer.openChooser(context, from)) {
                    Toast.makeText(context, R.string.default_player_tap_always, Toast.LENGTH_LONG).show()
                } else {
                    prompter.takePending()
                    Analytics.log(context, Analytics.DEFAULT_PLAYER_RESULT, "result" to "chooser_failed", "from" to from)
                    Toast.makeText(context, R.string.default_player_tap_always, Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}

/**
 * Home's "Play every video in VixPlay?" dialog. Shown by Home when [DefaultPlayerPrompter]
 * allows (see [DefaultPlayerPromptPolicy]); logs `default_player_prompt` set / not_now / dismissed
 * (Home logs shown). [onSetDefault] comes from [rememberSetDefaultPlayer] held by Home, so it
 * outlives this dialog.
 */
@Composable
fun DefaultPlayerPromptDialog(onSetDefault: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val prompter = rememberDefaultPlayerPrompter()
    val askNumber = remember { prompter.askCount }
    val log: (String) -> Unit = { action ->
        Analytics.log(context, Analytics.DEFAULT_PLAYER_PROMPT, "action" to action, "ask_number" to askNumber)
    }
    AlertDialog(
        onDismissRequest = { log("dismissed"); onClose() },
        icon = {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_play),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp),
                )
            }
        },
        title = { Text(stringResource(R.string.default_player_prompt_title), textAlign = TextAlign.Center) },
        text = { Text(stringResource(R.string.default_player_prompt_body), textAlign = TextAlign.Center) },
        confirmButton = {
            Button(onClick = { log("set"); onClose(); onSetDefault() }) {
                Text(stringResource(R.string.set_as_default_player))
            }
        },
        dismissButton = {
            TextButton(onClick = { log("not_now"); onClose() }) { Text(stringResource(R.string.not_now)) }
        },
    )
}

package com.devbytes.vixplayer.app.ui.settings

import androidx.compose.ui.res.pluralStringResource
import com.devbytes.vixplayer.app.ui.common.AppText
import androidx.compose.ui.res.stringResource
import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.analytics.Analytics
import com.devbytes.vixplayer.app.player.lyrics.LyricsTextSize
import com.devbytes.vixplayer.app.ui.common.screenInsets

/**
 * Lyrics in the music player: on/off, opening by itself, the screen staying on, text size,
 * and an optional folder of `.lrc` files. Lyrics are only ever read from this device.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsSettingsScreen(
    onBack: () -> Unit = {},
    viewModel: LyricsSettingsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    val folderStatus by viewModel.folderStatus.collectAsState()
    val on = settings.enabled

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            viewModel.onFolderPicked(uri)
            Analytics.log(context, Analytics.LYRICS_ACTION, "action" to "folder_set")
        }
    }
    val chooseFolder = {
        try {
            pickFolder.launch(null)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, AppText.get(R.string.this_device_has_no_folder_picker), Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        contentWindowInsets = screenInsets(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.lyrics)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painter = painterResource(R.drawable.ic_back), contentDescription = stringResource(R.string.back))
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
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            SectionHeader(AppText.get(R.string.music_player))
            SwitchRow(
                title = stringResource(R.string.show_lyrics),
                body = stringResource(R.string.adds_a_lyrics_button_to_the_music_player),
                iconRes = R.drawable.ic_lyrics,
                checked = on,
                onChange = viewModel::setEnabled,
            )
            SwitchRow(
                title = stringResource(R.string.open_lyrics_automatically),
                body = stringResource(R.string.show_the_lyrics_instead_of_the_artwork_when_a_so),
                iconRes = R.drawable.ic_play,
                checked = settings.autoOpen,
                enabled = on,
                onChange = viewModel::setAutoOpen,
            )
            SwitchRow(
                title = stringResource(R.string.keep_screen_on),
                body = stringResource(R.string.while_lyrics_are_on_screen_and_music_is_playing),
                iconRes = R.drawable.ic_brightness,
                checked = settings.keepScreenOn,
                enabled = on,
                onChange = viewModel::setKeepScreenOn,
            )

            SectionHeader(AppText.get(R.string.text_size))
            Column(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .alpha(if (on) 1f else 0.5f),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LyricsTextSize.entries.forEach { size ->
                        FilterChip(
                            selected = size == settings.textSize,
                            onClick = { viewModel.setTextSize(size) },
                            enabled = on,
                            label = { Text(size.label) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                TextSizePreview(settings.textSize)
            }

            SectionHeader(AppText.get(R.string.where_lyrics_come_from))
            Text(
                text = stringResource(R.string.lyrics_are_read_from_files_on_this_device_vixpla),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            ListItem(
                modifier = Modifier
                    .alpha(if (on) 1f else 0.5f)
                    .clickable(enabled = on, onClick = chooseFolder),
                headlineContent = { Text(stringResource(R.string.lyrics_folder)) },
                supportingContent = {
                    Column {
                        Text(folderText(settings.folderName, folderStatus))
                        if (settings.folderUri != null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = chooseFolder, enabled = on) { Text(stringResource(R.string.change)) }
                                TextButton(onClick = { viewModel.rescanFolder() }, enabled = on) { Text(stringResource(R.string.rescan)) }
                                TextButton(
                                    onClick = {
                                        viewModel.removeFolder()
                                        Analytics.log(context, Analytics.LYRICS_ACTION, "action" to "folder_removed")
                                    },
                                    enabled = on,
                                ) { Text(stringResource(R.string.remove)) }
                            }
                        }
                    }
                },
                leadingContent = {
                    Icon(
                        painter = painterResource(R.drawable.ic_folder),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
            )
            InfoRow(
                title = stringResource(R.string.next_to_the_song),
                body = stringResource(R.string.a_lrc_file_named_like_the_song_in_the_same_folde),
                iconRes = R.drawable.ic_nav_audio,
                dimmed = !on,
            )
            InfoRow(
                title = stringResource(R.string.inside_the_song),
                body = stringResource(R.string.lyrics_saved_in_the_song_s_tags_mp3_flac_ogg_m4a),
                iconRes = R.drawable.ic_info,
                dimmed = !on,
            )
            InfoRow(
                title = stringResource(R.string.a_file_you_choose),
                body = stringResource(R.string.in_the_player_open_the_lyrics_then_choose_a_lyri),
                iconRes = R.drawable.ic_more_vert,
                dimmed = !on,
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

private fun folderText(name: String?, status: LyricsFolderStatus): String = when (status) {
    LyricsFolderStatus.NotSet ->
        AppText.get(R.string.not_set_choose_a_folder_of_lrc_files_they_re_mat)
    LyricsFolderStatus.Checking -> (name ?: AppText.get(R.string.folder)) + " · " + AppText.get(R.string.checking)
    is LyricsFolderStatus.Ready -> (name ?: AppText.get(R.string.folder)) + " · " +
        AppText.plural(R.plurals.n_lyrics_files, status.files)
    LyricsFolderStatus.NoAccess -> (name ?: AppText.get(R.string.folder)) + " · " +
        AppText.get(R.string.vixplay_can_t_read_this_folder_any_more)
}

@Composable
private fun TextSizePreview(size: LyricsTextSize) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            val style = MaterialTheme.typography.titleLarge.copy(
                fontSize = size.sp.sp,
                lineHeight = (size.sp * 1.3f).sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                AppText.get(R.string.the_line_before),
                style = style,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
            )
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.the_line_playing_now), style = style, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    body: String,
    iconRes: Int,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    ListItem(
        modifier = Modifier.alpha(if (enabled) 1f else 0.5f),
        headlineContent = { Text(title) },
        supportingContent = { Text(body) },
        leadingContent = {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange, enabled = enabled) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
    )
}

@Composable
private fun InfoRow(title: String, body: String, iconRes: Int, dimmed: Boolean) {
    ListItem(
        modifier = Modifier.alpha(if (dimmed) 0.5f else 1f),
        headlineContent = { Text(title) },
        supportingContent = { Text(body) },
        leadingContent = {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
    )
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

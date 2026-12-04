package com.devbytes.vixplayer.app.ui.settings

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
            Toast.makeText(context, "This device has no folder picker", Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        contentWindowInsets = screenInsets(),
        topBar = {
            TopAppBar(
                title = { Text("Lyrics") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painter = painterResource(R.drawable.ic_back), contentDescription = "Back")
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
            SectionHeader("Music player")
            SwitchRow(
                title = "Show lyrics",
                body = "Adds a lyrics button to the music player.",
                iconRes = R.drawable.ic_lyrics,
                checked = on,
                onChange = viewModel::setEnabled,
            )
            SwitchRow(
                title = "Open lyrics automatically",
                body = "Show the lyrics instead of the artwork when a song has synced lyrics.",
                iconRes = R.drawable.ic_play,
                checked = settings.autoOpen,
                enabled = on,
                onChange = viewModel::setAutoOpen,
            )
            SwitchRow(
                title = "Keep screen on",
                body = "While lyrics are on screen and music is playing.",
                iconRes = R.drawable.ic_brightness,
                checked = settings.keepScreenOn,
                enabled = on,
                onChange = viewModel::setKeepScreenOn,
            )

            SectionHeader("Text size")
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

            SectionHeader("Where lyrics come from")
            Text(
                text = "Lyrics are read from files on this device. VixPlay doesn't download lyrics.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            ListItem(
                modifier = Modifier
                    .alpha(if (on) 1f else 0.5f)
                    .clickable(enabled = on, onClick = chooseFolder),
                headlineContent = { Text("Lyrics folder") },
                supportingContent = {
                    Column {
                        Text(folderText(settings.folderName, folderStatus))
                        if (settings.folderUri != null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = chooseFolder, enabled = on) { Text("Change") }
                                TextButton(onClick = { viewModel.rescanFolder() }, enabled = on) { Text("Rescan") }
                                TextButton(
                                    onClick = {
                                        viewModel.removeFolder()
                                        Analytics.log(context, Analytics.LYRICS_ACTION, "action" to "folder_removed")
                                    },
                                    enabled = on,
                                ) { Text("Remove") }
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
                title = "Next to the song",
                body = "A .lrc file named like the song, in the same folder: Song.mp3 → Song.lrc.",
                iconRes = R.drawable.ic_nav_audio,
                dimmed = !on,
            )
            InfoRow(
                title = "Inside the song",
                body = "Lyrics saved in the song's tags (MP3, FLAC, OGG, M4A).",
                iconRes = R.drawable.ic_info,
                dimmed = !on,
            )
            InfoRow(
                title = "A file you choose",
                body = "In the player, open the lyrics, then ⋮ → Choose a lyrics file.",
                iconRes = R.drawable.ic_more_vert,
                dimmed = !on,
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

private fun folderText(name: String?, status: LyricsFolderStatus): String = when (status) {
    LyricsFolderStatus.NotSet ->
        "Not set. Choose a folder of .lrc files — they're matched by the song's file name or \"Artist - Title\", in any subfolder."
    LyricsFolderStatus.Checking -> "${name ?: "Folder"} · checking…"
    is LyricsFolderStatus.Ready -> "${name ?: "Folder"} · " +
        if (status.files == 1) "1 lyrics file" else "${status.files} lyrics files"
    LyricsFolderStatus.NoAccess -> "${name ?: "Folder"} · VixPlay can't read this folder any more. Tap to choose it again."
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
                "The line before",
                style = style,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
            )
            Spacer(Modifier.height(6.dp))
            Text("The line playing now", style = style, color = MaterialTheme.colorScheme.onSurface)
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

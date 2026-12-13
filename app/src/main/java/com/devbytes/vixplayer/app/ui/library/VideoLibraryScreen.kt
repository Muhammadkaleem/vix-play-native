package com.devbytes.vixplayer.app.ui.library

import androidx.compose.ui.res.pluralStringResource
import com.devbytes.vixplayer.app.ui.common.AppText
import androidx.compose.ui.res.stringResource
import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.PermissionChecker
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.data.repository.VideoFile
import com.devbytes.vixplayer.app.ui.library.components.ContinueWatchingRail
import com.devbytes.vixplayer.app.ui.library.components.LibraryEmptyState
import com.devbytes.vixplayer.app.ui.library.components.LibrarySkeleton
import com.devbytes.vixplayer.app.ui.library.components.VideoCard
import com.devbytes.vixplayer.app.ui.library.components.VideoListRow
import com.devbytes.vixplayer.app.ui.common.screenInsets

private val SortOrder.label: String
    get() = when (this) {
        SortOrder.RECENT -> AppText.get(R.string.recent)
        SortOrder.NAME -> AppText.get(R.string.name_a_z)
        SortOrder.DURATION -> AppText.get(R.string.longest)
        SortOrder.SIZE -> AppText.get(R.string.largest)
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoLibraryScreen(
    onVideoClick: (Uri) -> Unit,
    onSearchClick: () -> Unit = {},
    onFolderBrowseClick: () -> Unit = {},
    onHistoryClick: () -> Unit = {},
    viewModel: VideoLibraryViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var sortMenuOpen by remember { mutableStateOf(false) }

    val selected by viewModel.selected.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val selectionMode = selected.isNotEmpty()
    // Only shown below API 30, where removal is permanent and nothing else confirms it.
    var confirmDelete by remember { mutableStateOf(false) }

    BackHandler(enabled = selectionMode) { viewModel.clearSelection() }

    val deleteConsent = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        viewModel.onDeleteConsentResult(result.resultCode == android.app.Activity.RESULT_OK)
    }

    fun removeSelection() {
        viewModel.deleteSelection(uiState.allVideos) { sender ->
            deleteConsent.launch(
                androidx.activity.result.IntentSenderRequest.Builder(sender).build()
            )
        }
    }

    fun moveSelectionToPrivate() {
        viewModel.moveToPrivate(uiState.allVideos) { sender ->
            deleteConsent.launch(
                androidx.activity.result.IntentSenderRequest.Builder(sender).build()
            )
        }
    }

    message?.let { text ->
        LaunchedEffect(text) {
            android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_SHORT).show()
            viewModel.consumeMessage()
        }
    }

    val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
        Manifest.permission.READ_MEDIA_VIDEO
    else
        Manifest.permission.READ_EXTERNAL_STORAGE

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.onPermissionGranted() else viewModel.onPermissionDenied()
    }

    // Splash owns the cold-start permission request (see Routes.kt). The library only
    // reflects the current grant state; if the user later revoked access it shows the
    // passive empty-state, and re-grants via that CTA — it never auto-fires the dialog.
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(context, permission) == PermissionChecker.PERMISSION_GRANTED
        if (granted) viewModel.onPermissionGranted() else viewModel.onPermissionDenied()
    }

    Scaffold(
        contentWindowInsets = screenInsets(),
        topBar = {
            if (selectionMode) {
                TopAppBar(
                    title = { Text(stringResource(R.string.selected, selected.size)) },
                    navigationIcon = {
                        IconButton(onClick = { viewModel.clearSelection() }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_close),
                                contentDescription = stringResource(R.string.clear_selection),
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            shareVideos(context, viewModel.selectedVideos(uiState.allVideos))
                            viewModel.clearSelection()
                        }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_share),
                                contentDescription = stringResource(R.string.share),
                            )
                        }
                        IconButton(onClick = { moveSelectionToPrivate() }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_lock),
                                contentDescription = stringResource(R.string.move_to_private),
                            )
                        }
                        IconButton(onClick = {
                            if (viewModel.systemConfirmsDelete) removeSelection()
                            else confirmDelete = true
                        }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_delete),
                                contentDescription = if (viewModel.deleteIsRecoverable) {
                                    AppText.get(R.string.move_to_trash)
                                } else {
                                    AppText.get(R.string.delete)
                                },
                            )
                        }
                        IconButton(onClick = { viewModel.selectAll(uiState.allVideos) }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_check),
                                contentDescription = stringResource(R.string.select_all),
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    ),
                )
                return@Scaffold
            }
            TopAppBar(
                title = { Text(stringResource(R.string.vixplay)) },
                actions = {
                    IconButton(onClick = onSearchClick) {
                        Icon(
                            painter = painterResource(R.drawable.ic_search),
                            contentDescription = stringResource(R.string.search),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(onClick = onFolderBrowseClick) {
                        Icon(
                            painter = painterResource(R.drawable.ic_folder),
                            contentDescription = stringResource(R.string.browse_folders),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    if (uiState.hasPermission && uiState.allVideos.isNotEmpty()) {
                        Box {
                            IconButton(onClick = { sortMenuOpen = true }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_sort),
                                    contentDescription = stringResource(R.string.sort),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            DropdownMenu(
                                expanded = sortMenuOpen,
                                onDismissRequest = { sortMenuOpen = false },
                            ) {
                                SortOrder.values().forEach { order ->
                                    DropdownMenuItem(
                                        text = { Text(order.label) },
                                        onClick = {
                                            viewModel.setSortOrder(order)
                                            sortMenuOpen = false
                                        },
                                        trailingIcon = if (order == uiState.sortOrder) {
                                            {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_check),
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                        } else null,
                                    )
                                }
                            }
                        }
                        IconButton(onClick = viewModel::toggleViewMode) {
                            Icon(
                                painter = painterResource(
                                    if (uiState.viewMode == ViewMode.GRID) R.drawable.ic_list else R.drawable.ic_grid,
                                ),
                                contentDescription = stringResource(R.string.toggle_view),
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        when {
            !uiState.hasPermission -> LibraryEmptyState(
                iconRes = R.drawable.ic_lock,
                title = stringResource(R.string.storage_access_needed),
                body = stringResource(R.string.vixplay_needs_permission_to_find_videos_on_your),
                primaryLabel = AppText.get(R.string.grant_access),
                onPrimary = { permissionLauncher.launch(permission) },
                modifier = Modifier.padding(padding),
            )
            uiState.isLoading -> LibrarySkeleton(
                columns = if (uiState.viewMode == ViewMode.GRID) 3 else 1,
                modifier = Modifier.padding(padding),
            )
            uiState.error != null -> Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) { Text(stringResource(R.string.error, uiState.error.orEmpty())) }
            uiState.allVideos.isEmpty() -> LibraryEmptyState(
                iconRes = R.drawable.ic_nav_video,
                title = stringResource(R.string.no_videos_yet),
                body = stringResource(R.string.we_couldn_t_find_any_videos_in_your_media_librar),
                primaryLabel = AppText.get(R.string.browse_folders),
                onPrimary = onFolderBrowseClick,
                modifier = Modifier.padding(padding),
            )
            else -> LibraryGrid(
                uiState = uiState,
                onVideoClick = onVideoClick,
                selected = selected,
                selectionMode = selectionMode,
                onToggleSelect = { viewModel.toggleSelection(it) },
                modifier = Modifier.padding(padding),
            )
        }
    }

    if (confirmDelete) {
        ConfirmDeleteDialog(
            count = selected.size,
            onConfirm = { confirmDelete = false; removeSelection() },
            onDismiss = { confirmDelete = false },
        )
    }
}

// Only reachable below API 30: no trash there, so this dialog is the sole thing between
// a tap and permanent deletion.
@Composable
private fun ConfirmDeleteDialog(
    count: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(pluralStringResource(R.plurals.delete_n_videos, count, count)) },
        text = { Text(stringResource(R.string.this_permanently_removes_them_from_this_device_i)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.delete)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Hands the selection to the system chooser, which is itself the confirmation step. */
private fun shareVideos(context: android.content.Context, videos: List<VideoFile>) {
    if (videos.isEmpty()) return
    val uris = ArrayList(videos.map { it.uri })
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).apply {
            type = "video/*"
            putExtra(Intent.EXTRA_STREAM, uris.first())
        }
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "video/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        }
    }
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(intent, AppText.get(R.string.share)))
}

@Composable
private fun LibraryGrid(
    uiState: VideoLibraryUiState,
    onVideoClick: (Uri) -> Unit,
    selected: Set<Long>,
    selectionMode: Boolean,
    onToggleSelect: (VideoFile) -> Unit,
    modifier: Modifier = Modifier,
) {
    val resumeMap = uiState.continueWatching.associate { it.video.mediaStoreId to it.progressFraction }
    val isList = uiState.viewMode == ViewMode.LIST

    LazyVerticalGrid(
        columns = GridCells.Fixed(if (isList) 1 else 3),
        // List mode is full-bleed with dividers, matching the folder list; grid keeps its padding.
        contentPadding = PaddingValues(if (isList) 0.dp else 12.dp),
        horizontalArrangement = Arrangement.spacedBy(if (isList) 0.dp else 8.dp),
        verticalArrangement = Arrangement.spacedBy(if (isList) 0.dp else 8.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        // Hidden while selecting: the rail's cards aren't selection-aware, so leaving it
        // up would mean a tap there opens the player while a tap below toggles a checkbox.
        if (uiState.continueWatching.isNotEmpty() && !selectionMode) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                ContinueWatchingRail(
                    items = uiState.continueWatching,
                    onVideoClick = { onVideoClick(it.uri) },
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
        }
        items(uiState.allVideos, key = { it.mediaStoreId }) { video ->
            val onClick: () -> Unit = {
                if (selectionMode) onToggleSelect(video) else onVideoClick(video.uri)
            }
            if (isList) {
                VideoListRow(
                    video = video,
                    resumeFraction = resumeMap[video.mediaStoreId] ?: 0f,
                    isSelected = video.mediaStoreId in selected,
                    onClick = onClick,
                    onLongClick = { onToggleSelect(video) },
                )
                // Divider between rows, matching the folder list's look.
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            } else {
                VideoCard(
                    video = video,
                    resumeFraction = resumeMap[video.mediaStoreId] ?: 0f,
                    isSelected = video.mediaStoreId in selected,
                    onClick = onClick,
                    onLongClick = { onToggleSelect(video) },
                )
            }
        }
    }
}

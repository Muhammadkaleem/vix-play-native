package com.devbytes.vixplayer.app.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.devbytes.vixplayer.app.data.repository.LyricsRepository
import com.devbytes.vixplayer.app.data.repository.SettingsRepository
import com.devbytes.vixplayer.app.player.lyrics.LyricsSettings
import com.devbytes.vixplayer.app.player.lyrics.LyricsTextSize
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** What the lyrics folder row says. */
sealed interface LyricsFolderStatus {
    data object NotSet : LyricsFolderStatus
    data object Checking : LyricsFolderStatus
    data class Ready(val files: Int) : LyricsFolderStatus
    /** The folder is set but the app can't read it any more (access removed, folder gone). */
    data object NoAccess : LyricsFolderStatus
}

@HiltViewModel
class LyricsSettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val lyricsRepository: LyricsRepository,
) : ViewModel() {

    val settings: StateFlow<LyricsSettings> = settingsRepository.lyricsSettings
        .stateIn(viewModelScope, SharingStarted.Eagerly, LyricsSettings())

    private val _folderStatus = MutableStateFlow<LyricsFolderStatus>(LyricsFolderStatus.NotSet)
    val folderStatus: StateFlow<LyricsFolderStatus> = _folderStatus.asStateFlow()

    init {
        viewModelScope.launch {
            settingsRepository.lyricsSettings.map { it.folderUri }.distinctUntilChanged().collect { check(it) }
        }
    }

    private suspend fun check(folderUri: String?) {
        if (folderUri == null) {
            _folderStatus.value = LyricsFolderStatus.NotSet
            return
        }
        _folderStatus.value = LyricsFolderStatus.Checking
        val count = lyricsRepository.folderFileCount(folderUri)
        _folderStatus.value = if (count == null) LyricsFolderStatus.NoAccess else LyricsFolderStatus.Ready(count)
    }

    fun setEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepository.setLyricsEnabled(enabled) }

    fun setAutoOpen(enabled: Boolean) = viewModelScope.launch { settingsRepository.setLyricsAutoOpen(enabled) }

    fun setKeepScreenOn(enabled: Boolean) = viewModelScope.launch { settingsRepository.setLyricsKeepScreenOn(enabled) }

    fun setTextSize(size: LyricsTextSize) = viewModelScope.launch { settingsRepository.setLyricsTextSize(size) }

    fun onFolderPicked(uri: Uri) = viewModelScope.launch {
        lyricsRepository.adoptFolder(uri, settings.value.folderUri)
        val name = withContext(Dispatchers.IO) { lyricsRepository.folderName(uri) }
        settingsRepository.setLyricsFolder(uri.toString(), name)
    }

    fun removeFolder() = viewModelScope.launch {
        settings.value.folderUri?.let { lyricsRepository.releaseFolder(it) }
        settingsRepository.setLyricsFolder(null, null)
    }

    /** Lists the folder again, for files added since. */
    fun rescanFolder() = viewModelScope.launch {
        lyricsRepository.invalidateFolder()
        check(settings.value.folderUri)
    }
}

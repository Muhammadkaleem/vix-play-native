package com.devbytes.vixplayer.app.ui.splash

import android.content.Context
import androidx.lifecycle.ViewModel
import com.devbytes.vixplayer.app.ui.common.MediaAccess
import com.devbytes.vixplayer.app.ui.common.VideoAccess
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

@HiltViewModel
class SplashViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private val _permissionGranted = MutableStateFlow(false)
    val permissionGranted: StateFlow<Boolean> = _permissionGranted.asStateFlow()

    // Flips true once the synchronous check resolves — used by setKeepOnScreenCondition.
    private val _checkDone = MutableStateFlow(false)
    val checkDone: StateFlow<Boolean> = _checkDone.asStateFlow()

    init {
        checkPermission()
    }

    /** Any video access, full or the Android 14 "limited" grant. */
    fun hasVideoAccess(): Boolean = MediaAccess.video(context) != VideoAccess.NONE

    fun checkPermission() {
        _permissionGranted.value = hasVideoAccess()
        _checkDone.value = true
    }
}

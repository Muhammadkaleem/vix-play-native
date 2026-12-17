package com.devbytes.vixplayer.app.ui.cast

import androidx.lifecycle.ViewModel
import com.devbytes.vixplayer.app.cast.CastController
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/** Hands the app-wide [CastController] to the Network tab's screens. */
@HiltViewModel
class CastViewModel @Inject constructor(val controller: CastController) : ViewModel()

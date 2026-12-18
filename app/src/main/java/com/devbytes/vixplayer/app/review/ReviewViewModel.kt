package com.devbytes.vixplayer.app.review

import androidx.activity.ComponentActivity
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/** Gives the nav graph the player enter/exit hooks of [ReviewPrompter]. */
@HiltViewModel
class ReviewViewModel @Inject constructor(
    private val prompter: ReviewPrompter,
) : ViewModel() {
    fun onPlayerEntered() = prompter.onPlayerEntered()
    fun markExternalPlayerVisit() = prompter.markExternalVisit()
    fun onPlayerLeft() = prompter.onPlayerLeft()
    fun onBreakFree(activity: ComponentActivity) = prompter.onBreakFree(activity)
}

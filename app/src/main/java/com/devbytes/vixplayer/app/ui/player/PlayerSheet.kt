package com.devbytes.vixplayer.app.ui.player

sealed class PlayerSheet {
    object Subtitles : PlayerSheet()
    object Audio     : PlayerSheet()
    object SleepTimer : PlayerSheet()
    object SubtitleStyle : PlayerSheet()
    object SubtitleSearch : PlayerSheet()
    object Cast      : PlayerSheet()
    object FileInfo  : PlayerSheet()
    object Chapters  : PlayerSheet()
}

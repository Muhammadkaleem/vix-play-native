package com.devbytes.vixplayer.app.ui.common

/**
 * Joins info parts ("Camera · 689 KB · 1 گھنٹے") so each part keeps its own reading order.
 * Each part is wrapped in Unicode first-strong isolates (U+2068 … U+2069): in a right-to-left
 * language a Latin file name no longer pulls the number away from its unit. Invisible, and
 * changes nothing in left-to-right languages.
 */
fun Iterable<String>.joinMeta(separator: String = " · "): String =
    joinToString(separator) { "⁨$it⁩" }

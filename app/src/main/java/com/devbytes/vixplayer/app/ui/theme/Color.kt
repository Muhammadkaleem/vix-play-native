package com.devbytes.vixplayer.app.ui.theme

import androidx.compose.ui.graphics.Color

// Brand gradient
val BrandStart = Color(0xFF6D5BFF)
val BrandEnd   = Color(0xFFB24BFF)

// The colours that flow through the animated VixPlay header (VixPlayWordmark). Brand colours,
// fixed in every theme like the splash gradient; each holds at least 3.5:1 against both the
// light and the dark background. Starts and ends on the same colour so the flow loops seamlessly.
val WordmarkSpectrum = listOf(
    BrandStart,
    BrandEnd,
    Color(0xFFE8458F), // magenta
    Color(0xFF4C7DFF), // blue
    BrandStart,
)

// Dark (default)
val DarkBackground       = Color(0xFF121316)
val DarkSurface          = Color(0xFF16171C)
val DarkSheet            = Color(0xFF1C1D22)
val DarkOverlay          = Color(0xFF1A1B1F)
val DarkContentPrimary   = Color(0xFFF2F3F5)
val DarkContentSecondary = Color(0xFFA0A3AD)
val DarkContentDisabled  = Color(0xFF565863)
val DarkAccent           = Color(0xFF8B5BFF)
val DarkAccentPressed    = Color(0xFF6D5BFF)
val OnAccent             = Color(0xFFFFFFFF)

// AMOLED overrides
val AmoledBackground = Color(0xFF000000)
val AmoledSheet      = Color(0xFF0A0A0A)

// Light
val LightBackground       = Color(0xFFF7F7F8)
val LightSurface          = Color(0xFFFFFFFF)
val LightSheet            = Color(0xFFEDEDF2)
val LightContentPrimary   = Color(0xFF14151A)
val LightContentSecondary = Color(0xFF5B5E6B)
val LightAccent           = Color(0xFF7A4BFF)

// State
val Success = Color(0xFF3FBE72)
val Warning = Color(0xFFF0B455)
val Error   = Color(0xFFFF6369)

// Overlay / scrim — used over thumbnail imagery (theme-independent by design)
val ScrimStrong   = Color(0xB8000000) // black 72% — duration badge / label backing
val OnScrim       = Color(0xFFFFFFFF) // text/icons on a scrim
val TrackInactive = Color(0x40FFFFFF) // inactive resume/progress track

// Speed-scale — a diverging data-viz palette for the over-video speed picker dots.
// Cool (slow) → neutral white at 1× → warm (fast), so you read "slow vs fast" by colour
// temperature. Like the scrim tokens above, it's theme-independent by design: the dots
// always render on the dark player scrim, so the hues are fixed, not light/dark variants.
object SpeedScale {
    private val stops: List<Pair<Float, Color>> = listOf(
        0.25f to Color(0xFF4F9DFF), // deep blue   — slowest
        0.5f  to Color(0xFF52C4FF), // sky blue
        1.0f  to OnScrim,           // neutral white — normal speed
        1.5f  to Color(0xFFB24BFF), // violet (brand end)
        2.0f  to Color(0xFFFF5BA3), // pink / magenta
        4.0f  to Color(0xFFFF5B5B), // red         — fastest
    )

    /**
     * The scale colour for [speed]: a stop's own colour at that stop, blended between the two
     * neighbouring stops in between (so the booster's 2.5× and 3× warm from pink towards red
     * instead of all reading as 2×'s pink). Clamped to the end colours outside 0.25×–4×.
     */
    fun colorFor(speed: Float): Color {
        if (speed <= stops.first().first) return stops.first().second
        val upper = stops.indexOfFirst { it.first >= speed }
        if (upper < 0) return stops.last().second
        val (hiSpeed, hiColor) = stops[upper]
        if (hiSpeed == speed) return hiColor
        val (loSpeed, loColor) = stops[upper - 1]
        return androidx.compose.ui.graphics.lerp(loColor, hiColor, (speed - loSpeed) / (hiSpeed - loSpeed))
    }
}

// Home's Pro card: black with a warm gold glow and a gold button, the same in every theme (like the
// scrim tokens above, its text always sits on its own dark surface).
object ProGold {
    val Surface = Color(0xFF141210)
    val Glow = Color(0xFFE8B86A)
    val Accent = Color(0xFFE4B968)
    val ButtonStart = Color(0xFFEBCB82)
    val ButtonEnd = Color(0xFFD2A24E)
    val OnButton = Color(0xFF201703)
}

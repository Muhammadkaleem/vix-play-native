package com.devbytes.vixplayer.app.ui.theme

import com.devbytes.vixplayer.app.ui.common.AppText
import com.devbytes.vixplayer.app.R
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color

/**
 * Base theme selection. Flat set (AMOLED is its own mode, not a modifier) so the picker
 * and its persistence stay a single choice. [DYNAMIC] is Material You — offered only on
 * API 31+, falling back to static Light/Dark below that.
 */
enum class ThemeMode(@StringRes private val labelRes: Int, @StringRes private val descriptionRes: Int) {
    SYSTEM(R.string.system, R.string.follow_the_device_light_dark_setting),
    LIGHT(R.string.light, R.string.bright_surfaces),
    DARK(R.string.dark, R.string.the_default_dark_theme),
    AMOLED(R.string.amoled, R.string.pure_black_saves_power_on_oled_screens),
    DYNAMIC(R.string.material_you, R.string.colors_from_your_wallpaper),
    ;

    val label: String get() = AppText.get(labelRes)
    val description: String get() = AppText.get(descriptionRes)
}

/**
 * Accent applied to `primary`. [DEFAULT] means "let the theme decide" — the wallpaper
 * primary in [ThemeMode.DYNAMIC], the brand violet otherwise. Any explicit choice
 * overrides even Dynamic's derived primary (the PRD rule). Each swatch is picked to stay
 * legible with white text on both light and dark surfaces.
 */
enum class AccentChoice(@StringRes private val labelRes: Int, val color: Color?) {
    DEFAULT(R.string.default_text, null),
    VIOLET(R.string.violet, Color(0xFF8B5BFF)),
    INDIGO(R.string.indigo, Color(0xFF5B7CFF)),
    TEAL(R.string.teal, Color(0xFF13A594)),
    GREEN(R.string.green, Color(0xFF3F9E5E)),
    AMBER(R.string.amber, Color(0xFFE08A2B)),
    ROSE(R.string.rose, Color(0xFFE0466E)),
    ;

    val label: String get() = AppText.get(labelRes)
}

/** The two persisted theming choices, read together so the theme resolves in one place. */
data class ThemeState(
    val mode: ThemeMode = ThemeMode.LIGHT,
    val accent: AccentChoice = AccentChoice.DEFAULT,
)

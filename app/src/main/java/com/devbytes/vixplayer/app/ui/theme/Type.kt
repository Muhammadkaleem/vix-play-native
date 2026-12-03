package com.devbytes.vixplayer.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.devbytes.vixplayer.app.R

/**
 * Rubik (SIL OFL 1.1) for all UI text. Static files rather than the variable font: variation
 * settings need API 26, and minSdk is 24.
 */
val Rubik: FontFamily = FontFamily(
    Font(R.font.rubik_regular,      FontWeight.Normal),
    Font(R.font.rubik_medium,       FontWeight.Medium),
    Font(R.font.rubik_semibold,     FontWeight.SemiBold),
    Font(R.font.rubik_bold,         FontWeight.Bold),
)
val Mono: FontFamily = FontFamily(Font(R.font.jetbrainsmono_medium, FontWeight.Medium))

/** Kaushan Script (SIL OFL 1.1): brush lettering for the VixPlay logo only, never for UI text. */
val LogoScript: FontFamily = FontFamily(Font(R.font.kaushan_script, FontWeight.Normal))

// Material's sizes for the styles we don't tune, so that every style is in Rubik (they used to
// fall back to the system font: top-bar titles, labelMedium, headlineMedium).
private val M3 = Typography()

val PlayerTypography = Typography(
    displayLarge   = TextStyle(fontFamily = Rubik, fontWeight = FontWeight.Bold,     fontSize = 28.sp, lineHeight = 34.sp),
    displayMedium  = M3.displayMedium.copy(fontFamily = Rubik),
    displaySmall   = M3.displaySmall.copy(fontFamily = Rubik),
    headlineLarge  = M3.headlineLarge.copy(fontFamily = Rubik),
    headlineMedium = M3.headlineMedium.copy(fontFamily = Rubik),
    headlineSmall  = TextStyle(fontFamily = Rubik, fontWeight = FontWeight.Bold,     fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge     = M3.titleLarge.copy(fontFamily = Rubik),
    titleMedium    = TextStyle(fontFamily = Rubik, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall     = TextStyle(fontFamily = Rubik, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge      = TextStyle(fontFamily = Rubik, fontWeight = FontWeight.Normal,   fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium     = TextStyle(fontFamily = Rubik, fontWeight = FontWeight.Normal,   fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall      = TextStyle(fontFamily = Rubik, fontWeight = FontWeight.Normal,   fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge     = TextStyle(fontFamily = Rubik, fontWeight = FontWeight.Medium,   fontSize = 14.sp, lineHeight = 18.sp),
    labelMedium    = M3.labelMedium.copy(fontFamily = Rubik),
    labelSmall     = TextStyle(fontFamily = Rubik, fontWeight = FontWeight.Medium,   fontSize = 11.sp, lineHeight = 14.sp),
)

val TimecodeStyle = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 16.sp)

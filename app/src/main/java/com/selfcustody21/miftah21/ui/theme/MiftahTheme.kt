// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.selfcustody21.miftah21.R

/** Every color in the app, once for light and once for dark mode. */
class MiftahPalette(
    val isDark: Boolean,
    val Page: Color,
    val Card: Color,
    /** Main text. */
    val Ink: Color,
    /** Longer text. */
    val Body: Color,
    val Muted: Color,
    /** Borders, icons and highlights. In light mode it is too light for text. */
    val Orange: Color,

    /** Text on [Orange]. */
    val OnOrange: Color,
    /** For small orange text. */
    val OrangeText: Color,
    val OrangeSoft: Color,
    /** Status badges. In dark mode a lighter shade with a border, so they stay visible. */
    val Navy: Color,
    val OnNavy: Color,
    val BadgeBorder: Color,
    /** Danger zone and errors only. Always shown together with an icon and words. */
    val Danger: Color,
    val DangerSoft: Color,
    val DangerBorder: Color,
    /** Only for what the card confirmed. Always shown together with a check mark and words. */
    val Green: Color,
    val GreenSoft: Color,
    /** Around an empty text box. Thin, but easy to see. Never orange, because that is for buttons. */
    val FieldLine: Color,
    /** PIN keyboard. */
    val KeyBorder: Color,
    /** Also behind a small note. */
    val SpecialKey: Color,
    /** Soft card shadow. Android 8 ignores the color and uses its normal shadow. */
    val Shadow: Color,
)

val LightPalette = MiftahPalette(
    isDark = false,
    Page = Color(0xFFF9FAFC),
    Card = Color(0xFFFFFFFF),
    Ink = Color(0xFF111111),
    Body = Color(0xFF3B3B3B),
    Muted = Color(0xFF52525B),
    Orange = Color(0xFFF7931A),
    OnOrange = Color(0xFF111827),
    OrangeText = Color(0xFF9A5208),
    OrangeSoft = Color(0xFFFFF6ED),
    Navy = Color(0xFF0F172A),
    OnNavy = Color(0xFFE2E8F0),
    BadgeBorder = Color(0xFF0F172A),
    Danger = Color(0xFFB3261E),
    DangerSoft = Color(0xFFFDF1F0),
    DangerBorder = Color(0xFFE5B4B0),
    Green = Color(0xFF1B5E20),
    GreenSoft = Color(0xFFE8F5EC),
    FieldLine = Color(0xFF757A86),
    KeyBorder = Color(0xFFC4C7D0),
    SpecialKey = Color(0xFFE8EBF1),
    Shadow = Color(0x66111111),
)

val DarkPalette = MiftahPalette(
    isDark = true,
    Page = Color(0xFF0B1220),
    Card = Color(0xFF151E2E),
    Ink = Color(0xFFF3F4F6),
    Body = Color(0xFFB6BECC),
    Muted = Color(0xFFB6BECC),
    Orange = Color(0xFFF7931A),
    OnOrange = Color(0xFF111827),
    OrangeText = Color(0xFFF7931A),
    OrangeSoft = Color(0xFF2B2219),
    Navy = Color(0xFF2B3B57),
    OnNavy = Color(0xFFF3F4F6),
    BadgeBorder = Color(0xFF5B6E91),
    Danger = Color(0xFFFF8A8A),
    DangerSoft = Color(0xFF33191F),
    DangerBorder = Color(0xFF84434B),
    Green = Color(0xFF7EE2A8),
    GreenSoft = Color(0xFF12301F),
    FieldLine = Color(0xFF8D99AF),
    KeyBorder = Color(0xFF46536B),
    SpecialKey = Color(0xFF26324A),
    Shadow = Color(0x66000000),
)

/** QR codes are black on white in every mode. Many cameras cannot read the opposite. */
val QrBlack = Color(0xFF000000)
val QrWhite = Color(0xFFFFFFFF)

/** Behind the logo in dark mode. White in every mode, like the app icon. */
val LogoWhite = Color(0xFFFFFFFF)

private val LocalPalette = staticCompositionLocalOf { LightPalette }
private val LocalTextStyles = staticCompositionLocalOf { MiftahTextStyles(LightPalette) }

/** The colors of the current mode. */
val MiftahColors: MiftahPalette
    @Composable @ReadOnlyComposable get() = LocalPalette.current

/** The text styles of the current mode. */
val MiftahText: MiftahTextStyles
    @Composable @ReadOnlyComposable get() = LocalTextStyles.current

object MiftahShapes {
    val Card = RoundedCornerShape(18.dp)
    val Notice = RoundedCornerShape(14.dp)
    val Pill = CircleShape
    val Key = RoundedCornerShape(8.dp)
    val Note = RoundedCornerShape(10.dp)
}

object MiftahSizes {
    val CardShadow = 8.dp
    val MaxContentWidth = 560.dp
    val KeyHeight = 50.dp
    val LogoCircle = 200.dp
    val IconOnCircle = 190.dp
}

/** Inter, or Almarai when the phone is in Arabic (res/font-ar). */
private val AppFont = FontFamily(
    Font(R.font.app_regular, FontWeight.Normal),
    Font(R.font.app_bold, FontWeight.Bold),
)

private val MonoFont = FontFamily(
    Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
)

/**
 * App text follows the direction of its own words. Without this, English text on a phone set to
 * Arabic would show "5 of 5" as "of 5 5".
 */
class MiftahTextStyles(colors: MiftahPalette) {
    val Title = TextStyle(
        fontFamily = AppFont, fontWeight = FontWeight.Bold,
        fontSize = 26.sp, lineHeight = 34.sp, color = colors.Ink,
        textDirection = TextDirection.Content,
    )
    val Heading = TextStyle(
        fontFamily = AppFont, fontWeight = FontWeight.Bold,
        fontSize = 20.sp, lineHeight = 28.sp, color = colors.Ink,
        textDirection = TextDirection.Content,
    )
    val Item = TextStyle(
        fontFamily = AppFont, fontWeight = FontWeight.Bold,
        fontSize = 16.sp, lineHeight = 24.sp, color = colors.Ink,
        textDirection = TextDirection.Content,
    )
    val Body = TextStyle(
        fontFamily = AppFont, fontWeight = FontWeight.Normal,
        fontSize = 16.sp, lineHeight = 24.sp, color = colors.Body,
        textDirection = TextDirection.Content,
    )
    val Small = TextStyle(
        fontFamily = AppFont, fontWeight = FontWeight.Normal,
        fontSize = 14.sp, lineHeight = 21.sp, color = colors.Muted,
        textDirection = TextDirection.Content,
    )
    /** A short explanation under a row. The lines keep their full height, so the icon is level with the first line. */
    val Note = TextStyle(
        fontFamily = AppFont, fontWeight = FontWeight.Normal,
        fontSize = 12.sp, lineHeight = 17.sp, color = colors.Muted,
        textDirection = TextDirection.Content,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )
    val Section = TextStyle(
        fontFamily = AppFont, fontWeight = FontWeight.Bold,
        fontSize = 14.sp, lineHeight = 21.sp, color = colors.OrangeText,
        textDirection = TextDirection.Content,
    )

    /**
     * PIN, PUK, seed words, fingerprints, paths and xpubs. Always left to right, also in Arabic.
     * Ligatures are off, so every character is shown exactly as it is.
     */
    val Code = TextStyle(
        fontFamily = MonoFont, fontWeight = FontWeight.Bold,
        fontSize = 16.sp, lineHeight = 24.sp, color = colors.Ink,
        textDirection = TextDirection.Ltr, fontFeatureSettings = "calt 0, liga 0",
    )
}

@Composable
fun MiftahTheme(isDark: Boolean, content: @Composable () -> Unit) {
    val colors = if (isDark) DarkPalette else LightPalette
    CompositionLocalProvider(
        LocalPalette provides colors,
        LocalTextStyles provides remember(colors) { MiftahTextStyles(colors) },
    ) {
        MaterialColors(content)
    }
}

@Composable
private fun MaterialColors(content: @Composable () -> Unit) {
    val base = if (MiftahColors.isDark) darkColorScheme() else lightColorScheme()
    MaterialTheme(
        colorScheme = base.copy(
            primary = MiftahColors.Orange,
            onPrimary = MiftahColors.Ink,
            background = MiftahColors.Page,
            onBackground = MiftahColors.Ink,
            surface = MiftahColors.Card,
            onSurface = MiftahColors.Ink,
            error = MiftahColors.Danger,
        ),
        typography = Typography(
            headlineSmall = MiftahText.Title,
            titleLarge = MiftahText.Heading,
            titleMedium = MiftahText.Item,
            bodyLarge = MiftahText.Body,
            bodyMedium = MiftahText.Small,
        ),
        content = content,
    )
}

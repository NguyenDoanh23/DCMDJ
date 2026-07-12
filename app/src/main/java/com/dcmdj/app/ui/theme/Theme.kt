package com.dcmdj.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// ── DJ Dark Palette (WeDJ-style) ─────────────────────────────────────────────
val DJBackground    = Color(0xFF000000)
val DJSurface       = Color(0xFF0D0D0D)
val DJSurfaceVar    = Color(0xFF111111)
val DJBorder        = Color(0xFF222222)
val DJDivider       = Color(0xFF1A1A1A)

val DJAccentOrange  = Color(0xFFFF6B00)
val DJAccentCyan    = Color(0xFF00D4FF)
val DJAccentGold    = Color(0xFFD4A843)   // WeDJ gold ring on CUE button
val DJAccentGreen   = Color(0xFF00FF88)
val DJAccentRed     = Color(0xFFFF2D55)
val DJAccentPurple  = Color(0xFF9B59B6)

// Waveform colours matching WeDJ screenshot
val DJWaveformLow   = Color(0xFF1A8FBF)   // blue-teal (low freq)
val DJWaveformMid   = Color(0xFF4CD964)   // green (mid)
val DJWaveformHigh  = Color(0xFFFF9500)   // orange (high)
val DJWaveformPeak  = Color(0xFFFF3B30)   // red (peak)

// Phrase band colours
val DJPhraseIntro   = Color(0xFF8B4513)   // brown/rust — INTRO band
val DJPhraseVerse   = Color(0xFF1A5276)
val DJPhraseDrop    = Color(0xFF7D3C98)
val DJPhraseOutro   = Color(0xFF1E8449)

val DJTextPrimary   = Color(0xFFFFFFFF)
val DJTextSecondary = Color(0xFFAAAAAA)
val DJTextMuted     = Color(0xFF555555)
val DJTextDim       = Color(0xFF333333)

private val DJColorScheme = darkColorScheme(
    primary          = DJAccentOrange,
    secondary        = DJAccentCyan,
    tertiary         = DJAccentGold,
    background       = DJBackground,
    surface          = DJSurface,
    surfaceVariant   = DJSurfaceVar,
    onPrimary        = Color.Black,
    onSecondary      = Color.Black,
    onBackground     = DJTextPrimary,
    onSurface        = DJTextPrimary,
    outline          = DJBorder,
    error            = DJAccentRed,
)

@Composable
fun DCMDJTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DJColorScheme,
        typography  = DJTypography,
        content     = content
    )
}

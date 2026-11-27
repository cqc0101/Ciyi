package com.cqc.ui.theme

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

data class CiyiPalette(
    val page: Color, val wash: Color, val surface: Color, val card: Color, val subtle: Color,
    val ink: Color, val quiet: Color, val line: Color, val accent: Color, val onAccent: Color, val danger: Color
)

private fun palette(page: Int, wash: Int, surface: Int, card: Int, subtle: Int, ink: Int,
    quiet: Int, line: Int, accent: Int, onAccent: Int, danger: Int): CiyiPalette {
    fun rgb(value: Int) = Color(value or 0xFF000000.toInt())
    return CiyiPalette(rgb(page), rgb(wash), rgb(surface), rgb(card), rgb(subtle), rgb(ink),
        rgb(quiet), rgb(line), rgb(accent), rgb(onAccent), rgb(danger))
}

enum class MizuTheme(val key: String, val label: String, val dark: Boolean, val palette: CiyiPalette) {
    LIGHT("light", "雾白", false, palette(
        0xEAF0E9, 0xF7F5ED, 0xFAFBF7, 0xFDFEFA, 0xEDF1E9,
        0x27382D, 0x526559, 0xDCE5DB, 0x365D46, 0xFFFFFF, 0x983F41
    )),
    DARK("dark", "墨绿", true, palette(
        0x1B2520, 0x29342B, 0x24312A, 0x28372F, 0x2E3E34,
        0xEDF5EE, 0xB5C9B8, 0x3A4D40, 0xB6D6B9, 0x152B1C, 0xFFAAAA
    )),
    NAVY("navy", "深蓝", true, palette(
        0x142033, 0x223957, 0x1C2C44, 0x21334E, 0x293E5B,
        0xEDF4FF, 0xBACDE6, 0x354B68, 0xB6D5FA, 0x142A43, 0xFFB2B7
    )),
    PINK("pink", "浅粉", false, palette(
        0xF4E7ED, 0xFFF5F3, 0xFCF3F7, 0xFFF9FB, 0xF5E7EE,
        0x442F3D, 0x6D4E60, 0xEBD8E3, 0x78485F, 0xFFFFFF, 0x9B343D
    )),
    LAVENDER("lavender", "浅紫", false, palette(
        0xEBE6F6, 0xF7EFFF, 0xF6F2FB, 0xFDFAFF, 0xEEE7F8,
        0x3D3353, 0x615474, 0xE2D8F0, 0x634D82, 0xFFFFFF, 0x993741
    ));

    companion object {
        fun fromKey(key: String?): MizuTheme = entries.firstOrNull { it.key == key } ?: LIGHT
    }
}

private val LocalPalette = staticCompositionLocalOf { MizuTheme.LIGHT.palette }
val CiyiColors: CiyiPalette @Composable get() = LocalPalette.current

@Composable
fun GameCollectionTheme(theme: MizuTheme = MizuTheme.LIGHT, content: @Composable () -> Unit) {
    val p = theme.palette
    val base = if (theme.dark) darkColorScheme() else lightColorScheme()
    val colors = base.copy(
        primary = p.accent, onPrimary = p.onAccent, primaryContainer = p.subtle, onPrimaryContainer = p.ink,
        secondary = p.accent, onSecondary = p.onAccent, secondaryContainer = p.subtle, onSecondaryContainer = p.ink,
        tertiary = p.accent, onTertiary = p.onAccent,
        background = p.page, onBackground = p.ink, surface = p.surface, onSurface = p.ink,
        surfaceTint = Color.Transparent, surfaceVariant = p.subtle, onSurfaceVariant = p.quiet,
        outline = p.quiet, outlineVariant = p.line, error = p.danger,
        surfaceContainerLowest = p.card, surfaceContainerLow = p.surface, surfaceContainer = p.surface,
        surfaceContainerHigh = p.subtle, surfaceContainerHighest = p.subtle
    )
    CompositionLocalProvider(LocalPalette provides p, LocalContentColor provides p.ink) {
        MaterialTheme(colorScheme = colors, typography = Typography, content = content)
    }
}

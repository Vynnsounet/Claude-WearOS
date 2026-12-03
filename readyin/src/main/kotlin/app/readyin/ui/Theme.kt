package app.readyin.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.readyin.data.FontChoice
import app.readyin.data.ThemeMode

/** Colours of the reading surface; the app chrome is derived from the same palette. */
data class ReaderColors(
    val bg: Color,
    val fg: Color,
    val muted: Color,
    val guide: Color,
    val surface: Color,
    val dark: Boolean,
)

private val Paper = ReaderColors(Color(0xFFF2EFE4), Color(0xFF1C1B18), Color(0xFF7B766A), Color(0xFFC4BDAA), Color(0xFFFAF8F0), false)
private val Light = ReaderColors(Color(0xFFFFFFFF), Color(0xFF16161A), Color(0xFF75757F), Color(0xFFD5D5DC), Color(0xFFF3F3F7), false)
private val Night = ReaderColors(Color(0xFF15171A), Color(0xFFE9E6DD), Color(0xFF9A978D), Color(0xFF3A3D42), Color(0xFF1F2226), true)
private val Black = ReaderColors(Color(0xFF000000), Color(0xFFDAD7CE), Color(0xFF8C8981), Color(0xFF2E2F31), Color(0xFF111113), true)

val LocalReaderColors = staticCompositionLocalOf { Paper }

private val Brand = Color(0xFFB3261E)
private val BrandDark = Color(0xFFFF8A7F)

fun fontFamilyOf(choice: FontChoice): FontFamily = when (choice) {
    FontChoice.SERIF -> FontFamily.Serif
    FontChoice.SANS -> FontFamily.SansSerif
    FontChoice.MONO -> FontFamily.Monospace
}

@Composable
fun ReadyinTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val systemDark = isSystemInDarkTheme()
    val colors = when (mode) {
        ThemeMode.SYSTEM -> if (systemDark) Night else Paper
        ThemeMode.PAPER -> Paper
        ThemeMode.LIGHT -> Light
        ThemeMode.NIGHT -> Night
        ThemeMode.BLACK -> Black
    }
    val accent = if (colors.dark) BrandDark else Brand
    val scheme = if (colors.dark) {
        darkColorScheme(
            primary = accent, onPrimary = Color(0xFF3B0906), background = colors.bg, onBackground = colors.fg,
            surface = colors.bg, onSurface = colors.fg, surfaceVariant = colors.surface, onSurfaceVariant = colors.muted,
            surfaceContainer = colors.surface, surfaceContainerHigh = colors.surface, surfaceContainerHighest = colors.guide,
            surfaceContainerLow = colors.surface, outline = colors.guide, outlineVariant = colors.guide,
            secondaryContainer = colors.guide, onSecondaryContainer = colors.fg,
        )
    } else {
        lightColorScheme(
            primary = accent, onPrimary = Color.White, background = colors.bg, onBackground = colors.fg,
            surface = colors.bg, onSurface = colors.fg, surfaceVariant = colors.surface, onSurfaceVariant = colors.muted,
            surfaceContainer = colors.surface, surfaceContainerHigh = colors.surface, surfaceContainerHighest = colors.guide,
            surfaceContainerLow = colors.surface, outline = colors.guide, outlineVariant = colors.guide,
            secondaryContainer = colors.guide, onSecondaryContainer = colors.fg,
        )
    }
    val base = Typography()
    val serif = FontFamily.Serif
    val typography = base.copy(
        displaySmall = base.displaySmall.copy(fontFamily = serif, fontWeight = FontWeight.Normal),
        headlineLarge = base.headlineLarge.copy(fontFamily = serif),
        headlineMedium = base.headlineMedium.copy(fontFamily = serif),
        headlineSmall = base.headlineSmall.copy(fontFamily = serif),
        titleLarge = base.titleLarge.copy(fontFamily = serif, fontWeight = FontWeight.SemiBold),
        titleMedium = base.titleMedium.copy(fontFamily = serif, fontWeight = FontWeight.SemiBold),
        labelSmall = TextStyle(fontSize = 11.sp, letterSpacing = 0.4.sp),
    )
    CompositionLocalProvider(LocalReaderColors provides colors) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}

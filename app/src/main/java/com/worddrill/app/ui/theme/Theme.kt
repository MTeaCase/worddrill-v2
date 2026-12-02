package com.worddrill.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.worddrill.app.domain.model.ThemeMode

object WordDrillDimens {
    val ScreenPadding = 20.dp
    val CardGap = 14.dp
    val SectionGap = 24.dp
    val RadiusHero = 26.dp
    val RadiusCard = 24.dp
    val RadiusSmall = 16.dp
    val RadiusSheet = 28.dp
    val RadiusIcon = 13.dp
    val RowIcon = 40.dp
}

private val ExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(24.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun WordDrillTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val palette = if (dark) DarkWordDrillPalette else LightWordDrillPalette
    val colorScheme = if (dark) {
        darkColorScheme(
            primary = palette.brand,
            onPrimary = Color(0xFF0A143A),
            primaryContainer = palette.brandContainer,
            onPrimaryContainer = palette.brandDark,
            secondary = palette.accent,
            secondaryContainer = palette.brandContainer,
            onSecondaryContainer = palette.brandDark,
            background = palette.bg,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceVariant,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.outline,
            outlineVariant = palette.divider,
            error = palette.wrong,
        )
    } else {
        lightColorScheme(
            primary = palette.brand,
            onPrimary = Color.White,
            primaryContainer = palette.brandContainer,
            onPrimaryContainer = palette.brandDark,
            secondary = palette.accent,
            secondaryContainer = palette.brandContainer,
            onSecondaryContainer = palette.brandDark,
            background = palette.bg,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceVariant,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.outline,
            outlineVariant = palette.divider,
            error = palette.wrong,
        )
    }

    CompositionLocalProvider(LocalWordDrillPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = ExpressiveShapes,
            content = content,
        )
    }
}

object WordDrillThemeTokens {
    val palette: WordDrillPalette
        @Composable get() = LocalWordDrillPalette.current
}

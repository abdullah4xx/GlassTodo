package com.abdullah.glasstodo

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Source of truth for the app's Material 3 roles.
 * The four themes keep their identity (glass / OnePlus red / AMOLED cyan / light)
 * but every colour is now expressed as an MD3 semantic role.
 */
internal fun colorSchemeFor(theme: ThemeType): ColorScheme = when (theme) {
    ThemeType.TACTO -> darkColorScheme(
        primary = Color(0xFFE0E0E0),
        onPrimary = Color(0xFF121212),
        primaryContainer = Color(0xFF2E2E2E),
        onPrimaryContainer = Color(0xFFE0E0E0),
        secondary = Color(0xFFA0A0A0),
        onSecondary = Color(0xFF121212),
        secondaryContainer = Color(0xFF5F5F5F), // FAB
        onSecondaryContainer = Color.White,
        tertiary = Color(0xFFA0A0A0),
        onTertiary = Color(0xFF121212),
        tertiaryContainer = Color(0xFF2E2E2E),
        onTertiaryContainer = Color(0xFFE0E0E0),
        background = Color.Black,
        onBackground = Color(0xFFE0E0E0),
        surface = Color(0xFF121212),
        onSurface = Color(0xFFE0E0E0),
        surfaceVariant = Color(0xFF2E2E2E),
        onSurfaceVariant = Color(0xFFA0A0A0),
        surfaceContainerLowest = Color(0xFF0C0C0C),
        surfaceContainerLow = Color(0xFF1A1A1A),    // task cards
        surfaceContainer = Color(0xFF161616),       // bottom bar
        surfaceContainerHigh = Color(0xFF2E2E2E),   // emoji tile, active day, selected chip
        surfaceContainerHighest = Color(0xFF2E2E2E),
        outline = Color(0xFF5F5F5F),
        outlineVariant = Color(0xFF2E2E2E),
    )

    ThemeType.GLASS -> darkColorScheme(
        primary = Color(0xFFE6EAF2),
        onPrimary = Color(0xFF171B22),
        primaryContainer = Color(0xFF3B4250),
        onPrimaryContainer = Color(0xFFF1F4FA),
        secondary = Color(0xFFBFC9DD),
        onSecondary = Color(0xFF1A2029),
        secondaryContainer = Color(0xFF303845),
        onSecondaryContainer = Color(0xFFDCE3EF),
        tertiary = Color(0xFFCDBFE8),
        onTertiary = Color(0xFF251B33),
        tertiaryContainer = Color(0xFF3F3552),
        onTertiaryContainer = Color(0xFFEADDFF),
        background = Color(0xFF14171C),
        onBackground = Color(0xFFF2F4F8),
        surface = Color(0xFF1B1F26),
        onSurface = Color(0xFFF2F4F8),
        surfaceVariant = Color(0xFF2A303B),
        onSurfaceVariant = Color(0xFFC4CBD7),
        outline = Color(0xFF8A94A6),
        outlineVariant = Color(0xFF3D4552),
    )

    ThemeType.ONEPLUS -> darkColorScheme(
        primary = Color(0xFFFF6E7E),
        onPrimary = Color(0xFF410006),
        primaryContainer = Color(0xFF8E0016),
        onPrimaryContainer = Color(0xFFFFDAD9),
        secondary = Color(0xFFFFB4AB),
        onSecondary = Color(0xFF410006),
        secondaryContainer = Color(0xFF4E1B1B),
        onSecondaryContainer = Color(0xFFFFDAD6),
        tertiary = Color(0xFFFFD3C2),
        onTertiary = Color(0xFF411B0C),
        tertiaryContainer = Color(0xFF5E2C1B),
        onTertiaryContainer = Color(0xFFFFDBCC),
        background = Color(0xFF101010),
        onBackground = Color(0xFFEDEDED),
        surface = Color(0xFF1B1B1B),
        onSurface = Color(0xFFEDEDED),
        surfaceVariant = Color(0xFF2A2A2A),
        onSurfaceVariant = Color(0xFFC2C2C2),
        outline = Color(0xFF9A9A9A),
        outlineVariant = Color(0xFF3A3A3A),
    )

    ThemeType.AMOLED -> darkColorScheme(
        primary = Color(0xFF4DD0E1),
        onPrimary = Color(0xFF00363D),
        primaryContainer = Color(0xFF005056),
        onPrimaryContainer = Color(0xFF9DEDFD),
        secondary = Color(0xFF81C3CC),
        onSecondary = Color(0xFF00343B),
        secondaryContainer = Color(0xFF22464B),
        onSecondaryContainer = Color(0xFFC3EFF4),
        tertiary = Color(0xFFB7C8FF),
        onTertiary = Color(0xFF1B2759),
        tertiaryContainer = Color(0xFF333E70),
        onTertiaryContainer = Color(0xFFDDE1FF),
        background = Color.Black,
        onBackground = Color.White,
        surface = Color(0xFF0A0A0A),
        onSurface = Color.White,
        surfaceVariant = Color(0xFF171717),
        onSurfaceVariant = Color(0xFFB0B0B0),
        outline = Color(0xFF8A8A8A),
        outlineVariant = Color(0xFF2C2C2C),
    )

    ThemeType.LIGHT -> lightColorScheme(
        primary = Color(0xFF2962FF),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFDCE3FF),
        onPrimaryContainer = Color(0xFF001A54),
        secondary = Color(0xFF565F71),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFDAE2F9),
        onSecondaryContainer = Color(0xFF131C2B),
        tertiary = Color(0xFF716073),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFFADDEC),
        onTertiaryContainer = Color(0xFF291B2C),
        background = Color(0xFFF6F7F9),
        onBackground = Color(0xFF1B1D21),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF1B1D21),
        surfaceVariant = Color(0xFFE9ECF2),
        onSurfaceVariant = Color(0xFF5F6570),
        outline = Color(0xFF767F8C),
        outlineVariant = Color(0xFFD3D7DE),
    )
}

internal fun backgroundBrushFor(theme: ThemeType, scheme: ColorScheme): Brush {
    val base = scheme.background
    val top = scheme.surfaceVariant
    return when (theme) {
        ThemeType.TACTO -> Brush.verticalGradient(listOf(Color.Black, Color.Black))
        ThemeType.GLASS -> Brush.verticalGradient(
            listOf(top.copy(alpha = 0.85f), base, Color(0xFF0B0D10))
        )
        ThemeType.ONEPLUS -> Brush.verticalGradient(listOf(base, scheme.surface, base))
        ThemeType.AMOLED -> Brush.verticalGradient(listOf(Color.Black, base))
        ThemeType.LIGHT -> Brush.verticalGradient(listOf(base, Color(0xFFE7E9EE)))
    }
}

@Composable
fun AppTheme(theme: ThemeType, content: @Composable () -> Unit) {
    val scheme = colorSchemeFor(theme)
    MaterialTheme(
        colorScheme = scheme,
        typography = tactoTypography(),
        shapes = Shapes(
            extraSmall = RoundedCornerShape(4.dp),
            small = RoundedCornerShape(8.dp),
            medium = RoundedCornerShape(12.dp),
            large = RoundedCornerShape(16.dp),
            extraLarge = RoundedCornerShape(28.dp),
        ),
        content = content,
    )
}


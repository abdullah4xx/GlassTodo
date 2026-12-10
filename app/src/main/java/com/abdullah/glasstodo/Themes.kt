package com.abdullah.glasstodo

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlin.math.roundToInt

enum class ThemeType(val label: String) {
    TACTO("Tacto Dark"),
    GLASS("Glass"),
    ONEPLUS("OnePlus Dark"),
    AMOLED("AMOLED"),
    LIGHT("Light")
}

/**
 * Bridge between the Material 3 colour roles and the non-Compose widget.
 * Everything is derived from [colorSchemeFor], so the app and the widget stay in sync.
 */
data class Palette(
    val bg: Brush,
    val card: Color,      // supports transparency (widget and cards)
    val border: Color,
    val text: Color,
    val sub: Color,
    val accent: Color,
    val widget: Color = card   // widget background (may be translucent)
)

fun paletteOf(t: ThemeType): Palette {
    val scheme = colorSchemeFor(t)
    val glass = t == ThemeType.GLASS
    return Palette(
        bg = backgroundBrushFor(t, scheme),
        card = if (glass) scheme.surfaceContainerHigh.copy(alpha = 0.45f) else scheme.surfaceContainer,
        border = scheme.outlineVariant,
        text = scheme.onSurface,
        sub = scheme.onSurfaceVariant,
        accent = scheme.primary,
        widget = if (t == ThemeType.TACTO) Color.Black.copy(alpha = 0.96f)
        else scheme.surfaceContainer.copy(alpha = if (glass) 0.72f else 0.96f),
    )
}

fun Palette.widgetOpacityPct(): Int = (widget.alpha * 100).roundToInt()

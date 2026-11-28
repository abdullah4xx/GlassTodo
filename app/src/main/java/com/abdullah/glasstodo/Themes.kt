package com.abdullah.glasstodo

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlin.math.roundToInt

enum class ThemeType(val label: String) {
    GLASS("Glass"),
    ONEPLUS("OnePlus Dark"),
    AMOLED("AMOLED"),
    LIGHT("Light")
}

data class Palette(
    val bg: Brush,
    val card: Color,      // يدعم الشفافية (للودجت والكروت)
    val border: Color,
    val text: Color,
    val sub: Color,
    val accent: Color,
    val widget: Color = card   // لون خلفية الودجت (ممكن يكون شفاف)
)

fun paletteOf(t: ThemeType): Palette = when (t) {
    ThemeType.GLASS -> Palette(
        bg = Brush.verticalGradient(listOf(Color(0xFF8C95A3), Color(0xFF2B3038), Color(0xFF0E1013))),
        card = Color(0x33FFFFFF),
        border = Color(0x55FFFFFF),
        text = Color(0xFFFFFFFF),
        sub = Color(0xB3FFFFFF),
        accent = Color(0xFFFFFFFF),
        widget = Color(0x661C1F24)
    )
    ThemeType.ONEPLUS -> Palette(
        bg = Brush.verticalGradient(listOf(Color(0xFF121212), Color(0xFF121212))),
        card = Color(0xFF1E1E1E),
        border = Color(0xFF2A2A2A),
        text = Color(0xFFEDEDED),
        sub = Color(0xFF9E9E9E),
        accent = Color(0xFFEB0028)   // أحمر ون بلس
    )
    ThemeType.AMOLED -> Palette(
        bg = Brush.verticalGradient(listOf(Color.Black, Color.Black)),
        card = Color(0xFF0D0D0D),
        border = Color(0xFF222222),
        text = Color.White,
        sub = Color(0xFF8A8A8A),
        accent = Color(0xFF4DD0E1)
    )
    ThemeType.LIGHT -> Palette(
        bg = Brush.verticalGradient(listOf(Color(0xFFF4F5F7), Color(0xFFE7E9EE))),
        card = Color(0xFFFFFFFF),
        border = Color(0xFFDADDE3),
        text = Color(0xFF1B1D21),
        sub = Color(0xFF6B7280),
        accent = Color(0xFF2962FF)
    )
}

fun Palette.widgetOpacityPct(): Int = (widget.alpha * 100).roundToInt()

package com.abdullah.glasstodo

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope

/**
 * الطيّارة اللي هو بعتها، متتبعتة من الملف نفسه مش مرسومة بالتخمين:
 * مثلث مستدير الحروف، طرفه على اليمين، وفيه حزّة داخلة من الشمال.
 * النقط متطابقة (0..1) على مربع، فبتتكبر من غير ما الشكل يتغير.
 */
private val PLANE: List<Pair<Float, Float>> = listOf(
    0.043f to 0.000f, 0.085f to 0.009f, 0.974f to 0.444f, 1.000f to 0.487f,
    0.983f to 0.547f, 0.085f to 0.991f, 0.060f to 1.000f, 0.026f to 0.991f,
    0.009f to 0.974f, 0.000f to 0.932f, 0.094f to 0.573f, 0.487f to 0.530f,
    0.504f to 0.513f, 0.504f to 0.487f, 0.487f to 0.470f, 0.094f to 0.427f,
    0.000f to 0.068f, 0.009f to 0.026f, 0.043f to 0.000f,
)

/** بترسم الطيّارة في مربع طول ضلعه [size]، مركزه ([cx], [cy]). */
fun DrawScope.drawPlane(cx: Float, cy: Float, size: Float, color: Color) {
    val half = size / 2f
    val path = Path()
    PLANE.forEachIndexed { i, (nx, ny) ->
        val x = cx - half + nx * size
        val y = cy - half + ny * size
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color)
}

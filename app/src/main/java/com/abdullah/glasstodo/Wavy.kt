package com.abdullah.glasstodo

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI

/**
 * مؤشر التحميل بتاع التطبيق: موجة، مش شريط.
 *
 * الشكل من المرجع اللي اختاره (Material 3 Expressive wavy progress)، لكن مرسوم
 * هنا بالـ Canvas لأنه مش موجود في نسخة material3 اللي التطبيق شغال عليها،
 * ورفع المكتبة كلها لمؤشر واحد مش صفقة كويسة.
 *
 * قاعدة واحدة في كل مكان: الموجة بتحكي حقيقة. [progress] اللي بين 0 و1 معناه
 * تقدم حقيقي من بايتات أو خطوات، و[bilinProgress] = null معناه "مش عارف"،
 * وساعتها الشكل مختلف: موجة رفيعة ماشية، مش نص موجة واقف.
 */
@Composable
fun WavyLine(
    progress: Float?,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    track: Color = Color.Unspecified,
    height: Dp = 14.dp,
) {
    val scheme = androidx.compose.material3.MaterialTheme.colorScheme
    val fg = if (color == Color.Unspecified) scheme.onSurface else color
    val bg = if (track == Color.Unspecified) scheme.surfaceContainerHigh else track
    val phase by rememberInfiniteTransition(label = "wavyline").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
        label = "wavylinephase",
    )
    Canvas(modifier.height(height).fillMaxWidth()) {
        val amp = size.height / 2f - 1.dp.toPx()
        val wavelen = 26.dp.toPx()
        val mid = size.height / 2f
        fun wave(from: Float, to: Float, path: Path) {
            path.moveTo(from, mid)
            var x = from
            while (x <= to) {
                val y = mid + amp * sinf(((x - from) / wavelen) * 2f * PI.toFloat() + phase * 2f * PI.toFloat())
                path.lineTo(x, y)
                x += 2f
            }
        }
        val trackPath = Path().apply { wave(0f, size.width, this) }
        drawPath(trackPath, bg, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
        if (progress != null) {
            val w = (size.width * progress.coerceIn(0f, 1f))
            if (w > 1f) {
                val p = Path().apply { wave(0f, w, this) }
                drawPath(p, fg, style = Stroke(width = 3.5f.dp.toPx(), cap = StrokeCap.Round))
            }
        } else {
            // مش عارف التقدم: موجة قصيرة ماشية على المسار، مش نص ثابت
            val seg = size.width * 0.28f
            val x0 = (size.width + seg) * phase - seg
            val p = Path().apply { wave(x0, x0 + seg, this) }
            drawPath(p, fg, style = Stroke(width = 3.5f.dp.toPx(), cap = StrokeCap.Round))
        }
    }
}

@Composable
fun WavyRing(
    progress: Float?,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    track: Color = Color.Unspecified,
    stroke: Dp = 4.dp,
    label: (@Composable () -> Unit)? = null,
) {
    val scheme = androidx.compose.material3.MaterialTheme.colorScheme
    val fg = if (color == Color.Unspecified) scheme.onSurface else color
    val bg = if (track == Color.Unspecified) scheme.surfaceContainerHigh else track
    val phase by rememberInfiniteTransition(label = "wavyring").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart),
        label = "wavyringphase",
    )
    Box(modifier, contentAlignment = androidx.compose.ui.Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val r = (minOf(size.width, size.height) - stroke.toPx()) / 2f
            val amp = stroke.toPx() * 0.55f
            val steps = 240
            fun arc(from: Float, to: Float, path: Path) {
                var i = 0
                while (i <= steps) {
                    val t = from + (to - from) * (i.toFloat() / steps)
                    val a = t * 2f * PI.toFloat() - PI.toFloat() / 2f
                    val rr = r + amp * sinf(t * 14f * PI.toFloat() + phase * 2f * PI.toFloat())
                    val x = center.x + rr * cosf(a)
                    val y = center.y + rr * sinf(a)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    i++
                }
            }
            drawPath(Path().apply { arc(0f, 1f, this) }, bg, style = Stroke(stroke.toPx(), cap = StrokeCap.Round))
            if (progress != null) {
                val p = progress.coerceIn(0f, 1f)
                if (p > 0.001f) {
                    drawPath(Path().apply { arc(0f, p, this) }, fg, style = Stroke(stroke.toPx(), cap = StrokeCap.Round))
                }
            } else {
                val seg = 0.22f
                val start = phase
                drawPath(Path().apply { arc(start, start + seg, this) }, fg, style = Stroke(stroke.toPx(), cap = StrokeCap.Round))
            }
        }
        label?.invoke()
    }
}

/** sin/cos بنسخة Float عشان حسابات الرسم تفضل Float من غير تحويلات. */
internal fun sinf(v: Float): Float = kotlin.math.sin(v.toDouble()).toFloat()
internal fun cosf(v: Float): Float = kotlin.math.cos(v.toDouble()).toFloat()

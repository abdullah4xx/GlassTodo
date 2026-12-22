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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import kotlin.math.PI
import kotlin.math.sin

/**
 * المزامنة زي ما هو طلبها: طيّارات ورق فوق الشاشة، واحدة لكل عنصر في الدفعة.
 *
 * كل طيّارة بتطلع لما العنصر بتاعها يتبعت، وبتاخد لونها لما السيرفر يرد:
 * أخضر لو نجح، أحمر لو فشل. الرسم بالكود (مفيش إيموجي ولا أيقونة جاهزة)،
 * والطيّارات اللي خلصت بتقف مكانها بدل ما تفضل تلف، فالحركة بتخلص لما الشغل يخلص.
 */
@Composable
fun SyncPlanes(
    flights: List<SyncStatus.Flight>,
    failed: Int,
    modifier: Modifier = Modifier,
    height: Dp = 18.dp,
) {
    val scheme = MaterialTheme.colorScheme
    val ok = Color(0xFF7FC4A8)
    val bad = GtColors.overdue
    val drift by rememberInfiniteTransition(label = "planes").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart),
        label = "planesdrift",
    )
    Canvas(modifier.height(height).fillMaxWidth()) {
        val shown = flights.take(28)
        if (shown.isEmpty()) return@Canvas
        val gap = size.width / (shown.size + 1).toFloat()
        val s = 4.2f.dp.toPx()
        shown.forEachIndexed { i, st ->
            val flying = st == SyncStatus.Flight.Flying
            val x = gap * (i + 1) + if (flying) 2.4f.dp.toPx() * sin(drift * 2f * PI.toFloat() + i) else 0f
            val y = size.height / 2f + 2.2f.dp.toPx() * sin(i * 1.7f + drift * 2f * PI.toFloat() * (if (flying) 1f else 0f))
            val color = when (st) {
                SyncStatus.Flight.Ok -> ok
                SyncStatus.Flight.Fail -> bad
                SyncStatus.Flight.Flying -> scheme.outline
            }
            // مثلث بسيط زي طيّارة ورق: جسم + جناح
            val body = Path().apply {
                moveTo(x - s, y)
                lineTo(x + s, y - s * 0.62f)
                lineTo(x + s, y + s * 0.62f)
                close()
            }
            drawPath(body, color)
            val wing = Path().apply {
                moveTo(x - s, y)
                lineTo(x + s * 0.2f, y)
                lineTo(x - s * 0.3f, y + s * 0.9f)
                close()
            }
            drawPath(wing, color.copy(alpha = 0.55f))
        }
    }
}

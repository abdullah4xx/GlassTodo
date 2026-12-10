package com.abdullah.glasstodo

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer

/**
 * تقدّم أنيميشن الغبار: 0 = الكارت زي ما هو، 1 = خلص واتحوّل لغبار.
 * لما يخلص بينادي onDone (وقتها بس بنعلّم المهمة خلصت، علشان الكارت يفضل مكانه
 * طول ما هو بيدوب).
 */
@Composable
fun rememberDustProgress(active: Boolean, onDone: () -> Unit): Float {
    val p = remember { Animatable(0f) }
    LaunchedEffect(active) {
        if (active) {
            p.animateTo(1f, tween(DustModel.DURATION_MS, easing = LinearOutSlowInEasing))
            onDone()
        }
    }
    return p.value
}

/**
 * بيرسم الكارت وبعده بيفتّته: خلايا صغيرة بتتشال بـ DstOut (فالمحتوى بيتآكل فعلًا،
 * مش بس بيخف)، وشوادر غبار بتطير لفوق في نفس اللحظة.
 */
fun Modifier.dust(progress: Float, seed: Int, dustColor: Color, cell: Float): Modifier =
    this.graphicsLayer {
        compositingStrategy = CompositingStrategy.Offscreen
        val s = 1f - 0.045f * progress
        scaleX = s
        scaleY = s
        // الكارت نفسه بيبهت مع التفتيت، فآخر الأنيميشن مفيش بقايا
        alpha = 1f - 0.5f * progress * progress
    }.drawWithContent {
        drawContent()
        if (progress <= 0f) return@drawWithContent

        DustModel.cells(size.width, size.height, cell, seed).forEach { c ->
            val k = DustModel.eaten(c, progress)
            if (k <= 0f) return@forEach
            // كل خلية بتتشال بنسبتها: الخرم بيبقى على مقاس الخلية بالظبط (مفيش نقط متبقية)
            // وبيرتفع شوية مع الانجراف، فحد التفتيت بيبان متكسر مش خط مستقيم
            drawRect(
                color = Color.Black,
                topLeft = Offset(
                    c.left + c.jx - c.w * 0.1f + c.drift * k * c.w * 0.3f,
                    c.top + c.jy - c.h * 0.1f - k * c.h * 0.3f,
                ),
                size = Size(c.w * 1.2f, c.h * 1.2f),
                alpha = k,
                blendMode = BlendMode.DstOut,
            )
        }

        DustModel.specks(size.width, size.height, seed).forEach { s ->
            val st = DustModel.speckAt(s, progress) ?: return@forEach
            if (st[2] <= 0.01f || st[3] <= 0.05f) return@forEach
            drawCircle(dustColor, radius = st[3], center = Offset(st[0], st[1]), alpha = st[2])
        }
    }

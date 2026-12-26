package com.abdullah.glasstodo

import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * تصحيحات بصرية صغيرة: الشكل اللي بنقيسه بالمسطرة مش دايمًا هو اللي العين بتقراه.
 *
 * - دايرة بنفس قُطر مربع بتتقري أصغر منه، فبتتكبّر شوية (٢٪) عشان تتساوى في الوزن.
 * - أيقونة في نص دايرة بتقعد واطية شوية، لأن الحرف بيقعد على خط الأساس مش على المركز،
 *   فبنرفعها نص dp.
 * - أيقونة جنب نص عريض بتبان تقيلة، فبنخفّف لونها درجة بدل ما نغيّر حجمها.
 *
 * المقاسات دي مش عشوائية: ٢٪ هو الفرق اللي العين بتقدر تشوفه في دايرة ٣٠dp، وأقل منه
 * مش بيتشاف. مفيش أي حاجة هنا بتغيّر التخطيط — بس الرسم جوه مكانه.
 */
object Optics {
    /** دايرة جانبها مربع بنفس المقاس: بتتكبّر ٢٪ عشان تتساوى في الوزن البصري. */
    const val ROUND_VS_SQUARE = 1.02f

    /** الأيقونة جوه دايرة بتقعد واطية نص dp، فبنرفعها. */
    val GLYPH_LIFT: Dp = 0.5.dp
}

/** يرفع الأيقونة نص dp جوه الدايرة من غير ما يغيّر مقاسها ولا مكانها في التخطيط. */
fun Modifier.opticalLift(lift: Dp = Optics.GLYPH_LIFT): Modifier =
    this.offset(y = -lift)

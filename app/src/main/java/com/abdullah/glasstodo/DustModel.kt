package com.abdullah.glasstodo

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * نموذج أنيميشن الغبار اللي بيحصل لما بتعلّم على مهمة: الكارت بيتفتّت لخلايا صغيرة
 * بتختفي واحدة ورا التانية (زي مسح رسالة في تليجرام)، ومعاها شوادر غبار بتطير لفوق.
 *
 * الملف ده Kotlin خالص: مفيش Compose ولا Android، علشان النموذج يتختبر ويتصوّر
 * بره الجهاز، والرسم في [Dust.kt] بيستخدم نفس الأرقام دي بالظبط.
 */
object DustModel {
    /** طول الأنيميشن. */
    const val DURATION_MS = 560

    /** رقم ثابت لنفس المدخلات: نفس الكارت بيدوب بنفس الشكل كل مرة. */
    fun hash(seed: Int, a: Int, b: Int): Float {
        var h = seed * 374761393 + a * 668265263 + b * 1274126177
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return (h and 0x7FFFFFFF) / 2147483648f
    }

    /**
     * خلية من شبكة التفتيت: مكانها، ولحظة ما تبدأ تختفي (0..1)، واتجاه انجرافها،
     * وإزاحة عشوائية صغيرة (jx/jy) علشان الحدود ما تبانش شبكة مربعات.
     */
    class Cell(
        val left: Float, val top: Float, val w: Float, val h: Float,
        val at: Float, val drift: Float,
        val jx: Float = 0f, val jy: Float = 0f,
    )

    fun cells(width: Float, height: Float, cell: Float, seed: Int): List<Cell> {
        if (width <= 0f || height <= 0f || cell <= 0f) return emptyList()
        val cols = ceil(width / cell).toInt()
        val rows = ceil(height / cell).toInt()
        val out = ArrayList<Cell>(cols * rows)
        for (r in 0 until rows) for (c in 0 until cols) {
            val h = hash(seed, c, r)
            out.add(
                Cell(
                    left = c * cell,
                    top = r * cell,
                    w = min(cell, width - c * cell),
                    h = min(cell, height - r * cell),
                    // التفتيت بيمشي موجة من فوق لتحت، ومعاه رعشة عشوائية.
                    // السقف 0.78 علشان كل خلية تخلص قبل نهاية الأنيميشن (0.78 + 0.18 < 1).
                    at = (0.55f * (r.toFloat() / rows) + 0.35f * h).coerceIn(0f, 0.78f),
                    drift = hash(seed + 7, c, r) * 2f - 1f,
                    jx = (hash(seed + 11, c, r) - 0.5f) * cell * 0.9f,
                    jy = (hash(seed + 13, c, r) - 0.5f) * cell * 0.9f,
                )
            )
        }
        return out
    }

    /** نسبة ما اتفتّت من الخلية: 0 = زي ما هي، 1 = اختفت خالص. */
    fun eaten(c: Cell, progress: Float): Float = ((progress - c.at) / 0.18f).coerceIn(0f, 1f)

    class Speck(val x0: Float, val y0: Float, val vx: Float, val vy: Float, val r: Float, val delay: Float, val life: Float)

    /** شوادر الغبار اللي بتطير من الكارت. */
    fun specks(width: Float, height: Float, seed: Int, count: Int = 96): List<Speck> {
        val out = ArrayList<Speck>(count)
        for (i in 0 until count) {
            val a = hash(seed + 31, i, 1)
            val b = hash(seed + 31, i, 2)
            val c = hash(seed + 31, i, 3)
            val d = hash(seed + 31, i, 4)
            val life = 0.45f + a * 0.35f
            // الغبار بيطلع من فوق الأول مع الموجة، وآخر شادرة لازم تكون خلصت قبل نهاية الأنيميشن
            val delay = min(0.08f + 0.55f * b + 0.12f * c, 1f - life).coerceAtLeast(0f)
            out.add(
                Speck(
                    x0 = a * width,
                    y0 = b * height,
                    vx = (c - 0.5f) * width * 0.6f,
                    vy = -(0.35f + d * 0.75f) * height,
                    r = 0.9f + d * 2.1f,
                    delay = delay,
                    life = life,
                )
            )
        }
        return out
    }

    /** مكان الشادرة وحجمها وشفافيتها عند لحظة p. null = لسه ما اتولدتش أو خلصت. */
    fun speckAt(s: Speck, p: Float): FloatArray? {
        if (p <= s.delay) return null
        val t = ((p - s.delay) / s.life).coerceIn(0f, 1f)
        val x = s.x0 + s.vx * t
        val y = s.y0 + s.vy * t + 0.35f * (s.vy * 0.35f) * t * t
        return floatArrayOf(x, y, max(0f, (1f - t) * 0.95f), s.r * (1f - 0.3f * t))
    }
}

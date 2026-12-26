package com.abdullah.glasstodo

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.widget.RemoteViews
import androidx.core.content.res.ResourcesCompat

/**
 * بطاقة عادة واحدة، مرسومة كلها bitmap واحد — زي المرجع بالحرف.
 *
 * كل المقاسات نسبة من عرض البطاقة، ومقاسة من صورة المرجع نفسها: البطاقة ٢٣٣×٢٦٢،
 * الحشو الجانبي ٦٪، المربع ١٨ بفاصل ٢.٨، سبعة صفوف، الشريط ٥٦ ونازل ٤٪،
 * ونصف قطر الأركان ١٣٪. الرسم بـ bitmap مش بـ RemoteViews عشان الشكل يطلع مضبوط
 * عند أي مقاس، ولأن ارتفاع البطاقة بيتبع عدد الصفوف: بطاقة بتاسكات قليلة بتطلع
 * أقصر، والمساحة الزيادة في الودجت بتفضل شفافة.
 *
 * المربعات = تاسكات: المتعلّم عليه بلون البطاقة البنفسجي الفاتح، واللي لسه بلونها
 * الخافت. مفيش إيموجي في العنوان (قاعدة ثابتة عند صاحب التطبيق).
 */
class CardWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { id ->
            manager.updateAppWidget(id, build(context, manager.getAppWidgetOptions(id)))
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        id: Int,
        newOptions: android.os.Bundle,
    ) {
        manager.updateAppWidget(id, build(context.applicationContext, newOptions))
    }

    companion object {

        fun refresh(context: Context) {
            val app = context.applicationContext
            val m = AppWidgetManager.getInstance(app)
            val ids = m.getAppWidgetIds(ComponentName(app, CardWidgetProvider::class.java))
            ids.forEach { id -> m.updateAppWidget(id, build(app, m.getAppWidgetOptions(id))) }
        }

        fun build(c: Context, opts: android.os.Bundle? = null): RemoteViews {
            val card = CardDemo.card
            val density = c.resources.displayMetrics.density
            val wDp = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 180) ?: 180
            val hDp = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 200) ?: 200
            val wPx = (wDp * density).toInt().coerceAtLeast(1)
            val hPx = (hDp * density).toInt().coerceAtLeast(1)
            val rv = RemoteViews(c.packageName, R.layout.widget_card)
            rv.setImageViewBitmap(R.id.card_image, cardBitmap(c, card, wPx, hPx))
            return rv
        }

        /** البطاقة كاملة: خلفية متدرجة بحلقة خفيفة، العنوان، الشبكة، والشريط. */
        private fun cardBitmap(c: Context, card: CardDemo.Card, wPx: Int, hPx: Int): Bitmap {
            // الصفوف قد التاسكات، وبس اللي بيوصل ارتفاع الودجت
            val rows = ((card.taskCount + COLS - 1) / COLS).coerceAtLeast(1)
            val gridHRef = rows * REF_CELL + (rows - 1) * REF_GAP
            val naturalRef = REF_GRID_TOP + gridHRef + REF_PILL_GAP + REF_PILL_H + REF_BOTTOM
            // البطاقة بتتحط جوه الودجت بنسبة المرجع نفسها: لو الودجت أقصر من
            // نسبة المرجع بنضغط المقاس شوية بدل ما نقص صف، وبعدين بنوسّطها.
            val s = minOf(wPx / REF_W, hPx / naturalRef)
            val cardW = REF_W * s
            val left0 = (wPx - cardW) / 2f
            val pad = REF_PAD * s
            val titleBaseline = REF_TITLE_BASELINE * s
            val titleSize = REF_TITLE_SIZE * s
            val gridTop = REF_GRID_TOP * s
            val cell = REF_CELL * s
            val gap = REF_GAP * s
            val pillH = REF_PILL_H * s
            val pillInset = REF_PILL_INSET * s
            val pillGap = REF_PILL_GAP * s
            val bottomPad = REF_BOTTOM * s

            val gridH = rows * cell + (rows - 1) * gap
            val natural = gridTop + gridH + pillGap + pillH + bottomPad
            val cardH = natural.toInt().coerceAtLeast(1)

            val bmp = Bitmap.createBitmap(wPx, cardH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val radius = REF_RADIUS * s

            // الخلفية: تدرّج خفيف من فوق لتحت + حلقة أفتح شوية على الحرف
            val rect = RectF(left0, 0f, left0 + cardW, cardH.toFloat())
            paint.shader = LinearGradient(
                0f, 0f, 0f, cardH.toFloat(),
                blend(card.background, Color.WHITE, 0.06f),
                card.background,
                Shader.TileMode.CLAMP,
            )
            canvas.drawRoundRect(rect, radius, radius, paint)
            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = RING * s
            paint.color = blend(card.background, Color.WHITE, 0.14f)
            val half = paint.strokeWidth / 2f
            canvas.drawRoundRect(
                RectF(left0 + half, half, left0 + cardW - half, cardH - half),
                radius,
                radius,
                paint,
            )
            paint.style = Paint.Style.FILL

            // العنوان: نفس خط التطبيق، أثقل من العادي زي المرجع
            paint.typeface = appTypeface(c, card.title, 600)
            paint.textSize = titleSize
            paint.color = card.titleColor
            // الخط المتغير مش بيرفع الوزن على كل الأجهزة، فبنسمّك بالحدوة شوية
            paint.style = Paint.Style.STROKE_AND_FILL
            paint.strokeWidth = titleSize * 0.022f
            canvas.drawText(card.title, left0 + pad, titleBaseline, paint)
            paint.style = Paint.Style.FILL

            // الشبكة: مربعات مدوّرة، المتعلّم بلون البطاقة الفاتح واللي لسه بالخافت
            val cellR = cell * CELL_RADIUS_RATIO
            val cellRect = RectF()
            for (i in 0 until rows * COLS) {
                val shade = card.shade(i) ?: break
                paint.color = shade
                val col = i % COLS
                val row = i / COLS
                val left = left0 + pad + col * (cell + gap)
                val top = gridTop + row * (cell + gap)
                cellRect.set(left, top, left + cell, top + cell)
                canvas.drawRoundRect(cellRect, cellR, cellR, paint)
            }

            // الشريط: كبسولة، إما "Check-In" فاتحة بنص غامق، أو غامقة فيها علامة وعدّاد
            val pillTop = gridTop + gridH + pillGap
            val pill = RectF(left0 + pillInset, pillTop, left0 + cardW - pillInset, pillTop + pillH)
            paint.color = if (card.done) card.pillDark else card.pillLight
            canvas.drawRoundRect(pill, pillH / 2f, pillH / 2f, paint)
            paint.typeface = appTypeface(c, "Check-In", 700)
            paint.isFakeBoldText = true
            paint.textSize = REF_PILL_TEXT * s
            if (card.done) {
                // دايرة بضا ونص العدّاد
                paint.color = card.countColor
                val d = pillH * 0.34f
                val cx = pill.centerX() - d * 0.9f
                canvas.drawCircle(cx, pill.centerY(), d / 2f, paint)
                paint.color = card.pillDark
                paint.textAlign = Paint.Align.CENTER
                paint.textSize = d * 0.62f
                canvas.drawText("✓", cx, pill.centerY() + d * 0.22f, paint)
                paint.color = card.countColor
                paint.textSize = REF_PILL_TEXT * s
                paint.textAlign = Paint.Align.LEFT
                canvas.drawText("× ${card.count}", cx + d * 0.9f, pill.centerY() + REF_PILL_TEXT * s * 0.35f, paint)
            } else {
                paint.color = card.pillText
                paint.textAlign = Paint.Align.CENTER
                canvas.drawText(
                    c.getString(R.string.card_check_in),
                    pill.centerX(),
                    pill.centerY() + paint.textSize * 0.35f,
                    paint,
                )
                paint.textAlign = Paint.Align.LEFT
            }
            return bmp
        }

        /** خط التطبيق: أوربانيست للنص اللاتيني، وبلكس للعربي. */
        private fun appTypeface(c: Context, text: String, weight: Int): Typeface {
            val arabic = text.any { it in '\u0600'..'\u06FF' }
            val base = ResourcesCompat.getFont(
                c,
                if (arabic) R.font.plex_arabic_medium else R.font.urbanist,
            ) ?: Typeface.DEFAULT
            // Typeface.create(tf, weight, italic) بيحتاج أندرويد ٩؛ قبله بنرجع الخط العادي
            if (android.os.Build.VERSION.SDK_INT < 28) return base
            return runCatching { Typeface.create(base, weight, false) }.getOrDefault(base)
        }

        private fun blend(base: Int, over: Int, amount: Float): Int {
            val r = (Color.red(base) * (1 - amount) + Color.red(over) * amount).toInt()
            val g = (Color.green(base) * (1 - amount) + Color.green(over) * amount).toInt()
            val b = (Color.blue(base) * (1 - amount) + Color.blue(over) * amount).toInt()
            return Color.rgb(r, g, b)
        }

        // مقاسات المرجع (بطاقة ٢٣٣×٢٦٢ في صورته)
        private const val REF_W = 233f
        private const val REF_FULL_H = 266.8f
        private const val REF_PAD = 14f
        private const val REF_TITLE_BASELINE = 35f
        private const val REF_TITLE_SIZE = 20f
        private const val REF_GRID_TOP = 48f
        private const val REF_CELL = 18f
        private const val REF_GAP = 2.8f
        private const val REF_PILL_H = 56f
        private const val REF_PILL_INSET = 9.5f
        private const val REF_PILL_GAP = 12f
        private const val REF_PILL_TEXT = 20f
        private const val REF_BOTTOM = 8f
        private const val REF_RADIUS = 31f
        private const val RING = 1.2f
        private const val COLS = 10
        private const val CELL_RADIUS_RATIO = 0.24f
    }
}

/**
 * بيانات البطاقة التجريبية لحد ما يتحدد مصدر التاسكات.
 * الألوان مقاسة من صورة المرجع نفسه (بطاقة Drink water).
 */
object CardDemo {

    /** للتصوير بس: لو اتحط، البطاقة بتتعرض بعدد التاسكات ده. */
    var previewTaskCount: Int? = null

    class Card(
        val title: String,
        val background: Int,
        val titleColor: Int,
        /** تدرّج لون البطاقة، مقاس من المرجع: خافت … الأبرز */
        val levels: IntArray,
        val pillLight: Int,
        val pillDark: Int,
        val pillText: Int,
        val countColor: Int,
        val done: Boolean,
        val count: Int,
        /** كل تاسك: true = متعلّم عليه */
        private val tasks: BooleanArray,
    ) {
        val taskCount: Int get() = previewTaskCount?.coerceIn(1, tasks.size) ?: tasks.size

        /**
         * لون المربع: متعلّم = البنفسجي الفاتح من المرجع (مش أبيض)،
         * لسه = أخفت درجة؛ بره عدد التاسكات = null.
         */
        fun shade(index: Int): Int? = when {
            index >= tasks.size -> null
            tasks[index] -> TICKED
            else -> levels.first()
        }

        private companion object {
            /** البنفسجي الفاتح اللي بيتعلّم بيه، مقاس من المرجع */
            val TICKED = Color.parseColor("#A0A1D7")
        }
    }

    private fun c(hex: String): Int = Color.parseColor(hex)

    val card = Card(
        title = "Drink water",
        background = c("#100F1D"),
        titleColor = c("#F2F2F5"),
        levels = intArrayOf(c("#2A2A36"), c("#7176C7"), c("#8A8BCF"), c("#A0A1D7"), c("#CDCCEB")),
        pillLight = c("#A6A6B0"),
        pillDark = c("#1C1B2E"),
        pillText = c("#16161A"),
        countColor = c("#E8E8EE"),
        done = false,
        count = 3,
        // ٧٠ تاسك (٧ صفوف × ١٠)، ١٥ منهم متعلّم عليهم — نفس كثافة المرجع
        tasks = booleanArrayOf(
            true, false, false, true, false, false, false, true, false, false,
            false, false, true, false, false, false, false, false, false, false,
            false, true, false, false, true, false, true, false, false, false,
            false, false, false, false, false, false, true, false, false, false,
            true, false, false, false, false, false, false, false, true, false,
            false, false, false, true, false, false, false, false, false, false,
            false, true, false, false, true, false, false, true, false, false,
        ),
    )
}

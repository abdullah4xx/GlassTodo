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
import android.widget.RemoteViews

/**
 * بطاقة عادة واحدة: شبكة مربعات بس — مفيش عنوان ومفيش شريط تحت، زي ما اتقرر.
 *
 * الألوان من التطبيق نفسه: أسود البطاقة، ورمادي خافت للمربع اللي لسه، وأبيض
 * التطبيق للمربع المتعلّم عليه. الحالة بتتفرق بالدرجة بس، مش بلون.
 *
 * كل المقاسات نسبة من عرض البطاقة ومقاسة من صورة المرجع: المربع ١٨ بفاصل ٢.٨،
 * الحشو ٦٪، نصف قطر الأركان ١٣٪، حلقة خفيفة على الحرف وتدرّج بسيط من فوق لتحت.
 * ارتفاع البطاقة من الصفوف بس: تاسكات أقل = بطاقة أقصر، والمساحة الزايدة في
 * الودجت بتفضل شفافة.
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
            rv.setImageViewBitmap(R.id.card_image, cardBitmap(card, wPx, hPx))
            return rv
        }

        /** البطاقة: خلفية بحلقة خفيفة وتدرّج بسيط، وجوّاها الشبكة. */
        private fun cardBitmap(card: CardDemo.Card, wPx: Int, hPx: Int): Bitmap {
            val rows = ((card.taskCount + COLS - 1) / COLS).coerceAtLeast(1)
            val gridHRef = rows * REF_CELL + (rows - 1) * REF_GAP
            val naturalRef = REF_PAD * 2 + gridHRef
            // بنحط البطاقة جوه الودجت بنسبة المرجع: لو الودجت أقصر بنضغط المقاس
            // شوية بدل ما نقص صف، وبعدها بنوسّطها أفقياً.
            val s = minOf(wPx / REF_W, hPx / naturalRef)
            val cardW = REF_W * s
            val left0 = (wPx - cardW) / 2f
            val pad = REF_PAD * s
            val cell = REF_CELL * s
            val gap = REF_GAP * s
            val cardH = (naturalRef * s).toInt().coerceAtLeast(1)
            val radius = REF_RADIUS * s

            val bmp = Bitmap.createBitmap(wPx, cardH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)

            // الخلفية: تدرّج خفيف + حلقة أفتح على الحرف
            paint.shader = LinearGradient(
                0f, 0f, 0f, cardH.toFloat(),
                blend(card.background, Color.WHITE, 0.05f),
                card.background,
                Shader.TileMode.CLAMP,
            )
            canvas.drawRoundRect(RectF(left0, 0f, left0 + cardW, cardH.toFloat()), radius, radius, paint)
            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = RING * s
            paint.color = blend(card.background, Color.WHITE, 0.12f)
            val half = paint.strokeWidth / 2f
            canvas.drawRoundRect(
                RectF(left0 + half, half, left0 + cardW - half, cardH - half),
                radius,
                radius,
                paint,
            )
            paint.style = Paint.Style.FILL

            // الشبكة: مربعات مدوّرة، المتعلّم عليه بأبيض التطبيق واللي لسه برمادي خافت
            val cellR = cell * CELL_RADIUS_RATIO
            val cellRect = RectF()
            for (i in 0 until rows * COLS) {
                val shade = card.shade(i) ?: break
                paint.color = shade
                val col = i % COLS
                val row = i / COLS
                val left = left0 + pad + col * (cell + gap)
                val top = pad + row * (cell + gap)
                cellRect.set(left, top, left + cell, top + cell)
                canvas.drawRoundRect(cellRect, cellR, cellR, paint)
            }
            return bmp
        }

        private fun blend(base: Int, over: Int, amount: Float): Int {
            val r = (Color.red(base) * (1 - amount) + Color.red(over) * amount).toInt()
            val g = (Color.green(base) * (1 - amount) + Color.green(over) * amount).toInt()
            val b = (Color.blue(base) * (1 - amount) + Color.blue(over) * amount).toInt()
            return Color.rgb(r, g, b)
        }

        // مقاسات المرجع (بطاقة ٢٣٣ عرض في صورته)
        private const val REF_W = 233f
        private const val REF_PAD = 14f
        private const val REF_CELL = 18f
        private const val REF_GAP = 2.8f
        private const val REF_RADIUS = 31f
        private const val RING = 1.2f
        private const val COLS = 10
        private const val CELL_RADIUS_RATIO = 0.24f
    }
}

/**
 * بيانات البطاقة التجريبية لحد ما يتحدد مصدر التاسكات.
 * الألوان من ثيم التطبيق نفسه: أسود، ورمادي خافت، وأبيض.
 */
object CardDemo {

    /** للتصوير بس: لو اتحط، البطاقة بتتعرض بعدد التاسكات ده. */
    var previewTaskCount: Int? = null

    class Card(
        /** أسود البطاقة */
        val background: Int,
        /** المربع المتعلّم عليه: أبيض التطبيق */
        val ticked: Int,
        /** المربع اللي لسه: رمادي خافت */
        val unticked: Int,
        /** كل تاسك: true = متعلّم عليه */
        private val tasks: BooleanArray,
    ) {
        val taskCount: Int get() = previewTaskCount?.coerceIn(1, tasks.size) ?: tasks.size

        /** لون المربع؛ بره عدد التاسكات = null (مفيش مربع). */
        fun shade(index: Int): Int? = when {
            index >= tasks.size -> null
            tasks[index] -> ticked
            else -> unticked
        }
    }

    private fun c(hex: String): Int = Color.parseColor(hex)

    val card = Card(
        background = c("#121212"),
        ticked = c("#E0E0E0"),
        unticked = c("#2E2E2E"),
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

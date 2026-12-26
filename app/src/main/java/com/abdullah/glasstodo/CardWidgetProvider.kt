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
            // بنرسم على أكبر مقاس ممكن للخانة الحالية، والصورة بتتمط على قد الودجت
            // بالظبط، عشان البطاقة تملأ الصندوق مهما اتكبرت
            val wDp = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0)?.takeIf { it > 0 }
                ?: opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 180) ?: 180
            val hDp = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)?.takeIf { it > 0 }
                ?: opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 200) ?: 200
            val wPx = (wDp * density).toInt().coerceAtLeast(1)
            val hPx = (hDp * density).toInt().coerceAtLeast(1)
            val rv = RemoteViews(c.packageName, R.layout.widget_card)
            rv.setImageViewBitmap(R.id.card_image, cardBitmap(card, wPx, hPx, density))
            return rv
        }

        /**
         * البطاقة: خلفية بحلقة خفيفة وتدرّج بسيط، وجوّاها الشبكة.
         *
         * الشبكة بتتأقلم مع صندوق الودجت: المربع مقاسه ثابت (مربع فعلاً)، وعدد
         * الأعمدة بيزيد لما الودجت يعرض، وعدد الصفوف بيقل لما يقصر، ومش بنرسم
         * صف نص صف — بس الصفوف الكاملة. ارتفاع البطاقة قد الصفوف اللي فيها.
         */
        private fun cardBitmap(card: CardDemo.Card, wPx: Int, hPx: Int, density: Float): Bitmap {
            val pad = wPx * PAD_RATIO
            val cell = CELL_DP * density
            val gap = GAP_DP * density
            val pitch = cell + gap
            val cols = (((wPx - pad * 2 + gap) / pitch).toInt()).coerceAtLeast(1)
            val rowsFit = (((hPx - pad * 2 + gap) / pitch).toInt()).coerceAtLeast(1)
            val rowsNeeded = ((card.taskCount + cols - 1) / cols).coerceAtLeast(1)
            val rows = minOf(rowsFit, rowsNeeded)
            val gridW = cols * cell + (cols - 1) * gap
            val gridH = rows * cell + (rows - 1) * gap
            val left0 = (wPx - gridW) / 2f
            // البطاقة بتملا صندوق الودجت بالكامل، والشبكة بتتقفل في نصه رأسياً
            val top0 = ((hPx - gridH) / 2f).coerceAtLeast(pad)
            val cardH = hPx
            val radius = wPx * RADIUS_RATIO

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
            canvas.drawRoundRect(RectF(0f, 0f, wPx.toFloat(), cardH.toFloat()), radius, radius, paint)
            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = RING_DP * density
            paint.color = blend(card.background, Color.WHITE, 0.12f)
            val half = paint.strokeWidth / 2f
            canvas.drawRoundRect(
                RectF(half, half, wPx - half, cardH - half),
                radius,
                radius,
                paint,
            )
            paint.style = Paint.Style.FILL

            // الشبكة: مربعات مدوّرة، المتعلّم عليه بأبيض التطبيق واللي لسه برمادي خافت
            val cellR = cell * CELL_RADIUS_RATIO
            val cellRect = RectF()
            val visible = minOf(card.taskCount, cols * rows)
            for (i in 0 until visible) {
                val shade = card.shade(i) ?: break
                paint.color = shade
                val col = i % cols
                val row = i / cols
                val left = left0 + col * pitch
                val top = top0 + row * pitch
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

        // من المرجع: الحشو ٦٪ من العرض، الأركان ١٣٪، والمربع ٧.٧٪ بفاصل ١٦٪ منه.
        // المربع هنا مقاس ثابت بالـ dp عشان الشبكة تعيد الترتيب مع العرض، مش نسبة.
        private const val PAD_RATIO = 0.06f
        private const val RADIUS_RATIO = 0.133f
        private const val CELL_DP = 11f
        private const val GAP_DP = 1.8f
        private const val RING_DP = 1.2f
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

package com.abdullah.glasstodo

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews

/**
 * بطاقة عادة واحدة: نفس شكل المرجع بالحرف — كارت مدوّر بلون خافت من لون البطاقة،
 * عنوان فوق، شبكة مربعات صغيرة، وشريط تحت.
 *
 * المربعات = تاسكات: كل مربع تاسك، المتعلّم عليه بلون البطاقة المشبع، واللي لسه
 * بلونه الخافت. عدد المربعات قد عدد التاسكات، مفيش محور تواريخ.
 * مفيش إيموجي في العنوان: صاحب التطبيق عنده قاعدة ثابتة ضد الإيموجي.
 *
 * اللي لسه مش محسوم: هل الودجت بيوري بطاقة واحدة ولا كام. عشان كده البطاقة
 * الواحدة مبنية لوحدها، والبيانات كلها من مكان واحد (CardDemo).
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
            val wDp = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 155) ?: 155
            val hDp = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 230) ?: 230

            val rv = RemoteViews(c.packageName, R.layout.widget_card)

            // خلفية الكارت: نفس الشكل المدوّر، بلون البطاقة الخافت
            rv.setInt(R.id.card_bg, "setColorFilter", card.background)
            rv.setTextColor(R.id.card_title, card.titleColor)
            rv.setTextViewText(R.id.card_title, card.title)

            // الشبكة: بنرسمها bitmap واحد، لأن RemoteViews مش بيعمل grids متغيرة
            val padPx = (wDp * density * PAD_RATIO).toInt()
            val gridW = (wDp * density).toInt() - padPx * 2
            val chromeDp = CARD_TOP_DP + TITLE_DP + GAP_DP + GAP_DP + PILL_DP + CARD_BOTTOM_DP
            val gridH = (hDp * density).toInt() - (chromeDp * density).toInt()
            val bmp = heatmap(card, gridW.coerceAtLeast(1), gridH.coerceAtLeast(1), density)
            rv.setImageViewBitmap(R.id.card_heat, bmp)
            rv.setViewPadding(
                R.id.card_content,
                padPx,
                (CARD_TOP_DP * density).toInt(),
                padPx,
                (CARD_BOTTOM_DP * density).toInt(),
            )
            // الشريط أوسع من الشبكة شوية في المرجع: بيدخل جوّه بالحرف بنسبة من العرض
            val pillInset = (wDp * density * PILL_INSET_RATIO).toInt()
            rv.setViewPadding(R.id.pill_box, pillInset, 0, pillInset, 0)

            // الشريط: إما "Check-In" فاتح، أو غامق فيه علامة وعدّاد
            if (card.done) {
                rv.setViewVisibility(R.id.pill_checkin, View.GONE)
                rv.setViewVisibility(R.id.pill_done, View.VISIBLE)
                rv.setInt(R.id.pill_bg, "setColorFilter", card.pillDark)
                rv.setTextColor(R.id.pill_count, card.countColor)
                rv.setTextViewText(R.id.pill_count, "× ${card.count}")
            } else {
                rv.setViewVisibility(R.id.pill_checkin, View.VISIBLE)
                rv.setViewVisibility(R.id.pill_done, View.GONE)
                rv.setInt(R.id.pill_bg, "setColorFilter", card.pillLight)
                rv.setTextColor(R.id.pill_checkin, card.pillText)
            }
            return rv
        }

        /** شبكة المربعات: ١٠ أعمدة، حجم المربع بيتحسب من العرض، والصفوف من الطول. */
        private fun heatmap(card: CardDemo.Card, wPx: Int, hPx: Int, density: Float): Bitmap {
            val gap = GAP_CELL_DP * density
            val cols = COLS
            val cell = ((wPx - gap * (cols - 1)) / cols).coerceAtLeast(1f)
            val fitRows = (((hPx + gap) / (cell + gap)).toInt()).coerceAtLeast(1)
            val needRows = ((card.taskCount + cols - 1) / cols).coerceAtLeast(1)
            val rows = minOf(fitRows, needRows)
            val bmpH = (rows * cell + (rows - 1) * gap).toInt().coerceAtLeast(1)
            val bmp = Bitmap.createBitmap(wPx, bmpH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val r = cell * CELL_RADIUS_RATIO
            val rect = RectF()
            for (row in 0 until rows) {
                for (col in 0 until cols) {
                    val index = row * cols + col
                    // المربعات قد عدد التاسكات بالظبط: اللي بعده بيتساب فاضي
                    val shade = card.shade(index) ?: continue
                    paint.color = shade
                    val left = col * (cell + gap)
                    val top = row * (cell + gap)
                    rect.set(left, top, left + cell, top + cell)
                    canvas.drawRoundRect(rect, r, r, paint)
                }
            }
            return bmp
        }

        private const val COLS = 10
        private const val PAD_RATIO = 0.06f
        private const val PILL_INSET_RATIO = 0.04f
        private const val CARD_TOP_DP = 12f
        private const val CARD_BOTTOM_DP = 10f
        private const val TITLE_DP = 20f
        private const val GAP_DP = 8f
        private const val PILL_DP = 44f
        private const val GAP_CELL_DP = 2f
        private const val CELL_RADIUS_RATIO = 0.22f
    }
}

/**
 * بيانات البطاقة التجريبية لحد ما يتحدد البطاقة بتعبّر عن إيه.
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

        /** لون المربع: متعلّم = أبرز درجة، لسه = أخفت درجة؛ بره عدد التاسكات = null. */
        fun shade(index: Int): Int? = when {
            index >= tasks.size -> null
            tasks[index] -> levels.last()
            else -> levels.first()
        }
    }

    private fun c(hex: String): Int = Color.parseColor(hex)

    // تدرّج البطاقة البنفسجي، مقاس من المرجع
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

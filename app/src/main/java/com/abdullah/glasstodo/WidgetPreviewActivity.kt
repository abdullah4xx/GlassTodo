package com.abdullah.glasstodo

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.activity.ComponentActivity

/**
 * شاشة تشخيصية لتصوير الودجت كامل من غير لانشر.
 *
 * الإموليتور في الـ CI مش بيسيب الودجت يتحط على اللانشر، فكل لقطة من هناك كانت
 * بتطلع لانشر فاضي. هنا بنرسم الودجت الحقيقي: نفس RemoteViews (TodoWidgetProvider.build)
 * ونفس الصفوف (widgetRow) ونفس بيانات TodoStore. الفرق الوحيد إن القايمة هنا
 * LinearLayout بدل الـ ListView، لأن صفوف الـ collection مبتترسمش غير جوّه لانشر.
 */
class WidgetPreviewActivity : ComponentActivity() {

    private var host: AppWidgetHost? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = FrameLayout(this).apply { setBackgroundColor(0xFF0A0A0B.toInt()) }
        // ٢×٢ بيتطلب من الـ intent: --ez small true، وإلا ٤×٢ زي الأول
        val small = intent?.getBooleanExtra("small", false) ?: false
        // محاكاة دوسة على صف في اللانشر: نفس الـbroadcast اللي اللانشر بيبعته
        // (fill-in intent + القالب). الـCI مش بيسيب الودجت يتحط على اللانشر،
        // فالطريق ده هو أقرب حاجة للدوسة الحقيقية.
        intent?.getStringExtra("tapId")?.let { id ->
            sendBroadcast(
                android.content.Intent(this, TaskActionReceiver::class.java)
                    .setAction(TodoWidgetProvider.ACTION_TOGGLE)
                    .putExtra("id", id)
            )
        }
        val wDp = if (small) W2_DP else W_DP
        val hDp = if (small) H2_DP else H_DP
        runCatching {
            val frame = TodoWidgetProvider.build(this, wDp)
            val widget = frame.apply(this, root)
            val grace = WidgetDone.recent(this)
            val open = TodoStore.load(this).filter { !it.done || grace.contains(it.id) }
            val todayStr = java.time.LocalDate.now().toString()
            val (dueToday, rest) = open.partition { it.dueDate == todayStr }
            val items = dueToday + rest
            val palette = paletteOf(TodoStore.theme(this))
            // بنقيس الودجت بالمقاس اللي اللانشر بيديه لـ ٤×٢ (مش الحد الأدنى المعلن)
            // وبنسيب القايمة تاخد اللي فاضل، فعدد الصفوف بيطلع من المساحة نفسها
            val wPx = dp(wDp)
            val hPx = dp(hDp)
            widget.measure(
                View.MeasureSpec.makeMeasureSpec(wPx, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(hPx, View.MeasureSpec.EXACTLY),
            )
            widget.layout(0, 0, wPx, hPx)
            val list = widget.findViewById<View>(R.id.list)
            val parent = list?.parent as? ViewGroup
            var rows = 0
            if (list != null && parent != null) {
                val avail = if (list.height > 0) list.height else hPx - dp(HEADER_DP)
                val fit = (avail / dp(ROW_DP)).coerceAtLeast(1)
                val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                items.take(fit).forEachIndexed { i, t ->
                    val row = widgetRow(this, t, palette, i == 0, compact = small, today = t.dueDate == todayStr).apply(this, column)
                    column.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ROW_DP)))
                }
                rows = items.take(fit).size
                val index = parent.indexOfChild(list)
                val lp = list.layoutParams
                parent.removeView(list)
                parent.addView(column, index, lp)
            }
            root.addView(widget, FrameLayout.LayoutParams(dp(wDp), dp(hDp), Gravity.CENTER))
            Log.i("GlassTodoWidget", "widget preview size=${wDp}x${hDp}dp rows=$rows total=" + items.size)
        }.onFailure { Log.e("GlassTodoWidget", "widget preview failed", it) }
        setContentView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private companion object {
        const val HOST_ID = 0x6774
        // مقاس ٤×٢ اللي اللانشر بيديه فعلاً على شاشة زي Pixel 6 (الحد الأدنى المعلن 250x110dp)
        const val W_DP = 320
        const val H_DP = 150
        // مقاس ٢×٢: 110×110dp هو أصغر خلية اللانشر بيديها، فالودجت بيترسم بيها
        const val W2_DP = 110
        const val H2_DP = 110
        // ارتفاع صف واحد في تخطيط الودجت نفسه (16dp أيقونة + 2+2 حشو + سطر نص)
        const val ROW_DP = 26
        const val HEADER_DP = 46
    }
}

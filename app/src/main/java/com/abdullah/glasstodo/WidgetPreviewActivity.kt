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
        runCatching {
            val frame = TodoWidgetProvider.build(this)
            val widget = frame.apply(this, root)
            val items = TodoStore.load(this)
            val palette = paletteOf(TodoStore.theme(this))
            val list = widget.findViewById<View>(R.id.list)
            val parent = list?.parent as? ViewGroup
            if (list != null && parent != null) {
                val column = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(0, dp(2), 0, dp(2))
                }
                items.take(ROWS).forEachIndexed { i, t ->
                    val row = widgetRow(this, t, palette, i == 0).apply(this, column)
                    column.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ROW_DP)))
                }
                val index = parent.indexOfChild(list)
                val lp = list.layoutParams
                parent.removeView(list)
                parent.addView(column, index, lp)
            }
            root.addView(widget, FrameLayout.LayoutParams(dp(W_DP), dp(H_DP), Gravity.CENTER))
            Log.i("GlassTodoWidget", "widget preview rows=" + items.take(ROWS).size + " total=" + items.size)
        }.onFailure { Log.e("GlassTodoWidget", "widget preview failed", it) }
        setContentView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private companion object {
        const val HOST_ID = 0x6774
        const val W_DP = 250
        const val H_DP = 110
        // الودجت بيعلن 250x110dp (4x2): بعد هيدر الـ32dp يفضل حوالي 64dp للقايمة
        const val ROWS = 2
        const val ROW_DP = 28
    }
}

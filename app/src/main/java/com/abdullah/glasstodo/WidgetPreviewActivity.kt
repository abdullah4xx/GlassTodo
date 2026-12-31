package com.abdullah.glasstodo

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.Intent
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
        val wDp = if (small) W2_DP else W_DP
        val hDp = if (small) H2_DP else H_DP
        runCatching {
            val frame = TodoWidgetProvider.build(this, wDp)
            val widget = frame.apply(this, root)
            val items = WidgetDone.visible(this)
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
                // ٢×٢ بيقعد سطرين للعنوان، فالصف أطول وبيدخل منه أقل
                val rowDp = if (small) 34 else ROW_DP
                val fit = (avail / dp(rowDp)).coerceAtLeast(1)
                val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                items.take(fit).forEachIndexed { i, t ->
                    val row = widgetRow(this, t, palette, i == 0, compact = small).apply(this, column)
                    // الدوسة هنا بتمشي على نفس الريسيفر اللي اللانشر بيبعته (نفس الفعل ونفس
                    // الـid)، فالصف اللي بيتعلّم خلصت بيسلك نفس الطريق بالظبط.
                    row.setOnClickListener {
                        sendBroadcast(
                            Intent(this, TaskActionReceiver::class.java)
                                .setAction(TodoWidgetProvider.ACTION_TOGGLE)
                                .putExtra("id", t.id)
                        )
                        // الودجت بيتعاد رسمه بعد التغيير، فبنعيد الشاشة زي ما اللانشر بيعمل
                        android.os.Handler(mainLooper).postDelayed({ recreate() }, 900)
                    }
                    // ارتفاع الصف من محتواه: صف الـ٢×٢ سطرين، والطول الثابت كان بيقص السطر التاني
                    column.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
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

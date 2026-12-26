package com.abdullah.glasstodo

import android.appwidget.AppWidgetManager
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity

/**
 * تشخيص بس (نسخة الـ debug): بيرسم بطاقة الودجت الحقيقية بنفس RemoteViews على
 * خلفية سودا، بمقاس الودجت اللي بنطلبه — عشان الصورة تكون نفس اللي هتطلع على
 * الشاشة، من غير لانشر في النص.
 *
 * --ei width / --ei height : مقاس الودجت بالـ dp
 */
class CardPreviewActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val wDp = intent?.getIntExtra("width", 155) ?: 155
        val hDp = intent?.getIntExtra("height", 230) ?: 230
        val root = FrameLayout(this).apply { setBackgroundColor(0xFF050505.toInt()) }
        setContentView(
            root,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        intent?.let { i -> if (i.hasExtra("tasks")) CardDemo.previewTaskCount = i.getIntExtra("tasks", 70) }
        try {
            val opts = Bundle().apply {
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, wDp)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, hDp)
            }
            val rv = CardWidgetProvider.build(this, opts)
            val card = rv.apply(this, root)
            val d = resources.displayMetrics.density
            val wPx = (wDp * d).toInt()
            val hPx = (hDp * d).toInt()
            card.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(wPx, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(hPx, android.view.View.MeasureSpec.EXACTLY),
            )
            card.layout(0, 0, wPx, hPx)
            root.addView(card, FrameLayout.LayoutParams(wPx, hPx, Gravity.CENTER))
            Log.i("GlassTodoCard", "card preview size=${wDp}x${hDp}dp px=${wPx}x${hPx}")
        } catch (t: Throwable) {
            Log.e("GlassTodoCard", "card preview failed", t)
            val err = TextView(this).apply {
                text = "card preview failed: ${t.message}"
                setTextColor(0xFFFF5555.toInt())
                textSize = 12f
            }
            root.addView(err, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        }
    }
}

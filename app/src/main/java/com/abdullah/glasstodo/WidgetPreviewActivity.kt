package com.abdullah.glasstodo

import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity

/**
 * شاشة تشخيصية لتصوير الودجت كامل.
 *
 * الإموليتور في الـ CI مش بيسيب الودجت يتحط على اللانشر، فكل لقطة من هناك
 * كانت بتطلع لانشر فاضي. هنا بنعمل نفس الـ RemoteViews اللي الودجت بيبعته
 * للانشر — نفس اللي أوت (TodoWidgetProvider.build) ونفس البيانات — وبنعمل
 * apply عليه بنفس مسار النظام، فالصورة هي الودجت الحقيقي مقاس ٤×٢.
 */
class WidgetPreviewActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = FrameLayout(this).apply { setBackgroundColor(0xFF0A0A0B.toInt()) }
        runCatching {
            val rv = TodoWidgetProvider.build(this)
            val view = rv.apply(this, root)
            root.addView(view, FrameLayout.LayoutParams(dp(250), dp(110), Gravity.CENTER))
            Log.i("GlassTodoWidget", "widget preview rendered")
        }.onFailure { Log.e("GlassTodoWidget", "widget preview failed", it) }
        setContentView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}

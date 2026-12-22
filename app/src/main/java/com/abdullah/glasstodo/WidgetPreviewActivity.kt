package com.abdullah.glasstodo

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity

/**
 * شاشة تشخيصية: التطبيق بيستضيف الودجت بتاعه هو، بنفس النظام وبنفس البيانات،
 * عشان نقدر نصوّره كامل من غير لانشر. الإموليتور في الـ CI مش بيسيبه يتحط
 * على اللانشر، وكل محاولة تصوير من هناك كانت بتطلع لانشر فاضي.
 *
 * التطبيق مسموح له يربط ودجته هو من غير صلاحية BIND_APPWIDGET.
 */
class WidgetPreviewActivity : ComponentActivity() {

    private var host: AppWidgetHost? = null
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val manager = AppWidgetManager.getInstance(this)
        val provider = ComponentName(this, TodoWidgetProvider::class.java)
        val h = AppWidgetHost(this, HOST_ID)
        host = h

        // ودجت ٤×٢: ٢٥٠×١١٠ ديوبنتسل
        val widthDp = 250
        val heightDp = 110

        val id = h.allocateAppWidgetId()
        val bound = manager.bindAppWidgetIdIfAllowed(id, provider)
        Log.i("GlassTodoWidget", "widget preview bind=$bound id=$id")
        if (!bound) {
            finish()
            return
        }
        widgetId = id
        h.startListening()

        val info = manager.getAppWidgetInfo(id) ?: run { finish(); return }
        val view: AppWidgetHostView = h.createView(this, id, info)
        view.layoutParams = FrameLayout.LayoutParams(dp(widthDp), dp(heightDp), Gravity.CENTER)

        val root = FrameLayout(this).apply {
            setBackgroundColor(0xFF0A0A0B.toInt())
            addView(view, FrameLayout.LayoutParams(dp(widthDp), dp(heightDp), Gravity.CENTER))
        }
        setContentView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        host?.let { h ->
            if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) runCatching { h.deleteAppWidgetId(widgetId) }
            runCatching { h.stopListening() }
        }
        super.onDestroy()
    }

    private companion object {
        const val HOST_ID = 0x6C74
    }
}

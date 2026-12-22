package com.abdullah.glasstodo

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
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
 * كانت بتطلع لانشر فاضي. هنا بنستضيف الودجت الحقيقي: نفس الـ RemoteViews اللي
 * الودجت بيبعته (TodoWidgetProvider.build) ونفس بياناته، بس جوّه AppWidgetHostView
 * حقيقي — وده اللي بيخلي القايمة (RemoteViewsService) ترسم صفوفها، لأن apply()
 * لوحده بيعمل الإطار وبس.
 */
class WidgetPreviewActivity : ComponentActivity() {

    private var host: AppWidgetHost? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = FrameLayout(this).apply { setBackgroundColor(0xFF0A0A0B.toInt()) }
        runCatching {
            val mgr = AppWidgetManager.getInstance(this)
            val h = AppWidgetHost(this, HOST_ID)
            host = h
            // من غير startListening الـ RemoteViewsAdapter بتاع القايمة ما بيربطش
            runCatching { h.startListening() }
            val id = h.allocateAppWidgetId()
            val info = mgr.installedProviders.firstOrNull { it.provider.packageName == packageName }
            val view: AppWidgetHostView = if (info != null) h.createView(this, id, info) else AppWidgetHostView(this)
            view.updateAppWidget(TodoWidgetProvider.build(this))
            Log.i("GlassTodoWidget", "widget preview providers=" + mgr.installedProviders.size)
            root.addView(view, FrameLayout.LayoutParams(dp(W_DP), dp(H_DP), Gravity.CENTER))
            Log.i("GlassTodoWidget", "widget preview bind=host view info=" + (info != null) + " id=" + id)
        }.onFailure { Log.e("GlassTodoWidget", "widget preview failed", it) }
        setContentView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    override fun onDestroy() {
        runCatching { host?.deleteAppWidgetId(host?.allocateAppWidgetId() ?: 0) }
        super.onDestroy()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private companion object {
        const val HOST_ID = 0x6774
        const val W_DP = 250
        const val H_DP = 110
    }
}

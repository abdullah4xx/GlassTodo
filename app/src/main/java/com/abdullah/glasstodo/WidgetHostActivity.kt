package com.abdullah.glasstodo

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity

/**
 * شاشة تشخيصية بتحط الودجت على مستضيف حقيقي (AppWidgetHost) زي اللانشر بالظبط:
 * نفس الـRemoteViews، ونفس القايمة اللي بتيجي من [TodoWidgetService]، ونفس نقرة الصف
 * اللي بتمشي على الـPendingIntent template.
 *
 * [WidgetPreviewActivity] بترسم الصفوف بإيدها، فما بتعدّيش على القايمة اللي اللانشر
 * بيقراها — وده بالظبط المكان اللي كان فيه العيب. الشاشة دي بتقفل الفراغ ده على
 * الإموليتور، لأن لانشر الـCI مش بيسيب الودجت يتحط عليه.
 */
class WidgetHostActivity : ComponentActivity() {

    private var host: AppWidgetHost? = null
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = FrameLayout(this).apply { setBackgroundColor(0xFF0A0A0B.toInt()) }
        val mgr = AppWidgetManager.getInstance(this)
        val provider = ComponentName(this, TodoWidgetProvider::class.java)
        val h = AppWidgetHost(this, HOST_ID)
        host = h
        runCatching {
            h.startListening()
            widgetId = h.allocateAppWidgetId()
            // ودجت من نفس الباكدج: النظام بيسمح للمستضيف يربطه من غير إذن BIND_APPWIDGET
            val bound = mgr.bindAppWidgetIdIfAllowed(widgetId, provider)
            Log.i(TAG, "host bind id=$widgetId bound=$bound")
            if (!bound) {
                Log.e(TAG, "host bind refused")
                return@runCatching
            }
            val info = mgr.getAppWidgetInfo(widgetId)
            if (info == null) {
                Log.e(TAG, "host has no provider info")
                return@runCatching
            }
            val view = h.createView(this, widgetId, info)
            root.addView(
                view,
                FrameLayout.LayoutParams(dp(W_DP), dp(H_DP), Gravity.CENTER),
            )
            // أول رسم للقايمة بيتم هنا، وبنطلب تحديث صريح كمان عشان السجل يبان
            mgr.notifyAppWidgetViewDataChanged(widgetId, R.id.list)
            Log.i(TAG, "host view ready ${W_DP}x${H_DP}dp")
        }.onFailure { Log.e(TAG, "host failed", it) }
        setContentView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    override fun onDestroy() {
        runCatching {
            if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) host?.deleteAppWidgetId(widgetId)
            host?.stopListening()
        }
        super.onDestroy()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private companion object {
        const val TAG = "GlassTodoWidget"
        const val HOST_ID = 0x6775
        // مقاس ٤×٢ اللي اللانشر بيديه على شاشة زي Pixel 6
        const val W_DP = 320
        const val H_DP = 150
    }
}

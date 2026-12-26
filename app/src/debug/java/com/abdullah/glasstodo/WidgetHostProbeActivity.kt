package com.abdullah.glasstodo

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity

/**
 * تشخيص بس، في نسخة الـ debug وخلاص: بتركّب الودجت الحقيقي في AppWidgetHost حقيقي،
 * فالـ ListView بيتوصل بـ TodoWidgetService الحقيقي، ودوسة على صف بتبعت نفس الـ
 * fill-in intent اللي اللانشر بيبعته. يعني نفس مسار اللانشر بالظبط، من غير لانشر.
 *
 * --ei width / --ei height: مقاس الودجت بالـ dp (الافتراضي 320×150 = 4×2).
 */
class WidgetHostProbeActivity : ComponentActivity() {

    private var host: AppWidgetHost? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = FrameLayout(this).apply { setBackgroundColor(0xFF0A0A0B.toInt()) }
        setContentView(
            root,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        try {
            val wDp = intent?.getIntExtra("width", 320) ?: 320
            val hDp = intent?.getIntExtra("height", 150) ?: 150
            val mgr = AppWidgetManager.getInstance(this)
            val provider = ComponentName(this, TodoWidgetProvider::class.java)
            val h = AppWidgetHost(this, 0x77AB)
            host = h
            h.startListening()
            val id = h.allocateAppWidgetId()
            val bound = mgr.bindAppWidgetIdIfAllowed(id, provider)
            Log.i("WPROBE", "allocate id=$id bindAllowed=$bound size=${wDp}x${hDp}dp")
            if (!bound) {
                Log.e("WPROBE", "bind refused")
                return
            }
            val view = h.createView(this, id, mgr.getAppWidgetInfo(id))
            if (view == null) {
                Log.e("WPROBE", "createView returned null")
                return
            }
            val d = resources.displayMetrics.density
            root.addView(view, FrameLayout.LayoutParams((wDp * d).toInt(), (hDp * d).toInt()))
            Log.i("WPROBE", "host view ready: ${view.javaClass.name}")
            // الودجت بيتبني من onUpdate؛ بنطلبه صريح عشان منستناش حد
            TodoWidgetProvider.refresh(this)
            val list = view.findViewById<View>(R.id.list)
            Log.i("WPROBE", "list=${list?.javaClass?.name} children=${(list as? ViewGroup)?.childCount}")
        } catch (t: Throwable) {
            Log.e("WPROBE", "probe threw", t)
        }
    }
}

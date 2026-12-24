package com.abdullah.glasstodo

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ListView
import android.widget.TextView
import androidx.activity.ComponentActivity

/**
 * تشخيص بس، مش جزء من التطبيق: بيركّب الودجت جوه AppWidgetHost حقيقي، فالـ ListView
 * بيتوصل بـ TodoWidgetService الحقيقي زي ما اللانشر بيعمل بالظبط. المعاينة العادية
 * (WidgetPreviewActivity) بترسم الصفوف بنفسها، فلو المشكلة في القايمة نفسها مش هتبان
 * منها. هنا بنسيب النظام يعمل كل حاجة، وبنسجل حالة الليستة كل شوية.
 */
class WidgetHostReproActivity : ComponentActivity() {

    private var host: AppWidgetHost? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            Log.e("WREPRO", "UNCAUGHT on thread ${t.name}", e)
            previous?.uncaughtException(t, e)
        }
        val root = FrameLayout(this).apply { setBackgroundColor(0xFF0A0A0B.toInt()) }
        setContentView(
            root,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        try {
            val mgr = AppWidgetManager.getInstance(this)
            val provider = ComponentName(this, TodoWidgetProvider::class.java)
            val h = AppWidgetHost(this, 0x77AA)
            host = h
            h.startListening()
            val id = h.allocateAppWidgetId()
            val ok = mgr.bindAppWidgetIdIfAllowed(id, provider)
            Log.i("WREPRO", "allocate id=$id bindAllowed=$ok provider=$provider")
            if (!ok) {
                Log.e("WREPRO", "bind refused: BIND_APPWIDGET is missing")
                return
            }
            val info = mgr.getAppWidgetInfo(id)
            Log.i("WREPRO", "info=$info min=${info?.minWidth}x${info?.minHeight}")
            val view = h.createView(this, id, info)
            Log.i("WREPRO", "hostView=${view?.javaClass?.name}")
            if (view == null) {
                Log.e("WREPRO", "createView returned null")
                return
            }
            val d = resources.displayMetrics.density
            root.addView(
                view,
                FrameLayout.LayoutParams((320 * d).toInt(), (150 * d).toInt()),
            )
            val list = view.findViewById<View>(R.id.list)
            Log.i("WREPRO", "list=${list?.javaClass?.name}")
            for (delay in longArrayOf(2_000L, 6_000L, 12_000L, 20_000L)) {
                view.postDelayed({ report(delay, list as? ListView) }, delay)
            }
        } catch (t: Throwable) {
            Log.e("WREPRO", "repro activity threw", t)
        }
    }

    private fun report(delay: Long, lv: ListView?) {
        try {
            Log.i(
                "WREPRO",
                "t=${delay}ms listNull=${lv == null} adapter=${lv?.adapter?.javaClass?.name} " +
                    "count=${lv?.adapter?.count} childCount=${lv?.childCount}",
            )
            if (lv == null) return
            for (i in 0 until minOf(lv.childCount, 4)) {
                val c = lv.getChildAt(i)
                Log.i("WREPRO", "  child[$i]=${c.javaClass.name} ${c.width}x${c.height} text=${texts(c)}")
            }
        } catch (t: Throwable) {
            Log.e("WREPRO", "report threw", t)
        }
    }

    private fun texts(v: View): String {
        val sb = StringBuilder()
        fun walk(x: View) {
            if (x is TextView) {
                val s = x.text?.toString() ?: ""
                if (s.isNotEmpty()) sb.append('[').append(s).append(']')
            }
            if (x is ViewGroup) for (i in 0 until x.childCount) walk(x.getChildAt(i))
        }
        walk(v)
        return sb.toString()
    }
}

package com.abdullah.glasstodo

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONObject

/**
 * المهمة اللي بتتعلم خلصت من الودجت بتفضل ظاهرة فيه دقيقتين، عشان العلامة تبان،
 * وبعدها بتختفي من الودجت وبتفضل خلصت في التطبيق.
 *
 * الدقيقتين محفوظة في prefs بوقت الخلاص نفسه، مش في الذاكرة: الودجت بيتعاد رسمه
 * كتير (لانشر بيعيد التشغيل، حجم بيتغير، تحديث دوري)، ولو الوقت كان في الذاكرة
 * كان الصف رجع أو قعد للأبد. وكمان بنحط منبّه في نفس اللحظة، والقراءة نفسها
 * بتشيل أي صف عدّى وقته — فحتى لو المنبّه ضاع، الصف مش هيفضل.
 */
object WidgetDone {

    private const val PREFS = "widget_done"
    private const val KEY = "items"
    private const val WINDOW_MS = 2 * 60 * 1000L
    const val ACTION_PRUNE = "com.abdullah.glasstodo.WIDGET_PRUNE"

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, 0)

    private fun read(c: Context): JSONObject =
        runCatching { JSONObject(prefs(c).getString(KEY, "{}") ?: "{}") }.getOrDefault(JSONObject())

    /** المهام اللي لسه في الدقيقتين، ومن غير أي صف عدّى وقته. */
    fun recent(c: Context): Set<String> {
        val now = System.currentTimeMillis()
        val all = read(c)
        val alive = JSONObject()
        val out = mutableSetOf<String>()
        all.keys().forEach { id ->
            val at = all.optLong(id, 0L)
            if (at > 0L && now - at < WINDOW_MS) {
                alive.put(id, at)
                out.add(id)
            }
        }
        if (alive.length() != all.length()) prefs(c).edit().putString(KEY, alive.toString()).apply()
        return out
    }

    /** اتعلّمت خلصت من الودجت: بنسجل الوقت وبنحط منبّه يشيلها بعد دقيقتين. */
    fun markDone(c: Context, id: String) {
        val all = read(c)
        all.put(id, System.currentTimeMillis())
        prefs(c).edit().putString(KEY, all.toString()).apply()
        schedulePrune(c)
    }

    fun forget(c: Context, id: String) {
        val all = read(c)
        if (!all.has(id)) return
        all.remove(id)
        prefs(c).edit().putString(KEY, all.toString()).apply()
    }

    private fun pruneIntent(c: Context): PendingIntent {
        val i = Intent(c, TaskActionReceiver::class.java).setAction(ACTION_PRUNE)
        return PendingIntent.getBroadcast(
            c, 77, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun schedulePrune(c: Context) {
        val at = recent(c).maxOfOrNull { read(c).optLong(it, 0L) } ?: return
        val whenAt = at + WINDOW_MS + 500
        val am = c.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = pruneIntent(c)
        runCatching {
            if (Build.VERSION.SDK_INT >= 23) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenAt, pi)
            else am.setExact(AlarmManager.RTC_WAKEUP, whenAt, pi)
        }.onFailure {
            // بعض الأجهزة بترفض الـ exact alarms من غير إذن؛ التحديث العادي بيمسح الصف لوحده
            runCatching { am.set(AlarmManager.RTC_WAKEUP, whenAt, pi) }
        }
    }
}

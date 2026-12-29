package com.abdullah.glasstodo

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import org.json.JSONObject

/**
 * المهمة اللي بتتعلم خلصت من الودجت بتفضل ظاهرة فيه دقيقتين عشان العلامة تبان، وبعدها
 * بتختفي من الودجت وبتفضل خلصت في التطبيق.
 *
 * الفلتر نفسه ([visible]) هو اللي بيطبّقه الودجت في كل حتة بترسم: القايمة اللي اللانشر
 * بيقراها (TodoWidgetService)، والـRemoteViews نفسه (TodoWidgetProvider.build). قبل كده
 * القايمة كانت بتقرا TodoStore.load على طول، فالمهمة اللي بتخلص من الودجت كانت بتفضل
 * فيه للأبد: الشاشة بتشيل اللي خلص، والودجت ما كانش بيعمل كده.
 *
 * الوقت محفوظ في prefs بوقت الخلاص نفسه، مش في الذاكرة: الودجت بيتعاد رسمه كتير (اللانشر
 * بيعيد التشغيل، الحجم بيتغير، تحديث دوري، مزامنة)، ولو الوقت كان في الذاكرة كان الصف رجع
 * أو قعد للأبد. والقراءة نفسها بتشيل أي صف عدّى وقته، فحتى لو المنبّه ضاع، الصف مش هيفضل.
 */
object WidgetDone {

    private const val PREFS = "widget_done"
    private const val KEY = "items"
    private const val ALARM_REQ = 77
    private const val TAG = "GlassTodoWidget"

    /** الدقيقتين اللي الصف بيفضل فيهم بعد التعليم. */
    const val WINDOW_MS = 2 * 60 * 1000L
    const val ACTION_PRUNE = "com.abdullah.glasstodo.WIDGET_PRUNE"

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, 0)

    private fun read(c: Context): JSONObject =
        runCatching { JSONObject(prefs(c).getString(KEY, "{}") ?: "{}") }.getOrDefault(JSONObject())

    private fun write(c: Context, o: JSONObject) =
        prefs(c).edit().putString(KEY, o.toString()).apply()

    /**
     * المهام اللي بتظهر في الودجت: المفتوحة، ومعاها اللي اتعلّمت خلصت من الودجت في الدقيقتين
     * الأخيرتين. دالة نضيفة من غير Context عشان الاختبار يشتغل عليها.
     */
    fun visible(items: List<Todo>, grace: Set<String>): List<Todo> =
        items.filter { !it.done || it.id in grace }

    /** نفس الفلتر، وبيقرا من المخزن ومعاه بينضّف أي صف عدّى وقته. */
    fun visible(c: Context): List<Todo> = visible(TodoStore.load(c), recent(c))

    /** المهام اللي لسه في الدقيقتين، ومن غير أي صف عدّى وقته. */
    fun recent(c: Context, now: Long = System.currentTimeMillis()): Set<String> {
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
        if (alive.length() != all.length()) write(c, alive)
        return out
    }

    /** اتعلّمت خلصت من الودجت: بنسجل الوقت وبنحط منبّه يشيلها بعد الدقيقتين. */
    fun markDone(c: Context, id: String, now: Long = System.currentTimeMillis()) {
        val all = read(c)
        all.put(id, now)
        write(c, all)
        schedulePrune(c)
    }

    /** رجعت مفتوحة (دوسة تانية على نفس الصف): بتخرج من الدقيقتين وبتفضل في الودجت. */
    fun forget(c: Context, id: String) {
        val all = read(c)
        if (!all.has(id)) return
        all.remove(id)
        write(c, all)
        schedulePrune(c)
    }

    private fun pruneIntent(c: Context): PendingIntent = PendingIntent.getBroadcast(
        c, ALARM_REQ,
        Intent(c, TaskActionReceiver::class.java).setAction(ACTION_PRUNE),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /**
     * منبّه واحد على **أقرب** انتهاء صلاحية، مش على أبعدها: لو مهمتين اتعلّموا ورا بعض،
     * الصف الأول لازم يمشي في وقته هو، مش يستنى التاني.
     */
    fun schedulePrune(c: Context, now: Long = System.currentTimeMillis()) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = pruneIntent(c)
        val earliest = recent(c, now).minOfOrNull { read(c).optLong(it, 0L) }
        if (earliest == null) {
            runCatching { am.cancel(pi) }
            return
        }
        val at = earliest + WINDOW_MS + 500
        // نفس طريق التنبيهات: exact لو مسموح، وإلا أقرب وقت ممكن بدل ما الصف يقعد
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        runCatching {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }.onFailure {
            // بعض الأجهزة بترفض الـexact alarms من غير إذن؛ التحديث العادي بيمسح الصف لوحده
            Log.w(TAG, "prune alarm fell back to an inexact one: ${it.message}")
            runCatching { am.set(AlarmManager.RTC_WAKEUP, at, pi) }
        }
    }
}

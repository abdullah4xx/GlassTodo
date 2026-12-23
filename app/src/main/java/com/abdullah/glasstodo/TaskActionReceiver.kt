package com.abdullah.glasstodo

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * كل الأفعال اللي بتغيّر حالة مهمة بقت هنا: تعليم مهمة خلصت من الإشعار أو من الودجت،
 * وفحص المواعيد اللي بيطلع التذكير.
 *
 * الريسيفر ده **مش exported**: أي تطبيق تاني على الموبايل ما يقدرش يبعتله broadcast،
 * فمحدش يقدر يعلّم أو يلغي تعليم مهمة من برّه. التطبيق نفسه بيوصله عادي لأن الـ
 * PendingIntent بتتنفّذ بهوية التطبيق مش بهوية اللي داس.
 */
class TaskActionReceiver : BroadcastReceiver() {
    companion object {
        /** زرار + في الودجت: التطبيق يفتح الكومبوزر. */
        const val ACTION_ADD = "com.abdullah.glasstodo.WIDGET_ADD"

        /** لحظة اتغيّر فيها لون صف (قرب المعاد أو عدّاه): الودجت بيتعاد رسمه. */
        const val ACTION_TICK = "com.abdullah.glasstodo.WIDGET_TICK"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        when (intent.action) {
            Reminders.ACTION_DONE, TodoWidgetProvider.ACTION_TOGGLE -> {
                val id = intent.getStringExtra("id")
                if (id != null) {
                    TodoStore.toggle(app, id)
                    // من الودجت: خلصت -> بتفضل ظاهرة دقيقتين بعلامة، ورجعت مفتوحة -> بتشيل
                    if (intent.action == TodoWidgetProvider.ACTION_TOGGLE) {
                        val now = TodoStore.load(app).firstOrNull { it.id == id }
                        if (now?.done == true) WidgetDone.markDone(app, id) else WidgetDone.forget(app, id)
                    }
                    TodoWidgetProvider.refresh(app)
                    Reminders.schedule(app)
                    // المزامنة مش لازم تعطّل الريسيفر: بنخلّص الـ broadcast الأول
                    val pending = goAsync()
                    TodoRepository.sync(app) { pending.finish() }
                }
            }
            ACTION_ADD -> {
                // النقرة جاية من PendingIntent، فالتطبيق مسموح له يفتح الـactivity هنا
                val open = Intent(app, MainActivity::class.java)
                    .setAction(MainActivity.ACTION_COMPOSE)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                runCatching { app.startActivity(open) }
                    .onFailure { android.util.Log.w("GlassTodoWidget", "add from widget failed: ${it.message}") }
            }
            ACTION_TICK -> TodoWidgetProvider.refresh(app)
            WidgetDone.ACTION_PRUNE -> {
                WidgetDone.recent(app)   // بينضّف اللي عدّى وقته
                TodoWidgetProvider.refresh(app)
            }
            Reminders.ACTION_DUE -> {
                val now = System.currentTimeMillis()
                TodoStore.load(app)
                    .filter { !it.done && it.time != null }
                    .forEach { t ->
                        val at = t.nextDueAfter(now - 60_000L) ?: return@forEach
                        if (at <= now) Reminders.notify(app, t)
                    }
                Reminders.schedule(app)
            }
            else -> Unit
        }
    }
}

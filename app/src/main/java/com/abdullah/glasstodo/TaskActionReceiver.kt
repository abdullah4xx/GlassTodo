package com.abdullah.glasstodo

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * كل الأفعال اللي بتغيّر حالة مهمة بقت هنا: تعليم مهمة خلصت من الإشعار أو من الودجت،
 * وفحص المواعيد اللي بيطلع التذكير.
 *
 * الريسيفر ده **مش exported**: أي تطبيق تاني على الموبايل ما يقدرش يبعتله broadcast،
 * فمحدش يقدر يعلّم أو يلغي تعليم مهمة من برّه. التطبيق نفسه بيوصله عادي لأن الـ
 * PendingIntent بتتنفّذ بهوية التطبيق مش بهوية اللي داس.
 */
class TaskActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        when (intent.action) {
            Reminders.ACTION_DONE, TodoWidgetProvider.ACTION_TOGGLE -> {
                val id = intent.getStringExtra("id")
                if (id != null) {
                    TodoStore.toggle(app, id)
                    // من الودجت: خلصت -> بتفضل ظاهرة دقيقتين بعلامة، ورجعت مفتوحة -> بتشيل
                    if (intent.action == TodoWidgetProvider.ACTION_TOGGLE) {
                        val nowDone = TodoStore.load(app).firstOrNull { it.id == id }?.done == true
                        if (nowDone) WidgetDone.markDone(app, id) else WidgetDone.forget(app, id)
                    }
                    TodoWidgetProvider.refresh(app)
                    Reminders.schedule(app)
                    // المزامنة مش لازم تعطّل الريسيفر: بنخلّص الـ broadcast الأول
                    val pending = goAsync()
                    TodoRepository.sync(app) { pending.finish() }
                }
            }
            // الدقيقتين خلصوا: بنشيل الصف من الودجت، وبنظبط المنبّه اللي بعده لو فيه
            WidgetDone.ACTION_PRUNE -> {
                val left = WidgetDone.recent(app)
                Log.i("GlassTodoWidget", "prune fired, left in the window=${left.size}")
                WidgetDone.schedulePrune(app)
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

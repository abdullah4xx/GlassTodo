package com.abdullah.glasstodo

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat

/**
 * تنبيه المهمة لما معادها يجي: ألارم واحد على أقرب معاد (وبيعيد جدولة نفسه بعد كل مرة)،
 * وإشعار على الشاشة بيفتح التطبيق أو بيعلّم المهمة خلصت من غير ما تفتحه.
 * الشاشة نفسها كمان بتوري شريط "Due now" من [MainActivity] طول ما التطبيق مفتوح.
 */
object Reminders {
    const val CHANNEL_ID = "due_tasks"
    const val ACTION_DUE = "com.abdullah.glasstodo.action.DUE"
    const val ACTION_DONE = "com.abdullah.glasstodo.action.DONE"
    private const val ALARM_REQ = 4201
    private const val NOTIFY_BASE = 8100

    /** أقرب مهمة معادها جاي من دلوقتي. المهام اللي ملهاش وقت مش بتنبه. */
    fun nextDue(c: Context, from: Long = System.currentTimeMillis()): Pair<Todo, Long>? =
        TodoStore.load(c)
            .filter { !it.done && it.time != null }
            .mapNotNull { t -> t.nextDueAfter(from)?.let { t to it } }
            .minByOrNull { it.second }

    /** بيظبط الألارم على أقرب معاد. بيتنادى بعد أي تعديل على المهام، وبعد كل تنبيه. */
    fun schedule(c: Context) {
        val app = c.applicationContext
        val am = app.getSystemService(AlarmManager::class.java) ?: return
        val pi = alarmIntent(app)
        val next = nextDue(app)
        if (next == null) {
            am.cancel(pi)
            return
        }
        // لو المعاد فات بلحظة، بنخليها بعد ثانيتين بدل ما تتجاهل
        val at = maxOf(next.second, System.currentTimeMillis() + 2_000L)
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        runCatching {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }.onFailure {
            runCatching { am.set(AlarmManager.RTC_WAKEUP, at, pi) }
        }
    }

    private fun alarmIntent(c: Context) = PendingIntent.getBroadcast(
        c, ALARM_REQ,
        Intent(c, ReminderReceiver::class.java).setAction(ACTION_DUE),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun ensureChannel(c: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = c.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Task reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Shows up when a task's time arrives"
            }
        )
    }

    fun notify(c: Context, t: Todo) {
        ensureChannel(c)
        val nm = c.getSystemService(NotificationManager::class.java) ?: return
        val open = PendingIntent.getActivity(
            c, 0,
            Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val done = PendingIntent.getBroadcast(
            c, t.id.hashCode(),
            Intent(c, ReminderReceiver::class.java).setAction(ACTION_DONE).putExtra("id", t.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val body = if (t.durationMin != null) "Now · ${durationLabel(t.durationMin)}" else "It's time"
        val n = NotificationCompat.Builder(c, CHANNEL_ID)
            .setSmallIcon(R.drawable.gt_mark)
            .setContentTitle("${t.emoji.ifBlank { "⏰" }} ${t.text}")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(open)
            .addAction(0, "Mark done", done)
            .build()
        runCatching { nm.notify(NOTIFY_BASE + (t.id.hashCode() and 0xFF), n) }
    }
}

/** بيتنادى من الألارم أو من BOOT_COMPLETED. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        when (intent.action) {
            Reminders.ACTION_DONE -> {
                val id = intent.getStringExtra("id")
                if (id != null) {
                    TodoStore.toggle(app, id)
                    TodoWidgetProvider.refresh(app)
                    TodoRepository.sync(app)
                }
            }
            Reminders.ACTION_DUE -> {
                val now = System.currentTimeMillis()
                TodoStore.load(app)
                    .filter { !it.done && it.time != null }
                    .forEach { t ->
                        val at = t.nextDueAfter(now - 60_000L) ?: return@forEach
                        if (at <= now) Reminders.notify(app, t)
                    }
            }
            else -> Unit // BOOT_COMPLETED وأي حاجة تانية: بنعيد الجدولة بس
        }
        Reminders.schedule(app)
    }
}

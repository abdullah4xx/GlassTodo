package com.abdullah.glasstodo

import android.app.PendingIntent
import android.util.Log
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb

class TodoWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, build(context)) }
        manager.notifyAppWidgetViewDataChanged(ids, R.id.list)
    }

    /** لما المستخدم يكبّر أو يصغّر الودجت، الحجم الجديد بيتطبّق فورًا. */
    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        id: Int,
        newOptions: android.os.Bundle,
    ) {
        val w = newOptions.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
        manager.updateAppWidget(id, build(context.applicationContext, w))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        // أفعال تغيير الحالة بقت في TaskActionReceiver (مش exported)،
        // فمفيش حاجة هنا غير تحديثات النظام للودجت.
    }

    companion object {
        const val ACTION_TOGGLE = "com.abdullah.glasstodo.TOGGLE"

        fun refresh(context: Context) {
            val app = context.applicationContext
            val m = AppWidgetManager.getInstance(app)
            val ids = m.getAppWidgetIds(ComponentName(app, TodoWidgetProvider::class.java))
            if (ids.isEmpty()) return
            ids.forEach { id ->
                val opts = m.getAppWidgetOptions(id)
                val w = opts.getInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
                m.updateAppWidget(id, build(app, w))
            }
            m.notifyAppWidgetViewDataChanged(ids, R.id.list)
            scheduleNextFlip(app)
        }

        /**
         * الصف بيتحول أحمر قبل معاده بساعة، وبيبقى متأخر في معاده. الودجت مش بيترسم
         * لوحده، فبنحط منبّه على أقرب لحظة من الاتنين — عشان اللون يتغير قرب المعاد
         * نفسه مش عند أول حاجة تانية تعيد رسم الودجت.
         */
        fun scheduleNextFlip(c: Context) {
            val now = System.currentTimeMillis()
            val next = TodoStore.load(c)
                .filter { !it.done && it.dueMillis() != null }
                .flatMap { t -> listOf(t.dueMillis()!! - 60L * 60 * 1000, t.dueMillis()!!) }
                .filter { it > now }
                .minOrNull() ?: return
            val am = c.getSystemService(Context.ALARM_SERVICE) as? android.app.AlarmManager ?: return
            val pi = PendingIntent.getBroadcast(
                c, 78,
                Intent(c, TaskActionReceiver::class.java).setAction(TaskActionReceiver.ACTION_TICK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            runCatching {
                if (android.os.Build.VERSION.SDK_INT >= 23) am.setExactAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, next + 500, pi)
                else am.setExact(android.app.AlarmManager.RTC_WAKEUP, next + 500, pi)
            }.onFailure { runCatching { am.set(android.app.AlarmManager.RTC_WAKEUP, next + 500, pi) } }
        }

        fun build(c: Context, widthDp: Int = 250): RemoteViews {
            // المهام المفتوحة، ومعاها اللي اتعلّمت خلصت من الودجت في الدقيقتين الأخيرتين
            // (عشان العلامة تبان)، وبعد الدقيقتين بتختفي من هنا وبتفضل خلصت في التطبيق
            val grace = WidgetDone.recent(c)
            val open = TodoStore.load(c).filter { !it.done || grace.contains(it.id) }
            // مهام النهاردة فوق الأول، والباقي بترتيبه العادي. اللي مش خلص واللي خلص
            // من الودجت في الدقيقتين بيتعاملوا بنفس القاعدة.
            val today = java.time.LocalDate.now().toString()
            val (dueToday, rest) = open.partition { it.dueDate == today }
            val items = dueToday + rest
            val p = paletteOf(TodoStore.theme(c))
            val rv = RemoteViews(c.packageName, R.layout.widget_todo)

            // الشفافية لازم تتعمل بـ setImageAlpha، الـ colorFilter لوحده بيتجاهل الألفا على بعض اللانشرات
            val argb = p.widget.toArgb()
            rv.setInt(R.id.bg, "setColorFilter", argb or (0xFF shl 24))
            val alpha = TodoStore.opacity(c)?.let { it * 255 / 100 } ?: ((argb ushr 24) and 0xFF)
            rv.setInt(R.id.bg, "setImageAlpha", alpha)
            // مفيش عدّاد كبير: القايمة بتاخد المساحة كلها
            // ٢×٢: نفس الودجت بس بهوامش أضيق وحشوة أقل، من غير ما يتغير أي حاجة في المحتوى
            if (widthDp < 200) {
                rv.setViewPadding(R.id.root, 0, 0, 0, 0)
                rv.setViewPadding(R.id.list, 10, 4, 8, 2)
            }
            rv.setTextColor(R.id.plus, p.text.toArgb())
            val empty = items.isEmpty()
            rv.setViewVisibility(R.id.list, if (empty) View.GONE else View.VISIBLE)
            rv.setViewVisibility(R.id.empty, if (empty) View.VISIBLE else View.GONE)
            if (empty) {
                rv.setTextColor(R.id.empty_title, p.text.toArgb())
                rv.setTextColor(R.id.empty_sub, p.sub.toArgb())
                rv.setInt(R.id.empty_ring, "setColorFilter", p.sub.toArgb())
            }

            // NEW_TASK: الودجت مش جوه تاسك التطبيق، ومن غير الفلاج ده اللانشر بيسيب النقرة
            // من غير ما يفتح حاجة على بعض الأجهزة. request code لوحده علشان ميلخبطش
            // مع أي PendingIntent تاني بنفس الـ Intent.
            // بيفتح التطبيق نفسه وبيطلب منه يفتح الكومبوزر، مش activity شفافة لوحدها:
            // الشفافة من ودجت بتتقفل على بعض الأجهزة (ColorOS بالذات) وده اللي كان بيخلي
            // الزرار "يقف". الباب واحد، والنافذة نافذة التطبيق.
            // الزرار بيدخل على التطبيق نفسه الأول (broadcast) والتطبيق هو اللي بيفتح
            // الكومبوزر. الاتنين بيروحوا لنفس المكان، بس الـbroadcast بيمشي على كل اللانشرات:
            // getActivity من ودجت كان بيقف على بعضها، ولما التطبيق بيبقى شغال في الخلفية
            // كان بيرجع لنفس الشاشة من غير ما يفتح حاجة.
            // الصف كله هو اللي بيتداس، والـ+ علامة على الشمال بس
            rv.setOnClickPendingIntent(
                R.id.head,
                PendingIntent.getBroadcast(
                    c, 42,
                    Intent(c, TaskActionReceiver::class.java).setAction(TaskActionReceiver.ACTION_ADD),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )

            // قائمة قابلة للسكرول
            val svc = Intent(c, TodoWidgetService::class.java)
            // الودجت الصغير بيقول للقايمة إنها ترسم صفوف مختصرة
            svc.putExtra("compact", widthDp < 200)
            svc.data = Uri.parse(svc.toUri(Intent.URI_INTENT_SCHEME))
            rv.setRemoteAdapter(R.id.list, svc)

            val template = PendingIntent.getBroadcast(
                c, 1,
                Intent(c, TaskActionReceiver::class.java).setAction(ACTION_TOGGLE),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            rv.setPendingIntentTemplate(R.id.list, template)
            return rv
        }
    }
}

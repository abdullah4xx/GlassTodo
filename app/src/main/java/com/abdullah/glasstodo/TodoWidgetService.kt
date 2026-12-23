package com.abdullah.glasstodo

import android.content.Context
import android.content.Intent
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StrikethroughSpan
import android.widget.RemoteViews
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViewsService
import androidx.compose.ui.graphics.toArgb

/**
 * لون نقطة التصنيف: من التصنيف نفسه اللي جاي من الويب (Categories)، مش خريطة
 * أسماء قديمة — أي تصنيف بيعمله هو بياخد لونه الصح، والمهمة من غير تصنيف
 * مالهاش نقطة خالص بدل ما تاخد رمادي ثابت.
 */
private fun tagColor(c: Context, tag: String): Int? {
    if (tag.isBlank()) return null
    val cat = Categories.load(c).firstOrNull { it.id == tag } ?: return null
    return runCatching { android.graphics.Color.parseColor(cat.color) }.getOrNull()
}

/**
 * صف واحد في الودجت. القايمة (RemoteViewsService) وشاشة المعاينة بيرسموا بنفس
 * الدالة دي، فالصورة اللي بتطلع من غير لانشر هي نفس الصف بالظبط.
 */
internal fun widgetRow(c: Context, t: Todo, palette: Palette, first: Boolean, compact: Boolean = false, today: Boolean = false): RemoteViews {
        val rv = RemoteViews(c.packageName, R.layout.widget_item)
        val done = t.done
        // علامة النهاردة: شريط رفيع بلون النص، بيختفي خالص لو المهمة مش النهاردة
        if (today) {
            rv.setViewVisibility(R.id.today_bar, View.VISIBLE)
            rv.setInt(R.id.today_bar, "setColorFilter", palette.text.toArgb())
        } else {
            rv.setViewVisibility(R.id.today_bar, View.GONE)
        }
        // دايرة رفيعة، والعلامة بتدخل بأنيميشن (ViewFlipper)
        rv.setInt(R.id.flip, "setDisplayedChild", if (done) 1 else 0)
        rv.setInt(R.id.c, "setColorFilter", (if (done) palette.sub else palette.text).toArgb())
        rv.setInt(R.id.ck, "setColorFilter", palette.text.toArgb())

        val s = SpannableString(t.text)
        if (done) s.setSpan(StrikethroughSpan(), 0, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        rv.setCharSequence(R.id.t, "setText", s)
        rv.setTextColor(R.id.t, (if (done) palette.sub else palette.text).toArgb())
        // أول مهمة أقوى شوية من الباقي (first جاي من اللي بينده)
        // ٢×٢: العنوان هو اللي بيفرق، فبنكبّره نسبةً للمساحة اللي فاضلة وبنسيب باقي التفاصيل
        rv.setTextViewTextSize(
            R.id.t,
            TypedValue.COMPLEX_UNIT_SP,
            when {
                compact -> 12.5f
                first -> 15.5f
                else -> 13.5f
            },
        )

        // نقطة لون التصنيف: بتختفي لو المهمة من غير تصنيف
        val dot = tagColor(c, t.tag)
        if (dot == null) {
            rv.setViewVisibility(R.id.dot, View.GONE)
        } else {
            rv.setViewVisibility(R.id.dot, View.VISIBLE)
            rv.setInt(R.id.dot, "setColorFilter", dot)
        }

        // العد التنازلي جوه الودجت: Chronometer بيعد لوحده جوه اللانشر (مش محتاج تحديث كل ثانية)،
        // وبعد ما الوقت يعدي بنبدله بـ"متأخر" أحمر في أول تحديث للودجت.
        val target = if (compact) null else t.dueMillis()
        when {
            target == null -> {
                rv.setViewVisibility(R.id.cd, View.GONE)
                rv.setViewVisibility(R.id.tm, View.GONE)
            }
            target > System.currentTimeMillis() -> {
                rv.setViewVisibility(R.id.cd, View.VISIBLE)
                // Chronometer بيعد من base بوحدات elapsedRealtime، مش من وقت حقيقي:
                // لو اديناه الـ epoch بيرسم رقم ضخم (499420:40:43) بدل العد التنازلي
                rv.setChronometer(
                    R.id.cd,
                    android.os.SystemClock.elapsedRealtime() + (target - System.currentTimeMillis()),
                    null,
                    true,
                )
                rv.setInt(R.id.cd, "setTextColor", palette.sub.toArgb())
                rv.setViewVisibility(R.id.tm, View.GONE)
            }
            else -> {
                rv.setViewVisibility(R.id.cd, View.GONE)
                rv.setViewVisibility(R.id.tm, View.VISIBLE)
                rv.setTextViewText(R.id.tm, OVERDUE)
                rv.setTextColor(R.id.tm, GtColors.overdueArgb)
            }
        }

        // قرب معادها (أقل من ساعة): الصف كله بيتحول أحمر شفاف، والنص بيفضل مقروء.
        // المتأخرة ليها علامتها لوحدها ("متأخر" بالأحمر)، فالحالتين مش شبه بعض.
        val due = if (compact) null else t.dueMillis()
        val soon = due != null && due > System.currentTimeMillis() && due - System.currentTimeMillis() < 60L * 60 * 1000
        if (soon) {
            rv.setInt(R.id.item, "setBackgroundResource", R.drawable.w_approaching)
        } else {
            rv.setInt(R.id.item, "setBackgroundResource", android.R.color.transparent)
        }

        rv.setOnClickFillInIntent(R.id.item, Intent().putExtra("id", t.id))
        return rv
}

class TodoWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        Factory(applicationContext, intent.getBooleanExtra("compact", false))

    private class Factory(private val c: Context, private val compact: Boolean) : RemoteViewsFactory {
        private var items: List<Todo> = emptyList()
        private var palette = paletteOf(ThemeType.TACTO)

        override fun onCreate() { onDataSetChanged() }

        override fun onDataSetChanged() {
            // نفس ترتيب الودجت: مهام النهاردة الأول، والباقي زي ما هو
            val grace = WidgetDone.recent(c)
            val open = TodoStore.load(c).filter { !it.done || grace.contains(it.id) }
            val today = java.time.LocalDate.now().toString()
            val (dueToday, rest) = open.partition { it.dueDate == today }
            items = dueToday + rest
            palette = paletteOf(TodoStore.theme(c))
        }

        override fun onDestroy() {}
        override fun getCount() = items.size
        override fun getViewAt(position: Int): RemoteViews {
            val t = items[position]
            return widgetRow(c, t, palette, position == 0, compact, today = t.dueDate == java.time.LocalDate.now().toString())
        }

        override fun getLoadingView(): RemoteViews? = null
        override fun getViewTypeCount() = 1
        override fun getItemId(position: Int) = items[position].id.hashCode().toLong()
        override fun hasStableIds() = true
    }
}

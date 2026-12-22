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

/** لون هادي لكل تصنيف */
private fun tagColor(tag: String): Int = when (tag) {
    "work" -> 0xFF7F9BC4.toInt()
    "shopping", "groceries" -> 0xFFC4A87F.toInt()
    "personal" -> 0xFFA98FC4.toInt()
    "home" -> 0xFF7FC4A8.toInt()
    else -> 0xFF5A5A60.toInt()
}

/**
 * صف واحد في الودجت. القايمة (RemoteViewsService) وشاشة المعاينة بيرسموا بنفس
 * الدالة دي، فالصورة اللي بتطلع من غير لانشر هي نفس الصف بالظبط.
 */
internal fun widgetRow(c: Context, t: Todo, palette: Palette, first: Boolean): RemoteViews {
        val rv = RemoteViews(c.packageName, R.layout.widget_item)
        val done = t.done
        // دايرة رفيعة، والعلامة بتدخل بأنيميشن (ViewFlipper)
        rv.setInt(R.id.flip, "setDisplayedChild", if (done) 1 else 0)
        rv.setInt(R.id.c, "setColorFilter", (if (done) palette.sub else palette.text).toArgb())
        rv.setInt(R.id.ck, "setColorFilter", palette.text.toArgb())

        val s = SpannableString(t.text)
        if (done) s.setSpan(StrikethroughSpan(), 0, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        rv.setCharSequence(R.id.t, "setText", s)
        rv.setTextColor(R.id.t, (if (done) palette.sub else palette.text).toArgb())
        // أول مهمة أقوى شوية من الباقي (first جاي من اللي بينده)
        rv.setTextViewTextSize(R.id.t, TypedValue.COMPLEX_UNIT_SP, if (first) 15.5f else 13.5f)

        // نقطة لون التصنيف
        rv.setInt(R.id.dot, "setColorFilter", tagColor(t.tag))

        // العد التنازلي جوه الودجت: Chronometer بيعد لوحده جوه اللانشر (مش محتاج تحديث كل ثانية)،
        // وبعد ما الوقت يعدي بنبدله بـ"متأخر" أحمر في أول تحديث للودجت.
        val target = t.dueMillis()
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

        rv.setOnClickFillInIntent(R.id.item, Intent().putExtra("id", t.id))
        return rv
}

class TodoWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = Factory(applicationContext)

    private class Factory(private val c: Context) : RemoteViewsFactory {
        private var items: List<Todo> = emptyList()
        private var palette = paletteOf(ThemeType.TACTO)

        override fun onCreate() { onDataSetChanged() }

        override fun onDataSetChanged() {
            items = TodoStore.load(c)
            palette = paletteOf(TodoStore.theme(c))
        }

        override fun onDestroy() {}
        override fun getCount() = items.size
        override fun getViewAt(position: Int): RemoteViews =
            widgetRow(c, items[position], palette, position == 0)

        override fun getLoadingView(): RemoteViews? = null
        override fun getViewTypeCount() = 1
        override fun getItemId(position: Int) = items[position].id.hashCode().toLong()
        override fun hasStableIds() = true
    }
}

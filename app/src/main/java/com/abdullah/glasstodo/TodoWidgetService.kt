package com.abdullah.glasstodo

import android.content.Context
import android.content.Intent
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StrikethroughSpan
import android.widget.RemoteViews
import android.util.Log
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
internal fun widgetRow(c: Context, t: Todo, palette: Palette, first: Boolean, compact: Boolean = false): RemoteViews {
        // ٢×٢: نفس الصف بس بتخطيط العنوان فيه سطرين، عشان العنوان الطويل بيتقص
        // على عرض ضيّق. باقي العناصر بنفس الـ id فكل النداءات تحت شغالة زي ما هي.
        val rv = RemoteViews(c.packageName, if (compact) R.layout.widget_item_compact else R.layout.widget_item)
        rv.setInt(
            R.id.item, "setLayoutDirection",
            if (LocalePrefs.isArabic(c)) android.view.View.LAYOUT_DIRECTION_RTL else android.view.View.LAYOUT_DIRECTION_LTR,
        )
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
        // ٢×٢: العنوان هو اللي بيفرق، فبنكبّره نسبةً للمساحة اللي فاضلة وبنسيب باقي التفاصيل
        rv.setTextViewTextSize(
            R.id.t,
            TypedValue.COMPLEX_UNIT_SP,
            when {
                compact -> 12f
                first -> 15.5f
                else -> 13.5f
            },
        )

        // نقطة لون التصنيف: بتختفي لو المهمة من غير تصنيف
        val dot = tagColor(c, t.tag)
        // ٢×٢: النقطة الزينة بتاخد ١٢dp من عرض العنوان، والعنوان هناك أولى بيها
        if (dot == null || compact) {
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
                rv.setTextViewText(R.id.tm, LocalePrefs.localized(c).getString(R.string.countdown_overdue))
                rv.setTextColor(R.id.tm, GtColors.overdueArgb)
            }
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
            // نفس الفلتر اللي الـRemoteViews بيستخدمه. القايمة دي هي اللي اللانشر بيرسمها
            // فعلًا، فمن غير الفلتر هنا المهمة اللي خلصت كانت بتفضل على الشاشة مهما حصل
            // في [TodoWidgetProvider.build].
            items = WidgetDone.visible(c)
            palette = paletteOf(TodoStore.theme(c))
            Log.i("GlassTodoWidget", "collection rows=${items.size}")
        }

        override fun onDestroy() {}
        override fun getCount() = items.size
        override fun getViewAt(position: Int): RemoteViews =
            widgetRow(c, items[position], palette, position == 0, compact)

        override fun getLoadingView(): RemoteViews? = null
        override fun getViewTypeCount() = 1
        override fun getItemId(position: Int) = items[position].id.hashCode().toLong()
        override fun hasStableIds() = true
    }
}

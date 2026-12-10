package com.abdullah.glasstodo

import android.content.Context
import android.content.Intent
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StrikethroughSpan
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import androidx.compose.ui.graphics.toArgb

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
        override fun getViewAt(position: Int): RemoteViews {
            val t = items[position]
            val rv = RemoteViews(c.packageName, R.layout.widget_item)
            rv.setTextViewText(R.id.c, t.emoji.ifBlank { if (t.done) "●" else "○" })
            rv.setTextColor(R.id.c, (if (t.done) palette.sub else palette.text).toArgb())

            val s = SpannableString(t.text)
            if (t.done) s.setSpan(StrikethroughSpan(), 0, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            rv.setCharSequence(R.id.t, "setText", s)
            rv.setTextColor(R.id.t, (if (t.done) palette.sub else palette.text).toArgb())

            rv.setOnClickFillInIntent(R.id.item, Intent().putExtra("id", t.id))
            return rv
        }

        override fun getLoadingView(): RemoteViews? = null
        override fun getViewTypeCount() = 1
        override fun getItemId(position: Int) = items[position].id.hashCode().toLong()
        override fun hasStableIds() = true
    }
}

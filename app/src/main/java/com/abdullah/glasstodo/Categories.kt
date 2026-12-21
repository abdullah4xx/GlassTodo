package com.abdullah.glasstodo

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/**
 * تصنيف زي ما الـ Worker بيبعته: المعرّف هو نفس القيمة اللي بتتحفظ في Todo.tag،
 * والاسم واللون والأيقونة بيتم إدارتهم من صفحة الويب.
 */
data class Category(
    val id: String,
    val name: String,
    val color: String = "#8E8B84",
    val icon: String = "",
    val position: Int = 0,
)

/**
 * التصنيفات بقت بتتظبط من صفحة الويب، والتطبيق بياخد نسخة منها مع كل مزامنة
 * ويحفظها في نفس الـ prefs، فوقتها الشيبس واللستات بتعرض نفس اللي على السيرفر.
 * لو لسه محصلش مزامنة (أو السيرفر قديم ومفيهوش /categories) بنرجع للتصنيفات القديمة.
 */
object Categories {
    private const val PREFS = "todo_prefs"
    private const val KEY = "categories"

    val defaults = listOf(
        Category("work", "Work", "#7C9CF5", "💼", 0),
        Category("shopping", "Shopping", "#E0A458", "🛒", 1),
        Category("personal", "Personal", "#A98BF0", "🙂", 2),
        Category("groceries", "Groceries", "#7FC8A9", "🥛", 3),
    )

    /** آخر قايمة اتقرت من الـ prefs أو من السيرفر — بتستخدمها الـ composables. */
    var items by mutableStateOf<List<Category>>(emptyList())
        private set

    fun load(c: Context): List<Category> {
        val raw = c.getSharedPreferences(PREFS, 0).getString(KEY, "") ?: ""
        if (raw.isBlank()) return defaults
        return runCatching {
            val a = JSONArray(raw)
            List(a.length()) { i ->
                val o = a.getJSONObject(i)
                Category(
                    id = o.getString("id"),
                    name = o.optString("name", o.getString("id")),
                    color = o.optString("color", "#8E8B84"),
                    icon = o.optString("icon", ""),
                    position = o.optInt("position", i),
                )
            }.sortedBy { it.position }
        }.getOrDefault(defaults)
    }

    fun save(c: Context, list: List<Category>) {
        if (list.isEmpty()) return
        val a = JSONArray()
        list.sortedBy { it.position }.forEach { cat ->
            a.put(
                JSONObject()
                    .put("id", cat.id).put("name", cat.name)
                    .put("color", cat.color).put("icon", cat.icon).put("position", cat.position)
            )
        }
        c.getSharedPreferences(PREFS, 0).edit().putString(KEY, a.toString()).apply()
        items = list.sortedBy { it.position }
    }

    /** بيقرا من الـ prefs في الذاكرة — بيتنادى في أول التطبيق وبعد كل مزامنة. */
    fun refresh(c: Context) {
        items = load(c)
    }

    /** التحويل من رد الـ Worker (GET /categories) لقايمة التطبيق. */
    fun parse(json: String): List<Category> = runCatching {
        val a = JSONArray(json)
        List(a.length()) { i ->
            val o = a.getJSONObject(i)
            Category(
                id = o.getString("id"),
                name = o.optString("name", o.getString("id")),
                color = o.optString("color", "#8E8B84"),
                icon = o.optString("icon", ""),
                position = o.optInt("position", i),
            )
        }.sortedBy { it.position }
    }.getOrDefault(emptyList())
}

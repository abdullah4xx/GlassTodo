package com.abdullah.glasstodo

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class Todo(val id: Long, val text: String, val done: Boolean)

object TodoStore {
    private const val PREFS = "todo_prefs"

    fun load(c: Context): List<Todo> {
        val s = c.getSharedPreferences(PREFS, 0).getString("items", "[]") ?: "[]"
        val a = JSONArray(s)
        return List(a.length()) {
            val o = a.getJSONObject(it)
            Todo(o.getLong("id"), o.getString("text"), o.getBoolean("done"))
        }
    }

    fun save(c: Context, list: List<Todo>) {
        val a = JSONArray()
        list.forEach {
            a.put(JSONObject().put("id", it.id).put("text", it.text).put("done", it.done))
        }
        c.getSharedPreferences(PREFS, 0).edit().putString("items", a.toString()).apply()
    }

    fun toggle(c: Context, id: Long) =
        save(c, load(c).map { if (it.id == id) it.copy(done = !it.done) else it })

    fun theme(c: Context): ThemeType =
        runCatching { ThemeType.valueOf(c.getSharedPreferences(PREFS, 0).getString("theme", "GLASS")!!) }
            .getOrDefault(ThemeType.GLASS)

    fun setTheme(c: Context, t: ThemeType) =
        c.getSharedPreferences(PREFS, 0).edit().putString("theme", t.name).apply()

    /** مستوى عتامة خلفية الودجت 0..100، أو null = الافتراضي حسب الثيم */
    fun opacity(c: Context): Int? {
        val v = c.getSharedPreferences(PREFS, 0).getInt("opacity", -1)
        return if (v < 0) null else v
    }

    fun setOpacity(c: Context, v: Int?) {
        val e = c.getSharedPreferences(PREFS, 0).edit()
        if (v == null) e.remove("opacity") else e.putInt("opacity", v.coerceIn(0, 100))
        e.apply()
    }
}

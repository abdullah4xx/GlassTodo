package com.abdullah.glasstodo

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object TodoStore {
    private const val PREFS = "todo_prefs"
    private val lock = Any()

    /** كل العناصر بما فيها المحذوفة (tombstones). للمزامنة بس. */
    fun loadAll(c: Context): List<Todo> {
        val s = c.getSharedPreferences(PREFS, 0).getString("items", "[]") ?: "[]"
        val a = JSONArray(s)
        return List(a.length()) {
            val o = a.getJSONObject(it)
            val id = o.get("id").toString() // الأرقام القديمة بتتحول لنص
            Todo(
                id = id,
                text = o.getString("text"),
                done = o.getBoolean("done"),
                updatedAt = o.optLong("updatedAt", 0L),
                deleted = o.optBoolean("deleted", false),
                createdAt = o.optLong("createdAt", id.toLongOrNull() ?: 0L),
                dueDate = if (o.isNull("dueDate")) null else o.optString("dueDate").ifBlank { null },
                tag = o.optString("tag", ""),
                emoji = o.optString("emoji", ""),
                time = if (o.isNull("time")) null else o.optString("time").ifBlank { null },
                durationMin = if (o.isNull("durationMin")) null else o.optInt("durationMin", 0).takeIf { it > 0 },
                allDay = o.optBoolean("allDay", false),
                endDate = if (o.isNull("endDate")) null else o.optString("endDate").ifBlank { null },
                repeat = if (o.isNull("repeat")) null else o.optString("repeat").ifBlank { null },
                priority = o.optInt("priority", 0),
                doneOn = o.optString("doneOn", ""),
                doneAt = o.optLong("doneAt", 0L),
                postponed = o.optInt("postponed", 0),
            )
        }
    }

    fun saveAll(c: Context, list: List<Todo>) {
        val a = JSONArray()
        list.forEach {
            a.put(
                JSONObject().put("id", it.id).put("text", it.text).put("done", it.done)
                    .put("updatedAt", it.updatedAt).put("deleted", it.deleted)
                    .put("createdAt", it.createdAt)
                    .put("dueDate", it.dueDate ?: JSONObject.NULL)
                    .put("tag", it.tag).put("emoji", it.emoji)
                    .put("time", it.time ?: JSONObject.NULL)
                    .put("durationMin", it.durationMin ?: JSONObject.NULL)
                    .put("allDay", it.allDay)
                    .put("endDate", it.endDate ?: JSONObject.NULL)
                    .put("repeat", it.repeat ?: JSONObject.NULL)
                    .put("priority", it.priority)
                    .put("doneOn", it.doneOn)
                    .put("doneAt", it.doneAt)
                    .put("postponed", it.postponed)
            )
        }
        c.getSharedPreferences(PREFS, 0).edit().putString("items", a.toString()).apply()
    }

    /** اللي بيظهر في الشاشة والودجت: من غير المحذوف. */
    fun load(c: Context): List<Todo> = loadAll(c).filter { !it.deleted }

    /**
     * بتاخد القايمة الظاهرة بعد التعديل وتقارنها بالمخزن:
     * الجديد أو المتغير بياخد updatedAt = دلوقتي، واللي اختفى بيتحول tombstone.
     */
    fun save(c: Context, list: List<Todo>) = synchronized(lock) {
        val now = System.currentTimeMillis()
        val old = loadAll(c).associateBy { it.id }
        val kept = list.map { t ->
            val o = old[t.id]
            when {
                o == null -> t.copy(updatedAt = now, createdAt = if (t.createdAt == 0L) now else t.createdAt, deleted = false)
                o.deleted || o.text != t.text || o.done != t.done ||
                    o.dueDate != t.dueDate || o.tag != t.tag || o.emoji != t.emoji || o.time != t.time ||
                    o.durationMin != t.durationMin || o.repeat != t.repeat || o.priority != t.priority || o.doneOn != t.doneOn || o.doneAt != t.doneAt || o.postponed != t.postponed ||
                    o.allDay != t.allDay || o.endDate != t.endDate ->
                    t.copy(updatedAt = now, createdAt = o.createdAt, deleted = false)
                else -> o
            }
        }
        val ids = list.map { it.id }.toSet()
        val tombstones = old.values.filter { it.id !in ids }
            .map { if (it.deleted) it else it.copy(deleted = true, updatedAt = now) }
        saveAll(c, kept + tombstones)
        // اللي اتغيّر فعلًا بيتسجل، والباقي زي ما هو
        val changed = kept.filter { t -> old[t.id]?.let { o -> o !== t } ?: true }.map { it.id } +
            tombstones.map { it.id }
        if (changed.isNotEmpty()) writeDirty(c, dirty(c) + changed)
    }

    /**
     * العناصر اللي اتغيرت محليًا ولسه ما وصلتش للسيرفر. الدمج بيعتمد عليها بدل الساعة:
     * لو السيرفر ساعته متقدمة أو ردّه قديم، التغيير المحلي بيفضل هو اللي باين.
     */
    fun dirty(c: Context): Set<String> =
        c.getSharedPreferences(PREFS, 0).getString("dirty", "")?.split(',')
            ?.filter { it.isNotBlank() }?.toSet() ?: emptySet()

    private fun writeDirty(c: Context, ids: Set<String>) =
        c.getSharedPreferences(PREFS, 0).edit().putString("dirty", ids.joinToString(",")).apply()

    fun clearDirty(c: Context, ids: Collection<String>) {
        if (ids.isEmpty()) return
        writeDirty(c, dirty(c) - ids.toSet())
    }

    fun toggle(c: Context, id: String) =
        save(c, load(c).map { if (it.id == id) it.copy(done = !it.done) else it })

    /** المزامنة بتستخدم نفس القفل علشان متتداخلش مع تعديل من الواجهة. */
    fun <T> locked(block: () -> T): T = synchronized(lock) { block() }

    /** الثيم الافتراضي دلوقتي TACTO. مرة واحدة بس بنحوّل أي ثيم قديم محفوظ ليه. */
    fun theme(c: Context): ThemeType {
        val p = c.getSharedPreferences(PREFS, 0)
        if (!p.getBoolean("theme_v2", false)) {
            p.edit().putString("theme", ThemeType.TACTO.name).putBoolean("theme_v2", true).apply()
        }
        return runCatching { ThemeType.valueOf(p.getString("theme", "TACTO")!!) }
            .getOrDefault(ThemeType.TACTO)
    }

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

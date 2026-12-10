package com.abdullah.glasstodo

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import org.json.JSONArray
import org.json.JSONObject
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Keeps the local SharedPreferences list (TodoStore) as the offline cache
 * and syncs it with the REST API (GET /todos, POST /todos).
 * Merge rule: per id, the item with the larger updatedAt wins; ties go to the server.
 */
/** حالة المزامنة اللي بتظهر في الهوم: بتزامن؟ آخر نجاح؟ آخر خطأ؟ متظبطة؟ */
data class SyncStatus(
    val syncing: Boolean = false,
    val lastOk: Long = 0L,
    val error: String? = null,
    val configured: Boolean = true,
)

object TodoRepository {
    private const val SYNC_PREFS = "sync_prefs"
    var status by mutableStateOf(SyncStatus())
        private set

    /** بتحمّل آخر حالة محفوظة (آخر نجاح وآخر خطأ) من الـ prefs. */
    fun loadStatus(c: Context) {
        val p = c.getSharedPreferences(SYNC_PREFS, 0)
        status = SyncStatus(
            syncing = false,
            lastOk = p.getLong("last_ok", 0L),
            error = p.getString("last_err", null),
            configured = isConfigured(c),
        )
    }

    private fun explain(e: Throwable): String = when {
        e is HttpException && e.code == 401 -> "Wrong token (401)"
        e is HttpException && e.code == 404 -> "Wrong URL (404)"
        e is HttpException -> "Server error (${e.code})"
        e is java.net.UnknownHostException -> "No internet or wrong URL"
        e is java.net.SocketTimeoutException -> "Timed out"
        e is org.json.JSONException -> "Unexpected reply, check the URL"
        else -> "Could not connect"
    }

    private class HttpException(val code: Int) : java.io.IOException("HTTP $code")
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    fun baseUrl(c: Context): String =
        c.getSharedPreferences(SYNC_PREFS, 0).getString("url", "")!!.trim().trimEnd('/')

    fun token(c: Context): String =
        c.getSharedPreferences(SYNC_PREFS, 0).getString("token", "")!!.trim()

    fun isConfigured(c: Context) = baseUrl(c).startsWith("https://") && token(c).isNotEmpty()

    fun saveConfig(c: Context, url: String, token: String) {
        c.getSharedPreferences(SYNC_PREFS, 0).edit()
            .putString("url", url.trim()).putString("token", token.trim()).apply()
        status = status.copy(configured = isConfigured(c), error = null)
    }

    /** onDone بيتنادى على الـ main thread، نجحت المزامنة أو فشلت (الكاش المحلي بيفضل شغال). */
    /** نفس المزامنة بس متزامنة، للـ WorkManager (بيشتغل على ثريد مش الـ main). */
    fun syncBlocking(c: Context): Boolean {
        if (!isConfigured(c)) return false
        val res = runCatching { TodoStore.locked { doSync(c) } }
        val now = System.currentTimeMillis()
        val p = c.getSharedPreferences(SYNC_PREFS, 0)
        if (res.isSuccess) p.edit().putLong("last_ok", now).remove("last_err").apply()
        else p.edit().putString("last_err", explain(res.exceptionOrNull()!!)).apply()
        TodoWidgetProvider.refresh(c)
        return res.isSuccess
    }

    fun sync(context: Context, onDone: (Boolean) -> Unit = {}) {
        val c = context.applicationContext
        if (!isConfigured(c)) {
            main.post {
                status = status.copy(syncing = false, configured = false, error = null)
                onDone(false)
            }
            return
        }
        main.post { status = status.copy(syncing = true, configured = true) }
        io.execute {
            val res = runCatching { doSync(c) }
            val now = System.currentTimeMillis()
            val p = c.getSharedPreferences(SYNC_PREFS, 0)
            if (res.isSuccess) p.edit().putLong("last_ok", now).remove("last_err").apply()
            else p.edit().putString("last_err", explain(res.exceptionOrNull()!!)).apply()
            main.post {
                status = SyncStatus(
                    syncing = false,
                    lastOk = p.getLong("last_ok", 0L),
                    error = p.getString("last_err", null),
                    configured = true,
                )
                TodoWidgetProvider.refresh(c)
                onDone(res.isSuccess)
            }
        }
    }

    private fun doSync(c: Context) {
        val remote = parseList(request(c, "GET", "/todos", null))
        val remoteById = remote.associateBy { it.id }

        // دمج + كتابة تحت نفس القفل بتاع TodoStore
        val toPush = TodoStore.locked {
            val local = TodoStore.loadAll(c)
            val localById = local.associateBy { it.id }
            val merged = HashMap<String, Todo>()
            val push = ArrayList<Todo>()
            (localById.keys + remoteById.keys).forEach { id ->
                val l = localById[id]
                val r = remoteById[id]
                when {
                    l == null -> merged[id] = r!!
                    r == null -> { merged[id] = l; push.add(l) }
                    l.updatedAt > r.updatedAt -> { merged[id] = l; push.add(l) }
                    else -> merged[id] = r
                }
            }
            // الأحدث فوق، وبنشيل الـ tombstones اللي السيرفر عارفها فعلًا
            val result = merged.values
                .filter { !(it.deleted && remoteById[it.id]?.deleted == true) }
                .sortedByDescending { it.createdAt }
            TodoStore.saveAll(c, result)
            push
        }

        for (t in toPush) {
            val body = JSONObject().put("id", t.id).put("text", t.text).put("done", t.done)
                .put("deleted", t.deleted).put("updatedAt", t.updatedAt).put("createdAt", t.createdAt)
                .put("dueDate", t.dueDate ?: JSONObject.NULL).put("tag", t.tag).put("emoji", t.emoji)
            request(c, "POST", "/todos", body.toString())
        }

        // بعد ما السيرفر استلم الـ tombstones نمسحها من الكاش
        if (toPush.any { it.deleted }) {
            TodoStore.locked {
                val pushedDeleted = toPush.filter { it.deleted }.map { it.id }.toSet()
                TodoStore.saveAll(c, TodoStore.loadAll(c).filter { !(it.deleted && it.id in pushedDeleted) })
            }
        }
    }

    private fun parseList(json: String): List<Todo> {
        val a = JSONArray(json)
        return List(a.length()) {
            val o = a.getJSONObject(it)
            Todo(
                id = o.getString("id"),
                text = o.getString("text"),
                done = o.getBoolean("done"),
                updatedAt = o.getLong("updatedAt"),
                deleted = o.optBoolean("deleted", false),
                createdAt = o.optLong("createdAt", 0L),
                dueDate = if (o.isNull("dueDate")) null else o.optString("dueDate").ifBlank { null },
                tag = o.optString("tag", ""),
                emoji = o.optString("emoji", ""),
            )
        }
    }

    private fun request(c: Context, method: String, path: String, body: String?): String {
        val conn = URL(baseUrl(c) + path).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            conn.setRequestProperty("Authorization", "Bearer " + token(c))
            conn.setRequestProperty("Accept", "application/json")
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            if (code !in 200..299) throw HttpException(code)
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}

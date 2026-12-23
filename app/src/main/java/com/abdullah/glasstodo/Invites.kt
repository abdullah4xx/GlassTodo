package com.abdullah.glasstodo

import android.content.Context
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import org.json.JSONArray
import org.json.JSONObject

/**
 * أكواد الدعوة، بنفس موديل Futurity: الكود بيتعمل مرة واحدة، بيتعرض مرة واحدة،
 * والسيرفر مش بيحتفظ بيه غير مبصوم. القسم ده لصاحب الحساب بس، والحكم على السيرفر
 * مش هنا: كل نداء بيرجع 403 لأي حساب تاني، حتى لو الواجهة اتعرضت.
 */
object Invites {

    /** نفس قاعدة Futurity: اسم الحساب بيبدأ بـ abdullah. */
    private const val OWNER_PREFIX = "abdullah"

    fun isOwner(c: Context): Boolean =
        TodoRepository.savedUser(c).trim().lowercase().startsWith(OWNER_PREFIX)

    data class Row(
        val id: String,
        val hint: String,
        val note: String,
        val uses: Int,
        val maxUses: Int,
        val usedBy: String?,
        val expiresAt: Long?,
        val revokedAt: Long?,
    ) {
        val open: Boolean
            get() = revokedAt == null && uses < maxUses && (expiresAt == null || expiresAt > System.currentTimeMillis())
    }

    data class Fresh(val id: String, val code: String, val expiresAt: Long?)

    private val io = Executors.newSingleThreadExecutor()

    /** رابط الدعوة: شايل الكود نفسه، والسيرفر بيقراه في صفحة /join. */
    fun joinUrl(c: Context, code: String): String =
        TodoRepository.baseUrl(c).trimEnd('/') + "/join/" + code

    private fun call(c: Context, method: String, path: String, body: String?): String {
        val conn = URL(TodoRepository.baseUrl(c).trimEnd('/') + path).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 30_000
            conn.readTimeout = 45_000
            conn.setRequestProperty("Authorization", "Bearer " + TodoRepository.token(c))
            conn.setRequestProperty("Accept", "application/json")
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) throw java.io.IOException("HTTP $code")
            return text
        } finally {
            conn.disconnect()
        }
    }

    fun list(c: Context, onDone: (List<Row>?, Throwable?) -> Unit) {
        io.execute {
            try {
                val arr = JSONObject(call(c, "GET", "/admin/invites", null)).optJSONArray("invites") ?: JSONArray()
                val rows = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    Row(
                        id = o.optString("id"),
                        hint = o.optString("hint"),
                        note = o.optString("note"),
                        uses = o.optInt("uses"),
                        maxUses = o.optInt("maxUses", 1),
                        usedBy = if (o.isNull("usedBy")) null else o.optString("usedBy"),
                        expiresAt = if (o.isNull("expiresAt")) null else o.optLong("expiresAt"),
                        revokedAt = if (o.isNull("revokedAt")) null else o.optLong("revokedAt"),
                    )
                }
                onDone(rows, null)
            } catch (e: Throwable) {
                onDone(null, e)
            }
        }
    }

    fun create(c: Context, onDone: (List<Fresh>?, Throwable?) -> Unit) {
        io.execute {
            try {
                val body = JSONObject().put("count", 1).put("expiresInDays", 30).toString()
                val arr = JSONObject(call(c, "POST", "/admin/invites", body)).optJSONArray("invites") ?: JSONArray()
                val out = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    Fresh(o.optString("id"), o.optString("code"), if (o.isNull("expiresAt")) null else o.optLong("expiresAt"))
                }
                onDone(out, null)
            } catch (e: Throwable) {
                onDone(null, e)
            }
        }
    }

    fun revoke(c: Context, id: String, onDone: (Boolean) -> Unit) {
        io.execute {
            val ok = try {
                call(c, "DELETE", "/admin/invites/" + android.net.Uri.encode(id), null)
                true
            } catch (e: Throwable) {
                false
            }
            onDone(ok)
        }
    }
}

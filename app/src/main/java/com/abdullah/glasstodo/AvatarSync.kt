package com.abdullah.glasstodo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.io.ByteArrayOutputStream

/**
 * صورة البروفايل بقت على السيرفر، مش على الجهاز لوحده.
 *
 * السيرفر هو المصدر: نفس الصف اللي بيستخدمه الويب (avatars). التطبيق بيقصّر
 * الصورة على ٥١٢ بكسل ويحوّلها JPEG قبل الرفع، وبيوصل النسبة من البايتات اللي
 * اتبعتت فعلًا، واللي على الويب بيظهر في نفس اللحظة.
 *
 * العقد (نفس اللي الويب بيستخدمه):
 *   PUT    /profile/avatar  {"data":"<base64>","mime":"image/jpeg"}
 *   GET    /profile/avatar  bytes + X-GT-Avatar-Updated
 *   DELETE /profile/avatar  204
 */
object AvatarSync {
    private const val PREFS = "profile_prefs"
    private const val KEY_STAMP = "avatar_stamp"
    private const val MAX_BYTES = 400 * 1024

    private val io = Executors.newSingleThreadExecutor()

    /** حالة الرفع: نسبة حقيقية من البايتات، ورسالة خطأ لو فشل. */
    data class Upload(val percent: Int? = null, val done: Boolean = false, val error: String? = null)

    var upload by mutableStateOf<Upload?>(null)
        private set

    private fun file(c: Context) = File(c.filesDir, "avatar.jpg")

    fun path(c: Context): String? {
        val f = file(c)
        return if (f.exists() && f.length() > 0) f.absolutePath else null
    }

    /** آخر رقم تحديث جاي من السيرفر، بنقارنه عشان نعرف نجيب الصورة من جديد. */
    private fun stamp(c: Context): String = c.getSharedPreferences(PREFS, 0).getString(KEY_STAMP, "") ?: ""

    /** بيقصّر الصورة لمربع ٥١٢ ويحوّلها JPEG — نفس اللي الويب بيعمله. */
    private fun prepare(c: Context, uri: Uri): ByteArray? = runCatching {
        val input = c.contentResolver.openInputStream(uri) ?: return null
        val bmp = input.use { BitmapFactory.decodeStream(it) } ?: return null
        val side = minOf(bmp.width, bmp.height)
        val square = Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side)
        val small = Bitmap.createScaledBitmap(square, 512, 512, true)
        var quality = 88
        var bytes = ByteArrayOutputStream().also { small.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()
        // لو لسه فوق الحد بننزّل الجودة لحد ما تدخل
        while (bytes.size > MAX_BYTES && quality > 40) {
            quality -= 12
            bytes = ByteArrayOutputStream().also { small.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()
        }
        bytes
    }.getOrNull()

    /** بيحفظ الصورة محليًا (كاش للعرض السريع) وبعدين يرفعها. */
    fun set(c: Context, uri: Uri) {
        val app = c.applicationContext
        val bytes = prepare(app, uri)
        if (bytes == null) {
            upload = Upload(error = Str.of(R.string.err_photo_unreadable))
            return
        }
        file(app).writeBytes(bytes)
        upload = Upload(percent = 0)
        io.execute {
            val base = TodoRepository.baseUrl(app)
            val token = TodoRepository.token(app)
            val conn = runCatching { (URL("$base/profile/avatar").openConnection() as HttpURLConnection) }.getOrNull()
            if (conn == null) {
                upload = Upload(error = Str.of(R.string.err_photo_offline))
                return@execute
            }
            try {
                conn.requestMethod = "PUT"
                conn.doOutput = true
                conn.connectTimeout = 15_000
                conn.readTimeout = 30_000
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                if (token.isNotBlank()) conn.setRequestProperty("Authorization", "Bearer $token")
                val payload = org.json.JSONObject()
                    .put("data", Base64.encodeToString(bytes, Base64.NO_WRAP))
                    .put("mime", "image/jpeg")
                    .toString().toByteArray(Charsets.UTF_8)
                conn.setFixedLengthStreamingMode(payload.size)
                conn.outputStream.use { out ->
                    var sent = 0
                    var lastPct = -1
                    var off = 0
                    val chunk = 8 * 1024
                    while (off < payload.size) {
                        val n = minOf(chunk, payload.size - off)
                        out.write(payload, off, n)
                        off += n
                        sent += n
                        val pct = (sent * 100) / payload.size
                        if (pct != lastPct) {
                            lastPct = pct
                            upload = Upload(percent = pct)
                        }
                    }
                    out.flush()
                }
                val code = conn.responseCode
                val txt = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() } ?: ""
                if (code in 200..299) {
                    val stamp = runCatching { org.json.JSONObject(txt).optLong("updatedAt", 0L) }.getOrDefault(0L)
                    app.getSharedPreferences(PREFS, 0).edit().putString(KEY_STAMP, stamp.toString()).apply()
                    upload = Upload(percent = 100, done = true)
                } else {
                    upload = Upload(error = when {
                        code == 413 -> Str.of(R.string.err_photo_big)
                        code == 400 -> Str.of(R.string.err_photo_format)
                        else -> Str.of(R.string.err_photo_http, code)
                    })
                }
            } catch (e: Throwable) {
                upload = Upload(error = e.message ?: Str.of(R.string.err_photo_failed))
            } finally {
                conn.disconnect()
            }
        }
    }

    fun clear(c: Context) {
        val app = c.applicationContext
        runCatching { file(app).delete() }
        upload = null
        io.execute {
            runCatching {
                val conn = (URL("${TodoRepository.baseUrl(app)}/profile/avatar").openConnection() as HttpURLConnection).apply {
                    requestMethod = "DELETE"
                    connectTimeout = 15_000
                    readTimeout = 20_000
                    val tk = TodoRepository.token(app)
                    if (tk.isNotBlank()) setRequestProperty("Authorization", "Bearer $tk")
                }
                conn.responseCode
                conn.disconnect()
            }
        }
    }

    /**
     * بيجيب الصورة من السيرفر لو اتغيّرت. بيتنادى مع كل مزامنة، فصورة الويب
     * بتظهر في التطبيق من غير ما هو يعمل حاجة.
     */
    fun pull(c: Context) {
        val app = c.applicationContext
        io.execute {
            runCatching {
                val conn = (URL("${TodoRepository.baseUrl(app)}/profile/avatar").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 15_000
                    readTimeout = 20_000
                    val tk = TodoRepository.token(app)
                    if (tk.isNotBlank()) setRequestProperty("Authorization", "Bearer $tk")
                }
                val code = conn.responseCode
                if (code == 200) {
                    val remote = conn.getHeaderField("X-GT-Avatar-Updated").orEmpty()
                    if (remote.isNotBlank() && remote != stamp(app)) {
                        val bytes = conn.inputStream.use { it.readBytes() }
                        if (bytes.isNotEmpty()) {
                            file(app).writeBytes(bytes)
                            app.getSharedPreferences(PREFS, 0).edit().putString(KEY_STAMP, remote).apply()
                        }
                    }
                } else if (code == 404) {
                    runCatching { file(app).delete() }
                }
                conn.disconnect()
            }
        }
    }
}

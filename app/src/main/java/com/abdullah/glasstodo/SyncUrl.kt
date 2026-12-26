package com.abdullah.glasstodo

import java.net.URI

/**
 * سبب الرفض كنوع، مش كنص جاهز. النص بيتبني في الواجهة من الموارد، والمنطق
 * بيفضل قابل للاختبار من غير أندرويد: الاختبارات القديمة كانت بتقارن نص جاي
 * من الموارد، وده بيبقى فاضي في اختبار JVM فبتفشل من غير ما يكون فيه عيب.
 */
enum class UrlReason { EMPTY, TOO_LONG, HTTP, HTTPS_START, CHARS, USERINFO, NO_HOST, HOST_SHORT, PORT, PATH }

/** نتيجة تنضيف رابط المزامنة: إما رابط نضيف جاهز، أو سبب الرفض. */
sealed class UrlCheck {
    data class Ok(val base: String) : UrlCheck()
    data class Bad(val reason: UrlReason, val detail: String = "") : UrlCheck()
}

/** النص اللي المستخدم بيقراه، من الموارد. */
fun UrlReason.text(detail: String = ""): String = when (this) {
    UrlReason.EMPTY -> Str.of(R.string.err_url_empty)
    UrlReason.TOO_LONG -> Str.of(R.string.err_url_long)
    UrlReason.HTTP -> Str.of(R.string.err_url_http)
    UrlReason.HTTPS_START -> Str.of(R.string.err_url_https_start)
    UrlReason.CHARS -> Str.of(R.string.err_url_chars)
    UrlReason.USERINFO -> Str.of(R.string.err_url_userinfo)
    UrlReason.NO_HOST -> Str.of(R.string.err_url_no_host)
    UrlReason.HOST_SHORT -> Str.of(R.string.err_url_host_short)
    UrlReason.PORT -> Str.of(R.string.err_url_port)
    UrlReason.PATH -> Str.of(R.string.err_url_path, detail)
}

/**
 * بتنضّف رابط الـ Worker اللي المستخدم بيلصقه وتتأكد إنه https صالح.
 * مفيش قص صامت: أي حاجة مش مفهومة بترجع [UrlCheck.Bad] بسبب واضح.
 */
object SyncUrl {

    /** مسافات وعلامات مش باينة (RTL/LTR marks، zero-width، NBSP) اللي بتيجي مع اللصق. */
    private val INVISIBLE = Regex("[\\s\\u00A0\\u061C\\u200B-\\u200F\\u202A-\\u202E\\u2066-\\u2069\\uFEFF]")

    private const val MAX_LEN = 512

    fun clean(raw: String): String = raw.replace(INVISIBLE, "")

    fun normalize(raw: String): UrlCheck {
        val s = clean(raw)
        if (s.isEmpty()) return UrlCheck.Bad(UrlReason.EMPTY)
        if (s.length > MAX_LEN) return UrlCheck.Bad(UrlReason.TOO_LONG)

        val withScheme = when {
            s.startsWith("https://", ignoreCase = true) -> "https://" + s.substring(8)
            s.startsWith("http://", ignoreCase = true) -> return UrlCheck.Bad(UrlReason.HTTP)
            s.contains("://") -> return UrlCheck.Bad(UrlReason.HTTPS_START)
            else -> "https://$s"
        }

        val uri = try {
            URI(withScheme)
        } catch (e: Exception) {
            return UrlCheck.Bad(UrlReason.CHARS)
        }

        if (!uri.scheme.equals("https", ignoreCase = true)) return UrlCheck.Bad(UrlReason.HTTPS_START)
        if (uri.userInfo != null) return UrlCheck.Bad(UrlReason.USERINFO)
        val host = uri.host ?: return UrlCheck.Bad(UrlReason.NO_HOST)
        if (!host.contains('.')) return UrlCheck.Bad(UrlReason.HOST_SHORT)
        if (uri.port != -1 && uri.port !in 1..65535) return UrlCheck.Bad(UrlReason.PORT)

        var path = (uri.path ?: "").trimEnd('/')
        // لو لصق الإندبوينت نفسه (/todos أو /todos/<id>) بنشيله
        if (path.equals("/todos", ignoreCase = true) || path.startsWith("/todos/", ignoreCase = true)) path = ""
        if (path.isNotEmpty()) {
            return UrlCheck.Bad(UrlReason.PATH, path)
        }

        val port = if (uri.port == -1) "" else ":" + uri.port
        return UrlCheck.Ok("https://" + host.lowercase() + port)
    }

    /** العنوان الكامل اللي التطبيق بينده عليه فعلاً. */
    fun endpoint(base: String): String = base.trimEnd('/') + "/todos"
}

package com.abdullah.glasstodo

import java.net.URI

/** نتيجة تنضيف رابط المزامنة: إما رابط نضيف جاهز، أو سبب الرفض. */
sealed class UrlCheck {
    data class Ok(val base: String) : UrlCheck()
    data class Bad(val reason: String) : UrlCheck()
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
        if (s.isEmpty()) return UrlCheck.Bad(Str.of(R.string.err_url_empty))
        if (s.length > MAX_LEN) return UrlCheck.Bad(Str.of(R.string.err_url_long))

        val withScheme = when {
            s.startsWith("https://", ignoreCase = true) -> "https://" + s.substring(8)
            s.startsWith("http://", ignoreCase = true) -> return UrlCheck.Bad(Str.of(R.string.err_url_http))
            s.contains("://") -> return UrlCheck.Bad(Str.of(R.string.err_url_https_start))
            else -> "https://$s"
        }

        val uri = try {
            URI(withScheme)
        } catch (e: Exception) {
            return UrlCheck.Bad(Str.of(R.string.err_url_chars))
        }

        if (!uri.scheme.equals("https", ignoreCase = true)) return UrlCheck.Bad(Str.of(R.string.err_url_https_start))
        if (uri.userInfo != null) return UrlCheck.Bad(Str.of(R.string.err_url_userinfo))
        val host = uri.host ?: return UrlCheck.Bad(Str.of(R.string.err_url_no_host))
        if (!host.contains('.')) return UrlCheck.Bad(Str.of(R.string.err_url_host_short))
        if (uri.port != -1 && uri.port !in 1..65535) return UrlCheck.Bad(Str.of(R.string.err_url_port))

        var path = (uri.path ?: "").trimEnd('/')
        // لو لصق الإندبوينت نفسه (/todos أو /todos/<id>) بنشيله
        if (path.equals("/todos", ignoreCase = true) || path.startsWith("/todos/", ignoreCase = true)) path = ""
        if (path.isNotEmpty()) {
            return UrlCheck.Bad(Str.of(R.string.err_url_path, path))
        }

        val port = if (uri.port == -1) "" else ":" + uri.port
        return UrlCheck.Ok("https://" + host.lowercase() + port)
    }

    /** العنوان الكامل اللي التطبيق بينده عليه فعلاً. */
    fun endpoint(base: String): String = base.trimEnd('/') + "/todos"
}

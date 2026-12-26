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
    /** نوع الخطأ كرمز ثابت، عشان الواجهة تترجمه بدل ما تعرض نص جاهز بلغة واحدة. */
    val errorKind: String = "",
    /** خطوة المزامنة الحقيقية: بنقرأ، بنرفع، بنخلّص. */
    val phase: Phase = Phase.Idle,
    val done: Int = 0,
    val total: Int = 0,
    /** طيّارة لكل عنصر في الدفعة: بتبدأ طايرة وبتتلوّن لما السيرفر يرد. */
) {
    enum class Phase { Idle, Reading, Uploading, Finishing }
    /** حالة طيّارة واحدة: في الهوا، نجحت، أو فشلت. */
    /** نسبة من ٠ لـ ١، أو null لما عدد الخطوات لسه مش معروف. */
    val fraction: Float?
        get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else null
}

/** نتيجة اختبار الاتصال: سبب واحد واضح، وكود الـ HTTP معاه مش تخمين. */
sealed class ConnectionResult {
    data class Ok(val code: Int) : ConnectionResult()
    data class InvalidUrl(val reason: String) : ConnectionResult()
    data object NoInternet : ConnectionResult()
    data object Timeout : ConnectionResult()
    data class Unauthorized(val code: Int) : ConnectionResult()
    data class NotFound(val code: Int) : ConnectionResult()
    data class ServerMisconfigured(val code: Int) : ConnectionResult()
    data class ServerError(val code: Int) : ConnectionResult()
    data class Unexpected(val code: Int) : ConnectionResult()
    data object NotJson : ConnectionResult()
    data object TooManyAttempts : ConnectionResult()
    data class Failed(val reason: String) : ConnectionResult()

    fun text(): String = when (this) {
        is Ok -> Str.of(R.string.err_sync_ok, code)
        is InvalidUrl -> Str.of(R.string.err_sync_bad_url, reason)
        NoInternet -> Str.of(R.string.err_sync_no_internet)
        Timeout -> Str.of(R.string.err_sync_timeout)
        is Unauthorized -> Str.of(R.string.err_sync_unauthorized, code)
        TooManyAttempts -> Str.of(R.string.err_sync_too_many)
        is NotFound -> Str.of(R.string.err_sync_not_found, code)
        is ServerMisconfigured -> Str.of(R.string.err_sync_misconfigured, code)
        is ServerError -> Str.of(R.string.err_sync_server, code)
        is Unexpected -> Str.of(R.string.err_sync_unexpected, code)
        NotJson -> Str.of(R.string.err_sync_not_json)
        is Failed -> Str.of(R.string.err_sync_failed, reason)
    }
}

/** نتيجة الدخول من شاشة البداية. */
sealed class SignInResult {
    data object Ok : SignInResult()
    data class Wrong(val message: String) : SignInResult()
}

object TodoRepository {
    /** رابط السيرفر مدمج في التطبيق: محدش بيلصق عنوان. */
    const val DEFAULT_BASE = "https://glasstodo.abdullah684u.workers.dev"

    private const val SYNC_PREFS = "sync_prefs"
    // نفس مهل التحديث: 30 للاتصال و45 للقراءة
    private const val CONNECT_TIMEOUT_MS = 30_000
    private const val READ_TIMEOUT_MS = 45_000
    var status by mutableStateOf(SyncStatus())
        private set

    /** بتحمّل آخر حالة محفوظة (آخر نجاح وآخر خطأ) من الـ prefs. */
    fun loadStatus(c: Context) {
        val p = prefs(c)
        status = SyncStatus(
            syncing = false,
            lastOk = p.getLong("last_ok", 0L),
            error = p.getString("last_err", null),
            configured = isConfigured(c),
        )
        Categories.refresh(c)
    }

    /** الرد بتاع الـ Worker دايمًا JSON فيه error؛ صفحة HTML أو رد فاضي معناها إن طبقة الملفات الثابتة هي اللي بترد. */
    private fun looksLikeApiJson(body: String): Boolean {
        val t = body.trim()
        return t.startsWith("{") && t.contains("\"error\"")
    }

    private fun classify(e: Throwable): ConnectionResult = when (e) {
        is HttpException -> when {
            e.code == 401 || e.code == 403 -> ConnectionResult.Unauthorized(e.code)
            // الـ API بقى بيحدّ المحاولات الغلط لكل IP، والرد بقى 429
            e.code == 429 -> ConnectionResult.TooManyAttempts
            e.code == 404 && !looksLikeApiJson(e.body) -> ConnectionResult.ServerMisconfigured(e.code)
            e.code == 404 -> ConnectionResult.NotFound(e.code)
            e.code in 500..599 -> ConnectionResult.ServerError(e.code)
            else -> ConnectionResult.Unexpected(e.code)
        }
        is org.json.JSONException -> ConnectionResult.NotJson
        is java.net.MalformedURLException -> ConnectionResult.InvalidUrl(Str.of(R.string.err_url_malformed))
        is java.net.UnknownHostException -> ConnectionResult.NoInternet
        is java.net.SocketTimeoutException -> ConnectionResult.Timeout
        is java.net.ConnectException -> ConnectionResult.NoInternet
        is javax.net.ssl.SSLException -> ConnectionResult.Failed(Str.of(R.string.err_ssl))
        is java.io.IOException -> ConnectionResult.NoInternet
        else -> ConnectionResult.Failed(e.javaClass.simpleName)
    }

    private fun explain(e: Throwable): String = classify(e).text()

    /** رمز نوع الخطأ للواجهة: auth / offline / timeout / server / url / other. */
    private fun kindOf(e: Throwable): String = when (val r = classify(e)) {
        is ConnectionResult.Unauthorized -> "auth"
        is ConnectionResult.NoInternet -> "offline"
        is ConnectionResult.Timeout -> "timeout"
        is ConnectionResult.ServerError, is ConnectionResult.ServerMisconfigured -> "server"
        is ConnectionResult.InvalidUrl -> "url"
        is ConnectionResult.TooManyAttempts -> "auth"
        else -> "other"
    }

    private class HttpException(val code: Int, val body: String = "") : java.io.IOException("HTTP $code")
    private class Resp(val code: Int, val body: String)
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    /** الرابط المتخزن، بينضف كل مرة يتقرا فيها (بيصلّح أي قيمة قديمة اتخزنت قبل التنضيف). */
    fun baseUrl(c: Context): String {
        val raw = prefs(c).getString("url", "") ?: ""
        if (raw.isBlank()) return DEFAULT_BASE
        return when (val v = SyncUrl.normalize(raw)) {
            is UrlCheck.Ok -> v.base
            is UrlCheck.Bad -> SyncUrl.clean(raw).trimEnd('/').ifBlank { DEFAULT_BASE }
        }
    }

    /** التوكن بيتقرا من التخزين المشفّر، ولو لسه في الـ prefs العادي بيتنقل هناك. */
    fun token(c: Context): String {
        val raw = SecurePrefs.read(c, "token") ?: ""
        val clean = SyncUrl.clean(raw)
        if (clean.isNotEmpty() && SecurePrefs.secure(c)?.getString("token", null) == null) {
            SecurePrefs.write(c, "token", clean)
        }
        return clean
    }

    /** إعدادات المزامنة العادية (الرابط وحالة آخر مزامنة). التوكن لوحده في SecurePrefs. */
    private fun prefs(c: Context): android.content.SharedPreferences =
        c.getSharedPreferences(SYNC_PREFS, 0)

    /** دخول من شاشة البداية: يوزر + باسورد بس، والتوكن بيتحفظ للتطبيق. */
    /** الاسم المحفوظ من آخر دخول ناجح، عشان الشاشة تفتح عليه. */
    fun savedUser(c: Context): String = c.getSharedPreferences("sync_prefs", 0).getString("user", "") ?: ""

    /** كلمة السر المحفوظة (مشفّرة). مش بتتعرض غير بعد البصمة. */
    /** مفيش قراءة لكلمة السر من هنا: مكانها PasswordVault بمفتاح بصمة، مش مخزن عادي. */


    fun signIn(c: Context, username: String, password: String, onDone: (SignInResult) -> Unit) {
        val user = username.trim().lowercase()
        if (user.isEmpty() || password.isEmpty()) {
            main.post { onDone(SignInResult.Wrong(Str.of(R.string.err_signin_empty))) }
            return
        }
        io.execute {
            val result = try {
                val body = JSONObject().put("username", user).put("password", password).put("token", true).toString()
                val conn = (URL("$DEFAULT_BASE/auth/login").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15000
                    readTimeout = 20000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("Accept", "application/json")
                }
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val txt = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { r -> r.readText() } ?: ""
                if (code in 200..299) {
                    val token = JSONObject(txt).optString("token", "")
                    if (token.isBlank()) SignInResult.Wrong(Str.of(R.string.err_signin_no_token))
                    else when (val saved = saveConfig(c, DEFAULT_BASE, token)) {
                        is UrlCheck.Bad -> SignInResult.Wrong(Str.of(R.string.err_sync_bad_url, saved.reason.text(saved.detail)))
                        is UrlCheck.Ok -> {
                            // بنحفظ الاسم (مش سر) وكلمة السر (مشفّرة في الـ Keystore)
                            // عشان شاشة الدخول تفتح باسمه، والبصمة هي اللي تكشف الباسورد
                            c.getSharedPreferences("sync_prefs", 0).edit().putString("user", user).apply()
                            // كلمة السر مش بتتخزن هنا: PasswordVault بيقفلها بمفتاح البصمة
                            // في شاشة الدخول بعد ما البصمة تنجح
                            SignInResult.Ok
                        }
                    }
                } else {
                    // السيرفر بيرجّع رسالة عربي جاهزة في message؛ بنعرضها زي ما هي
                    // بدل ما نخمّن من الكود، وبنرجع للخريطة القديمة لو مفيش message
                    val serverMessage = runCatching { JSONObject(txt).optString("message", "") }.getOrDefault("")
                    if (serverMessage.isNotBlank()) {
                        SignInResult.Wrong(serverMessage)
                    } else {
                    val err = runCatching { JSONObject(txt).optString("error", "") }.getOrDefault("")
                    SignInResult.Wrong(
                        when (err) {
                            "invalid_credentials" -> Str.of(R.string.err_signin_bad_creds)
                            "too_many_attempts" -> Str.of(R.string.err_sync_too_many)
                            "bad_request" -> Str.of(R.string.err_signin_bad_request)
                            else -> Str.of(R.string.err_signin_other, code)
                        }
                    )
                    }
                }
            } catch (e: Throwable) {
                SignInResult.Wrong(explain(e))
            }
            main.post { onDone(result) }
        }
    }

    /**
     * سيرفر محلي للقطات الـ CI بس: نسخة الـ debug هي الوحيدة اللي بتقبل http على
     * لوب-باك الإنيميوليتور. نسخة الـ release بتفضل https لوحدها زي ما هي.
     */
    private fun localStubAllowed(c: Context): Boolean {
        val debuggable = (c.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (!debuggable) return false
        val b = baseUrl(c)
        return b.startsWith("http://10.0.2.2:") || b.startsWith("http://127.0.0.1:")
    }

    fun isConfigured(c: Context) =
        (baseUrl(c).startsWith("https://") || localStubAllowed(c)) && token(c).isNotEmpty()

    /** بينضّف ويحفظ. بيرجع سبب واضح لو الرابط مرفوض، ومش بيحفظ حاجة في الحالة دي. */
    fun saveConfig(c: Context, url: String, token: String): UrlCheck {
        val check = SyncUrl.normalize(url)
        if (check is UrlCheck.Bad) {
            status = status.copy(configured = isConfigured(c), error = Str.of(R.string.err_sync_bad_url, check.reason.text(check.detail)))
            return check
        }
        val base = (check as UrlCheck.Ok).base
        prefs(c).edit().putString("url", base).apply()
        SecurePrefs.write(c, "token", SyncUrl.clean(token))
        status = status.copy(configured = isConfigured(c), error = null)
        return check
    }

    /** بيجرب الرابط والتوكن من غير ما يحفظهم ومن غير ما يلمس المهام المحلية. */
    fun testConnection(c: Context, rawUrl: String, rawToken: String, onDone: (ConnectionResult) -> Unit) {
        val check = SyncUrl.normalize(rawUrl)
        if (check is UrlCheck.Bad) {
            main.post { onDone(ConnectionResult.InvalidUrl(check.reason.text(check.detail))) }
            return
        }
        val base = (check as UrlCheck.Ok).base
        val tk = SyncUrl.clean(rawToken)
        if (tk.isEmpty()) {
            main.post { onDone(ConnectionResult.InvalidUrl(Str.of(R.string.err_token_empty))) }
            return
        }
        io.execute {
            val res = try {
                val resp = request(base, exchangePasswordForToken(c, base, tk), "GET", "/todos", null)
                parseList(resp.body) // لو الرد HTML مش JSON بيرمي JSONException
                ConnectionResult.Ok(resp.code)
            } catch (e: Throwable) {
                classify(e)
            }
            main.post { onDone(res) }
        }
    }

    /** نفس المزامنة بس متزامنة، للـ WorkManager (بيشتغل على ثريد مش الـ main). */
    fun syncBlocking(c: Context): Boolean {
        if (!isConfigured(c)) return false
        val res = runCatching { TodoStore.locked { doSync(c) } }
        val now = System.currentTimeMillis()
        val p = prefs(c)
        if (res.isSuccess) p.edit().putLong("last_ok", now).remove("last_err").apply()
        else p.edit().putString("last_err", explain(res.exceptionOrNull()!!)).apply()
        TodoWidgetProvider.refresh(c)
        Reminders.schedule(c)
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
        main.post { status = status.copy(syncing = true, configured = true, phase = SyncStatus.Phase.Reading, done = 0, total = 0) }
        io.execute {
            val res = runCatching { doSync(c) }
            val now = System.currentTimeMillis()
            val p = prefs(c)
            val kind = res.exceptionOrNull()?.let { kindOf(it) } ?: ""
            if (res.isSuccess) {
                p.edit().putLong("last_ok", now).remove("last_err").remove("last_err_kind").apply()
                // صورة البروفايل جزء من المزامنة: اللي اتحط على الويب بيظهر هنا
                AvatarSync.pull(c)
            }
            else p.edit().putString("last_err", explain(res.exceptionOrNull()!!)).putString("last_err_kind", kind).apply()
            main.post {
                status = SyncStatus(
                    syncing = false,
                    lastOk = p.getLong("last_ok", 0L),
                    error = p.getString("last_err", null),
                    errorKind = p.getString("last_err_kind", "") ?: "",
                    configured = true,
                )
                TodoWidgetProvider.refresh(c)
                Reminders.schedule(c)
                onDone(res.isSuccess)
            }
        }
    }

    /** لو الطلب الأول (GET) فشل بنطلع استثناء قبل أي كتابة، فالمهام المحلية بتفضل زي ما هي. */
    /** تحديث الحالة من الخيط الخلفي على المين ثريد. */
    /** بتحدّث حالة طيّارة واحدة في الدفعة الحالية. */

    private fun progress(phase: SyncStatus.Phase, done: Int, total: Int) {
        main.post { status = status.copy(syncing = true, phase = phase, done = done, total = total) }
    }

    private fun doSync(c: Context) {
        val base = baseUrl(c)
        // لو الخانة فيها باسورد مش توكن، بنجيبه مرة واحدة هنا قبل أي طلب
        val tk = exchangePasswordForToken(c, base, token(c))
        // خطوتين معروفين من الأول: قراءة المهام وقراءة التصنيفات، والرفع بيتضاف بعد القراءة
        progress(SyncStatus.Phase.Reading, 0, 2)
        val parsed = parseList(request(base, tk, "GET", "/todos", null).body)
        progress(SyncStatus.Phase.Reading, 1, 2)
        // التصنيفات بقت بتتدار من صفحة الويب؛ لو السيرفر لسه قديم الطلب ده بيفشل وبنكمل عادي
        runCatching {
            val cats = Categories.parse(request(base, tk, "GET", "/categories", null).body)
            if (cats.isNotEmpty()) Categories.save(c, cats)
        }
        progress(SyncStatus.Phase.Reading, 2, 2)
        val remote = parsed.items
        val remoteById = remote.associateBy { it.id }

        // دمج + كتابة تحت نفس القفل بتاع TodoStore
        val toPush = TodoStore.locked {
            val local = TodoStore.loadAll(c)
            val dirty = TodoStore.dirty(c)
            val localById = local.associateBy { it.id }
            val merged = HashMap<String, Todo>()
            val push = ArrayList<Todo>()
            (localById.keys + remoteById.keys).forEach { id ->
                val l = localById[id]
                val r = remoteById[id]
                when {
                    l == null -> merged[id] = r!!
                    r == null -> { merged[id] = l; push.add(l) }
                    // تغيير محلي لسه ما اتبعتش: بيفضل هو الصح مهما كان وقت السيرفر
                    id in dirty -> { merged[id] = l; push.add(l) }
                    l.updatedAt > r.updatedAt -> { merged[id] = l; push.add(l) }
                    // سيرفر قديم مش بيرجّع الحقول الجديدة: بنحافظ على اللي عندنا بدل ما نضيّعه
                    id in parsed.withoutExtras -> merged[id] = keepLocalExtras(l, r)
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

        val pushTotal = 2 + toPush.size
        var pushed = 2
        if (toPush.isNotEmpty()) progress(SyncStatus.Phase.Uploading, pushed, pushTotal)
        for (t in toPush) {
            val body = JSONObject().put("id", t.id).put("text", t.text).put("done", t.done)
                .put("deleted", t.deleted).put("updatedAt", t.updatedAt).put("createdAt", t.createdAt)
                .put("dueDate", t.dueDate ?: JSONObject.NULL).put("tag", t.tag).put("emoji", t.emoji)
                .put("time", t.time ?: JSONObject.NULL).put("repeat", t.repeat ?: JSONObject.NULL)
                .put("durationMin", t.durationMin ?: JSONObject.NULL)
                .put("allDay", t.allDay)
                .put("endDate", t.endDate ?: JSONObject.NULL)
                .put("priority", t.priority)
                .put("doneOn", t.doneOn)
                .put("doneAt", t.doneAt)
                .put("postponed", t.postponed)
            // فشل طلب واحد مش بيوقف باقي الدفعة، والباقي بيتحفظ ويتبعت في المرة الجاية
            val ok = runCatching { request(base, tk, "POST", "/todos", body.toString()) }.isSuccess
            if (ok) {
                // السيرفر استلم التغيير، فمش محتاجين نفضل ماسكين النسخة المحلية
                TodoStore.clearDirty(c, listOf(t.id))
            }
            pushed++
            progress(SyncStatus.Phase.Uploading, pushed, pushTotal)
        }
        progress(SyncStatus.Phase.Finishing, pushTotal, pushTotal)

        // بعد ما السيرفر استلم الـ tombstones نمسحها من الكاش
        if (toPush.any { it.deleted }) {
            TodoStore.locked {
                val pushedDeleted = toPush.filter { it.deleted }.map { it.id }.toSet()
                TodoStore.saveAll(c, TodoStore.loadAll(c).filter { !(it.deleted && it.id in pushedDeleted) })
            }
        }
    }

    /** الرد بعد التحليل + معرفات العناصر اللي ردت من سيرفر قديم من غير الحقول الجديدة. */
    private class Parsed(val items: List<Todo>, val withoutExtras: Set<String>)

    private fun parseList(json: String): Parsed {
        val a = JSONArray(json)
        val items = ArrayList<Todo>(a.length())
        val without = HashSet<String>()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            val id = o.getString("id")
            if (!o.has("time") && !o.has("repeat") && !o.has("durationMin")) without.add(id)
            items.add(
                Todo(
                    id = id,
                    text = o.getString("text"),
                    done = o.getBoolean("done"),
                    updatedAt = o.getLong("updatedAt"),
                    deleted = o.optBoolean("deleted", false),
                    createdAt = o.optLong("createdAt", 0L),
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
            )
        }
        return Parsed(items, without)
    }

    private fun keepLocalExtras(l: Todo, r: Todo) = r.copy(
        time = r.time ?: l.time,
        repeat = r.repeat ?: l.repeat,
        durationMin = r.durationMin ?: l.durationMin,
        allDay = r.allDay || l.allDay,
        endDate = r.endDate ?: l.endDate,
        priority = if (r.priority != 0) r.priority else l.priority,
        doneOn = if (r.doneOn.isNotBlank()) r.doneOn else l.doneOn,
        doneAt = if (r.doneAt > 0L) r.doneAt else l.doneAt,
        postponed = if (r.postponed > 0) r.postponed else l.postponed,
    )


    /**
     * الخانة اللي اسمها "باسورد / توكن" ممكن يكون فيها باسورد الحساب مش توكن.
     * الباسورد مش بيشتغل كتوكن، فالسيرفر بيرفضه بـ401 ويفضل محفوظ كأنه شغال.
     * هنا بنبدله بتوكن حقيقي مرة واحدة (دخول بنفس الباسورد) وبنحفظ التوكن.
     * لو مش باسورد صح، بيفضل زي ما هو والسيرفر بيرفضه، والسبب بيظهر في الشريط.
     */
    private fun looksLikeToken(t: String) = t.startsWith("gt_")

    private fun exchangePasswordForToken(c: Context, base: String, raw: String): String {
        if (raw.isEmpty() || looksLikeToken(raw)) return raw
        val user = savedUser(c).trim().lowercase()
        if (user.isEmpty()) return raw
        var opened: HttpURLConnection? = null
        return try {
            val body = JSONObject().put("username", user).put("password", raw).put("token", true).toString()
            val conn = (URL(base.trimEnd('/') + "/auth/login").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "application/json")
            }
            opened = conn
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode !in 200..299) {
                raw
            } else {
                val txt = conn.inputStream.bufferedReader().use { it.readText() }
                val fresh = runCatching { JSONObject(txt).optString("token", "") }.getOrDefault("")
                if (looksLikeToken(fresh)) {
                    SecurePrefs.write(c, "token", fresh)
                    fresh
                } else raw
            }
        } catch (e: Throwable) {
            raw
        } finally {
            runCatching { opened?.disconnect() }
        }
    }

    /**
     * نداء واحد للسيرفر، بمهلة أطول ومحاولة تانية.
     *
     * 10 ثواني كانت قليلة: نفس المهلة اللي خلت فحص التحديث يقع على شبكته،
     * والمزامنة بتمشي على نفس الشبكة. 30 للاتصال و45 للقراءة، ومحاولة تانية
     * لو اللي فشل كان مهلة مش رفض من السيرفر.
     */
    private fun request(base: String, tk: String, method: String, path: String, body: String?): Resp {
        var last: Throwable? = null
        for (attempt in 1..2) {
            try {
                return requestOnce(base, tk, method, path, body)
            } catch (e: Throwable) {
                last = e
                val retriable = e is java.net.SocketTimeoutException ||
                    e is java.net.ConnectException ||
                    e is java.net.UnknownHostException
                if (!retriable || attempt == 2) throw e
                runCatching { Thread.sleep(1_000L) }
            }
        }
        throw last ?: java.io.IOException("request failed")
    }

    private fun requestOnce(base: String, tk: String, method: String, path: String, body: String?): Resp {
        val url = base.trimEnd('/') + path
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.setRequestProperty("Authorization", "Bearer " + tk)
            conn.setRequestProperty("Accept", "application/json")
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                val err = runCatching {
                    conn.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                }.getOrDefault("")
                throw HttpException(code, err)
            }
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            return Resp(code, text)
        } finally {
            conn.disconnect()
        }
    }
}

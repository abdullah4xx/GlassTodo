package com.abdullah.glasstodo

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors
import org.json.JSONObject

/**
 * التحديث من جوه التطبيق.
 *
 * - بيسأل جت هب عن آخر إصدار في ريبو GlassTodo بس (مفيش أي مصدر تاني، ومفيش لينك من بره).
 * - لو الإصدار أحدث من اللي متثبت: بينزّل الـAPK، بيتأكد إنه موقّع بنفس مفتاح التطبيق،
 *   وبعدين بيفتح شاشة التثبيت بتاعة أندرويد — تبقى دوسة تثبيت واحدة بدل تنزيل يدوي.
 * - الفحص بيحصل مرة كل يوم من غير أي إزعاج، وفي زرار "تحقق دلوقتي" في البروفايل.
 * - أي مشكلة (مفيش نت، السيرفر مردّش، ملف غريب) بتتسجل في الحالة وبس: مفيش كراش ومفيش دايالوج.
 */
object Updater {
    /**
     * الريبو اتغيّر اسمه من GlassTodo لـ Tend. الترتيب هنا مقصود: بندوّر على
     * الاسم الجديد الأول، وبعدين القديم — علشان النسخ المثبتة قبل النقل تفضل
     * قادرة تلاقي التحديث، وجت هب بيسيب تحويل من القديم للجديد.
     */
    private val REPOS = listOf("abdullah4xx/Tend", "abdullah4xx/GlassTodo")
    private const val REPO = "abdullah4xx/Tend"
    private fun latestUrl(repo: String) = "https://api.github.com/repos/$repo/releases/latest"
    private fun pageUrl(repo: String) = "https://github.com/$repo/releases/latest"
    private const val PREFS = "updater_prefs"
    private const val CHANNEL_UPDATE = "app_updates"
    private const val NOTIFY_ID = 4211
    /** اللي بيتفتح لما يتدوس على إشعار التحديث. */
    const val EXTRA_OPEN = "open"
    const val OPEN_UPDATES = "updates"
    /**
     * كل قد إيه بنسأل لو التطبيق فتح. كانت 24 ساعة، وده كان معناها إنه لو ما فتحش
     * التطبيق في الميعاد اللي الـ worker بيشتغل فيه، مفيش إشعار خالص.
     */
    private const val CHECK_EVERY_MS = 6 * 3600 * 1000L
    private val io = Executors.newSingleThreadExecutor()

    sealed class State {
        data object Idle : State()
        data object Checking : State()
        data object UpToDate : State()
        /**
         * التحميل الحقيقي: عدد البايتات اللي نزلت من إجمالي الملف.
         * totalBytes = -1 لما السيرفر ما يبعتش الطول، وساعتها النسبة تبقى null
         * والشريط بيبقى غير محدد بدل ما يكذب.
         */
        data class Downloading(
            val version: String,
            val doneBytes: Long = 0L,
            val totalBytes: Long = -1L,
        ) : State() {
            val percent: Int?
                get() = if (totalBytes > 0L) ((doneBytes * 100L) / totalBytes).toInt().coerceIn(0, 100) else null
        }
        data class Ready(val version: String) : State()
        /**
         * الفشل بنوعه: المستخدم لازم يفرّق بين "مفيش نت عندك" و"جت هب مش موصول"
         * و"الملف نفسه مش نازل". التفصيلة الخام بتتحفظ للتفاصيل وبس.
         */
        data class Failed(val kind: Kind, val detail: String = "") : State() {
            enum class Kind { NO_NETWORK, UNREACHABLE, DOWNLOAD, SIGNATURE, OTHER }
        }
    }

    var state by mutableStateOf<State>(State.Idle)
        private set

    fun installedVersion(c: Context): String = runCatching {
        c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: "0"
    }.getOrDefault("0")

    private fun lastCheck(c: Context) = c.getSharedPreferences(PREFS, 0).getLong("last_check", 0L)

    private fun setLastCheck(c: Context, v: Long) =
        c.getSharedPreferences(PREFS, 0).edit().putLong("last_check", v).apply()

    /** فحص صامت: مرة كل يوم. */
    fun maybeCheck(c: Context) {
        if (System.currentTimeMillis() - lastCheck(c) < CHECK_EVERY_MS) return
        check(c)
    }

    /** فحص بالإيد من زرار البروفايل. */
    fun checkNow(c: Context) = check(c)

    private fun check(c: Context) {
        val app = c.applicationContext
        if (state is State.Checking || state is State.Downloading) return
        state = State.Checking
        io.execute {
            when (val r = runCatching { latest(app) }.getOrElse { classify(it) }) {
                is Lookup.Failed -> {
                    // فحص فشل مش معناه إننا على آخر إصدار: بنقولها، وبنحاول تاني في الدورة الجاية
                    state = State.Failed(r.kind, r.detail)
                }
                is Lookup.None -> {
                    setLastCheck(app, System.currentTimeMillis())
                    state = State.UpToDate
                }
                is Lookup.Found -> {
                    setLastCheck(app, System.currentTimeMillis())
                    runCatching { download(app, r.release) }
                        .onFailure { state = State.Failed(State.Failed.Kind.DOWNLOAD, it.message ?: "") }
                }
            }
        }
    }

    /**
     * ملفات الإصدار: بعض الإصدارات بتنزل ملفين، واحد صغير للتحديث (ABI واحد)
     * وواحد كامل. القرار بينهم بيتاخد وقت التنزيل، مش هنا.
     */
    private class Release(
        val version: String,
        val updateUrl: String?,   // الملف الصغير لو موجود
        val fullUrl: String,      // النسخة الكاملة
        val requiresFull: Boolean,
    )

    /**
     * نتيجة الفحص. الفرق بين "مفيش جديد" و"معرفتش أسأل" هو الفرق بين تطبيق ساكت
     * وتطبيق بيقول الحقيقة، وده كان سبب إن الإشعار ما وصلش: جت هب رد 403 (حد
     * الطلبات) واتقريت زي "إنت على آخر إصدار".
     */
    private sealed class Lookup {
        class Found(val release: Release) : Lookup()
        data object None : Lookup()
        class Failed(val kind: State.Failed.Kind, val detail: String) : Lookup()
    }

    /** نوع الفشل من الاستثناء، ومعرفة هل الجهاز أصلاً على الشبكة. */
    private fun classify(e: Throwable): Lookup.Failed {
        val kind = when (e) {
            is java.net.UnknownHostException -> State.Failed.Kind.UNREACHABLE
            is java.net.SocketTimeoutException -> State.Failed.Kind.UNREACHABLE
            is java.net.ConnectException -> State.Failed.Kind.UNREACHABLE
            is java.io.IOException -> State.Failed.Kind.UNREACHABLE
            else -> State.Failed.Kind.OTHER
        }
        return Lookup.Failed(kind, e.message ?: e.javaClass.simpleName)
    }

    /** فيه شبكة أصلاً؟ الفرق مهم في الرسالة اللي بتظهر للمستخدم. */
    private fun online(c: Context): Boolean = runCatching {
        val cm = c.getSystemService(android.net.ConnectivityManager::class.java) ?: return@runCatching true
        val n = cm.activeNetwork ?: return@runCatching false
        val caps = cm.getNetworkCapabilities(n) ?: return@runCatching false
        caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(true)

    private fun latest(c: Context): Lookup {
        // مفيش شبكة أصلاً: مش محتاجين نحاول ولا نستنى 30 ثانية
        if (!online(c)) return Lookup.Failed(State.Failed.Kind.NO_NETWORK, "device offline")
        var lastFailure: Lookup.Failed? = null
        for (repo in REPOS) {
            var attempt = 0
            while (attempt < ATTEMPTS) {
                when (val r = runCatching { latestIn(c, repo) }.getOrElse { classify(it) }) {
                    is Lookup.Found -> return r
                    is Lookup.None -> return r
                    is Lookup.Failed -> {
                        lastFailure = r
                        attempt++
                        if (attempt < ATTEMPTS) runCatching { Thread.sleep(1_200L * attempt) }
                    }
                }
            }
        }
        return lastFailure ?: Lookup.Failed(State.Failed.Kind.UNREACHABLE, "no repo")
    }

    private fun latestIn(c: Context, repo: String): Lookup {
        val conn = URL(latestUrl(repo)).openConnection() as HttpURLConnection
        try {
            // 10 ثواني كانت قليلة على شبكة الموبايل في مصر: الاتصال بـ api.github.com
            // كان بيقع قبل ما يبدأ. المهلة بقت 30 ثانية، والفحص بيعيد المحاولة.
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.setRequestProperty("User-Agent", "GlassTodo/" + installedVersion(c))
            val code = conn.responseCode
            if (code != 200) {
                // 403/429 = حد طلبات على الـ API. بنقرا صفحة الإصدارات نفسها بدل ما نسكت
                if (code == 403 || code == 429) return fromReleasesPage(c, repo)
                if (code == 404) return Lookup.Failed(State.Failed.Kind.OTHER, "http 404")
                return Lookup.Failed(State.Failed.Kind.OTHER, "http $code")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val o = JSONObject(body)
            val tag = o.optString("tag_name", "").trim()
            if (tag.isEmpty()) return Lookup.Failed(State.Failed.Kind.OTHER, "no tag")
            if (!AppVersion.isNewer(tag, installedVersion(c))) return Lookup.None
            val assets = o.optJSONArray("assets") ?: return Lookup.None
            var updateUrl: String? = null
            var fullUrl: String? = null
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                val name = a.optString("name", "")
                val url = a.optString("browser_download_url", "")
                // بس من إصدارات نفس الريبو (بالاسمين)، وبس ملف APK
                if (!name.endsWith(".apk", true)) continue
                if (!REPOS.any { url.startsWith("https://github.com/$it/releases/download/") }) continue
                if (isUpdateAsset(name)) {
                    if (updateUrl == null) updateUrl = url
                } else if (fullUrl == null) {
                    fullUrl = url
                }
            }
            val full = fullUrl ?: updateUrl ?: return Lookup.None
            val notes = o.optString("body", "")
            return Lookup.Found(
                Release(
                    tag.removePrefix("v"),
                    updateUrl = updateUrl ?: full,
                    fullUrl = full,
                    requiresFull = needsFullApk(notes),
                )
            )
        } finally {
            conn.disconnect()
        }
    }

    /**
     * لما الـ API يرد 403، بنقرا صفحة releases/latest (مفيش حد طلبات عليها)
     * وبنطلّع منها الوسم ورابط الـ APK.
     */
    private fun fromReleasesPage(c: Context, repo: String): Lookup {
        val conn = URL(pageUrl(repo)).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "GlassTodo/" + installedVersion(c))
            if (conn.responseCode != 200) {
                return Lookup.Failed(State.Failed.Kind.UNREACHABLE, "page http ${conn.responseCode}")
            }
            val html = conn.inputStream.bufferedReader().use { it.readText() }
            val tag = Regex("/" + repo + "/releases/tag/(v?[0-9][0-9.]*)").find(html)?.groupValues?.get(1)
                ?: return Lookup.Failed(State.Failed.Kind.OTHER, "no tag on page")
            if (!AppVersion.isNewer(tag, installedVersion(c))) return Lookup.None
            val v = tag.removePrefix("v")
            // روابط الملفات مش في صفحة الإصدار، في جزء صغير لوحده
            val frag = URL("https://github.com/" + repo + "/releases/expanded_assets/" + tag).openConnection() as HttpURLConnection
            val assetsHtml = try {
                frag.connectTimeout = 10_000
                frag.readTimeout = 15_000
                frag.setRequestProperty("User-Agent", "GlassTodo/" + installedVersion(c))
                if (frag.responseCode != 200) return Lookup.None
                frag.inputStream.bufferedReader().use { it.readText() }
            } finally {
                frag.disconnect()
            }
            val apk = Regex("/" + repo + "/releases/download/[^\"]+?\\.apk").find(assetsHtml)?.value
                ?: return Lookup.None
            val url = "https://github.com" + apk
            val name = apk.substringAfterLast('/')
            return Lookup.Found(
                Release(
                    v,
                    updateUrl = url,
                    fullUrl = url,
                    requiresFull = false,
                )
            )
        } finally {
            conn.disconnect()
        }
    }

    /** ملف التحديث الصغير بيبان من اسمه: -update أو update-. */
    private fun isUpdateAsset(name: String): Boolean {
        val n = name.lowercase()
        return n.contains("-update") || n.contains("update-") || n.contains("update.apk")
    }

    /**
     * علامة في كلام الإصدار: لو الإصدار فيه ترحيل بيانات، النسخة الكاملة مطلوبة
     * مهما كان الفارق بين الإصدارين. بتتكتب في وصف الإصدار على جت هب.
     */
    private fun needsFullApk(notes: String): Boolean =
        notes.contains("FULL-APK-REQUIRED", ignoreCase = true)

    /**
     * فارق الإصدارات اللي بعده بناخد النسخة الكاملة. التطبيق بيزود versionCode
     * واحد كل إصدار، وبياناته SharedPreferences وملف JSON واحد بيتكتب كامل،
     * ومفيش سلسلة ترحيل مرقّمة. فوق 5 إصدارات فايتة، الأخطر إن حاجة في النص
     * تكون اتغيّرت، فبناخد الحزمة الكاملة. رقم صغير = أكثر تحفّظًا.
     */
    private const val FULL_APK_GAP = 5
<<<<<<< Updated upstream
    // 30 ثانية على الاتصال و45 على القراءة، ومحاولتين: شبكة الموبايل في مصر
    // بتاخد وقت أطول من 10 ثواني على api.github.com
    private const val CONNECT_TIMEOUT_MS = 30_000
    private const val READ_TIMEOUT_MS = 45_000
    private const val ATTEMPTS = 2
=======
>>>>>>> Stashed changes

    private fun installedVersionCode(c: Context): Long = runCatching {
        val info = c.packageManager.getPackageInfo(c.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
    }.getOrDefault(0L)

    private fun apkVersionCode(c: Context, apk: File): Long = runCatching {
        @Suppress("DEPRECATION")
        val info = c.packageManager.getPackageArchiveInfo(apk.absolutePath, 0) ?: return@runCatching 0L
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
    }.getOrDefault(0L)

    /** الفارق بين الإصدار المتاح واللي على الجهاز. */
    private fun gapTo(c: Context, rel: Release, apk: File): Long {
        val installed = installedVersionCode(c)
        val offered = apkVersionCode(c, apk)
        return if (offered > 0 && installed > 0) offered - installed else 0L
    }

    /** الملف اللي المفروض ننزّله: الكامل لو الفارق كبير أو الإصدار بيطلب كده. */
    private fun chooseUrl(rel: Release): String =
        if (rel.requiresFull) rel.fullUrl else (rel.updateUrl ?: rel.fullUrl)

    private fun download(c: Context, rel: Release) {
        state = State.Downloading(rel.version)
        val dir = File(c.getExternalFilesDir(null), "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, "GlassTodo-${rel.version}.apk")
        val firstUrl = chooseUrl(rel)
        fetch(c, rel, firstUrl, out)
        if (out.length() <= 0L) return
        // لو نزّلنا الملف الصغير والفارق بين الإصدارين كبير، بناخد النسخة الكاملة بدل
        // ما نعدّي إصدارات في النص. القرار من versionCode اللي جوه الملف نفسه.
        val usedUpdate = firstUrl != rel.fullUrl
        if (usedUpdate && !rel.requiresFull && gapTo(c, rel, out) >= FULL_APK_GAP) {
            out.delete()
            fetch(c, rel, rel.fullUrl, out)
        }
        if (out.length() <= 0L) return
        // مش بنعرض تثبيت أي ملف مش متوقّع بنفس مفتاح التطبيق
        if (!sameSignature(c, out)) {
            out.delete()
<<<<<<< Updated upstream
            state = State.Failed(State.Failed.Kind.SIGNATURE, Str.of(R.string.err_update_unsigned))
=======
            state = State.Failed(Str.of(R.string.err_update_unsigned))
>>>>>>> Stashed changes
            return
        }
        state = State.Ready(rel.version)
        // الإشعار مبقى مش مربوط بالـ worker بس: أي فحص لاقى إصدار جديد بيبلّغ
        notifyReady(c.applicationContext, rel.version)
    }

    /** تنزيل ملف واحد للحالة اللي في الواجهة، مع النسبة. */
    private fun fetch(c: Context, rel: Release, url: String, out: File) {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.setRequestProperty("User-Agent", "GlassTodo/" + installedVersion(c))
            if (conn.responseCode != 200) {
                state = State.Failed(
                    State.Failed.Kind.DOWNLOAD,
                    Str.of(R.string.err_update_download_http, conn.responseCode),
                )
                return
            }
            val total = conn.contentLengthLong
            state = State.Downloading(rel.version, 0L, total)
            var done = 0L
            var lastPct = -1
            conn.inputStream.use { input ->
                out.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        output.write(buf, 0, n)
                        done += n
                        val pct = if (total > 0L) ((done * 100L) / total).toInt() else -1
                        // بنحدّث الحالة مع كل نسبة جديدة، مش مع كل بلوك، عشان الواجهة ما تتعبش
                        if (pct != lastPct) {
                            lastPct = pct
                            state = State.Downloading(rel.version, done, total)
                        }
                    }
                }
            }
            state = State.Downloading(rel.version, done, if (total > 0L) total else done)
        } finally {
            conn.disconnect()
        }
    }

    private fun sameSignature(c: Context, apk: File): Boolean = runCatching {
        val pm = c.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES
        else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES
        val mine = pm.getPackageInfo(c.packageName, flags)
        val theirs = pm.getPackageArchiveInfo(apk.absolutePath, flags) ?: return@runCatching false
        if (theirs.packageName != c.packageName) return@runCatching false
        val a = certs(mine)
        val b = certs(theirs)
        a.isNotEmpty() && a == b
    }.getOrDefault(false)

    private fun certs(info: PackageInfo): Set<String> {
        val sigs = if (Build.VERSION.SDK_INT >= 28) {
            val si = info.signingInfo ?: return emptySet()
            si.apkContentsSigners
        } else {
            @Suppress("DEPRECATION")
            info.signatures ?: return emptySet()
        }
        return sigs.filterNotNull().map { s ->
            MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    /** بيفتح شاشة التثبيت. أول مرة أندرويد ممكن يطلب السماح بالتثبيت من التطبيق، فبنفتحله الشاشة دي. */
    fun install(c: Context, version: String) {
        val apk = File(File(c.getExternalFilesDir(null), "updates"), "GlassTodo-$version.apk")
        if (!apk.exists()) {
            state = State.Idle
            return
        }
        if (!c.packageManager.canRequestPackageInstalls()) {
            runCatching {
                c.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + c.packageName))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }.onFailure { state = State.Failed(State.Failed.Kind.OTHER, Str.of(R.string.err_update_settings)) }
            return
        }
        runCatching {
            val uri = FileProvider.getUriForFile(c, c.packageName + ".updates", apk)
            val i = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            c.startActivity(i)
        }.onFailure { state = State.Failed(State.Failed.Kind.OTHER, Str.of(R.string.err_update_installer)) }
    }
    /** مكان الـ APK اللي اتنزّل لإصدار معيّن. */
    private fun apkFile(c: Context, version: String) =
        File(File(c.getExternalFilesDir(null), "updates").apply { mkdirs() }, "GlassTodo-$version.apk")

    /** أي إصدار نزل ومستني التثبيت (أحدث من المثبّت)، أو null. */
    fun downloadedVersion(c: Context): String? = runCatching {
        val dir = File(c.getExternalFilesDir(null), "updates")
        val installed = installedVersion(c)
        dir.listFiles().orEmpty()
            .mapNotNull { f ->
                val v = Regex("GlassTodo-(.+)\\.apk").find(f.name)?.groupValues?.get(1) ?: return@mapNotNull null
                if (f.length() > 0 && AppVersion.isNewer(v, installed)) v to f.length() else null
            }
            .maxByOrNull { (v, _) -> AppVersion.parts(v).fold(0L) { acc, n -> acc * 1000 + n } }
            ?.first
    }.getOrNull()

    /** أول ما التطبيق يفتح: لو فيه تحديث نازل خلاص، الحالة تبقى جاهزة على طول. */
    fun adoptDownloaded(c: Context) {
        cleanupInstalled(c)
        if (state is State.Ready || state is State.Downloading || state is State.Checking) return
        downloadedVersion(c)?.let { state = State.Ready(it) }
    }

    /**
     * بعد التثبيت بنمسح ملف الـ APK. الشرط إن الإصدار المثبّت بقى مساوي أو أحدث
     * من الملف نفسه، علشان لو التثبيت اتلغى الملف يفضل موجود ويعيد المحاولة.
     */
    fun cleanupInstalled(c: Context) {
        runCatching {
            val installed = installedVersion(c)
            File(c.getExternalFilesDir(null), "updates").listFiles().orEmpty().forEach { f ->
                val v = Regex("GlassTodo-(.+)\\.apk").find(f.name)?.groupValues?.get(1) ?: return@forEach
                if (!AppVersion.isNewer(v, installed)) f.delete()
            }
        }
    }

    /** الإشعارات مقفولة للتطبيق؟ ده أشهر سبب إن مفيش إشعار بيوصل. */
    fun notificationsBlocked(c: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            androidx.core.content.ContextCompat.checkSelfPermission(c, android.Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return true
        val nm = c.getSystemService(android.app.NotificationManager::class.java) ?: return false
        return !nm.areNotificationsEnabled()
    }

    /** بياخد المستخدم لإعدادات إشعارات التطبيق نفسه. */
    fun openNotificationSettings(c: Context) {
        val i = if (Build.VERSION.SDK_INT >= 26) {
            Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, c.packageName)
        } else {
            Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + c.packageName))
        }
        runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /**
     * اللي بيشتغل من الـ WorkManager: فحص، تحميل، وإشعار واحد لكل إصدار.
     * بيرجع false بس لما تكون المشكلة شبكة (عشان إعادة المحاولة)، وأي فشل تاني
     * بيسيب التطبيق يتعامل معاه لما يفتح.
     */
    fun backgroundUpdate(c: Context): Boolean {
        val app = c.applicationContext
        val rel = when (val r = runCatching { latest(app) }.getOrElse { classify(it) }) {
            is Lookup.Failed -> return false   // بنسيب WorkManager يعيد المحاولة
            is Lookup.None -> return true
            is Lookup.Found -> r.release
        }
        val have = downloadedVersion(app)
        if (have == rel.version) {
            notifyReady(app, rel.version)
            return true
        }
        val file = apkFile(app, rel.version)
        val ok = runCatching { downloadTo(app, rel, file) }.getOrDefault(false)
        if (!ok) return true // مش بنبلّغ عن فشل تحميل: مش خبر
        notifyReady(app, rel.version)
        return true
    }

    /** تنزيل للملف من غير ما يلمس حالة الواجهة. */
    private fun downloadTo(c: Context, rel: Release, out: File): Boolean {
        if (!grab(c, chooseUrl(rel), out)) return false
        // نفس قاعدة الواجهة: الملف الصغير مرفوض لو الفارق كبير
        val usedUpdate = chooseUrl(rel) != rel.fullUrl
        if (usedUpdate && !rel.requiresFull && gapTo(c, rel, out) >= FULL_APK_GAP) {
            out.delete()
            if (!grab(c, rel.fullUrl, out)) return false
        }
        return true
    }

    /** تنزيل خام لملف واحد. */
    private fun grab(c: Context, url: String, out: File): Boolean {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.setRequestProperty("User-Agent", "GlassTodo/" + installedVersion(c))
            if (conn.responseCode != 200) return false
            conn.inputStream.use { input -> out.outputStream().use { output -> input.copyTo(output, 64 * 1024) } }
        } finally {
            conn.disconnect()
        }
        if (out.length() <= 0L || !sameSignature(c, out)) {
            out.delete()
            return false
        }
        return true
    }

    /** إشعار واحد لكل إصدار، وبس لو الإشعارات مسموحة. */
    private fun notifyReady(c: Context, version: String) {
        val p = c.getSharedPreferences(PREFS, 0)
        if (p.getString("notified", "") == version) return
        if (Build.VERSION.SDK_INT >= 33 &&
            androidx.core.content.ContextCompat.checkSelfPermission(c, android.Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        val nm = c.getSystemService(android.app.NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL_UPDATE) == null) {
            nm.createNotificationChannel(
                android.app.NotificationChannel(
                    CHANNEL_UPDATE,
                    c.getString(R.string.updater_channel),
                    android.app.NotificationManager.IMPORTANCE_DEFAULT,
                )
            )
        }
        // الدوس على الإشعار بيفتح شاشة التحديثات على طول، مش التطبيق وبس
        val open = Intent(c, MainActivity::class.java)
            .putExtra(EXTRA_OPEN, OPEN_UPDATES)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val pi = android.app.PendingIntent.getActivity(
            c, 9, open,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
        )
        val n = androidx.core.app.NotificationCompat.Builder(c, CHANNEL_UPDATE)
            .setSmallIcon(R.drawable.gt_mark)
            .setContentTitle(c.getString(R.string.updater_notif_title))
            .setContentText(c.getString(R.string.updater_notif_body, version))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        runCatching {
            nm.notify(NOTIFY_ID, n)
            p.edit().putString("notified", version).apply()
        }
    }
}


/**
 * تنبيه التحديث على شاشات ما قبل الدخول (الترحيب والدخول).
 * بيقرا الحالة اللي التطبيق نفسه بيتابعها، مش ملف على القرص مرة واحدة،
 * علشان لو التحميل خلص والتطبيق مفتوح على شاشة الدخول التنبيه يظهر لوحده.
 */
@Composable
fun UpdatePromptOnGate() {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val ready = (Updater.state as? Updater.State.Ready)?.version ?: return
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(scheme.surfaceContainerHigh).padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(R.string.update_prompt_line, ready),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Button(onClick = { Updater.install(ctx.applicationContext, ready) }) {
            Text(stringResource(R.string.update_install))
        }
    }
}

package com.abdullah.glasstodo

/**
 * مقارنة أرقام الإصدارات: "1.7.0" أحدث من "1.6.0"؟
 * جت هب مابيرجّعش versionCode مع الإصدار، فبنقارن رقم الإصدار اللي في اسم التاج (v1.7.0)
 * بالرقم اللي التطبيق متسجل بيه، رقم رقم من الشمال.
 */
object AppVersion {
    /** رقم الإصدار اللي التطبيق متسجل بيه، زي ما بيظهر في الإعدادات. */
    val name: String
        get() = runCatching {
            val c = appContext
            if (c == null) "" else c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: ""
        }.getOrDefault("")

    val code: Long
        get() = runCatching {
            val c = appContext
            if (c == null) 0L else {
                val info = c.packageManager.getPackageInfo(c.packageName, 0)
                if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
            }
        }.getOrDefault(0L)

    /** بيتظبط من GtApp، عشان الكراش لوج يقرا النسخة من غير activity. */
    var appContext: android.content.Context? = null

    fun isNewer(remote: String, local: String): Boolean {
        val a = parts(remote)
        val b = parts(local)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** "v1.7.0-beta" -> [1, 7, 0] */
    fun parts(v: String): List<Int> =
        v.trim().removePrefix("v").split('-', '+').first()
            .split('.')
            .map { it.trim().toIntOrNull() ?: 0 }
}

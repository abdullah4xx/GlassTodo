package com.abdullah.glasstodo

/**
 * مقارنة أرقام الإصدارات: "1.7.0" أحدث من "1.6.0"؟
 * جت هب مابيرجّعش versionCode مع الإصدار، فبنقارن رقم الإصدار اللي في اسم التاج (v1.7.0)
 * بالرقم اللي التطبيق متسجل بيه، رقم رقم من الشمال.
 */
object AppVersion {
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

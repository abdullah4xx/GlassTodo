package com.abdullah.glasstodo

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/**
 * لغة الواجهة: إنجليزي (الافتراضي) أو عربي. بتتخزن في نفس prefs البروفايل،
 * وبتتطبّق قبل بناء الشاشة، فالاتجاه (RTL) بييجي مع اللغة من النظام.
 */
object LocalePrefs {
    private const val PREFS = "profile_prefs"
    private const val KEY = "lang"

    const val EN = "en"
    const val AR = "ar"

    fun language(c: Context): String {
        val v = c.getSharedPreferences(PREFS, 0).getString(KEY, EN) ?: EN
        return if (v == AR) AR else EN
    }

    fun set(c: Context, lang: String) =
        c.getSharedPreferences(PREFS, 0).edit().putString(KEY, if (lang == AR) AR else EN).apply()

    fun isArabic(c: Context) = language(c) == AR

    /**
     * نفس الكون텍ست بس بلغة الواجهة المختارة. الودجت والإشعارات بيتبنوا برّه الشاشة،
     * فمن غير الحتة دي بيرجعوا للغة النظام مهما اختار من الإعدادات.
     */
    fun localized(c: Context): Context {
        val lang = language(c)
        val cfg = Configuration(c.resources.configuration)
        cfg.setLocale(Locale(lang))
        cfg.setLayoutDirection(Locale(lang))
        return c.createConfigurationContext(cfg)
    }
}

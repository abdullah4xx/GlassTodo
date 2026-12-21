package com.abdullah.glasstodo

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * مكان توكن المزامنة (كلمة السر). زمان كان في SharedPreferences عادي، وأي حد يقدر
 * يقراه من نسخة احتياطية أو من root. دلوقتي بيتحفظ مشفّر بمفتاح في الـ Keystore.
 *
 * الاحتياط: لو الـ Keystore رفض (جهاز غريب أو مشكلة في الـ keyset) بنرجع للـ prefs
 * العادي، علشان المزامنة ما تقفش فجأة على حد. القراءة بتجرّب المشفّر الأول وبعدين
 * العادي، فالتوكن القديم بيتنقل لوحده أول مرة.
 */
object SecurePrefs {
    private const val FILE = "sync_secure"

    @Volatile
    private var cached: SharedPreferences? = null

    fun secure(c: Context): SharedPreferences? {
        cached?.let { return it }
        return runCatching {
            val key = MasterKey.Builder(c.applicationContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                c.applicationContext,
                FILE,
                key,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        }.onSuccess { cached = it }.getOrNull()
    }

    /** بيقرا من المشفّر الأول، ولو مفيش بيرجع للعادي (توكن قديم لسه ما اتنقلش). */
    fun read(c: Context, key: String): String? {
        val v = secure(c)?.getString(key, null)
        if (v != null) return v
        return c.getSharedPreferences("sync_prefs", 0).getString(key, null)
    }

    /** بيكتب في المشفّر، وبيشيل النسخة العادية لو الكتابة نجحت. */
    fun write(c: Context, key: String, value: String) {
        val s = secure(c)
        if (s != null) {
            s.edit().putString(key, value).apply()
            c.getSharedPreferences("sync_prefs", 0).edit().remove(key).apply()
        } else {
            c.getSharedPreferences("sync_prefs", 0).edit().putString(key, value).apply()
        }
    }
}

package com.abdullah.glasstodo

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * كلمة السر المحفوظة، مقفولة بمفتاح في الـ Keystore مربوط بالبصمة.
 *
 * الفرق عن [SecurePrefs]: المفتاح هنا `setUserAuthenticationRequired(true)` وبصمة
 * قوية بس، ولكل عملية (per-use). يعني القيمة نفسها مش بتتفك إلا لما البصمة تنجح
 * في نفس اللحظة: الإلغاء والفشل والقفل ومفيش بصمة مسجّلة كلهم بينتهوا بصفر
 * فك تشفير، مش بشاشة بتستخبى وراها قيمة مقروءة.
 *
 * مفتاح جديد بيتعمل عند أول حفظ. إضافة بصمة جديدة للجهاز بتبطّل المفتاح
 * (setInvalidatedByBiometricEnrollment) عشان صباع جديد ما يفتحش سر قديم.
 */
object PasswordVault {
    private const val ALIAS = "gt_password_v1"
    private const val PREFS = "password_vault"
    private const val BLOB = "blob"
    private const val TAG_BYTES = 128

    fun has(c: Context): Boolean =
        c.getSharedPreferences(PREFS, 0).getString(BLOB, null)?.isNotEmpty() == true

    /** تشفير لكلمة سر لسه مكتوبة على الشاشة؛ بيتنادى بعد بصمة ناجحة. */
    fun encryptCipher(c: Context): Cipher? = runCatching {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, ensureKey())
        cipher
    }.getOrNull()

    /** فك التشفير؛ الـ init نفسه بيرمي لو المفتاح محتاج بصمة ولسه ما اتأكدتش. */
    fun decryptCipher(c: Context): Cipher? = runCatching {
        val blob = c.getSharedPreferences(PREFS, 0).getString(BLOB, null)
        if (blob.isNullOrEmpty()) return null
        val raw = Base64.decode(blob, Base64.NO_WRAP)
        if (raw.size <= IV_BYTES) return null
        val iv = raw.copyOfRange(0, IV_BYTES)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, ensureKey(), GCMParameterSpec(TAG_BYTES, iv))
        cipher
    }.getOrNull()

    /** بعد ما البصمة تنجح في مسار التشفير: بنخزّن الـ iv + النص المشفّر. */
    fun save(c: Context, cipher: Cipher, password: String): Boolean = runCatching {
        val body = cipher.doFinal(password.toByteArray(Charsets.UTF_8))
        val blob = Base64.encodeToString(cipher.iv + body, Base64.NO_WRAP)
        c.getSharedPreferences(PREFS, 0).edit().putString(BLOB, blob).apply()
        true
    }.getOrDefault(false)

    /** بعد ما البصمة تنجح في مسار فك التشفير. */
    fun read(c: Context, cipher: Cipher): String? = runCatching {
        val blob = c.getSharedPreferences(PREFS, 0).getString(BLOB, null) ?: return null
        val raw = Base64.decode(blob, Base64.NO_WRAP)
        val body = raw.copyOfRange(IV_BYTES, raw.size)
        String(cipher.doFinal(body), Charsets.UTF_8)
    }.getOrNull()

    fun clear(c: Context) {
        c.getSharedPreferences(PREFS, 0).edit().remove(BLOB).apply()
        runCatching {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (ks.containsAlias(ALIAS)) ks.deleteEntry(ALIAS)
        }
    }

    /**
     * النسخة القديمة كانت بتخزّن كلمة السر في sync_secure بمفتاح مش مربوط بالبصمة.
     * بنمسحها مرة واحدة عند أول تشغيل بعد التحديث، ومش بنحاول ننقلها: قيمة مقروءة
     * من غير بصمة مش حاجة ننقلها لمخزن أأمن، بنطلبها منه يكتبها تاني.
     */
    fun purgeLegacy(c: Context) {
        runCatching { SecurePrefs.secure(c)?.edit()?.remove("password")?.apply() }
        runCatching {
            c.getSharedPreferences("sync_prefs", 0).edit().remove("password").apply()
        }
    }

    private fun ensureKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val b = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)
        if (Build.VERSION.SDK_INT >= 30) {
            b.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
        } else {
            @Suppress("DEPRECATION")
            b.setUserAuthenticationValidityDurationSeconds(-1)
        }
        gen.init(b.build())
        return gen.generateKey()
    }

    private const val IV_BYTES = 12
}

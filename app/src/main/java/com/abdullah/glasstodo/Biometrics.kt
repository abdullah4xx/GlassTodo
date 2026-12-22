package com.abdullah.glasstodo

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat

/**
 * بصمة الجهاز من النظام نفسه، من غير مكتبة زيادة.
 *
 * الفكرة: شاشة الدخول بتفضل مخفية، والبصمة هي اللي بتكشف كلمة السر المحفوظة.
 * ولو الجهاز مش فيه بصمة أو مفيش بصمة مسجّلة أو المستخدم لغى، بنرجع لعين الإظهار
 * العادية — مفيش طريق مسدود.
 */
object Biometrics {

    /** هل الجهاز يقدر يطلع بصمة دلوقتي؟ (عتاد + مقفول بشاشة + بصمة مسجّلة) */
    fun available(c: Context): Boolean {
        if (Build.VERSION.SDK_INT < 28) return false
        val pm = c.packageManager
        val hasHardware = pm.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT) ||
            pm.hasSystemFeature(PackageManager.FEATURE_FACE) ||
            pm.hasSystemFeature(PackageManager.FEATURE_IRIS)
        if (!hasHardware) return false
        val keyguard = c.getSystemService(android.app.KeyguardManager::class.java)
        if (keyguard?.isDeviceSecure != true) return false
        if (Build.VERSION.SDK_INT >= 29) {
            val bm = c.getSystemService(BiometricManager::class.java) ?: return false
            return bm.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
        }
        return true
    }

    /**
     * بيطلب البصمة. onSuccess بيتنادى على المين ثريد، و onFail مع سبب واضح
     * (لغى، مقفول مؤقتًا، مفيش بصمة) عشان الشاشة تقدر تقول له إيه اللي حصل.
     */
    fun ask(
        activity: Activity,
        title: String,
        subtitle: String,
        cancel: String,
        onSuccess: () -> Unit,
        onFail: (reason: String) -> Unit,
    ) = ask(activity, title, subtitle, cancel, null, onSuccess, onFail)

    /**
     * نفس الطلب، بس مربوط بمفتاح في الـ Keystore ([crypto]). البصمة هنا جزء من
     * فك التشفير نفسه: لو اتلغت أو فشلت، الـ Cipher بيفضل مقفول ومفيش قيمة بتطلع.
     */
    fun ask(
        activity: Activity,
        title: String,
        subtitle: String,
        cancel: String,
        crypto: BiometricPrompt.CryptoObject?,
        onSuccess: () -> Unit,
        onFail: (reason: String) -> Unit,
    ) {
        if (Build.VERSION.SDK_INT < 28 || !available(activity)) {
            onFail("no_biometric")
            return
        }
        val executor = ContextCompat.getMainExecutor(activity)
        val signal = CancellationSignal()
        val prompt = BiometricPrompt.Builder(activity)
            .setTitle(title)
            .setSubtitle(subtitle)
            .setNegativeButton(cancel, executor) { _, _ -> onFail("cancelled") }
            .build()
        val callback = object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                    val reason = when (errorCode) {
                        BiometricPrompt.BIOMETRIC_ERROR_NO_BIOMETRICS -> "no_biometric"
                        BiometricPrompt.BIOMETRIC_ERROR_HW_UNAVAILABLE -> "unavailable"
                        BiometricPrompt.BIOMETRIC_ERROR_LOCKOUT,
                        BiometricPrompt.BIOMETRIC_ERROR_LOCKOUT_PERMANENT -> "lockout"
                        BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED,
                        BiometricPrompt.BIOMETRIC_ERROR_CANCELED -> "cancelled"
                        else -> "failed"
                    }
                    onFail(reason)
                }
        }
        // ترتيب المعاملات في النظام: الـ CryptoObject الأول، وبعدين الإشارة والمنفّذ والكولباك
        if (crypto != null) prompt.authenticate(crypto, signal, executor, callback)
        else prompt.authenticate(signal, executor, callback)
    }
}

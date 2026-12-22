package com.abdullah.glasstodo

import android.hardware.biometrics.BiometricPrompt
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity

/**
 * شاشة تشخيصية لكلمة السر المحفوظة — مش جزء من التطبيق اللي بيوصله المستخدم،
 * والـ alias بتاعها موجود في manifest الـ debug بس.
 *
 * بتستخدم [PasswordVault] نفسه بمفتاح البصمة نفسه، بس بكلمة سر وهمية (throwaway)
 * عشان نقدر نقول إن المسار ده بيشتغل على جهاز حقيقي: القفل بيحتاج بصمة،
 * والكشف بيحتاج بصمة، والإلغاء بيسيب كل حاجة مقفولة.
 */
class VaultProbeActivity : ComponentActivity() {

    private lateinit var status: TextView
    private val throwaway = "throwaway-1234"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
        }
        status = TextView(this).apply { text = "ready"; textSize = 16f }
        val seal = Button(this).apply { text = "SEAL" }
        val reveal = Button(this).apply { text = "REVEAL" }
        val wipe = Button(this).apply { text = "WIPE" }
        root.addView(status)
        root.addView(seal)
        root.addView(reveal)
        root.addView(wipe)
        setContentView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        fun log(s: String) {
            Log.i(TAG, s)
            status.text = s
        }

        log("biometrics_available=" + Biometrics.available(this) + " has=" + PasswordVault.has(this))

        seal.setOnClickListener {
            val cipher = PasswordVault.encryptCipher(this)
            if (cipher == null) { log("seal: no cipher"); return@setOnClickListener }
            Biometrics.ask(
                this, "SEAL", "seal the throwaway", "cancel",
                crypto = BiometricPrompt.CryptoObject(cipher),
                onSuccess = {
                    val ok = PasswordVault.save(this, cipher, throwaway)
                    log("seal: " + (if (ok) "saved" else "save_failed"))
                },
                onFail = { log("seal: fail=$it saved=" + PasswordVault.has(this)) },
            )
        }

        reveal.setOnClickListener {
            val cipher = PasswordVault.decryptCipher(this)
            if (cipher == null) { log("reveal: no cipher (nothing stored or key locked)"); return@setOnClickListener }
            Biometrics.ask(
                this, "REVEAL", "decrypt the throwaway", "cancel",
                crypto = BiometricPrompt.CryptoObject(cipher),
                onSuccess = {
                    val v = PasswordVault.read(this, cipher)
                    log("reveal: " + if (v == throwaway) "ok match" else "mismatch=" + (v == null))
                },
                onFail = { log("reveal: fail=$it nothing_decrypted=" + (PasswordVault.read(this, cipher) == null)) },
            )
        }

        wipe.setOnClickListener {
            PasswordVault.clear(this)
            log("wipe: cleared has=" + PasswordVault.has(this))
        }
    }

    private companion object { const val TAG = "VaultProbe" }
}

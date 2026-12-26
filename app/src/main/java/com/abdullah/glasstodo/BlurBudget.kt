package com.abdullah.glasstodo

import android.content.Context
import android.view.Choreographer

/**
 * ميزانية البلور.
 *
 * البلور الحقيقي بيكلّف، ومش كل جهاز بيقدر عليه. بدل ما نقرر من نوع الجهاز
 * أو من رقم مقاس على محاكي، بنقيس وقت الإطار بنفسنا أول مرة القائمة بتتفتح:
 * لو المتوسط فوق الحد، بنطفي البلور ونستخدم الستارة العادية، والقرار بيتحفظ
 * فمش بيتقاس كل مرة ومش بيرجع يبان تقطيع للمستخدم.
 */
object BlurBudget {
    private const val PREFS = "blur_prefs"
    private const val KEY_OFF = "blur_off"

    /** ٢٠ms في المتوسط = أقل من ٥٠ إطار في التانية، وده اللي التقطيع بيبان عنده. */
    private const val SLOW_MS = 20.0

    private const val SAMPLES = 30

    fun isOff(c: Context): Boolean = c.getSharedPreferences(PREFS, 0).getBoolean(KEY_OFF, false)

    fun turnOff(c: Context) {
        c.getSharedPreferences(PREFS, 0).edit().putBoolean(KEY_OFF, true).apply()
    }

    /**
     * بيقيس لحد [SAMPLES] إطار وبيتصل بـ [onSlow] لو المتوسط أبطأ من الحد.
     * بيرجّع دالة بتوقف القياس، عشان القياس ميشتغلش والقائمة مقفولة.
     */
    fun watch(onSlow: () -> Unit): () -> Unit {
        var last = 0L
        var n = 0
        var total = 0L
        var stopped = false
        val cb = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (stopped) return
                if (last != 0L) {
                    total += (frameTimeNanos - last) / 1_000_000L
                    n++
                }
                last = frameTimeNanos
                if (n >= SAMPLES) {
                    if (total.toDouble() / n > SLOW_MS) onSlow()
                } else {
                    Choreographer.getInstance().postFrameCallback(this)
                }
            }
        }
        Choreographer.getInstance().postFrameCallback(cb)
        return { stopped = true }
    }
}

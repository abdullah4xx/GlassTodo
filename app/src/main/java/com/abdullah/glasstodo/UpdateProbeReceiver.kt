package com.abdullah.glasstodo

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * تشغيل فحص التحديث فورًا — للاختبار بس (موجود في مانيفست الـ debug).
 *
 * الـ Worker الحقيقي بيشتغل كل ٦ ساعات، ومفيش اختبار على إيميوليتور يقدر يستنى ٦ ساعات.
 * ده بيطلب نفس الـ Worker بنفس الشغل: نفس التنزيل، نفس التحقق من التوقيع، نفس الإشعار.
 * اللي بيتغيّر هو التوقيت بس، مش الشغل.
 */
class UpdateProbeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        UpdateWorker.runNow(context)
    }
}

package com.abdullah.glasstodo

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/** بيطبع نتيجة الفهم لكل عبارة في اللوج، عشان الجدول اللي بنشوفه يكون من التطبيق نفسه. */
class QuickAddProbeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val now = java.time.LocalDateTime.now()
        val phrases = intent.getStringArrayExtra("phrases") ?: arrayOf(
            "بكرة الساعة ٥ اتصل بأحمد",
            "النهاردة ٣ العصر رن على ماما",
            "الجمعة الجاية الساعة ١٠ الصبح اجتماع",
            "بعد بكرة اشتري لين وعيش",
            "كل يوم الساعة ٨ رياضة",
            "السبت ٧ بالليل عشاء مع العيلة",
            "بعد ٣ ايام جدد البطاقة",
            "اكتب التقرير",
        )
        for (p in phrases) {
            val r = QuickAdd.parse(p, now)
            Log.i(
                "GT_QUICKADD",
                "in=[$p] title=[${r.title}] date=${r.date ?: "-"} time=${r.time ?: "-"} repeat=${r.repeat ?: "-"} understood=${r.understood}",
            )
        }
    }
}

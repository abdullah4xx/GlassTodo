package com.abdullah.glasstodo

import java.util.Locale

/**
 * الوقت بيتخزن في المهمة بصيغة 24 ساعة ("17:00") وبيتعرض 12 ساعة:
 * "5:00 م" بالعربي و"5:00 PM" بالإنجليزي. كل حتة بتعرض وقت لازم تعدي من هنا،
 * علشان الشكل يبقى واحد في القايمة والشيبس والودجت والتنبيهات.
 */
fun prettyTime(hhmm: String?): String? {
    if (hhmm.isNullOrBlank()) return null
    // مهمة قديمة مخزّنة بأرقام عربية-هندية ("١١:٠٣"): بنصلّحها قبل القراءة
    val parts = asciiDigits(hhmm).split(":")
    val h = parts.getOrNull(0)?.toIntOrNull() ?: return hhmm
    val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
    val pm = h >= 12
    val h12 = (h % 12).let { if (it == 0) 12 else it }
    val suffix = if (Locale.getDefault().language == "ar") {
        if (pm) "م" else "ص"
    } else {
        if (pm) "PM" else "AM"
    }
    // Locale.US: الأرقام تفضل لاتينية زي باقي التطبيق مهما كانت لغة الواجهة
    return String.format(Locale.US, "%d:%02d %s", h12, m, suffix)
}

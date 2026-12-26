package com.abdullah.glasstodo

import androidx.compose.ui.unit.dp

/**
 * المقاسات اللي بتتكرر في أكتر من ملف. الأرقام دي كانت مكتوبة باليد في كل مكان،
 * ولما الترس احتاج يقف فوق الزرار، الرقم الغلط (٦٤ بدل ٧٢) خلّى اسم أول عنصر
 * يلمس الزرار. مصدر واحد أسلم.
 */
object MarkTone {
    /** التلات درجات اللي العلامة بترسم بيهم، على الأسود بس. */
    val light = androidx.compose.ui.graphics.Color(0xFFE0E0E0)
    val mid = androidx.compose.ui.graphics.Color(0xFFA0A0A0)
    val dark = androidx.compose.ui.graphics.Color(0xFF5F5F5F)
}

object Dims {
    /** قطر زرار الإضافة نفسه (مش الـ ٤٨ بتاعة عناصر القائمة). */
    val fab = 72.dp

    /** مسافة الزرار من حرف الشاشة. */
    val fabMargin = 24.dp

    /** الفراغ بين الزرار وأي قائمة بتطلع منه. */
    val menuClearance = 12.dp

    /** المسافة بين آخر عنصر في العمود وحرف الشاشة تحت: الزرار + هامشه + الفراغ. */
    val menuBottom = fabMargin + fab + menuClearance

    /** قطر دايرة التعليم في الكارت. */
    val checkRing = 30.dp
}

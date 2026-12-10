package com.abdullah.glasstodo

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** ألوان الحالة الوحيدة اللي مش جزء من الثيم (سحب، حذف، متأخر) — مكان واحد بدل ما تتكرر. */
object GtColors {
    val swipeDone = Color(0xFF2E7D32)
    val swipeDelete = Color(0xFFC62828)
    val overdue = Color(0xFFEF5350)

    /** نفس الأحمر للودجت (RemoteViews بياخد int). */
    const val overdueArgb = 0xFFEF5350.toInt()
}

/** نظام المسافات الوحيد: 8 / 16 / 24. */
object Space {
    val xs = 8.dp
    val s = 16.dp
    val m = 24.dp

    /** مساحة أسفل القوايم علشان الشريط السفلي والـ FAB. */
    val bottomClear = 150.dp
}

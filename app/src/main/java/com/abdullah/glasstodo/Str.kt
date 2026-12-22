package com.abdullah.glasstodo

/**
 * نصوص بتتقرا من الموارد بدل ما تتكتب في الكود.
 *
 * السبب: أي جملة مكتوبة هنا بالعربي كانت بتفضل عربي حتى لو الواجهة إنجليزي،
 * فاللي بيحوّل اللغة كان بيلاقي رسايل الخطأ عربي. كل حاجة بتتقال للمستخدم
 * بقت من strings.xml، ولها توأم في values-ar بنفس الكلام اللي كان مكتوب.
 */
object Str {
    fun of(id: Int, vararg args: Any): String =
        AppVersion.appContext?.getString(id, *args) ?: ""

    fun of(id: Int): String =
        AppVersion.appContext?.getString(id) ?: ""
}

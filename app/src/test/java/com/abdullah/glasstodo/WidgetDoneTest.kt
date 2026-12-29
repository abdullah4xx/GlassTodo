package com.abdullah.glasstodo

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * الودجت: المهمة اللي بتتعلم خلصت من الودجت بتفضل دقيقتين بعلامة، وبعدها بتمشي منه،
 * والمهمة اللي خلصت من التطبيق ما بتظهرش فيه أصلًا.
 */
class WidgetDoneTest {

    private fun t(id: String, done: Boolean) = Todo(id = id, text = id, done = done)

    @Test
    fun `a task checked on the widget shows through its two minutes and then leaves`() {
        val items = listOf(t("a", false), t("b", true))
        // جوّه الدقيقتين: الصف لسه باين بعلامة
        assertEquals(listOf("a", "b"), WidgetDone.visible(items, setOf("b")).map { it.id })
        // بعد الدقيقتين: الـid خرج من النافذة، والصف مشي من الودجت
        assertEquals(listOf("a"), WidgetDone.visible(items, emptySet()).map { it.id })
    }

    @Test
    fun `a task completed anywhere else never shows in the widget`() {
        val items = listOf(t("a", false), t("b", true), t("c", false))
        assertEquals(listOf("a", "c"), WidgetDone.visible(items, emptySet()).map { it.id })
    }

    @Test
    fun `unchecking a task puts it back in the widget`() {
        // اللي رجع مفتوح بعد ما كان في النافذة: مفتوح، فبيظهر مهما كانت النافذة
        val back = t("b", false)
        assertEquals(listOf("b"), WidgetDone.visible(listOf(back), setOf("b")).map { it.id })
        assertEquals(listOf("b"), WidgetDone.visible(listOf(back), emptySet()).map { it.id })
    }
}

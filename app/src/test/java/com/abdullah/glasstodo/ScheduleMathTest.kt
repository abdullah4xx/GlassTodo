package com.abdullah.glasstodo

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * الحساب اللي بيحدد المهمة بتظهر في أنهي يوم: المهمة الممتدة، وشريط الأسبوع،
 * والتأخير. الحاجات دي كانت من غير أي اختبار، وهي أول حاجة بتتكسر لو التاريخ اتحرك.
 */
class ScheduleMathTest {
    private val today = LocalDate.of(2026, 12, 26)   // السبت

    @Test
    fun aSpanShowsOnEveryDayBetweenItsEnds() {
        val t = Todo(id = "1", text = "trip", done = false, dueDate = "2026-12-24", endDate = "2026-12-28")
        assertTrue(t.occursOn(LocalDate.of(2026, 12, 24), today))
        assertTrue(t.occursOn(LocalDate.of(2026, 12, 26), today))
        assertTrue(t.occursOn(LocalDate.of(2026, 12, 28), today))
        assertFalse(t.occursOn(LocalDate.of(2026, 12, 23), today))
        assertFalse(t.occursOn(LocalDate.of(2026, 12, 29), today))
    }

    @Test
    fun aSpanNeedsAnEndAfterItsStart() {
        assertNull(Todo(id = "1", text = "t", done = false, dueDate = "2026-12-24", endDate = "2026-12-24").spanEnd())
        assertNull(Todo(id = "1", text = "t", done = false, dueDate = "2026-12-24", endDate = "2026-12-20").spanEnd())
        assertFalse(Todo(id = "1", text = "t", done = false, dueDate = "2026-12-24", endDate = "2026-12-20").isSpan())
        assertTrue(Todo(id = "1", text = "t", done = false, dueDate = "2026-12-24", endDate = "2026-12-30").isSpan())
    }

    @Test
    fun aTaskWithoutADateShowsOnlyToday() {
        val t = Todo(id = "1", text = "t", done = false)
        assertTrue(t.occursOn(today, today))
        assertFalse(t.occursOn(today.plusDays(1), today))
    }

    @Test
    fun theWeekStartsOnMondayAndHasSevenDays() {
        val week = weekOf(today)
        assertEquals(7, week.size)
        assertEquals(LocalDate.of(2026, 12, 21), week.first())
        assertEquals(LocalDate.of(2026, 12, 27), week.last())
        // يوم الاتنين نفسه لازم يفضل أول يوم، مش الأسبوع اللي قبله
        assertEquals(LocalDate.of(2026, 12, 21), weekOf(LocalDate.of(2026, 12, 21)).first())
    }

    @Test
    fun overdueIsWhenTheTargetHasPassed() {
        assertTrue(isOverdue(target = 1_000L, now = 1_500L))
        assertTrue(isOverdue(target = 1_000L, now = 1_000L))
        assertFalse(isOverdue(target = 2_000L, now = 1_500L))
    }
}

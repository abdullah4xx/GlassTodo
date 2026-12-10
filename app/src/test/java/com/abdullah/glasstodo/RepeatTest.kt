package com.abdullah.glasstodo

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** التكرار: يوم واحد، كل يوم، عدد أيام، وأيام محددة — والتنبيه بيحسب المعاد الجاي منها. */
class RepeatTest {

    private val monday = LocalDate.of(2026, 12, 7) // الاتنين

    private fun todo(
        due: LocalDate?,
        rule: String? = null,
        time: String? = null,
        done: Boolean = false,
    ) = Todo(
        id = "t", text = "task", done = done,
        dueDate = due?.toString(), time = time, repeat = rule,
    )

    @Test
    fun oneDayHappensOnlyOnItsDay() {
        val t = todo(monday)
        assertTrue(t.occursOn(monday, monday))
        assertFalse(t.occursOn(monday.plusDays(1), monday))
    }

    @Test
    fun everyDayRunsFromTheStartDate() {
        val t = todo(monday, Repeat.ALL)
        assertFalse(t.occursOn(monday.minusDays(1), monday))
        assertTrue(t.occursOn(monday, monday))
        assertTrue(t.occursOn(monday.plusDays(20), monday))
    }

    @Test
    fun countedDaysStopAfterN() {
        val t = todo(monday, Repeat.count(5))
        assertTrue(t.occursOn(monday.plusDays(4), monday))
        assertFalse(t.occursOn(monday.plusDays(5), monday))
        assertFalse(t.occursOn(monday.minusDays(1), monday))
    }

    @Test
    fun chosenDaysRepeatEveryWeek() {
        // الاتنين والأربع
        val t = todo(monday, Repeat.days(listOf(1, 3)))
        assertTrue(t.occursOn(monday, monday))
        assertTrue(t.occursOn(monday.plusDays(2), monday))
        assertFalse(t.occursOn(monday.plusDays(1), monday))
        assertTrue(t.occursOn(monday.plusDays(9), monday))
    }

    @Test
    fun noDateShowsTodayOnly() {
        val t = todo(null)
        assertTrue(t.occursOn(monday, monday))
        assertFalse(t.occursOn(monday.plusDays(1), monday))
    }

    @Test
    fun ruleStringsRoundTrip() {
        assertEquals(7, Repeat.countOf(Repeat.count(7)))
        assertEquals(2, Repeat.countOf(Repeat.count(1)))   // بيتظبط على 2
        assertEquals(60, Repeat.countOf(Repeat.count(999))) // و60 أقصى حاجة
        assertNull(Repeat.countOf("all"))
        assertEquals(setOf(1, 3, 5), Repeat.daysOf(Repeat.days(listOf(5, 1, 3, 3))))
        assertEquals(Repeat.ONCE, Repeat.days(emptyList()))
        assertEquals("Every day", Repeat.label(Repeat.ALL))
        assertEquals("7 days", Repeat.label(Repeat.count(7)))
        assertEquals("Mon Wed", Repeat.label(Repeat.days(listOf(3, 1))))
    }

    @Test
    fun nextDueSkipsDoneAndTasksWithoutTime() {
        val zone = ZoneId.systemDefault()
        val now = monday.atTime(8, 0).atZone(zone).toInstant().toEpochMilli()
        val today = monday.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()

        assertEquals(today, todo(monday, time = "09:00").nextDueAfter(now))
        assertNull(todo(monday, time = "09:00", done = true).nextDueAfter(now))
        assertNull(todo(monday, time = null).nextDueAfter(now))
    }

    @Test
    fun nextDueRollsOverToTheNextRepeat() {
        val zone = ZoneId.systemDefault()
        val now = monday.atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
        val tomorrow = monday.plusDays(1).atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        assertEquals(tomorrow, todo(monday, Repeat.ALL, "09:00").nextDueAfter(now))
        // مهمة يوم واحد فات معادها: مفيش معاد جاي
        assertNull(todo(monday, null, "09:00").nextDueAfter(now))
    }

    @Test
    fun durationLabelReadsNaturally() {
        assertEquals("No duration", durationLabel(null))
        assertEquals("45 min", durationLabel(45))
        assertEquals("2 h", durationLabel(120))
        assertEquals("1 h 30 min", durationLabel(90))
    }

    @Test
    fun dueAtUsesTheGivenDay() {
        val zone = ZoneId.systemDefault()
        val t = todo(monday, time = "07:30")
        val expected = LocalDateTime.of(monday, java.time.LocalTime.of(7, 30)).atZone(zone).toInstant().toEpochMilli()
        assertEquals(expected, t.dueAt(monday))
        assertNull(todo(monday).dueAt(monday))
    }
}

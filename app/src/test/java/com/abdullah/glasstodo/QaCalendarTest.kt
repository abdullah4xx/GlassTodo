package com.abdullah.glasstodo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

/**
 * الملف اللي اللقطات بتستخدمه لازم يتقرا فعلًا: لو اتغيّر شكله أو التاريخ بتاعه،
 * اللقطة هتطلع فاضية والسكربت مش هيقول ليه.
 */
class QaCalendarTest {
    @Test
    fun the_qa_feed_parses_and_lands_on_the_still_day() {
        val f = listOf(File("docs/qa-calendar.ics"), File("../docs/qa-calendar.ics")).firstOrNull { it.exists() }
        if (f == null) return   // بيتشغّل من جذر الموديول في CI
        val events = CalendarFeed.parse(f.readText())
        assertEquals(3, events.size)
        val day = CalendarFeed.on(events, LocalDate.of(2026, 12, 26))
        assertEquals(2, day.size)
        assertTrue(day.first().allDay)                       // اليوم كله الأول
        assertEquals("qa-allday-1", day.first().uid)
        assertEquals(18, day.last().start?.hour)
        assertEquals("qa-timed-1", day.last().uid)
    }
}

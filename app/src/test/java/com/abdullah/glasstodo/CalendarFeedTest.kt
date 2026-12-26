package com.abdullah.glasstodo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CalendarFeedTest {
    private val ics = """
        BEGIN:VCALENDAR
        VERSION:2.0
        BEGIN:VEVENT
        UID:abc-1
        SUMMARY:Chemistry revision
        DTSTART;VALUE=DATE:20261226
        DTEND;VALUE=DATE:20261227
        END:VEVENT
        BEGIN:VEVENT
        UID:abc-2
        SUMMARY:Dentist\, then pharmacy
        DTSTART;TZID=Africa/Cairo:20261226T180000
        DTEND;TZID=Africa/Cairo:20261226T190000
        END:VEVENT
        BEGIN:VEVENT
        UID:abc-3
        SUMMARY:Something on another day
        DTSTART:20261227T090000
        END:VEVENT
        END:VCALENDAR
    """.trimIndent()

    @Test
    fun parses_events_and_dates() {
        val events = CalendarFeed.parse(ics)
        assertEquals(3, events.size)
        val allDay = events.first { it.uid == "abc-1" }
        assertTrue(allDay.allDay)
        assertEquals(LocalDate.of(2026, 12, 26), allDay.start?.toLocalDate())
        assertEquals("Chemistry revision", allDay.summary)
        val timed = events.first { it.uid == "abc-2" }
        assertEquals(18, timed.start?.hour)
        assertEquals(0, timed.start?.minute)
        assertEquals("Dentist, then pharmacy", timed.summary)
    }

    @Test
    fun keeps_only_the_requested_day_in_time_order() {
        val day = CalendarFeed.on(CalendarFeed.parse(ics), LocalDate.of(2026, 12, 26))
        assertEquals(listOf("abc-1", "abc-2"), day.map { it.uid })
    }
}

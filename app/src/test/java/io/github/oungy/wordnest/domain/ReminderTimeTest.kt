package io.github.oungy.wordnest.domain

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.*
import org.junit.Test

class ReminderTimeTest {
    @Test fun schedulesOncePerLocalDayAcrossMidnight() {
        val day = ZonedDateTime.of(2026, 12, 31, 20, 0, 0, 0, ZoneId.of("Asia/Shanghai"))
        assertEquals(day.plusMinutes(1), nextReminder(day, 1201))
        assertEquals(day.plusDays(1), nextReminder(day, 1200))
        assertEquals(day.plusHours(4), nextReminder(day, 0))
        assertEquals("08:05", clockLabel(485))
        assertEquals("23:59", clockLabel(1439))
        assertTrue(runCatching { nextReminder(day, -1) }.isFailure)
        assertTrue(runCatching { nextReminder(day, 1440) }.isFailure)
    }

    @Test fun daylightSavingSkipsAndRepeatedHoursDoNotTriggerTwice() {
        val zone = ZoneId.of("America/New_York")
        val spring = ZonedDateTime.of(2026, 3, 8, 0, 0, 0, 0, zone)
        val autumn = ZonedDateTime.of(2026, 11, 1, 1, 30, 0, 0, zone)
        assertEquals(3, nextReminder(spring, 150).hour)
        assertEquals(2, nextReminder(autumn, 90).dayOfMonth)
        assertEquals(2, nextReminder(autumn.withLaterOffsetAtOverlap(), 90).dayOfMonth)
    }
}

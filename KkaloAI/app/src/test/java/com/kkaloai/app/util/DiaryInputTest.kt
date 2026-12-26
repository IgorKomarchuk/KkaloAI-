package com.kkaloai.app.util

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.Instant

class DiaryInputTest {
    private val zone = ZoneId.of("Europe/Kyiv")
    private val now = ZonedDateTime.of(2026, 4, 6, 14, 30, 0, 0, zone).toInstant()

    @Test fun usesActualInstantForToday() {
        assertEquals(now.toEpochMilli(), MealDay.timestampFor(null, now, zone))
    }

    @Test fun changingDaysPreservesCalendarDateAcrossDst() {
        listOf("2026-03-29", "2026-03-28", "2026-04-05").forEach {
            val date = LocalDate.parse(it)
            val timestamp = MealDay.timestampFor(date.toEpochDay(), now, zone)
            assertEquals(date, Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate())
            assertEquals(14, Instant.ofEpochMilli(timestamp).atZone(zone).hour)
        }
    }

    @Test fun rejectsFutureAndInvalidDates() {
        assertTrue(runCatching { MealDay.timestampFor(LocalDate.parse("2026-04-07").toEpochDay(), now, zone) }.isFailure)
        assertTrue(runCatching { MealDay.timestampFor(Long.MAX_VALUE, now, zone) }.isFailure)
    }

    @Test fun acceptsDecimalCommaOnlyWithRealNumbers() {
        assertEquals(12.5f, DiaryInput.number("12,5")!!, 0.001f)
        assertEquals(12.5f, DiaryInput.number("12.5")!!, 0.001f)
        listOf("-3","-0.1","NaN","Infinity","3,4.2","", "1e3"," ").forEach { assertNull(DiaryInput.number(it)) }
    }

    @Test fun manualEntryOnlyRequiresNameAndCalories() {
        assertTrue(DiaryInput.valid("Сирники", "300", listOf("", "", ""), ""))
        assertFalse(DiaryInput.valid("  ", "100", emptyList(), ""))
        assertFalse(DiaryInput.valid("Сік", "0", emptyList(), ""))
        assertFalse(DiaryInput.valid("Сік", "80", listOf("-1"), ""))
        assertFalse(DiaryInput.valid("Сік", "80", emptyList(), "0"))
    }
}

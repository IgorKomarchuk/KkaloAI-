package com.kkaloai.app.util

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

object MealDay {
    fun timestampFor(
        targetEpochDay: Long?,
        now: Instant = Instant.now(),
        zone: ZoneId = ZoneId.systemDefault()
    ): Long {
        if (targetEpochDay == null) return now.toEpochMilli()
        val date = LocalDate.ofEpochDay(targetEpochDay)
        val current = now.atZone(zone)
        require(!date.isAfter(current.toLocalDate()))
        if (date == current.toLocalDate()) return now.toEpochMilli()
        return date.atTime(current.toLocalTime()).atZone(zone).toInstant().toEpochMilli()
    }
}

object DiaryInput {
    private val decimal = Regex("""\d+(?:[.,]\d+)?""")

    fun number(text: String): Float? = text.trim().takeIf(decimal::matches)
        ?.replace(',', '.')?.toFloatOrNull()?.takeIf { it.isFinite() }

    fun valid(name: String, calories: String, macros: List<String>, grams: String): Boolean =
        name.isNotBlank() && name.trim().length <= 200 &&
            calories.toIntOrNull()?.let { it in 1..100_000 } == true &&
            macros.all { raw -> raw.isBlank() || number(raw)?.let { it <= 100_000f } == true } &&
            (grams.isBlank() || number(grams)?.let { it > 0 && it <= 100_000f } == true)
}

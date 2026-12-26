package com.kkaloai.app.util

import java.time.LocalDate
import java.time.ZoneId

data class DayWindow(val start: Long, val end: Long) {
    companion object {
        fun of(date: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()) = DayWindow(
            date.atStartOfDay(zone).toInstant().toEpochMilli(),
            date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        )
    }
}

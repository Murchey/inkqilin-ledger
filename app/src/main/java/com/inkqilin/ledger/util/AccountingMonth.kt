package com.inkqilin.ledger.util

import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

internal fun accountingMonthRange(month: YearMonth, day: Int, zone: ZoneId = ZoneId.systemDefault()): LongRange {
    fun start(value: YearMonth): Long = value.atDay(day.coerceIn(1, value.lengthOfMonth()))
        .atStartOfDay(zone).toInstant().toEpochMilli()
    return start(month) until start(month.plusMonths(1))
}

internal fun accountingMonthAt(timestamp: Long, day: Int, zone: ZoneId = ZoneId.systemDefault()): YearMonth {
    val localDate = Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()
    val month = YearMonth.from(localDate)
    return if (localDate.dayOfMonth < day.coerceIn(1, month.lengthOfMonth())) month.minusMonths(1) else month
}

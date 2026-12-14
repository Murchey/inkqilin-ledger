package com.inkqilin.ledger.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class AccountingMonthTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private fun at(date: String) = LocalDate.parse(date).atStartOfDay(zone).toInstant().toEpochMilli()

    @Test fun customStartSpansTwoCalendarMonths() {
        val range = accountingMonthRange(YearMonth.of(2026, 1), 15, zone)
        assertTrue(at("2026-01-15") in range)
        assertTrue(at("2026-02-14") in range)
        assertTrue(at("2026-02-15") !in range)
        assertEquals(YearMonth.of(2026, 1), accountingMonthAt(at("2026-02-14"), 15, zone))
    }

    @Test fun day31ClampsInFebruaryAndLeapYears() {
        val range = accountingMonthRange(YearMonth.of(2024, 2), 31, zone)
        assertEquals(at("2024-02-29"), range.first)
        assertEquals(at("2024-03-31") - 1, range.last)
        assertEquals(YearMonth.of(2024, 1), accountingMonthAt(at("2024-02-28"), 31, zone))
    }
}

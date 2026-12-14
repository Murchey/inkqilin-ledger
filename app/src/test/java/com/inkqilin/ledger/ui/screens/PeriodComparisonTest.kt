package com.inkqilin.ledger.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PeriodComparisonTest {
    @Test
    fun zeroPreviousTotalHasNoPercentage() {
        assertEquals(PeriodComparison.NoPreviousData, ComparePeriods(10910.43, 0.0))
    }

    @Test
    fun negativePreviousTotalHasNoPercentage() {
        assertEquals(PeriodComparison.NoPreviousData, ComparePeriods(100.0, -1.0))
    }

    @Test
    fun equalPeriodsAreZeroPercent() {
        val result = ComparePeriods(100.0, 100.0)
        assertTrue(result is PeriodComparison.Change)
        assertEquals(0.0, (result as PeriodComparison.Change).percent, 0.0001)
    }

    @Test
    fun positiveChangeIsCalculated() {
        val result = ComparePeriods(125.0, 100.0) as PeriodComparison.Change
        assertEquals(25.0, result.percent, 0.0001)
    }

    @Test
    fun negativeChangeIsCalculated() {
        val result = ComparePeriods(50.0, 100.0) as PeriodComparison.Change
        assertEquals(-50.0, result.percent, 0.0001)
    }
}

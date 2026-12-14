package com.inkqilin.ledger.util

import org.junit.Assert.assertEquals
import org.junit.Test

class AmountFormatTest {
    @Test
    fun formatsThousandsWithTwoDecimals() {
        assertEquals("10,910.43", FormatMoney(10910.43))
    }

    @Test
    fun formatsNegativeThousands() {
        assertEquals("-1,475.11", FormatMoney(-1475.11))
    }

    @Test
    fun compactFormatTrimsFractionalZeros() {
        assertEquals("1,001", FormatMoneyCompact(1001.0))
        assertEquals("1,001.08", FormatMoneyCompact(1001.08))
    }
}

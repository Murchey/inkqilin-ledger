package com.inkqilin.ledger.util

import org.junit.Assert.assertEquals
import org.junit.Test

/** 保留有效的模式选择，无效值回退为基础版。 */
class AppModeNormalizationTest {

    @Test
    fun storedSmartModeIsPreserved() {
        assertEquals(AppMode.SMART, NormalizeAppMode(AppMode.SMART.name))
    }

    @Test
    fun unknownModeFallsBackToBasic() {
        assertEquals(AppMode.BASIC, NormalizeAppMode("LEGACY"))
    }

    @Test
    fun missingValueFallsBackToBasic() {
        assertEquals(AppMode.BASIC, NormalizeAppMode(null))
    }

    @Test
    fun smartModeIsAvailableForOptInAnalysis() {
        assertEquals(true, SmartModeAvailable)
    }
}

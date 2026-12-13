package com.inkqilin.ledger.util

import org.junit.Assert.assertEquals
import org.junit.Test

/** 智能版停用后，任何持久化值都必须收敛为基础版。 */
class AppModeNormalizationTest {

    @Test
    fun storedSmartModeFallsBackToBasicWhenSmartIsRetired() {
        assertEquals(AppMode.BASIC, NormalizeAppMode(AppMode.SMART.name))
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
    fun smartModeIsNotAvailableInThisRelease() {
        assertEquals(false, SmartModeAvailable)
    }
}

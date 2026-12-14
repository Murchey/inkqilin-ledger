package com.inkqilin.ledger.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class BankStackLayersTest {
    @Test fun exposesOnlyThreeCardOutlines() {
        assertEquals(0, bankStackBackgroundLayers(1))
        assertEquals(1, bankStackBackgroundLayers(2))
        for (total in 3..20) assertEquals(2, bankStackBackgroundLayers(total))
    }
}

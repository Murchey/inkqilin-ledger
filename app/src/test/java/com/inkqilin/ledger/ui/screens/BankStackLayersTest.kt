package com.inkqilin.ledger.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class BankStackLayersTest {
    @Test fun exposesOneLayerForEveryCardUpToFive() {
        for (total in 1..5) {
            val layers = bankStackLayerCounts(total)
            assertEquals(total - 1, layers.size)
            assertEquals(total, 1 + layers.sum())
        }
    }

    @Test fun combinesCardsAfterFiveIntoOneLayer() {
        assertEquals(listOf(1, 1, 1, 1, 1), bankStackLayerCounts(6))
        assertEquals(listOf(1, 1, 1, 1, 7), bankStackLayerCounts(12))
    }
}

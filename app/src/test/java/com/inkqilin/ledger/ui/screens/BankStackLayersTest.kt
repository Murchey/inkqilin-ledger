package com.inkqilin.ledger.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BankStackLayersTest {
    @Test fun exposedCardsStayFullyOpaque() {
        for (total in 2..8) {
            for (depth in 1..minOf(total - 1, 2)) {
                for (phase in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
                    assertEquals(
                        "total=$total depth=$depth phase=$phase",
                        1f,
                        bankStackCardPose(depth, total, phase).alpha,
                        0f,
                    )
                }
            }
        }
    }

    @Test fun cardLeavingABiggerDeckFadesOnlyInTheLastSlot() {
        val atSecondSlot = bankStackCardPose(0, 5, 0.5f + 0.5f * 2f / 3f)
        assertEquals(1f, atSecondSlot.alpha, 0f)
        val beyondLastSlot = bankStackCardPose(0, 5, 1f)
        assertEquals(0f, beyondLastSlot.alpha, 0f)
    }

    @Test fun outgoingCardChangesDrawOrderWithoutJumping() {
        val before = bankStackCardPose(0, 3, 0.499f)
        val after = bankStackCardPose(0, 3, 0.501f)
        assertTrue(before.z > bankStackCardPose(1, 3, 0.499f).z)
        assertTrue(after.z < bankStackCardPose(2, 3, 0.501f).z)
        assertEquals(before.arcY, after.arcY, 0.001f)
        assertEquals(before.arcX, after.arcX, 0.001f)
        assertEquals(before.depth, after.depth, 0.001f)
    }

    @Test fun completedTurnMatchesRestingSlotsAndHidesCardsBeyondVisibleStack() {
        for (total in 2..7) {
            val returned = bankStackCardPose(0, total, 1f)
            assertEquals(minOf(total - 1, 3).toFloat(), returned.depth, 0f)
            assertEquals(0f, returned.arcX, 0f)
            assertEquals(0f, returned.arcY, 0f)
            assertEquals(if (total > 3) 0f else 1f, returned.alpha, 0f)
            for (depth in 1..minOf(total - 1, 3)) {
                val end = bankStackCardPose(depth, total, 1f)
                assertEquals(depth - 1f, end.depth, 0f)
                assertEquals(1f, end.alpha, 0f)
            }
        }
    }

    @Test fun exposesOnlyThreeCardOutlines() {
        assertEquals(0, bankStackBackgroundLayers(1))
        assertEquals(1, bankStackBackgroundLayers(2))
        for (total in 3..20) assertEquals(2, bankStackBackgroundLayers(total))
    }
}

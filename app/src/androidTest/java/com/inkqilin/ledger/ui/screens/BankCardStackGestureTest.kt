package com.inkqilin.ledger.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.inkqilin.ledger.data.BankAccount
import com.inkqilin.ledger.data.BankAccountBalance
import org.junit.Rule
import org.junit.Test

class BankCardStackGestureTest {
    @get:Rule val rule = createComposeRule()

    private var manageClicks = 0

    private fun showStack(total: Int, fontScale: Float = 1f) {
        val accounts = (1 until total).map { id -> BankAccountBalance(
            BankAccount(id = id.toLong(), name = "Account " + id, bankName = "Test bank", openingBalance = 1000.0), 1000.0,
        ) }
        rule.setContent {
            val density = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density.density, fontScale)
            ) {
            MaterialTheme {
                LazyColumn(Modifier.fillMaxSize().testTag("home-list")) {
                    item { BankCardStack(accounts, listOf("CNY"), { manageClicks++ }) { DefaultCard() } }
                    items(30) { Text("Row " + it, Modifier.fillMaxWidth().height(64.dp)) }
                }
            }
            }
        }
    }

    @Composable private fun DefaultCard() {
        Box(Modifier.fillMaxWidth().height(230.dp).padding(24.dp)) { Text("Monthly balance") }
    }

    @Test fun removingAccountDuringSettleResetsTheStack() {
        val account = BankAccountBalance(
            BankAccount(id = 1L, name = "Disposable card", bankName = "Test bank", openingBalance = 10.0), 10.0,
        )
        val accounts = androidx.compose.runtime.mutableStateOf(listOf(account))
        rule.setContent {
            MaterialTheme {
                BankCardStack(accounts.value, listOf("CNY"), {}) { DefaultCard() }
            }
        }
        rule.mainClock.autoAdvance = false
        rule.onNode(hasStateDescription("第 1 张，共 2 张")).performTouchInput {
            swipe(Offset(center.x, height * 0.8f), Offset(center.x, height * 0.2f), 70)
        }
        rule.mainClock.advanceTimeBy(80)
        rule.runOnIdle { accounts.value = emptyList() }
        rule.mainClock.advanceTimeBy(700)
        rule.mainClock.autoAdvance = true
        rule.onNodeWithText("上下滑动 · 1 / 1").assertExists()
        rule.onNodeWithText("Monthly balance").assertIsDisplayed()
        rule.onNode(hasStateDescription("第 1 张，共 1 张")).performTouchInput { swipeUp() }
        rule.onNodeWithText("上下滑动 · 1 / 1").assertExists()
    }

    @Test fun exposedHeadersAndManageButtonStayInsideCardAtLargeFont() {
        showStack(5, fontScale = 1.5f)
        rule.onNodeWithTag("bank-stack-header-1", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("bank-stack-header-2", useUnmergedTree = true).assertIsDisplayed()
        val card = rule.onNode(hasStateDescription("第 1 张，共 5 张"))
        card.performTouchInput {
            swipe(Offset(center.x, height * 0.8f), Offset(center.x, height * 0.2f), 400)
        }
        val button = rule.onNodeWithText("管理银行卡").assertIsDisplayed()
        val bounds = rule.onNode(hasStateDescription("第 2 张，共 5 张")).fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertTrue(bounds.contains(button.fetchSemanticsNode().boundsInRoot.bottomRight))
        button.performClick()
        rule.runOnIdle { org.junit.Assert.assertEquals(1, manageClicks) }
    }

    @Test fun heldCardTracksEveryDragAndReversesBeforeRelease() {
        showStack(3)
        val stack = rule.onNode(hasStateDescription("第 1 张，共 3 张"))
        val card = rule.onNodeWithTag("bank-stack-card-0", useUnmergedTree = true)
        val before = card.fetchSemanticsNode().boundsInRoot
        stack.performTouchInput { down(Offset(center.x, height * 0.85f)); moveBy(Offset(0f, -height * 0.15f), 100) }
        rule.waitForIdle()
        val first = card.fetchSemanticsNode().boundsInRoot
        stack.performTouchInput { moveBy(Offset(0f, -40f), 100) }
        rule.waitForIdle()
        val second = card.fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertTrue(first.center.y < before.center.y)
        org.junit.Assert.assertEquals(-40f, second.center.y - first.center.y, 2f)
        stack.performTouchInput { moveBy(Offset(0f, 30f), 100) }
        rule.waitForIdle()
        val reversed = card.fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertEquals(30f, reversed.center.y - second.center.y, 2f)
        stack.performTouchInput { up() }
        rule.waitForIdle()
        rule.onNodeWithText("上下滑动 · 1 / 3").assertExists()
    }

    @Test fun fastSwipeMovesCardAndStackProportionallyToPointerDistance() {
        showStack(3)
        val stack = rule.onNode(hasStateDescription("第 1 张，共 3 张"))
        val top = rule.onNodeWithTag("bank-stack-card-0", useUnmergedTree = true)
        val back = rule.onNodeWithTag("bank-stack-card-1", useUnmergedTree = true)
        val topStart = top.fetchSemanticsNode().boundsInRoot
        val backStart = back.fetchSemanticsNode().boundsInRoot
        val stackHeight = stack.fetchSemanticsNode().boundsInRoot.height
        stack.performTouchInput { down(Offset(center.x, height * 0.85f)); moveBy(Offset(0f, -height * 0.45f), 30) }
        rule.waitForIdle()
        val topFast = top.fetchSemanticsNode().boundsInRoot
        val backFast = back.fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertTrue(topStart.center.y - topFast.center.y > stackHeight * 0.30f)
        org.junit.Assert.assertTrue("backStart=$backStart backFast=$backFast", kotlin.math.abs(backFast.center.y - backStart.center.y) > 1f)
        stack.performTouchInput { up() }
        rule.waitForIdle()
    }

    @Test fun newDragOwnsPositionWhilePreviousSettleWouldStillBeRunning() {
        showStack(5)
        rule.mainClock.autoAdvance = false
        rule.onNode(hasStateDescription("第 1 张，共 5 张")).performTouchInput {
            swipe(Offset(center.x, height * 0.8f), Offset(center.x, height * 0.2f), 70)
        }
        rule.mainClock.advanceTimeBy(80)
        rule.onNode(hasStateDescription("第 1 张，共 5 张")).performTouchInput {
            down(Offset(center.x, height * 0.8f))
            moveBy(Offset(0f, -height * 0.15f), 30)
        }
        rule.mainClock.advanceTimeByFrame()
        val current = rule.onNode(hasStateDescription("第 2 张，共 5 张"))
        val top = rule.onNodeWithTag("bank-stack-card-0", useUnmergedTree = true)
        val held = top.fetchSemanticsNode().boundsInRoot
        rule.mainClock.advanceTimeBy(120)
        val stillHeld = top.fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertEquals(held, stillHeld)
        current.performTouchInput { moveBy(Offset(0f, -40f), 16) }
        rule.mainClock.advanceTimeByFrame()
        val moved = top.fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertEquals(-40f, moved.center.y - held.center.y, 2f)
        current.performTouchInput { moveBy(Offset(0f, -height * 0.2f), 16); up() }
        rule.mainClock.advanceTimeBy(700)
        rule.mainClock.autoAdvance = true
        rule.onNodeWithText("上下滑动 · 3 / 5").assertExists()
    }

    @Test fun reverseDragCanTakeOverAnUnfinishedForwardTurn() {
        showStack(5)
        rule.mainClock.autoAdvance = false
        rule.onNode(hasStateDescription("第 1 张，共 5 张")).performTouchInput {
            swipe(Offset(center.x, height * 0.8f), Offset(center.x, height * 0.2f), 70)
        }
        rule.mainClock.advanceTimeBy(80)
        rule.onNode(hasStateDescription("第 1 张，共 5 张")).performTouchInput {
            down(Offset(center.x, height * 0.2f))
            moveBy(Offset(0f, height * 0.25f), 30)
        }
        rule.mainClock.advanceTimeByFrame()
        val current = rule.onNode(hasStateDescription("第 2 张，共 5 张"))
        val top = rule.onNodeWithTag("bank-stack-card-1", useUnmergedTree = true)
        val held = top.fetchSemanticsNode().boundsInRoot
        rule.mainClock.advanceTimeBy(120)
        org.junit.Assert.assertEquals(held, top.fetchSemanticsNode().boundsInRoot)
        current.performTouchInput { moveBy(Offset(0f, 40f), 16) }
        rule.mainClock.advanceTimeByFrame()
        org.junit.Assert.assertEquals(40f, top.fetchSemanticsNode().boundsInRoot.center.y - held.center.y, 2f)
        current.performTouchInput { up() }
        rule.mainClock.advanceTimeBy(700)
        rule.mainClock.autoAdvance = true
        rule.onNodeWithText("上下滑动 · 1 / 5").assertExists()
    }

    @Test fun consecutiveFastSwipesFinishBothTurns() {
        showStack(5)
        val stack = rule.onNode(hasStateDescription("第 1 张，共 5 张"))
        rule.mainClock.autoAdvance = false
        stack.performTouchInput {
            swipe(Offset(center.x, height * 0.8f), Offset(center.x, height * 0.2f), 70)
            swipe(Offset(center.x, height * 0.8f), Offset(center.x, height * 0.2f), 70)
        }
        rule.mainClock.advanceTimeBy(1200)
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        rule.onNodeWithText("上下滑动 · 3 / 5").assertExists()
    }

    @Test fun topCardFollowsArcBeforeItJoinsTheBottom() {
        showStack(3)
        val stack = rule.onNode(hasStateDescription("第 1 张，共 3 张"))
        val before = rule.onNodeWithTag("bank-stack-card-0", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        rule.mainClock.autoAdvance = false
        val actions = stack.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.CustomActions]
        rule.runOnIdle { actions.first { it.label == "下一张卡片" }.action() }
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeBy(80)
        val outgoing = rule.onNodeWithTag("bank-stack-card-0", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertTrue("before=$before outgoing=$outgoing", outgoing.top < before.top)
        org.junit.Assert.assertTrue(outgoing.left > before.left)
        rule.onNodeWithText("上下滑动 · 1 / 3").assertExists()
        rule.mainClock.advanceTimeBy(500)
        rule.mainClock.autoAdvance = true
        rule.onNodeWithText("上下滑动 · 2 / 3").assertExists()
        val after = rule.onNodeWithTag("bank-stack-card-0", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertEquals(before, after)
    }

    @Test fun verticalDragTurnsBothWaysAndShortDragReturns() {
        showStack(7)
        rule.onNodeWithText("+2 张", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithText("上下滑动 · 1 / 7").assertExists()
        val first = rule.onNode(hasStateDescription("第 1 张，共 7 张"))
        val boundsBefore = first.fetchSemanticsNode().boundsInRoot
        first.performTouchInput { swipe(Offset(center.x, height * 0.65f), Offset(center.x, height * 0.55f), 300) }
        rule.waitForIdle()
        rule.onNodeWithText("上下滑动 · 1 / 7").assertExists()
        first.performTouchInput { swipe(Offset(center.x, height * 0.8f), Offset(center.x, height * 0.2f), 400) }
        rule.waitForIdle()
        rule.onNodeWithText("上下滑动 · 2 / 7").assertExists()
        org.junit.Assert.assertEquals(boundsBefore, rule.onNode(hasStateDescription("第 2 张，共 7 张")).fetchSemanticsNode().boundsInRoot)
        rule.onNode(hasStateDescription("第 2 张，共 7 张")).performTouchInput {
            swipe(Offset(center.x, height * 0.2f), Offset(center.x, height * 0.8f), 400)
        }
        rule.waitForIdle()
        rule.onNodeWithText("上下滑动 · 1 / 7").assertExists()
        rule.onNodeWithTag("home-list").performTouchInput { swipeUp(startY = height * 0.85f, endY = height * 0.5f) }
        rule.waitForIdle()
        org.junit.Assert.assertTrue(rule.onNodeWithTag("home-list").fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange].value() > 0f)
    }

    @Test fun extraCardsRemainAccessibleWithThreeVisibleOutlines() {
        showStack(5)
        rule.onNodeWithText("上下滑动 · 1 / 5").assertExists()
        rule.onNodeWithText("Monthly balance").assertExists()
        rule.onNode(hasStateDescription("第 1 张，共 5 张")).performTouchInput {
            swipe(Offset(center.x, height * 0.2f), Offset(center.x, height * 0.8f), 400)
        }
        rule.onNodeWithText("上下滑动 · 5 / 5").assertExists()
        rule.onNodeWithText("Account 4").assertIsDisplayed()
    }
}

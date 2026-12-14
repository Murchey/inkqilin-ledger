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

    private fun showStack(total: Int) {
        val accounts = (1 until total).map { id -> BankAccountBalance(
            BankAccount(id = id.toLong(), name = "Account " + id, bankName = "Test bank", openingBalance = 1000.0), 1000.0,
        ) }
        rule.setContent {
            MaterialTheme {
                LazyColumn(Modifier.fillMaxSize().testTag("home-list")) {
                    item { BankCardStack(accounts, listOf("CNY"), {}) { DefaultCard() } }
                    items(30) { Text("Row " + it, Modifier.fillMaxWidth().height(64.dp)) }
                }
            }
        }
    }

    @Composable private fun DefaultCard() {
        Box(Modifier.fillMaxWidth().height(230.dp).padding(24.dp)) { Text("Monthly balance") }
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

package com.inkqilin.ledger.ui.screens

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.inkqilin.ledger.data.BankAccount
import com.inkqilin.ledger.data.BankAccountBalance
import com.inkqilin.ledger.data.CurrencyAsset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class BankAccountEditorTest {
    @get:Rule val rule = createComposeRule()

    private val cny = CurrencyAsset(code = "CNY", symbol = "¥", name = "人民币", cardColor = "#43A047", isDefault = true)

    private fun original(balance: Double = 987.655) = BankAccountBalance(
        BankAccount(id = 7L, name = "工资卡", bankName = "测试银行", lastFour = "1234", openingBalance = 1000.0, exportKey = "stable-key"),
        balance = balance,
    )

    @Test fun metadataOnlySaveSendsExactBalanceAndOriginalExportKey() {
        var saved: BankAccount? = null
        var savedBalance = Double.NaN
        var savedBalanceChanged = true
        rule.setContent {
            MaterialTheme {
                BankAccountEditor(
                    original = original(),
                    currencies = listOf(cny),
                    busy = false,
                    error = null,
                    onClearError = {},
                    onSave = { account, balance, balanceChanged ->
                        saved = account
                        savedBalance = balance
                        savedBalanceChanged = balanceChanged
                    },
                    onDelete = {},
                )
            }
        }
        rule.onNodeWithTag("bank-account-name").performTextReplacement("改名卡")
        rule.onNodeWithText("保存").performClick()
        rule.waitForIdle()
        val account = checkNotNull(saved)
        assertEquals("改名卡", account.name)
        assertEquals(7L, account.id)
        assertEquals("stable-key", account.exportKey)
        assertEquals(987.655, savedBalance, 0.0)
        assertFalse(savedBalanceChanged)
    }

    @Test fun editedBalanceIsSentAsChanged() {
        var savedBalance = Double.NaN
        var savedBalanceChanged = false
        rule.setContent {
            MaterialTheme {
                BankAccountEditor(
                    original = original(),
                    currencies = listOf(cny),
                    busy = false,
                    error = null,
                    onClearError = {},
                    onSave = { _, balance, balanceChanged ->
                        savedBalance = balance
                        savedBalanceChanged = balanceChanged
                    },
                    onDelete = {},
                )
            }
        }
        rule.onNodeWithTag("bank-account-balance").performTextReplacement("900.50")
        rule.onNodeWithText("保存").performClick()
        rule.waitForIdle()
        assertEquals(900.5, savedBalance, 0.0)
        assertTrue(savedBalanceChanged)
    }

    @Test fun removeNeedsConfirmationAndSendsAccountId() {
        var removedId: Long? = null
        rule.setContent {
            MaterialTheme {
                BankAccountEditor(
                    original = original(),
                    currencies = listOf(cny),
                    busy = false,
                    error = null,
                    onClearError = {},
                    onSave = { _, _, _ -> },
                    onDelete = { removedId = it },
                )
            }
        }
        rule.onNodeWithText("移除银行卡").performClick()
        rule.onNodeWithText("移除银行卡？").assertExists()
        rule.onNodeWithText("取消").performClick()
        rule.onNodeWithText("移除银行卡？").assertDoesNotExist()
        rule.onNodeWithText("移除银行卡").performClick()
        rule.onNodeWithText("移除").performClick()
        rule.waitForIdle()
        assertEquals(7L, removedId)
    }

    @Test fun busyDisablesSaveAndRemoveActions() {
        rule.setContent {
            MaterialTheme {
                BankAccountEditor(
                    original = original(),
                    currencies = listOf(cny),
                    busy = true,
                    error = null,
                    onClearError = {},
                    onSave = { _, _, _ -> },
                    onDelete = {},
                )
            }
        }
        rule.onNodeWithText("保存").assertIsNotEnabled()
        rule.onNodeWithText("移除银行卡").assertIsNotEnabled()
    }
}

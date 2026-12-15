package com.inkqilin.ledger.ui.screens

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.inkqilin.ledger.data.BankAccount
import com.inkqilin.ledger.data.BankAccountBalance
import com.inkqilin.ledger.data.BankAccountType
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

    private fun openBalanceKeypad() {
        rule.onNodeWithTag("bank-account-balance").performScrollTo().performClick()
        rule.waitForIdle()
    }

    /** 应用内金额键盘：按无障碍描述点键，避免与余额展示文本重名。 */
    private fun tapKeys(vararg descriptions: String) {
        descriptions.forEach { rule.onNodeWithContentDescription(it).performClick() }
        rule.waitForIdle()
    }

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
        rule.onNodeWithText("保存").performScrollTo().performClick()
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
        // 余额不再使用系统输入法：点击余额 → 应用内金额键盘清零后重新输入。
        openBalanceKeypad()
        tapKeys("清除", "9", "0", "0", "小数点", "5", "0", "完成")
        rule.onNodeWithText("保存").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(900.5, savedBalance, 0.0)
        assertTrue(savedBalanceChanged)
    }

    @Test fun choosingCreditCardTypeDoesNotRewriteUntouchedBalance() {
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
        rule.onNodeWithText("信用卡").performClick()
        rule.onNodeWithText("保存").performScrollTo().performClick()
        rule.waitForIdle()
        val account = checkNotNull(saved)
        assertEquals(BankAccountType.CREDIT, account.type)
        assertEquals(7L, account.id)
        assertEquals("stable-key", account.exportKey)
        // 只改类型仍属于 metadata-only：余额保持原始精确值，不触发期初重算。
        assertEquals(987.655, savedBalance, 0.0)
        assertFalse(savedBalanceChanged)
    }

    @Test fun negativeCardBalanceEntersThroughSignedKeypadAndIsSavedAsChanged() {
        var saved: BankAccount? = null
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
                    onSave = { account, balance, balanceChanged ->
                        saved = account
                        savedBalance = balance
                        savedBalanceChanged = balanceChanged
                    },
                    onDelete = {},
                )
            }
        }
        openBalanceKeypad()
        // 现有余额 987.66：清零后用一元负号输入信用卡欠款。
        tapKeys("清除", "减", "8", "8", "8", "完成")
        rule.onNodeWithText("保存").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(BankAccountType.DEBIT, checkNotNull(saved).type)
        assertEquals(-888.0, savedBalance, 0.0)
        assertTrue(savedBalanceChanged)
    }

    @Test fun newHuabeiCreditCardSavesTypeAndSignedBalance() {
        var saved: BankAccount? = null
        var savedBalance = Double.NaN
        var savedBalanceChanged = false
        rule.setContent {
            MaterialTheme {
                BankAccountEditor(
                    original = null,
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
        rule.onNodeWithTag("bank-account-name").performTextReplacement("花呗")
        rule.onNodeWithText("信用卡").performClick()
        openBalanceKeypad()
        tapKeys("减", "1", "2", "3", "小数点", "4", "5", "完成")
        rule.onNodeWithText("保存").performScrollTo().performClick()
        rule.waitForIdle()
        val account = checkNotNull(saved)
        assertEquals(0L, account.id)
        assertEquals("花呗", account.name)
        assertEquals(BankAccountType.CREDIT, account.type)
        assertEquals(-123.45, savedBalance, 0.0)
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
        rule.onNodeWithText("移除银行卡").performScrollTo().performClick()
        rule.onNodeWithText("移除银行卡？").assertExists()
        rule.onNodeWithText("取消").performClick()
        rule.onNodeWithText("移除银行卡？").assertDoesNotExist()
        rule.onNodeWithText("移除银行卡").performScrollTo().performClick()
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

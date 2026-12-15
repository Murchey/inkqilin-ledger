package com.inkqilin.ledger.ui.screens

import com.inkqilin.ledger.data.BankAccount
import com.inkqilin.ledger.data.BankAccountBalance
import com.inkqilin.ledger.data.BankAccountType
import com.inkqilin.ledger.data.Category
import com.inkqilin.ledger.data.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 记一笔/编辑账单「还款/转账」表单的纯 JVM 回归，不需要 Room/Android/Compose。 */
class TransactionEntryPolicyTest {

    private fun account(id: Long, currency: String = "CNY", type: BankAccountType = BankAccountType.DEBIT) =
        BankAccountBalance(
            BankAccount(
                id = id, name = "账户$id", bankName = "测试银行", currency = currency,
                openingBalance = 0.0, type = type,
            ),
            0.0,
        )

    private val accounts = listOf(
        account(1L, "CNY"),
        account(2L, "CNY"),
        account(3L, "USD"),
        account(4L, "CNY", BankAccountType.CREDIT),
    )

    @Test
    fun primaryTabIsExactlyRepaymentTransferWithRepaymentAndTransferSecondaryChoices() {
        assertEquals(
            listOf("支出", "收入", "还款/转账"),
            transactionPrimaryTypes.map { it.second },
        )
        assertEquals(
            listOf(TransactionType.REPAYMENT, TransactionType.TRANSFER),
            repaymentTransferTypes.map { it.first },
        )
        assertEquals(listOf("还款", "转账"), repaymentTransferTypes.map { it.second })
        // 「还款/转账」入口默认落在还款，转账是次级选择。
        assertEquals(TransactionType.REPAYMENT, repaymentTransferTypes.first().first)
    }

    @Test
    fun repaymentAndTransferSharePrimaryTabAndKeepRepaymentCategory() {
        assertTrue(isRepaymentOrTransfer(TransactionType.REPAYMENT))
        assertTrue(isRepaymentOrTransfer(TransactionType.TRANSFER))
        assertFalse(isRepaymentOrTransfer(TransactionType.EXPENSE))
        assertFalse(isRepaymentOrTransfer(TransactionType.INCOME))

        val userCategories = listOf(Category(name = "餐饮", icon = "🍜", type = TransactionType.EXPENSE))
        assertEquals(listOf("信用卡还款"), entryCategoriesFor(TransactionType.REPAYMENT, userCategories).map { it.name })
        assertEquals(listOf("账户转账"), entryCategoriesFor(TransactionType.TRANSFER, userCategories).map { it.name })
        assertEquals(TransactionType.TRANSFER, transferCategory.type)
        assertEquals("账户转账", transferCategory.name)
        assertEquals("", defaultCategoryFor(TransactionType.EXPENSE))
    }

    @Test
    fun destinationOptionsAreSameCurrencyAndNeverTheSourceAccount() {
        assertEquals(
            listOf(2L, 4L),
            transferDestinationAccounts(accounts, "CNY", 1L).map { it.account.id },
        )
        assertEquals(
            listOf(1L, 2L, 4L),
            transferDestinationAccounts(accounts, "CNY", 3L).map { it.account.id },
        )
    }

    @Test
    fun currencyAlwaysFollowsSelectedSourceAccount() {
        assertEquals("USD", currencyAfterSourceSelection("CNY", account(3L, "USD")))
        assertEquals("CNY", currencyAfterSourceSelection("CNY", null))
    }

    @Test
    fun changingSourceKeepsOnlyStillValidDestination() {
        // 转出换成另一个同币种账户，原转入仍合法：保留。
        assertEquals(2L, destinationAfterSourceChange(1L, 2L, accounts, "CNY"))
        // 转出就是原转入账户：必须清空，避免转出=转入。
        assertNull(destinationAfterSourceChange(2L, 2L, accounts, "CNY"))
        // 转出币种变化后，原转入不再同币种：清空。
        assertNull(destinationAfterSourceChange(3L, 2L, accounts, "USD"))
        // 清空转出时一并清空转入。
        assertNull(destinationAfterSourceChange(null, 2L, accounts, "CNY"))
    }

    @Test
    fun transferValidationRequiresDistinctSameCurrencyAccounts() {
        assertNull(transferValidationError(accounts, "CNY", 1L, 2L))
        assertTrue(isValidTransfer(accounts, "CNY", 1L, 2L))

        assertNotNull(transferValidationError(accounts, "CNY", null, 2L))
        assertNotNull(transferValidationError(accounts, "CNY", 1L, null))
        assertNotNull(transferValidationError(accounts, "CNY", 1L, 1L))
        assertNotNull(transferValidationError(accounts, "CNY", 1L, 3L))
        // 币种参数必须与转出账户一致（例如外部把币种改回 CNY 但转出是 USD 账户）。
        assertNotNull(transferValidationError(accounts, "CNY", 3L, 2L))
        assertFalse(isValidTransfer(accounts, "CNY", 1L, 3L))
    }
}

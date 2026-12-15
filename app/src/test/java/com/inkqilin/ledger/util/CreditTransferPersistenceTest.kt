package com.inkqilin.ledger.util

import com.inkqilin.ledger.data.BankAccount
import com.inkqilin.ledger.data.BankAccountBalance
import com.inkqilin.ledger.data.BankAccountType
import com.inkqilin.ledger.data.Transaction
import com.inkqilin.ledger.data.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 信用卡/还款导入导出的纯逻辑回归（不需要 Room/Android）。 */
class CreditTransferPersistenceTest {

    @Test
    fun typeLabelsAndParserRoundTripRepaymentDistinctFromIncome() {
        assertEquals("支出", transactionTypeLabel(TransactionType.EXPENSE))
        assertEquals("收入", transactionTypeLabel(TransactionType.INCOME))
        assertEquals("还款", transactionTypeLabel(TransactionType.REPAYMENT))
        assertEquals(TransactionType.EXPENSE, parseTransactionType("支出"))
        assertEquals(TransactionType.INCOME, parseTransactionType("收入"))
        assertEquals(TransactionType.REPAYMENT, parseTransactionType("还款"))
        // 枚举名兼容，便于旧/手工 CSV 使用英文类型。
        assertEquals(TransactionType.REPAYMENT, parseTransactionType("REPAYMENT"))
        assertEquals(TransactionType.INCOME, parseTransactionType("income"))
        assertNull(parseTransactionType("不计收支"))
    }

    @Test
    fun bankPayloadKeepsCreditTypeAndRepaymentCountsPositiveForOpeningBalance() {
        val account = BankAccount(id = 5, name = "花呗", bankName = "支付宝", openingBalance = -500.0,
            exportKey = "credit-key", type = BankAccountType.CREDIT)
        val expense = Transaction(amount = 200.0, category = "购物", note = "", date = 1,
            type = TransactionType.EXPENSE, currency = "CNY", bankAccountId = 5)
        val repayment = Transaction(amount = 100.0, category = "信用卡还款", note = "", date = 2,
            type = TransactionType.REPAYMENT, currency = "CNY", bankAccountId = 5)

        val payload = bankTransferPayloads(listOf(BankAccountBalance(account, -600.0)), listOf(expense, repayment)).getValue(5L)
        assertEquals(true, payload.contains("\"type\":\"CREDIT\""))
        val decoded = checkNotNull(decodeBankAccount(payload))
        assertEquals(BankAccountType.CREDIT, decoded.type)
        assertEquals("credit-key", decoded.exportKey)
        // -600 = opening - 200 + 100；若把还款当支出，反推期初会被误算成 -300。
        assertEquals(-500.0, decoded.openingBalance, 0.0)
    }

    @Test
    fun legacyPayloadWithoutTypeDefaultsToDebit() {
        val decoded = checkNotNull(decodeBankAccount(
            """{"key":"legacy-key","name":"旧卡","bank":"旧银行","lastFour":"1234","currency":"CNY","openingBalance":10.0}"""
        ))
        assertEquals(BankAccountType.DEBIT, decoded.type)
        assertEquals("legacy-key", decoded.exportKey)
        assertNull(decodeBankAccount(""))
    }
}

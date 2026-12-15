package com.inkqilin.ledger.ui.screens

import androidx.compose.ui.graphics.Color
import com.inkqilin.ledger.data.BankAccount
import com.inkqilin.ledger.data.BankAccountBalance
import com.inkqilin.ledger.data.Transaction
import com.inkqilin.ledger.data.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Calendar

/**
 * 账户间转账（TransactionType.TRANSFER）的只读展示/统计口径回归：
 * 只生成一条账单行，展示「转出 → 转入」；金额中性，不计入收入/支出/预算/趋势/币种汇总。
 */
class TransferDisplayTest {

    private val zone: ZoneId = ZoneId.systemDefault()

    private fun at(year: Int, month: Int, day: Int, hour: Int = 12): Long =
        LocalDate.of(year, month, day).atStartOfDay(zone).plusHours(hour.toLong())
            .toInstant().toEpochMilli()

    private fun tx(
        amount: Double,
        type: TransactionType,
        date: Long,
        currency: String = "CNY",
        category: String = if (type == TransactionType.TRANSFER) "账户转账" else "餐饮",
        bankAccountId: Long? = null,
        transferToAccountId: Long? = null,
    ) = Transaction(
        amount = amount,
        category = category,
        note = "",
        date = date,
        type = type,
        currency = currency,
        bankAccountId = bankAccountId,
        transferToAccountId = transferToAccountId,
    )

    private fun account(
        id: Long,
        name: String,
        bankName: String,
        lastFour: String = "1234",
    ) = BankAccountBalance(
        account = BankAccount(
            id = id,
            name = name,
            bankName = bankName,
            lastFour = lastFour,
            currency = "CNY",
            openingBalance = 0.0,
        ),
        balance = 0.0,
    )

    @Test
    fun periodSummaryKeepsOneTransferRowButExcludesItFromIncomeAndExpense() {
        val date = at(2026, 12, 10)
        val summary = BuildPeriodSummary(
            allTransactions = listOf(
                tx(10.0, TransactionType.EXPENSE, date),
                tx(20.0, TransactionType.INCOME, date, category = "工资"),
                tx(300.0, TransactionType.TRANSFER, date, bankAccountId = 1, transferToAccountId = 2),
            ),
            selectedPeriod = 2,
            selectedYearMonth = 2026 to 11,
            monthStartDay = 1,
        )

        assertEquals(3, summary.transactions.size)
        assertEquals(1, summary.transactions.count { it.type == TransactionType.TRANSFER })
        assertTrue(summary.transactions.any { it.type == TransactionType.TRANSFER && it.bankAccountId == 1L && it.transferToAccountId == 2L })
        assertEquals(20.0, summary.income, 0.0001)
        assertEquals(10.0, summary.expense, 0.0001)
    }

    @Test
    fun dayGroupsKeepTransferRowButExcludeItFromDailyTotals() {
        val date = at(2026, 12, 10)
        val groups = BuildDayTransactionGroups(
            allTransactions = listOf(
                tx(10.0, TransactionType.EXPENSE, date),
                tx(300.0, TransactionType.TRANSFER, date, bankAccountId = 1, transferToAccountId = 2),
            ),
            selectedYearMonth = 2026 to 11,
            monthStartDay = 1,
        )

        val group = groups.single()
        assertEquals(2, group.transactions.size)
        assertEquals(1, group.transactions.count { it.type == TransactionType.TRANSFER })
        assertEquals(0.0, group.income, 0.0001)
        assertEquals(10.0, group.expense, 0.0001)
        assertEquals(-10.0, group.balance, 0.0001)
    }

    @Test
    fun currencySummariesIgnoreTransferOnlyCurrenciesAndAmounts() {
        val date = at(2026, 12, 10)
        val summaries = BuildCurrencySummaries(
            listOf(
                tx(10.0, TransactionType.EXPENSE, date),
                tx(100.0, TransactionType.TRANSFER, date, bankAccountId = 1, transferToAccountId = 2),
                tx(50.0, TransactionType.TRANSFER, date, currency = "USD", bankAccountId = 3, transferToAccountId = 4),
            )
        )

        assertEquals(setOf("CNY"), summaries.keys)
        val cny = summaries.getValue("CNY")
        assertEquals(0.0, cny.income, 0.0001)
        assertEquals(10.0, cny.expense, 0.0001)
    }

    @Test
    fun recentExpenseTrendAndBudgetIgnoreTransfer() {
        val now = ZonedDateTime.of(2026, 12, 10, 12, 0, 0, 0, zone)
        val date = now.toInstant().toEpochMilli()
        val rows = listOf(
            tx(30.0, TransactionType.EXPENSE, date),
            tx(800.0, TransactionType.TRANSFER, date, bankAccountId = 1, transferToAccountId = 2),
        )

        val trend = BuildRecentExpenseTrend(rows, "CNY", date, zone)
        assertEquals(30.0, trend.last().second, 0.0001)

        val budget = BuildBudgetMonthExpense(rows, 2026, Calendar.DECEMBER, "CNY", 1)
        assertEquals(30.0, budget, 0.0001)
    }

    @Test
    fun transferAmountIsUnsignedAndUsesSuppliedNeutralColor() {
        val incomeColor = Color(0xFF2E7D32)
        val expenseColor = Color(0xFFC62828)
        val repaymentColor = Color(0xFF715CFF)
        val transferColor = Color(0xFF6B7280)

        val transfer = transactionAmountStyle(
            TransactionType.TRANSFER,
            incomeColor,
            expenseColor,
            repaymentColor,
            transferColor,
        )
        val income = transactionAmountStyle(TransactionType.INCOME, incomeColor, expenseColor, repaymentColor)
        val expense = transactionAmountStyle(TransactionType.EXPENSE, incomeColor, expenseColor, repaymentColor)
        val repayment = transactionAmountStyle(TransactionType.REPAYMENT, incomeColor, expenseColor, repaymentColor)

        assertEquals("", transfer.sign)
        assertNotEquals(income.sign, transfer.sign)
        assertNotEquals(expense.sign, transfer.sign)
        assertNotEquals(repayment.sign, transfer.sign)
        assertEquals(transferColor, transfer.color)
        assertNotEquals(income.color, transfer.color)
        assertNotEquals(expense.color, transfer.color)
        assertNotEquals(repayment.color, transfer.color)
    }

    @Test
    fun transferLabelShowsSourceToDestinationAndFallsBackWhenOneSideIsMissing() {
        val labels = bankAccountLabels(
            listOf(
                account(1, name = "微信余额", bankName = "微信", lastFour = ""),
                account(2, name = "工资卡", bankName = "招商银行"),
            )
        )
        val transfer = tx(
            100.0,
            TransactionType.TRANSFER,
            at(2026, 12, 10),
            bankAccountId = 1,
            transferToAccountId = 2,
        )

        assertEquals("微信余额 → 招商银行 · 工资卡 · 1234", transferAccountsLabel(transfer, labels))

        val missingDestination = transfer.copy(transferToAccountId = 99)
        assertEquals("微信余额 → $TransferUnknownAccountLabel", transferAccountsLabel(missingDestination, labels))

        val missingSource = transfer.copy(bankAccountId = 99)
        assertEquals("$TransferUnknownAccountLabel → 招商银行 · 工资卡 · 1234", transferAccountsLabel(missingSource, labels))

        val neitherKnown = transfer.copy(bankAccountId = 98, transferToAccountId = 99)
        assertNull(transferAccountsLabel(neitherKnown, labels))
        // 非转账行绝不走转账标题，避免影响普通收支的展示
        assertNull(transferAccountsLabel(tx(10.0, TransactionType.EXPENSE, at(2026, 12, 10)), labels))
    }
}

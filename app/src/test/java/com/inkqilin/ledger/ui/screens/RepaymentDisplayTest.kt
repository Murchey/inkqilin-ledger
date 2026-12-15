package com.inkqilin.ledger.ui.screens

import androidx.compose.ui.graphics.Color
import com.inkqilin.ledger.data.Transaction
import com.inkqilin.ledger.data.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Calendar

/**
 * 信用卡还款（TransactionType.REPAYMENT）的展示/统计口径回归：
 * 会计入账单列表，但不进入普通收入、支出、预算、趋势与币种汇总。
 */
class RepaymentDisplayTest {

    private val zone: ZoneId = ZoneId.systemDefault()

    private fun at(year: Int, month: Int, day: Int, hour: Int = 12): Long =
        LocalDate.of(year, month, day).atStartOfDay(zone).plusHours(hour.toLong())
            .toInstant().toEpochMilli()

    private fun tx(
        amount: Double,
        type: TransactionType,
        date: Long,
        currency: String = "CNY",
        category: String = "信用卡还款",
    ) = Transaction(amount = amount, category = category, note = "", date = date, type = type, currency = currency)

    @Test
    fun periodSummaryKeepsRepaymentRowButExcludesItFromIncomeAndExpense() {
        val repaymentDate = at(2026, 12, 10)
        val summary = BuildPeriodSummary(
            allTransactions = listOf(
                tx(10.0, TransactionType.EXPENSE, repaymentDate, category = "餐饮"),
                tx(20.0, TransactionType.INCOME, repaymentDate, category = "工资"),
                tx(500.0, TransactionType.REPAYMENT, repaymentDate),
            ),
            selectedPeriod = 2,
            selectedYearMonth = 2026 to 11,
            monthStartDay = 1,
        )

        assertEquals(3, summary.transactions.size)
        assertTrue(summary.transactions.any { it.type == TransactionType.REPAYMENT })
        assertEquals(20.0, summary.income, 0.0001)
        assertEquals(10.0, summary.expense, 0.0001)
    }

    @Test
    fun dayGroupsKeepRepaymentRowButExcludeItFromDailyTotals() {
        val date = at(2026, 12, 10)
        val groups = BuildDayTransactionGroups(
            allTransactions = listOf(
                tx(10.0, TransactionType.EXPENSE, date, category = "餐饮"),
                tx(500.0, TransactionType.REPAYMENT, date),
            ),
            selectedYearMonth = 2026 to 11,
            monthStartDay = 1,
        )

        val group = groups.single()
        assertEquals(2, group.transactions.size)
        assertTrue(group.transactions.any { it.type == TransactionType.REPAYMENT })
        assertEquals(0.0, group.income, 0.0001)
        assertEquals(10.0, group.expense, 0.0001)
        assertEquals(-10.0, group.balance, 0.0001)
    }

    @Test
    fun currencySummariesIgnoreRepaymentOnlyCurrenciesAndAmounts() {
        val date = at(2026, 12, 10)
        val summaries = BuildCurrencySummaries(
            listOf(
                tx(10.0, TransactionType.EXPENSE, date),
                tx(100.0, TransactionType.REPAYMENT, date),
                tx(50.0, TransactionType.REPAYMENT, date, currency = "USD"),
            )
        )

        assertEquals(setOf("CNY"), summaries.keys)
        val cny = summaries.getValue("CNY")
        assertEquals(0.0, cny.income, 0.0001)
        assertEquals(10.0, cny.expense, 0.0001)
    }

    @Test
    fun recentExpenseTrendAndBudgetIgnoreRepayment() {
        val now = ZonedDateTime.of(2026, 12, 10, 12, 0, 0, 0, zone)
        val date = now.toInstant().toEpochMilli()
        val rows = listOf(
            tx(30.0, TransactionType.EXPENSE, date, category = "餐饮"),
            tx(800.0, TransactionType.REPAYMENT, date),
        )

        val trend = BuildRecentExpenseTrend(rows, "CNY", now.toInstant().toEpochMilli(), zone)
        assertEquals(30.0, trend.last().second, 0.0001)

        val budget = BuildBudgetMonthExpense(rows, 2026, Calendar.DECEMBER, "CNY", 1)
        assertEquals(30.0, budget, 0.0001)
    }

    @Test
    fun repaymentAmountUsesPositiveSignAndDedicatedColor() {
        val incomeColor = Color(0xFF2E7D32)
        val expenseColor = Color(0xFFC62828)
        val repaymentColor = Color(0xFF715CFF)

        val income = transactionAmountStyle(TransactionType.INCOME, incomeColor, expenseColor, repaymentColor)
        val expense = transactionAmountStyle(TransactionType.EXPENSE, incomeColor, expenseColor, repaymentColor)
        val repayment = transactionAmountStyle(TransactionType.REPAYMENT, incomeColor, expenseColor, repaymentColor)

        assertEquals("+", repayment.sign)
        assertEquals(repaymentColor, repayment.color)
        assertEquals("+", income.sign)
        assertEquals("-", expense.sign)
        assertNotEquals(income.color, repayment.color)
        assertNotEquals(expense.color, repayment.color)
        assertNotEquals(expense.sign, repayment.sign)
    }
}

package com.inkqilin.ledger.ui.screens

import com.inkqilin.ledger.data.Transaction
import com.inkqilin.ledger.data.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class BudgetModelTest {

    @Test
    fun sanitizeBudgetInput_keepsOneDotAndTwoDecimals() {
        assertEquals("1234.56", SanitizeBudgetInput("1234.567"))
        assertEquals("12", SanitizeBudgetInput("0012"))
        assertEquals("0.5", SanitizeBudgetInput(".5"))
        assertEquals("3000.", SanitizeBudgetInput("3000."))
        assertEquals("0.50", SanitizeBudgetInput("0.50"))
        assertEquals("1000", SanitizeBudgetInput("1，000"))
        assertEquals("", SanitizeBudgetInput("abc"))
        assertEquals("-12.34", SanitizeBudgetInput("-12.345"))
        assertEquals("9999999999", SanitizeBudgetInput("99999999999"))
    }

    @Test
    fun validateBudgetInput_acceptsZeroAndDecimals() {
        assertEquals(0.0, ValidateBudgetInput("0").amount ?: -1.0, 0.0)
        assertEquals(3000.5, ValidateBudgetInput("3000.50").amount ?: -1.0, 0.0)
        assertEquals(1.0, ValidateBudgetInput("1.").amount ?: -1.0, 0.0)
        assertEquals(BUDGET_MAX_AMOUNT, ValidateBudgetInput("999999999.99").amount ?: -1.0, 0.0)
    }

    @Test
    fun validateBudgetInput_rejectsNegativeTooLargeAndMalformed() {
        assertNull(ValidateBudgetInput("").amount)
        assertNotNull(ValidateBudgetInput("").error)
        assertTrue(ValidateBudgetInput("-1").error!!.contains("负数"))
        assertTrue(ValidateBudgetInput("1000000000").error!!.contains("超过"))
        assertNotNull(ValidateBudgetInput("12.345").error)
        assertNotNull(ValidateBudgetInput("1e3").error)
        assertNotNull(ValidateBudgetInput("NaN").error)
        assertNotNull(ValidateBudgetInput(".").error)
    }

    @Test
    fun formatBudgetAmount_keepsTwoDecimalsOnlyWhenNeeded() {
        assertEquals("3000", FormatBudgetAmount(3000.0))
        assertEquals("3000.50", FormatBudgetAmount(3000.5))
        assertEquals("3000.05", FormatBudgetAmount(3000.05))
        assertEquals("0", FormatBudgetAmount(0.0))
        assertEquals("0", FormatBudgetAmount(Double.NaN))
        assertEquals("3000.50", FormatBudgetInput(3000.5))
        assertEquals("", FormatBudgetInput(0.0))
    }

    @Test
    fun budgetMonth_usesCurrentCalendarMonth() {
        val calendar = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.DECEMBER, 10, 12, 0, 0)
        }
        val month = CurrentBudgetMonth(calendar)
        assertEquals(2026, month.year)
        assertEquals(Calendar.DECEMBER, month.monthIndex)
        assertEquals("2026.12", month.label)
        assertEquals("2026.01", BudgetMonthLabel(2026, Calendar.JANUARY))
    }

    @Test
    fun calculateBudgetSnapshot_handlesNormalNearAndOverBudget() {
        val normal = CalculateBudgetSnapshot(budget = 1000.0, expense = 250.0)
        assertEquals(750.0, normal.remaining, 0.0)
        assertEquals(0.25f, normal.progress, 0.0001f)
        assertEquals(25, normal.percent)
        assertFalse(normal.isOver)
        assertFalse(normal.isNearLimit)

        val near = CalculateBudgetSnapshot(budget = 1000.0, expense = 900.0)
        assertTrue(near.isNearLimit)
        assertFalse(near.isOver)
        assertEquals(100.0, near.remaining, 0.0)

        val exact = CalculateBudgetSnapshot(budget = 1000.0, expense = 1000.0)
        assertFalse(exact.isOver)
        assertEquals(0.0, exact.remaining, 0.0)
        assertEquals(100, exact.percent)

        val over = CalculateBudgetSnapshot(budget = 1000.0, expense = 1250.0)
        assertTrue(over.isOver)
        assertEquals(250.0, over.overBy, 0.0)
        assertEquals(0.0, over.remaining, 0.0)
        assertEquals(1f, over.progress, 0.0f)
        assertEquals(125, over.percent)
    }

    @Test
    fun calculateBudgetSnapshot_withoutBudgetIsEmptyState() {
        val snapshot = CalculateBudgetSnapshot(budget = 0.0, expense = 500.0)
        assertFalse(snapshot.hasBudget)
        assertFalse(snapshot.isOver)
        assertEquals(0f, snapshot.progress, 0f)
        assertEquals(0, snapshot.percent)

        val invalid = CalculateBudgetSnapshot(budget = Double.NaN, expense = 500.0)
        assertFalse(invalid.hasBudget)
    }

    @Test
    fun buildBudgetMonthExpense_filtersByMonthCurrencyAndType() {
        val march = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.MARCH, 10, 12, 0, 0)
        }
        val inMonth = march.timeInMillis
        val previousMonth = (march.clone() as Calendar).apply { add(Calendar.MONTH, -1) }.timeInMillis
        val nextMonth = (march.clone() as Calendar).apply { add(Calendar.MONTH, 1) }.timeInMillis

        val transactions = listOf(
            Transaction(amount = 100.0, category = "餐饮", note = "", date = inMonth, type = TransactionType.EXPENSE, currency = "CNY"),
            Transaction(amount = 50.0, category = "购物", note = "", date = inMonth, type = TransactionType.EXPENSE, currency = "USD"),
            Transaction(amount = 30.0, category = "工资", note = "", date = inMonth, type = TransactionType.INCOME, currency = "CNY"),
            Transaction(amount = 20.0, category = "餐饮", note = "", date = previousMonth, type = TransactionType.EXPENSE, currency = "CNY"),
            Transaction(amount = 5.0, category = "餐饮", note = "", date = nextMonth, type = TransactionType.EXPENSE, currency = "CNY"),
            Transaction(amount = 2.5, category = "餐饮", note = "", date = inMonth, type = TransactionType.EXPENSE, currency = "cny"),
            Transaction(amount = 1.0, category = "餐饮", note = "", date = inMonth, type = TransactionType.EXPENSE, currency = "")
        )

        val total = BuildBudgetMonthExpense(
            transactions = transactions,
            year = 2026,
            monthIndex = Calendar.MARCH,
            currencyCode = "CNY"
        )
        assertEquals(103.5, total, 0.0001)
    }
}

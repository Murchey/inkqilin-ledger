package com.inkqilin.ledger.widget

import com.inkqilin.ledger.data.Transaction
import com.inkqilin.ledger.data.TransactionType
import com.inkqilin.ledger.ui.screens.BuildBudgetMonthExpense
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/**
 * 概览小部件预算展示值的回归测试。
 *
 * 修复前桌面组件用的是自造的 `(expense / budget * 100).toInt().coerceIn(0, 100)`：
 * 一来超支永远停在 100，二来 99.95% 会被截断成 99%。这里锁定「与首页同口径」的新行为，
 * 并覆盖币种标注与进度条 0..100 的独立封顶。
 */
class OverviewBudgetDisplayTest {

    @Test
    fun overBudget_keepsRealPercentButCapsProgressBar() {
        val display = BuildOverviewBudgetDisplay(budget = 1000.0, expense = 1250.0, currencyCode = "CNY")
        // 旧实现会得到 "100%"，超支程度在桌面上完全丢失。
        assertEquals("CNY 125%", display.percentText)
        // 进度条仍是 0..100 的有效区间，不能溢出。
        assertEquals(100, display.progressValue)
        assertTrue(display.isOver)
    }

    @Test
    fun nearFullPercent_roundsInsteadOfTruncating() {
        // 999.5 / 1000 = 99.95%：旧实现的 toInt() 截断会显示 99%。
        val display = BuildOverviewBudgetDisplay(1000.0, 999.5, "CNY")
        assertEquals("CNY 100%", display.percentText)
        assertEquals(100, display.progressValue)
        // 进度条四舍五入到 100 并不代表超支，红色必须以真实是否超支为准。
        assertFalse(display.isOver)
    }

    @Test
    fun normalUsage_reportsPercentAndProgress() {
        val display = BuildOverviewBudgetDisplay(budget = 1000.0, expense = 250.0, currencyCode = "USD")
        assertEquals("USD 25%", display.percentText)
        assertEquals(25, display.progressValue)
        assertFalse(display.isOver)
    }

    @Test
    fun noBudget_isEmptyStateRegardlessOfExpense() {
        val none = BuildOverviewBudgetDisplay(budget = 0.0, expense = 500.0, currencyCode = "CNY")
        assertEquals("未设预算", none.percentText)
        assertEquals(0, none.progressValue)
        assertFalse(none.isOver)

        // NaN / 负数同样按「未设置」处理，不把脏值画成百分比。
        assertEquals("未设预算", BuildOverviewBudgetDisplay(Double.NaN, 500.0, "CNY").percentText)
        assertEquals("未设预算", BuildOverviewBudgetDisplay(-1.0, 500.0, "CNY").percentText)
    }

    @Test
    fun blankCurrency_fallsBackToCny() {
        assertEquals("CNY 10%", BuildOverviewBudgetDisplay(1000.0, 100.0, "").percentText)
        assertEquals("CNY 10%", BuildOverviewBudgetDisplay(1000.0, 100.0, "   ").percentText)
    }

    @Test
    fun widgetBudgetExpense_ignoresNonDefaultCurrency() {
        // 组件侧现在用 BuildBudgetMonthExpense + 默认币种，与首页预算卡同一函数。
        // 这里锁定「外币支出不能被算进预算进度」这条曾经被桌面包揽错的契约。
        val thisMonth = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.DECEMBER, 10, 12, 0, 0)
        }.timeInMillis
        val transactions = listOf(
            Transaction(amount = 300.0, category = "餐饮", note = "", date = thisMonth, type = TransactionType.EXPENSE, currency = "CNY"),
            Transaction(amount = 800.0, category = "购物", note = "", date = thisMonth, type = TransactionType.EXPENSE, currency = "USD"),
            Transaction(amount = 50.0, category = "餐饮", note = "", date = thisMonth, type = TransactionType.EXPENSE, currency = "")
        )

        val budgetExpense = BuildBudgetMonthExpense(
            transactions, 2026, Calendar.DECEMBER, "CNY"
        )
        assertEquals(350.0, budgetExpense, 0.0001)

        // 若沿用旧的「全币种支出合计」口径，这里会变成 1150 并直接超支。
        val display = BuildOverviewBudgetDisplay(budget = 1000.0, expense = budgetExpense, currencyCode = "CNY")
        assertEquals("CNY 35%", display.percentText)
        assertEquals(35, display.progressValue)
    }
}

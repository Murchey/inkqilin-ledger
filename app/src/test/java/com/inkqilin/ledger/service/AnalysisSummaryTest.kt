package com.inkqilin.ledger.service

import com.inkqilin.ledger.data.Transaction
import com.inkqilin.ledger.data.TransactionType
import com.inkqilin.ledger.util.AiDataRange
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class AnalysisSummaryTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private fun epoch(date: String) = LocalDate.parse(date).atStartOfDay(zone).toInstant().toEpochMilli()

    @Test fun isolatesCurrencyAndNeverPutsNotesIntoPrompt() {
        val rows = listOf(
            Transaction(amount = 12.5, category = "餐饮", note = "SECRET NOTE", date = epoch("2026-12-10"), type = TransactionType.EXPENSE, currency = "CNY"),
            Transaction(amount = 50.0, category = "出行", note = "OTHER NOTE", date = epoch("2026-12-10"), type = TransactionType.EXPENSE, currency = "USD"),
        )
        val prompt = buildAnalysisPrompt(rows, AiDataRange.THIS_MONTH_AND_LAST, 1, epoch("2026-12-14"), zone)
        assertTrue(prompt.contains("CNY")); assertTrue(prompt.contains("USD"))
        assertFalse(prompt.contains("SECRET NOTE")); assertFalse(prompt.contains("OTHER NOTE"))
        assertTrue(prompt, prompt.contains("12.5"))
        assertTrue(prompt, prompt.contains("50"))
        assertTrue(prompt, prompt.contains("餐饮"))
    }

    @Test fun respectsCustomBillingMonthBoundary() {
        val rows = listOf(
            Transaction(amount = 1.0, category = "边界", note = "", date = epoch("2026-01-30"), type = TransactionType.EXPENSE),
            Transaction(amount = 2.0, category = "本期", note = "", date = epoch("2026-01-31"), type = TransactionType.EXPENSE),
        )
        val prompt = buildAnalysisPrompt(rows, AiDataRange.THIS_MONTH_AND_LAST, 31, epoch("2026-02-05"), zone)
        assertTrue(prompt, prompt.contains("边界"))
        assertTrue(prompt, prompt.contains("本期"))
        assertTrue(prompt, prompt.contains("2"))
    }

    @Test fun repaymentIsSeparateFromIncomeExpenseAndCount() {
        val rows = listOf(
            Transaction(amount = 10.0, category = "餐饮", note = "", date = epoch("2026-12-10"), type = TransactionType.EXPENSE),
            Transaction(amount = 20.0, category = "工资", note = "", date = epoch("2026-12-10"), type = TransactionType.INCOME),
            Transaction(amount = 500.0, category = "信用卡还款", note = "", date = epoch("2026-12-10"), type = TransactionType.REPAYMENT),
        )
        val prompt = buildAnalysisPrompt(rows, AiDataRange.THIS_MONTH_AND_LAST, 1, epoch("2026-12-14"), zone)
        assertTrue(prompt, prompt.contains("\"income\":20"))
        assertTrue(prompt, prompt.contains("\"expense\":10"))
        assertTrue(prompt, prompt.contains("\"count\":2"))
        assertTrue(prompt, prompt.contains("\"repayment\":500"))
    }

    @Test fun transferIsSeparateFromIncomeExpenseAndCount() {
        val rows = listOf(
            Transaction(amount = 10.0, category = "餐饮", note = "", date = epoch("2026-12-10"), type = TransactionType.EXPENSE),
            Transaction(amount = 20.0, category = "工资", note = "", date = epoch("2026-12-10"), type = TransactionType.INCOME),
            Transaction(amount = 300.0, category = "账户转账", note = "", date = epoch("2026-12-10"), type = TransactionType.TRANSFER),
        )
        val prompt = buildAnalysisPrompt(rows, AiDataRange.THIS_MONTH_AND_LAST, 1, epoch("2026-12-14"), zone)
        assertTrue(prompt, prompt.contains("\"income\":20"))
        assertTrue(prompt, prompt.contains("\"expense\":10"))
        assertTrue(prompt, prompt.contains("\"count\":2"))
        assertTrue(prompt, prompt.contains("\"transfer\":300"))
    }

    @Test fun rejectsEmptyCurrentPeriod() {
        try { buildAnalysisPrompt(emptyList(), AiDataRange.TODAY_AND_YESTERDAY, 1, epoch("2026-02-10"), zone); fail("expected no data") }
        catch (_: IllegalArgumentException) { }
    }
}

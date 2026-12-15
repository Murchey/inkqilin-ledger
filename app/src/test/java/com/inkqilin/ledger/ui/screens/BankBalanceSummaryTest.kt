package com.inkqilin.ledger.ui.screens

import com.inkqilin.ledger.data.BankAccount
import com.inkqilin.ledger.data.BankAccountBalance
import com.inkqilin.ledger.data.BankAccountType
import org.junit.Assert.*
import org.junit.Test

class BankBalanceSummaryTest {
    private fun row(
        name: String,
        balance: Double,
        currency: String = "CNY",
        type: BankAccountType = BankAccountType.DEBIT,
        bankName: String = "招商银行",
        lastFour: String = "1234",
    ) = BankAccountBalance(
        account = BankAccount(
            name = name,
            bankName = bankName,
            lastFour = lastFour,
            currency = currency,
            openingBalance = 0.0,
            type = type,
        ),
        balance = balance,
    )

    @Test fun aggregatesSignedBalancesPerCurrencyWithoutCrossCurrencyAddition() {
        val totals = bankBalanceTotals(
            listOf(
                row("工资卡", balance = 8000.0),
                row("信用卡", balance = -2500.0, type = BankAccountType.CREDIT),
                row("美元储蓄", balance = 320.0, currency = "USD"),
                row("美元信用卡", balance = -120.0, currency = "USD", type = BankAccountType.CREDIT),
            )
        ).associateBy { it.currency }

        // 每个币种各自净额：CNY 8000-2500 / USD 320-120，不把 USD 并入 CNY
        assertEquals(setOf("CNY", "USD"), totals.keys)
        assertEquals(5500.0, totals.getValue("CNY").balance, 0.0)
        assertEquals(2, totals.getValue("CNY").accountCount)
        assertEquals(1, totals.getValue("CNY").creditCount)
        assertEquals(200.0, totals.getValue("USD").balance, 0.0)
        assertEquals(2, totals.getValue("USD").accountCount)
        assertEquals(1, totals.getValue("USD").creditCount)
    }

    @Test fun creditDebtStaysNegativeAndSortsAfterPositiveCurrencies() {
        val totals = bankBalanceTotals(
            listOf(
                row("美元信用卡", balance = -300.0, currency = "USD", type = BankAccountType.CREDIT),
                row("人民币储蓄卡", balance = 100.0),
            )
        )

        assertEquals(listOf("CNY", "USD"), totals.map { it.currency })
        assertEquals(100.0, totals.first().balance, 0.0)
        assertEquals(-300.0, totals.last().balance, 0.0)
        assertEquals(1, totals.last().creditCount)
        assertEquals(0, totals.first().creditCount)
    }

    @Test fun debtOnlyCurrencyKeepsItsNegativeTotal() {
        val totals = bankBalanceTotals(
            listOf(
                row("信用卡 A", balance = -100.0, type = BankAccountType.CREDIT),
                row("信用卡 B", balance = -50.0, type = BankAccountType.CREDIT),
            )
        )

        assertEquals(1, totals.size)
        assertEquals(-150.0, totals.single().balance, 0.0)
        assertEquals(2, totals.single().creditCount)
    }

    @Test fun ordersCurrenciesByBalanceThenCodeForStableOutput() {
        val totals = bankBalanceTotals(
            listOf(
                row("美元卡", balance = 100.0, currency = "USD"),
                row("人民币卡", balance = 100.0, currency = "CNY"),
                row("日元卡", balance = 250.0, currency = "JPY"),
            )
        )

        assertEquals(listOf("JPY", "CNY", "USD"), totals.map { it.currency })
    }

    @Test fun emptyAccountsProduceNoTotalsAndZeroCaption() {
        assertTrue(bankBalanceTotals(emptyList()).isEmpty())
        assertEquals("共 0 张卡", bankBalanceCaption(accountCount = 0, creditCount = 0))
    }

    @Test fun captionMentionsCreditAccountsOnlyWhenPresent() {
        assertEquals("共 3 张卡", bankBalanceCaption(accountCount = 3, creditCount = 0))
        assertEquals("共 3 张卡 · 含 1 张信用卡", bankBalanceCaption(accountCount = 3, creditCount = 1))
    }

    @Test fun subtitleMarksCreditCardsAndKeepsBankDetails() {
        val debit = row("工资卡", balance = 0.0)
        val credit = row("信用卡", balance = 0.0, type = BankAccountType.CREDIT, bankName = "招商银行", lastFour = "8888")

        assertEquals("招商银行 · 尾号 1234", bankAccountSubtitle(debit.account))
        assertEquals("信用卡 · 招商银行 · 尾号 8888", bankAccountSubtitle(credit.account))
    }

    @Test fun creditSubtitleIndicatesCardEvenWithoutBankOrLastFour() {
        val credit = BankAccount(
            name = "信用卡",
            bankName = "",
            lastFour = "",
            openingBalance = 0.0,
            type = BankAccountType.CREDIT,
        )

        assertEquals("信用卡", bankAccountSubtitle(credit))
        assertEquals("银行卡", bankAccountSubtitle(credit.copy(type = BankAccountType.DEBIT)))
    }
}

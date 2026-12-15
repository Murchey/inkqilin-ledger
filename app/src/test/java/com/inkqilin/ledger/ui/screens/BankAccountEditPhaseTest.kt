package com.inkqilin.ledger.ui.screens

import com.inkqilin.ledger.data.BankAccount
import com.inkqilin.ledger.data.BankAccountBalance
import org.junit.Assert.assertEquals
import org.junit.Test

class BankAccountEditPhaseTest {
    private val account = BankAccountBalance(
        BankAccount(id = 7L, name = "工资卡", bankName = "测试银行", openingBalance = 1000.0, exportKey = "phase-key"),
        balance = 999.0,
    )

    @Test fun existingAccountWaitsForBankAccountsBeforeReportingMissing() {
        assertEquals(
            BankAccountEditPhase.LOADING,
            bankAccountEditPhase(7L, null, bankAccountsLoaded = false, currenciesLoaded = true),
        )
        assertEquals(
            BankAccountEditPhase.EDIT,
            bankAccountEditPhase(7L, account, bankAccountsLoaded = false, currenciesLoaded = false),
        )
        assertEquals(
            BankAccountEditPhase.MISSING,
            bankAccountEditPhase(7L, null, bankAccountsLoaded = true, currenciesLoaded = true),
        )
    }

    @Test fun newAccountWaitsForCurrenciesBeforeChoosingDefault() {
        assertEquals(
            BankAccountEditPhase.LOADING,
            bankAccountEditPhase(null, null, bankAccountsLoaded = false, currenciesLoaded = false),
        )
        assertEquals(
            BankAccountEditPhase.NEW,
            bankAccountEditPhase(null, null, bankAccountsLoaded = false, currenciesLoaded = true),
        )
    }
}

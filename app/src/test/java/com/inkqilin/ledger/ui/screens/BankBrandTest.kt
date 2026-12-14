package com.inkqilin.ledger.ui.screens

import com.inkqilin.ledger.data.BankAccount
import org.junit.Assert.*
import org.junit.Test

class BankBrandTest {
    private fun account(bank: String, name: String = "工资卡") =
        BankAccount(name = name, bankName = bank, openingBalance = 0.0)

    @Test fun matchesAliasesAndLegacyWalletNames() {
        assertEquals(BankBrand.CCB, bankBrandFor(account("建行")))
        assertEquals(BankBrand.ICBC, bankBrandFor(account(" ICBC ")))
        assertEquals(BankBrand.WECHAT, bankBrandFor(account("", "微信余额")))
        assertEquals(BankBrand.ALIPAY, bankBrandFor(account("支付宝")))
        assertNull(bankBrandFor(account("自定义银行")))
        assertNull(bankBrandFor(account("自定义银行", "微信余额")))
    }

    @Test fun suggestionsCompleteAbbreviationsAndPreferExactIssuer() {
        assertEquals(BankBrand.CCB, bankBrandSuggestions("建行").first())
        assertEquals(BankBrand.BOC, bankBrandSuggestions("中国银行").first())
        assertEquals(BankBrand.CMBC, bankBrandSuggestions("cmbc").first())
        assertTrue(bankBrandSuggestions("自定义银行").isEmpty())
        assertTrue(bankBrandSuggestions("").size <= 4)
    }

    @Test fun everySupportedIssuerHasUniqueLogoAndMatchesItself() {
        assertEquals(20, BankBrand.entries.map { it.logo }.distinct().size)
        BankBrand.entries.forEach { assertEquals(it, bankBrandFor(account(it.title))) }
    }
}

package com.inkqilin.ledger.ui.screens

import com.inkqilin.ledger.data.BankAccount
import com.inkqilin.ledger.data.BankAccountType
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

    @Test fun huabeiAccountNameUsesAlipayEvenWhenIssuerDiffers() {
        // 花呗是支付宝的产品：账户名优先于发卡行，即使发卡行是别家银行也显示支付宝。
        assertEquals(BankBrand.ALIPAY, bankBrandFor(account("招商银行", "花呗")))
        assertEquals(BankBrand.ALIPAY, bankBrandFor(account("测试银行", "花呗")))
        assertEquals(BankBrand.ALIPAY, bankBrandFor(account("", "花呗")))
        assertEquals(BankBrand.ALIPAY, bankBrandFor(account("招商银行", "我的花呗")))
        assertEquals(
            BankBrand.ALIPAY,
            bankBrandFor(BankAccount(
                name = "花呗", bankName = "招商银行", openingBalance = 0.0,
                exportKey = "huabei-credit", type = BankAccountType.CREDIT,
            )),
        )
        // 其他账户仍只看发卡行，不会因为账户名含某个机构名就覆盖发卡行。
        assertEquals(BankBrand.CMB, bankBrandFor(account("招商银行", "支付宝余额")))
        assertNull(bankBrandFor(account("自定义银行", "工资卡")))
    }

    @Test fun suggestionsCompleteAbbreviationsAndPreferExactIssuer() {
        assertEquals(BankBrand.CCB, bankBrandSuggestions("建行").first())
        assertEquals(BankBrand.BOC, bankBrandSuggestions("中国银行").first())
        assertEquals(BankBrand.CMBC, bankBrandSuggestions("cmbc").first())
        assertTrue(bankBrandSuggestions("自定义银行").isEmpty())
        assertTrue(bankBrandSuggestions("").size <= 4)
        assertEquals(BankBrand.ALIPAY, bankBrandSuggestions("花呗").first())
    }

    @Test fun everySupportedIssuerHasUniqueLogoAndMatchesItself() {
        assertEquals(20, BankBrand.entries.map { it.logo }.distinct().size)
        BankBrand.entries.forEach { assertEquals(it, bankBrandFor(account(it.title))) }
    }
}

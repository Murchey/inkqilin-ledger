package com.inkqilin.ledger.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.inkqilin.ledger.R
import com.inkqilin.ledger.data.BankAccount
import java.util.Locale

internal enum class BankBrand(val title: String, @DrawableRes val logo: Int, vararg val aliases: String) {
    ICBC("中国工商银行", R.drawable.bank_logo_icbc, "工商银行", "工行", "ICBC"),
    ABC("中国农业银行", R.drawable.bank_logo_abc, "农业银行", "农行", "ABC"),
    BOC("中国银行", R.drawable.bank_logo_boc, "中行", "BOC"),
    CCB("中国建设银行", R.drawable.bank_logo_ccb, "建设银行", "建行", "CCB"),
    CMB("招商银行", R.drawable.bank_logo_cmb, "招行", "CMB"),
    BOCOM("交通银行", R.drawable.bank_logo_bocom, "交行", "BOCOM"),
    PSBC("中国邮政储蓄银行", R.drawable.bank_logo_psbc, "邮政储蓄银行", "邮储银行", "邮政银行", "邮储", "PSBC"),
    SPDB("浦发银行", R.drawable.bank_logo_spdb, "浦发", "上海浦东发展银行", "浦东发展银行", "SPDB"),
    CGB("广发银行", R.drawable.bank_logo_cgb, "广发", "广东发展银行", "CGB"),
    CITIC("中信银行", R.drawable.bank_logo_citic, "中信", "CITIC"),
    CIB("兴业银行", R.drawable.bank_logo_cib, "兴业", "CIB"),
    CMBC("中国民生银行", R.drawable.bank_logo_cmbc, "民生银行", "民生", "CMBC"),
    HUAXIA("华夏银行", R.drawable.bank_logo_huaxia, "华夏", "HXB"),
    CEB("中国光大银行", R.drawable.bank_logo_ceb, "光大银行", "光大", "CEB"),
    BOHAI("渤海银行", R.drawable.bank_logo_bohai, "渤海", "CBHB"),
    NINGBO("宁波银行", R.drawable.bank_logo_ningbo, "宁波", "BONB"),
    JIANGSU("江苏银行", R.drawable.bank_logo_jiangsu, "江苏", "BOJS"),
    SHANGHAI("上海银行", R.drawable.bank_logo_shanghai, "上海", "BOS"),
    ALIPAY("支付宝", R.drawable.bank_logo_alipay, "支付宝余额", "Alipay", "花呗"),
    WECHAT("微信", R.drawable.bank_logo_wechat, "微信支付", "微信余额", "微信零钱", "WeChat Pay", "WeChat"),
    ;

    val searchTerms: List<String> = (listOf(title) + aliases).map(::normalizeBankName)
}

private fun normalizeBankName(value: String): String =
    value.filterNot(Char::isWhitespace).lowercase(Locale.ROOT)

internal fun bankBrandFor(account: BankAccount): BankBrand? {
    val name = normalizeBankName(account.name)
    // 花呗 is an Alipay product, so the account name wins even when the issuer was filled in as another bank.
    if (HUABEI_MARK in name) return BankBrand.ALIPAY
    val issuer = normalizeBankName(account.bankName)
    val exactMatch = BankBrand.entries.firstOrNull { issuer in it.searchTerms }
    if (exactMatch != null || issuer.isNotEmpty()) return exactMatch
    // Older wallets may have a recognizable account name but no issuer field.
    return BankBrand.entries.firstOrNull { name in it.searchTerms }
}

private const val HUABEI_MARK = "花呗"

internal fun bankBrandSuggestions(query: String): List<BankBrand> {
    val key = normalizeBankName(query)
    if (key.isEmpty()) return BankBrand.entries.take(4)
    return BankBrand.entries.mapNotNull { brand ->
        val rank = when {
            key == brand.searchTerms.first() -> 0
            key in brand.searchTerms -> 1
            brand.searchTerms.any { it.startsWith(key) } -> 2
            brand.searchTerms.any { key in it } -> 3
            else -> return@mapNotNull null
        }
        brand to rank
    }.sortedBy { it.second }.take(4).map { it.first }
}

@Composable
internal fun BankBrandIcon(
    brand: BankBrand?,
    modifier: Modifier = Modifier,
    fallbackTint: Color = MaterialTheme.colorScheme.primary,
) {
    if (brand == null) {
        Icon(Icons.Default.AccountBalance, contentDescription = null, modifier = modifier, tint = fallbackTint)
    } else {
        Image(painterResource(brand.logo), contentDescription = null, modifier = modifier.clip(RoundedCornerShape(7.dp)))
    }
}

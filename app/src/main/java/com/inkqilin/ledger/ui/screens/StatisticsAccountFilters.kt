package com.inkqilin.ledger.ui.screens

import com.inkqilin.ledger.data.BankAccountBalance
import com.inkqilin.ledger.data.CurrencyAsset
import com.inkqilin.ledger.data.Transaction
import com.inkqilin.ledger.data.TransactionType
import java.util.Locale

/**
 * 统计页的账户范围。
 *
 * 统计不能把不同银行卡、未关联账单和不同币种混在一个金额里，所以范围与币种
 * 必须先于汇总、图表、分类排行和「查看明细」确定下来，四处共用同一份筛选结果。
 */
internal sealed interface StatisticsAccountScope {
    /** 不按银行卡筛选：所有银行卡账单 + 未关联账单。 */
    data object All : StatisticsAccountScope

    /** 只统计没有关联任何银行卡的账单。 */
    data object Unlinked : StatisticsAccountScope

    /** 只统计某一张银行卡。 */
    data class Account(val id: Long) : StatisticsAccountScope
}

internal const val StatisticsScopeAllKey = "all"
internal const val StatisticsScopeUnlinkedKey = "unlinked"
private const val StatisticsScopeAccountPrefix = "account:"

internal fun statisticsAccountScopeKey(scope: StatisticsAccountScope): String = when (scope) {
    StatisticsAccountScope.All -> StatisticsScopeAllKey
    StatisticsAccountScope.Unlinked -> StatisticsScopeUnlinkedKey
    is StatisticsAccountScope.Account -> "$StatisticsScopeAccountPrefix${scope.id}"
}

internal fun statisticsAccountScopeFromKey(key: String?): StatisticsAccountScope = when {
    key == StatisticsScopeUnlinkedKey -> StatisticsAccountScope.Unlinked
    key != null && key.startsWith(StatisticsScopeAccountPrefix) ->
        key.removePrefix(StatisticsScopeAccountPrefix).toLongOrNull()
            ?.let { StatisticsAccountScope.Account(it) }
            ?: StatisticsAccountScope.All
    else -> StatisticsAccountScope.All
}

/**
 * 解析持久化的范围 key，并校验指定银行卡是否仍然存在。
 * 账户被删除后不把整页冻结在空结果上，而是回退到「全部账户」；
 * 若账户列表尚未从数据库返回，也同样按全部账户计算，等列表到达后自动恢复选中。
 */
internal fun resolveStatisticsAccountScope(
    key: String?,
    accounts: List<BankAccountBalance>,
): StatisticsAccountScope {
    val parsed = statisticsAccountScopeFromKey(key)
    return when (parsed) {
        is StatisticsAccountScope.Account ->
            if (accounts.any { it.account.id == parsed.id }) parsed else StatisticsAccountScope.All
        else -> parsed
    }
}

/** 银行卡在统计筛选行里的短标签：机构/账户名 + 尾号（+ 币种）。 */
internal fun statisticsBankAccountLabel(
    row: BankAccountBalance,
    includeCurrency: Boolean = false,
): String {
    val account = row.account
    val issuer = combineAccountIssuer(account.bankName, account.name)
    val tail = account.lastFour.trim().takeIf { it.isNotEmpty() }?.let { " · $it" }.orEmpty()
    val currency = account.currency.trim()
        .takeIf { includeCurrency && it.isNotEmpty() }
        ?.let { " · $it" }
        .orEmpty()
    return issuer + tail + currency
}

private fun combineAccountIssuer(bankName: String, name: String): String {
    val bank = bankName.trim()
    val accountName = name.trim()
    return when {
        bank.isEmpty() -> accountName
        accountName.isEmpty() -> bank
        bank == accountName -> bank
        // 「微信」+「微信余额」这类前缀重复只保留更完整的一项。
        accountName.startsWith(bank) -> accountName
        bank.startsWith(accountName) -> bank
        else -> "$bank · $accountName"
    }
}

internal fun statisticsScopeLabel(
    scope: StatisticsAccountScope,
    accounts: List<BankAccountBalance>,
): String = when (scope) {
    StatisticsAccountScope.All -> "全部账户"
    StatisticsAccountScope.Unlinked -> "未关联账单"
    is StatisticsAccountScope.Account ->
        accounts.firstOrNull { it.account.id == scope.id }
            ?.let { statisticsBankAccountLabel(it, includeCurrency = false) }
            ?: "全部账户"
}

/**
 * 转账同时属于转出账户（bankAccountId）和转入账户（transferToAccountId）；
 * 其它类型只有 bankAccountId 一侧。账户筛选、删除校验等都应走这一口径。
 */
internal fun Transaction.involvesAccount(accountId: Long): Boolean =
    bankAccountId == accountId || transferToAccountId == accountId

/** 只有转出、转入账户都未关联时才属于「未关联账单」；转出账户被删但仍有转入账户的转账不算。 */
internal fun Transaction.isUnlinkedToAccount(): Boolean =
    bankAccountId == null && transferToAccountId == null

/** 账户 ID → 列表展示名，供页面一次性解析转账两侧账户，避免每行订阅账户表。 */
internal fun bankAccountLabels(accounts: List<BankAccountBalance>): Map<Long, String> =
    accounts.associate { it.account.id to statisticsBankAccountLabel(it, includeCurrency = false) }

internal fun filterByStatisticsAccountScope(
    transactions: List<Transaction>,
    scope: StatisticsAccountScope,
): List<Transaction> = when (scope) {
    StatisticsAccountScope.All -> transactions
    StatisticsAccountScope.Unlinked -> transactions.filter { it.isUnlinkedToAccount() }
    is StatisticsAccountScope.Account -> transactions.filter { it.involvesAccount(scope.id) }
}

/**
 * 当前统计区间 + 账户范围 + 币种 + 收支类型的唯一筛选入口。
 * 汇总、图表、分类排行、环比与分类明细导航都从这里取数，避免各算一套。
 */
internal fun filterStatisticsTransactions(
    transactions: List<Transaction>,
    range: LongRange,
    scope: StatisticsAccountScope,
    currencyCode: String,
    type: TransactionType,
): List<Transaction> {
    if (range.first > range.last || currencyCode.isBlank()) return emptyList()
    val inRangeAndType = transactions.filter {
        it.date in range && it.type == type && it.currency == currencyCode
    }
    return filterByStatisticsAccountScope(inRangeAndType, scope)
}

/**
 * 统计币种：指定银行卡时以该卡币种为准（即使全局多币种关闭，也不能把 USD 卡显示成 CNY）；
 * 全部账户/未关联账单时沿用默认资产币种或用户显式选择的币种。
 */
internal fun resolveStatisticsCurrencyCode(
    scope: StatisticsAccountScope,
    accounts: List<BankAccountBalance>,
    multiCurrencyEnabled: Boolean,
    selectedCurrencyCode: String?,
    defaultCurrencyCode: String,
): String {
    if (scope is StatisticsAccountScope.Account) {
        accounts.firstOrNull { it.account.id == scope.id }
            ?.account?.currency
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let { return it }
    }
    val fallback = defaultCurrencyCode.trim().ifEmpty { "CNY" }
    if (!multiCurrencyEnabled) return fallback
    return selectedCurrencyCode?.trim()?.takeIf { it.isNotEmpty() } ?: fallback
}

/** 币种符号：优先用资产卡片配置的符号，未知币种退回 ISO 代码，避免把 USD 显示成 ¥。 */
internal fun statisticsCurrencySymbol(
    currencyCode: String,
    assets: List<CurrencyAsset>,
): String {
    assets.firstOrNull { it.code == currencyCode }
        ?.symbol
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?.let { return it }
    return when (currencyCode.uppercase(Locale.ROOT)) {
        "CNY", "RMB" -> "¥"
        "USD" -> "\$"
        "EUR" -> "€"
        "GBP" -> "£"
        "JPY" -> "¥"
        "KRW" -> "₩"
        "HKD" -> "HK\$"
        "TWD" -> "NT\$"
        else -> "$currencyCode "
    }
}

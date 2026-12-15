package com.inkqilin.ledger.ui.screens

import com.inkqilin.ledger.data.BankAccountBalance
import com.inkqilin.ledger.data.Category
import com.inkqilin.ledger.data.TransactionType

/**
 * 记账页主类型：用户可见的「还款/转账」入口同时承载还款与转账，默认落在还款。
 * 保留 [transactionEntryTypes] 给账单导入编辑使用（那里没有转账状态机）。
 */
internal val transactionPrimaryTypes = listOf(
    TransactionType.EXPENSE to "支出",
    TransactionType.INCOME to "收入",
    TransactionType.REPAYMENT to "还款/转账",
)

/** 「还款/转账」主类型下的次级选择。 */
internal val repaymentTransferTypes = listOf(
    TransactionType.REPAYMENT to "还款",
    TransactionType.TRANSFER to "转账",
)

/** 转账账单固定分类（与信用卡还款一样是内置分类，不写入用户分类表）。 */
internal val transferCategory = Category(name = "账户转账", icon = "🔄", type = TransactionType.TRANSFER)

internal fun isRepaymentOrTransfer(type: TransactionType): Boolean =
    type == TransactionType.REPAYMENT || type == TransactionType.TRANSFER

internal fun entryCategoriesFor(type: TransactionType, allCategories: List<Category>): List<Category> = when (type) {
    TransactionType.REPAYMENT -> listOf(creditRepaymentCategory)
    TransactionType.TRANSFER -> listOf(transferCategory)
    else -> allCategories.filter { it.type == type }
}

/** 切换到该类型时默认选中的分类。 */
internal fun defaultCategoryFor(type: TransactionType): String = when (type) {
    TransactionType.REPAYMENT -> creditRepaymentCategory.name
    TransactionType.TRANSFER -> transferCategory.name
    else -> ""
}

/** 选完转出账户后的币种：始终跟随转出账户。 */
internal fun currencyAfterSourceSelection(selectedCurrency: String, source: BankAccountBalance?): String =
    source?.account?.currency ?: selectedCurrency

/**
 * 转出账户变化后，只有仍与转出账户不同、且同币种的转入账户才保留；
 * 否则清空转入账户，避免留下无效/相同的账户组合。
 */
internal fun destinationAfterSourceChange(
    sourceId: Long?,
    destinationId: Long?,
    accounts: List<BankAccountBalance>,
    currency: String,
): Long? {
    if (sourceId == null || destinationId == null) return null
    val destination = accounts.firstOrNull { it.account.id == destinationId } ?: return null
    return destinationId.takeIf { it != sourceId && destination.account.currency == currency }
}

/** 转账转入账户候选：必须是同币种账户，且不能与转出账户相同。 */
internal fun transferDestinationAccounts(
    accounts: List<BankAccountBalance>,
    currency: String,
    sourceId: Long?,
): List<BankAccountBalance> = accounts.filter {
    it.account.id != sourceId && it.account.currency == currency
}

/**
 * 转账保存前的完整校验；返回 null 表示可保存，否则返回给用户看的原因。
 * 转出账户必须存在、币种与当前币种一致；转入账户必须存在、不同且同币种。
 */
internal fun transferValidationError(
    accounts: List<BankAccountBalance>,
    currency: String,
    sourceId: Long?,
    destinationId: Long?,
): String? {
    val source = accounts.firstOrNull { it.account.id == sourceId } ?: return "请选择转出账户"
    if (source.account.currency != currency) return "转出账户币种已变化，请重新选择"
    val destination = accounts.firstOrNull { it.account.id == destinationId } ?: return "请选择转入账户"
    if (destination.account.id == source.account.id) return "转出和转入账户不能相同"
    if (destination.account.currency != currency) return "请选择同币种的转入账户"
    return null
}

internal fun isValidTransfer(
    accounts: List<BankAccountBalance>,
    currency: String,
    sourceId: Long?,
    destinationId: Long?,
): Boolean = transferValidationError(accounts, currency, sourceId, destinationId) == null

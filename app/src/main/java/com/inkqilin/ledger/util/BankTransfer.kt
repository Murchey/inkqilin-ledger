package com.inkqilin.ledger.util

import com.inkqilin.ledger.data.BankAccount
import com.inkqilin.ledger.data.BankAccountBalance
import com.inkqilin.ledger.data.BankAccountType
import com.inkqilin.ledger.data.Transaction
import com.inkqilin.ledger.data.TransactionType
import org.json.JSONObject

/** 账单类型的中文文本：导出用，也是 CSV/Excel 导入的兼容格式。 */
internal fun transactionTypeLabel(type: TransactionType): String = when (type) {
    TransactionType.EXPENSE -> "支出"
    TransactionType.INCOME -> "收入"
    TransactionType.REPAYMENT -> "还款"
    TransactionType.TRANSFER -> "转账"
}

/** 解析旧文件的 收入/支出 以及新文件的 还款/转账（也兼容枚举名，忽略大小写）。 */
internal fun parseTransactionType(raw: String): TransactionType? {
    val value = raw.trim()
    if (value.isEmpty()) return null
    return TransactionType.entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: when (value) {
        "支出" -> TransactionType.EXPENSE
        "收入" -> TransactionType.INCOME
        "还款" -> TransactionType.REPAYMENT
        "转账" -> TransactionType.TRANSFER
        else -> null
    }
}

/**
 * 还原账户期初余额：导出时账户余额与账单是一起快照的，因此按当前余额减掉这批账单对余额的净影响。
 * 转账同时计入转出方（负向）与转入方（正向）；即使源账户已删除只剩转入链接，也要计入转入方，
 * 否则导出后再导入会丢失该账户的期初余额。
 *
 * 先按交易预计算每个账户的净影响再生成 payload（O(transactions + accounts)），
 * 并保持与 DAO 相同的口径：只有币种与账户一致的交易计入该账户。
 */
internal fun bankTransferPayloads(accounts: List<BankAccountBalance>, transactions: List<Transaction>): Map<Long, String> {
    val currencyByAccount = HashMap<Long, String>(accounts.size)
    accounts.forEach { currencyByAccount[it.account.id] = it.account.currency }
    val netByAccount = HashMap<Long, Double>()
    fun addNetEffect(accountId: Long?, currency: String, effect: Double) {
        if (accountId == null || currencyByAccount[accountId] != currency) return
        netByAccount[accountId] = (netByAccount[accountId] ?: 0.0) + effect
    }
    for (tx in transactions) {
        // 支出与转账的转出方为负向；收入、还款为正向。
        val sourceEffect = if (tx.type == TransactionType.EXPENSE || tx.type == TransactionType.TRANSFER) {
            -tx.amount
        } else {
            tx.amount
        }
        addNetEffect(tx.bankAccountId, tx.currency, sourceEffect)
        if (tx.type == TransactionType.TRANSFER) addNetEffect(tx.transferToAccountId, tx.currency, tx.amount)
    }
    return accounts.associate { row ->
        val net = netByAccount[row.account.id] ?: 0.0
        row.account.id to encodeBankAccount(row.account.copy(openingBalance = row.balance - net))
    }
}

internal fun encodeBankAccount(account: BankAccount): String = JSONObject().apply {
    put("key", account.exportKey)
    put("name", account.name)
    put("bank", account.bankName)
    put("lastFour", account.lastFour)
    put("currency", account.currency)
    put("openingBalance", account.openingBalance)
    put("type", account.type.name)
}.toString()

internal fun decodeBankAccount(raw: String): BankAccount? {
    if (raw.isBlank()) return null
    val json = JSONObject(raw)
    val key = json.getString("key").also { require(it.isNotBlank()) }
    // 旧文件没有 type 字段：默认储蓄卡（DEBIT），未知值也按旧行为回退。
    val type = json.optString("type").trim().let { rawType ->
        BankAccountType.entries.firstOrNull { it.name.equals(rawType, ignoreCase = true) } ?: BankAccountType.DEBIT
    }
    return BankAccount(name = json.getString("name"), bankName = json.optString("bank"),
        lastFour = json.optString("lastFour"), currency = json.optString("currency", "CNY"),
        openingBalance = json.getDouble("openingBalance").also { require(it.isFinite()) }, exportKey = key,
        type = type)
}

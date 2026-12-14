package com.inkqilin.ledger.util

import com.inkqilin.ledger.data.BankAccount
import com.inkqilin.ledger.data.BankAccountBalance
import com.inkqilin.ledger.data.Transaction
import com.inkqilin.ledger.data.TransactionType
import org.json.JSONObject

internal fun bankTransferPayloads(accounts: List<BankAccountBalance>, transactions: List<Transaction>): Map<Long, String> {
    val changes = transactions.groupBy { it.bankAccountId }
    return accounts.associate { row ->
        val net = changes[row.account.id].orEmpty().filter { it.currency == row.account.currency }
            .sumOf { if (it.type == TransactionType.INCOME) it.amount else -it.amount }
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
}.toString()

internal fun decodeBankAccount(raw: String): BankAccount? {
    if (raw.isBlank()) return null
    val json = JSONObject(raw)
    val key = json.getString("key").also { require(it.isNotBlank()) }
    return BankAccount(name = json.getString("name"), bankName = json.optString("bank"),
        lastFour = json.optString("lastFour"), currency = json.optString("currency", "CNY"),
        openingBalance = json.getDouble("openingBalance").also { require(it.isFinite()) }, exportKey = key)
}

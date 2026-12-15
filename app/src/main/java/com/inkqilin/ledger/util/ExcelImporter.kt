package com.inkqilin.ledger.util

import android.content.Context
import android.net.Uri
import com.inkqilin.ledger.data.BankAccount
import com.inkqilin.ledger.data.Category
import com.inkqilin.ledger.data.Transaction
import com.inkqilin.ledger.data.TransactionType

/** 旧版账单导入 API 复用当前文件解析器，保留新旧表格字段。 */
object ExcelImporter {
    data class ImportResult(
        val transactions: List<Transaction>,
        val newCategories: List<Category>,
        val bankAccounts: List<BankAccount> = emptyList(),
        /** 每条账单的转出/支付账户（按账单下标）。 */
        val linkedAccounts: Map<Int, BankAccount> = emptyMap(),
        /** 转账账单的转入账户（按账单下标）；非转账或旧文件没有转入账户时为空。 */
        val linkedTransferAccounts: Map<Int, BankAccount> = emptyMap(),
    )

    fun importTransactionsFromUri(
        context: Context, uri: Uri, existingCategories: List<Category>,
        onProgress: ((fraction: Float, message: String) -> Unit)? = null,
    ): ImportResult {
        onProgress?.invoke(0.05f, "读取文件…")
        val result = BillImporter.parseAppFull(context, uri)
        val existing = existingCategories.map { it.name to it.type }.toSet()
        val categories = result.categories.toMutableList()
        val keys = categories.map { it.name to it.type }.toMutableSet()
        result.bills.forEach { bill ->
            if (keys.add(bill.category to bill.type)) categories.add(Category(name = bill.category, icon = "🆕", type = bill.type))
        }
        onProgress?.invoke(0.95f, "解析完成，共 " + result.bills.size + " 条")
        return ImportResult(
            result.bills.map { bill -> Transaction(amount = bill.amount, category = bill.category, note = bill.note,
                date = bill.date.time, type = bill.type, currency = bill.currency, uuid = bill.uuid) },
            categories.filter { (it.name to it.type) !in existing },
            result.bankAccounts,
            result.bills.mapIndexedNotNull { index, bill -> bill.bankAccount?.let { index to it } }.toMap(),
            result.bills.mapIndexedNotNull { index, bill ->
                if (bill.type == TransactionType.TRANSFER) bill.transferToAccount?.let { index to it } else null
            }.toMap(),
        )
    }
}

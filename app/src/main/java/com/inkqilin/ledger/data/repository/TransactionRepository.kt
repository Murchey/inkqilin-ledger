package com.inkqilin.ledger.data.repository

import com.inkqilin.ledger.data.CategoryTotal
import com.inkqilin.ledger.data.CategoryUsage
import com.inkqilin.ledger.data.SearchSummary
import com.inkqilin.ledger.data.Transaction
import com.inkqilin.ledger.data.TransactionDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import com.inkqilin.ledger.data.AssetFlow
import com.inkqilin.ledger.data.BankAccountBalance
import com.inkqilin.ledger.data.BankAccountType
import com.inkqilin.ledger.data.TransactionType
import com.inkqilin.ledger.data.Category
import com.inkqilin.ledger.data.UserAsset
import androidx.room.withTransaction
import com.inkqilin.ledger.data.AppDatabase

/** 账单读写入口。UI/ViewModel 不直接触达 Dao。 */
class TransactionRepository(private val dao: TransactionDao, private val db: AppDatabase) {
    data class ExportSnapshot(
        val transactions: List<Transaction>, val assets: List<UserAsset>, val flows: List<AssetFlow>,
        val categories: List<Category>, val bankAccounts: List<BankAccountBalance>,
    )

    suspend fun exportSnapshot(range: LongRange?) = db.withTransaction {
        ExportSnapshot(
            (if (range == null) dao.getAllTransactions() else dao.getTransactionsByDateRange(range.first, range.last)).first(),
            db.userAssetDao().getAllAssets().first(),
            db.assetFlowDao().getAllFlows().first(),
            db.categoryDao().getAllCategories().first(),
            db.bankAccountDao().balances().first(),
        )
    }

    suspend fun saveManual(transaction: Transaction, editing: Boolean) = db.withTransaction {
        require(transaction.amount.isFinite() && transaction.amount > 0) { "账单金额无效" }
        val account = transaction.bankAccountId?.let { id -> db.bankAccountDao().find(id) }
        if (transaction.bankAccountId != null) {
            require(account?.currency == transaction.currency) { "关联账户已不可用，请重新选择" }
        }
        if (transaction.type == TransactionType.REPAYMENT) {
            require(account?.type == BankAccountType.CREDIT) { "请选择要还款的信用卡" }
        }
        if (transaction.type == TransactionType.TRANSFER) {
            val destination = transaction.transferToAccountId?.let { db.bankAccountDao().find(it) }
            require(account != null && destination != null) { "请选择转出和转入账户" }
            require(account.id != destination.id) { "转出和转入账户不能相同" }
            require(destination.currency == transaction.currency) { "请选择同币种的转入账户" }
            if (!editing && !transaction.uuid.isNullOrBlank() && dao.countByUuid(transaction.uuid) > 0) return@withTransaction
        } else {
            require(transaction.transferToAccountId == null) { "只有转账可以关联转入账户" }
        }
        if (editing) dao.updateTransaction(transaction) else dao.insertTransaction(transaction)
    }
    suspend fun importTransfer(
        transaction: Transaction,
        account: com.inkqilin.ledger.data.BankAccount?,
        targetAccount: com.inkqilin.ledger.data.BankAccount? = null,
    ): Boolean = db.withTransaction {
        val uuid = transaction.uuid
        if (!uuid.isNullOrBlank() && dao.countByUuid(uuid) > 0) return@withTransaction false
        val accountId = account?.let {
            require(it.currency == transaction.currency) { "导入账户币种与账单不一致" }
            resolveImportedAccount(it)
        }
        val targetId = targetAccount?.let {
            require(transaction.type == TransactionType.TRANSFER && it.currency == transaction.currency) { "转入账户与转账不匹配" }
            resolveImportedAccount(it)
        }
        if (transaction.type == TransactionType.TRANSFER && accountId != null && targetId != null) {
            require(accountId != targetId) { "转出和转入账户不能相同" }
        }
        val row = transaction.copy(id = 0, bankAccountId = accountId, transferToAccountId = targetId,
            uuid = uuid ?: java.util.UUID.randomUUID().toString())
        dao.insertTransactionIgnore(row) != -1L
    }
    private suspend fun resolveImportedAccount(account: com.inkqilin.ledger.data.BankAccount): Long {
        val banks = db.bankAccountDao()
        val existing = banks.findByExportKey(account.exportKey) ?: return banks.insert(account.copy(id = 0))
        require(existing.currency == account.currency) { "账户币种冲突" }
        val resolved = if (existing.type == BankAccountType.DEBIT && account.type == BankAccountType.CREDIT) {
            existing.copy(type = BankAccountType.CREDIT).also { banks.update(it) }
        } else existing
        if (resolved.exportKey in setOf("wallet-wechat-v1", "wallet-alipay-v1") && resolved.openingBalance == 0.0 && banks.transactionCount(resolved.id) == 0) {
            banks.update(resolved.copy(openingBalance = account.openingBalance))
        }
        return existing.id
    }
    suspend fun importBankAccount(account: com.inkqilin.ledger.data.BankAccount) = db.withTransaction {
        resolveImportedAccount(account)
    }
    fun getAllTransactions(): Flow<List<Transaction>> = dao.getAllTransactions()
    fun getTransactionsByCategory(category: String): Flow<List<Transaction>> =
        dao.getTransactionsByCategory(category)

    fun searchTransactions(query: String): Flow<List<Transaction>> = dao.searchTransactions(query)
    suspend fun insertTransaction(transaction: Transaction) = dao.insertTransaction(transaction)
    suspend fun insertNotificationIfAbsent(transaction: Transaction, source: String? = null): Boolean = db.withTransaction {
        val accountId = source?.let { db.bankAccountDao().notificationAccountId(it) }
        val validId = accountId?.takeIf { db.bankAccountDao().find(it)?.currency == transaction.currency }
        dao.insertNotificationIfAbsent(if (source == null) transaction else transaction.copy(bankAccountId = validId))
    }
    suspend fun updateTransaction(transaction: Transaction) = saveManual(transaction, editing = true)
    suspend fun deleteTransaction(transaction: Transaction) = dao.deleteTransaction(transaction)
    fun getTotalIncome(): Flow<Double?> = dao.getTotalIncome()
    fun getTotalExpense(): Flow<Double?> = dao.getTotalExpense()
    fun getTransactionsByDateRange(startTime: Long, endTime: Long): Flow<List<Transaction>> =
        dao.getTransactionsByDateRange(startTime, endTime)

    fun getTotalIncomeByCurrency(currency: String): Flow<Double?> =
        dao.getTotalIncomeByCurrency(currency)

    fun getTotalExpenseByCurrency(currency: String): Flow<Double?> =
        dao.getTotalExpenseByCurrency(currency)

    fun getTransactionsByCurrency(currency: String): Flow<List<Transaction>> =
        dao.getTransactionsByCurrency(currency)

    suspend fun countByUuid(uuid: String): Int = dao.countByUuid(uuid)
    suspend fun insertTransactionIgnore(transaction: Transaction): Long =
        dao.insertTransactionIgnore(transaction)

    suspend fun getTransactionsWithoutUuid(): List<Transaction> = dao.getTransactionsWithoutUuid()
    suspend fun updateTransactions(transactions: List<Transaction>) = dao.updateTransactions(transactions)
    suspend fun getIncomeSumByRangeSync(start: Long, end: Long): Double =
        dao.getIncomeSumByRangeSync(start, end)

    suspend fun getExpenseSumByRangeSync(start: Long, end: Long): Double =
        dao.getExpenseSumByRangeSync(start, end)

    suspend fun getTopExpenseCategoriesSync(start: Long, end: Long, limit: Int): List<CategoryTotal> =
        dao.getTopExpenseCategoriesSync(start, end, limit)

    suspend fun getRecentExpenseCategoriesSync(since: Long, limit: Int): List<CategoryUsage> =
        dao.getRecentExpenseCategoriesSync(since, limit)

    fun searchSummary(query: String): Flow<SearchSummary> = dao.searchSummary(query)
    fun searchTransactionsFiltered(query: String, start: Long, end: Long): Flow<List<Transaction>> =
        dao.searchTransactionsFiltered(query, start, end)

    fun searchSummaryFiltered(query: String, start: Long, end: Long): Flow<SearchSummary> =
        dao.searchSummaryFiltered(query, start, end)
}

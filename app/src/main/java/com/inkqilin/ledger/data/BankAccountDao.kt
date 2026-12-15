package com.inkqilin.ledger.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface BankAccountDao {
    @Query("""SELECT b.*, b.openingBalance
        + COALESCE((SELECT SUM(CASE WHEN t.type IN ('EXPENSE', 'TRANSFER') THEN -t.amount ELSE t.amount END)
            FROM transactions t WHERE t.bankAccountId = b.id AND t.currency = b.currency), 0)
        + COALESCE((SELECT SUM(t.amount) FROM transactions t
            WHERE t.type = 'TRANSFER' AND t.transferToAccountId = b.id AND t.currency = b.currency), 0) AS balance
        FROM bank_accounts b ORDER BY b.id""")
    fun balances(): Flow<List<BankAccountBalance>>

    @Query("SELECT COUNT(*) FROM transactions WHERE bankAccountId = :id OR transferToAccountId = :id")
    suspend fun transactionCount(id: Long): Int
    @Query("SELECT * FROM bank_accounts WHERE exportKey = :key")
    suspend fun findByExportKey(key: String): BankAccount?
    @Query("SELECT * FROM notification_account_routes")
    fun notificationRoutes(): Flow<List<NotificationAccountRoute>>
    @Query("SELECT accountId FROM notification_account_routes WHERE source = :source")
    suspend fun notificationAccountId(source: String): Long?
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putNotificationRoute(route: NotificationAccountRoute)
    @Query("DELETE FROM notification_account_routes WHERE source = :source")
    suspend fun clearNotificationRoute(source: String)
    @Query("DELETE FROM notification_account_routes WHERE accountId = :id")
    suspend fun clearNotificationRoutesForAccount(id: Long)
    @androidx.room.Transaction
    suspend fun setNotificationAccount(source: String, id: Long?) {
        if (id == null) clearNotificationRoute(source) else {
            require(find(id)?.currency == "CNY") { "请选择人民币账户" }
            putNotificationRoute(NotificationAccountRoute(source, id))
        }
    }

    @Insert suspend fun insert(account: BankAccount): Long
    @Update suspend fun update(account: BankAccount)

    @Query("""SELECT
        COALESCE((SELECT SUM(CASE WHEN type IN ('EXPENSE', 'TRANSFER') THEN -amount ELSE amount END)
            FROM transactions WHERE bankAccountId = :id AND currency = :currency), 0)
        + COALESCE((SELECT SUM(amount) FROM transactions
            WHERE type = 'TRANSFER' AND transferToAccountId = :id AND currency = :currency), 0)""")
    suspend fun netChange(id: Long, currency: String): Double

    @Query("SELECT * FROM bank_accounts WHERE id = :id")
    suspend fun find(id: Long): BankAccount?

    /**
     * 保存银行卡。[balanceChanged] 为 false 表示用户只改了名称/银行/尾号：
     * 此时保留 existing.openingBalance，不能用界面上的旧余额反推期初（会抹平期间新增的账单，
     * 也会因界面两位小数四舍五入造成精度漂移）。真实修改余额时才重算期初。
     */
    @androidx.room.Transaction
    suspend fun saveBalance(account: BankAccount, currentBalance: Double) = saveBalance(account, currentBalance, true)

    @androidx.room.Transaction
    suspend fun saveBalance(account: BankAccount, currentBalance: Double, balanceChanged: Boolean) {
        require(currentBalance.isFinite())
        require(account.name.isNotBlank() && account.currency.isNotBlank())
        if (account.id == 0L) {
            insert(account.copy(openingBalance = currentBalance))
        } else {
            val existing = checkNotNull(find(account.id)) { "银行卡已删除" }
            require(existing.currency == account.currency) { "已有账户的币种不能更改" }
            val openingBalance = if (balanceChanged) {
                currentBalance - netChange(account.id, account.currency)
            } else {
                existing.openingBalance
            }
            update(account.copy(exportKey = existing.exportKey, openingBalance = openingBalance))
        }
    }

    @Query("UPDATE transactions SET bankAccountId = NULL WHERE bankAccountId = :id")
    suspend fun unlink(id: Long)
    @Query("UPDATE transactions SET transferToAccountId = NULL WHERE transferToAccountId = :id")
    suspend fun unlinkTransferTarget(id: Long)

    @Query("DELETE FROM bank_accounts WHERE id = :id")
    suspend fun remove(id: Long)
    @androidx.room.Transaction
    suspend fun deleteAccount(id: Long) {
        clearNotificationRoutesForAccount(id)
        unlink(id)
        unlinkTransferTarget(id)
        remove(id)
    }
}

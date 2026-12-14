package com.inkqilin.ledger.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface BankAccountDao {
    @Query("SELECT b.*, b.openingBalance + COALESCE(SUM(CASE WHEN t.type = 'INCOME' THEN t.amount ELSE -t.amount END), 0) AS balance FROM bank_accounts b LEFT JOIN transactions t ON t.bankAccountId = b.id AND t.currency = b.currency GROUP BY b.id ORDER BY b.id")
    fun balances(): Flow<List<BankAccountBalance>>

    @Insert suspend fun insert(account: BankAccount): Long
    @Update suspend fun update(account: BankAccount)

    @Query("SELECT COALESCE(SUM(CASE WHEN type = 'INCOME' THEN amount ELSE -amount END), 0) FROM transactions WHERE bankAccountId = :id AND currency = :currency")
    suspend fun netChange(id: Long, currency: String): Double

    @Query("SELECT * FROM bank_accounts WHERE id = :id")
    suspend fun find(id: Long): BankAccount?

    @androidx.room.Transaction
    suspend fun saveBalance(account: BankAccount, currentBalance: Double) {
        require(currentBalance.isFinite())
        require(account.name.isNotBlank() && account.currency.isNotBlank())
        if (account.id == 0L) {
            insert(account.copy(openingBalance = currentBalance))
        } else {
            val existing = checkNotNull(find(account.id)) { "银行卡已删除" }
            require(existing.currency == account.currency) { "已有账户的币种不能更改" }
            update(account.copy(openingBalance = currentBalance - netChange(account.id, account.currency)))
        }
    }

    @Query("UPDATE transactions SET bankAccountId = NULL WHERE bankAccountId = :id")
    suspend fun unlink(id: Long)
    @Query("DELETE FROM bank_accounts WHERE id = :id")
    suspend fun remove(id: Long)
    @androidx.room.Transaction
    suspend fun deleteAccount(id: Long) {
        unlink(id)
        remove(id)
    }
}

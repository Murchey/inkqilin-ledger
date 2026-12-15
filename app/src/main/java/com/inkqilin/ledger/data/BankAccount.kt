package com.inkqilin.ledger.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

enum class BankAccountType { DEBIT, CREDIT }

@Entity(tableName = "bank_accounts", indices = [androidx.room.Index(value = ["exportKey"], unique = true)])
data class BankAccount(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val bankName: String,
    val lastFour: String = "",
    val currency: String = "CNY",
    val openingBalance: Double,
    @ColumnInfo(defaultValue = "''") val exportKey: String = java.util.UUID.randomUUID().toString(),
    @ColumnInfo(defaultValue = "'DEBIT'") val type: BankAccountType = BankAccountType.DEBIT,
)

data class BankAccountBalance(
    @androidx.room.Embedded val account: BankAccount,
    val balance: Double,
)

@Entity(tableName = "notification_account_routes")
data class NotificationAccountRoute(@PrimaryKey val source: String, val accountId: Long)

internal fun seedDefaultWallets(db: androidx.sqlite.db.SupportSQLiteDatabase) {
    listOf(Triple("微信余额", "微信", "wallet-wechat-v1"), Triple("支付宝余额", "支付宝", "wallet-alipay-v1")).forEach { (name, bank, key) ->
        db.execSQL("INSERT INTO bank_accounts(name, bankName, lastFour, currency, openingBalance, exportKey) SELECT ?, ?, '', 'CNY', 0, ? WHERE NOT EXISTS (SELECT 1 FROM bank_accounts WHERE name = ? AND currency = 'CNY')", arrayOf(name, bank, key, name))
    }
}

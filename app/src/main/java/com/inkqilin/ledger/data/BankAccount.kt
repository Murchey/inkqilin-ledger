package com.inkqilin.ledger.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "bank_accounts")
data class BankAccount(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val bankName: String,
    val lastFour: String = "",
    val currency: String = "CNY",
    val openingBalance: Double,
)

data class BankAccountBalance(
    @androidx.room.Embedded val account: BankAccount,
    val balance: Double,
)

package com.inkqilin.ledger.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.inkqilin.ledger.data.repository.TransactionRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BankAccountLedgerTest {
    @Test fun transferTracksBothBalancesAsOneRecordAndReversesWhenDeleted() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build()
        try {
            val bank = db.bankAccountDao()
            val dao = db.transactionDao()
            val repository = TransactionRepository(dao, db)
            val from = bank.insert(BankAccount(name = "转出卡", bankName = "", openingBalance = 1000.0))
            val to = bank.insert(BankAccount(name = "转入卡", bankName = "", openingBalance = 200.0))
            val other = bank.insert(BankAccount(name = "美元卡", bankName = "", currency = "USD", openingBalance = 0.0))
            val transfer = Transaction(
                amount = 100.0, category = "账户转账", note = "", date = 1L,
                type = TransactionType.TRANSFER, bankAccountId = from, transferToAccountId = to, uuid = "transfer-once",
            )
            suspend fun balances() = bank.balances().first().associate { it.account.id to it.balance }
            repository.saveManual(transfer, false)
            repository.saveManual(transfer, false)
            val saved = dao.getAllTransactions().first().single()
            assertEquals(900.0, balances().getValue(from), 0.0)
            assertEquals(300.0, balances().getValue(to), 0.0)
            assertEquals(0.0, dao.getTotalIncome().first() ?: 0.0, 0.0)
            assertEquals(0.0, dao.getTotalExpense().first() ?: 0.0, 0.0)

            repository.saveManual(saved.copy(amount = 150.0), true)
            assertEquals(850.0, balances().getValue(from), 0.0)
            assertEquals(350.0, balances().getValue(to), 0.0)
            repository.saveManual(saved.copy(type = TransactionType.EXPENSE, transferToAccountId = null), true)
            assertEquals(900.0, balances().getValue(from), 0.0)
            assertEquals(200.0, balances().getValue(to), 0.0)
            repository.saveManual(saved.copy(amount = 150.0), true)
            bank.saveBalance(checkNotNull(bank.find(to)), 400.0)
            assertEquals(250.0, checkNotNull(bank.find(to)).openingBalance, 0.0)
            repository.deleteTransaction(saved)
            assertEquals(1000.0, balances().getValue(from), 0.0)
            assertEquals(250.0, balances().getValue(to), 0.0)

            for (invalidDestination in listOf(null, from, other, Long.MAX_VALUE)) {
                try {
                    repository.saveManual(transfer.copy(transferToAccountId = invalidDestination), false)
                    fail("Invalid transfer destination must be rejected")
                } catch (_: IllegalArgumentException) { }
            }
            assertTrue(dao.getAllTransactions().first().isEmpty())
            repository.saveManual(transfer, false)
            bank.deleteAccount(from)
            assertNull(dao.getAllTransactions().first().single().bankAccountId)
            assertEquals(to, dao.getAllTransactions().first().single().transferToAccountId)
            assertEquals(350.0, balances().getValue(to), 0.0)
            bank.deleteAccount(to)
            assertNull(dao.getAllTransactions().first().single().transferToAccountId)
        } finally { db.close() }
    }

    @Test fun creditRepaymentsReduceDebtAndRemainOutsideIncomeExpenseTotals() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build()
        try {
            val bank = db.bankAccountDao()
            val repository = TransactionRepository(db.transactionDao(), db)
            val creditId = bank.insert(BankAccount(name = "花呗", bankName = "", openingBalance = -500.0, type = BankAccountType.CREDIT))
            val debitId = bank.insert(BankAccount(name = "储蓄卡", bankName = "", openingBalance = 800.0))
            fun repayment(accountId: Long?) = Transaction(
                amount = 100.0, category = "信用卡还款", note = "test", date = 1735689600000,
                type = TransactionType.REPAYMENT, bankAccountId = accountId,
            )
            suspend fun balance() = bank.balances().first().single { it.account.id == creditId }.balance
            repository.saveManual(repayment(creditId), false)
            assertEquals(-400.0, balance(), 0.0)
            assertEquals(0.0, db.transactionDao().getTotalIncome().first() ?: 0.0, 0.0)
            assertEquals(0.0, db.transactionDao().getTotalExpense().first() ?: 0.0, 0.0)
            val saved = db.transactionDao().getAllTransactions().first().single()
            repository.saveManual(saved.copy(amount = 200.0), true)
            assertEquals(-300.0, balance(), 0.0)
            bank.saveBalance(checkNotNull(bank.find(creditId)), -600.0)
            assertEquals(-600.0, balance(), 0.0)
            repository.deleteTransaction(saved)
            assertEquals(-800.0, balance(), 0.0)
            for (invalidId in listOf(null, debitId, Long.MAX_VALUE)) {
                try {
                    repository.saveManual(repayment(invalidId), false)
                    fail("Repayment must require an existing credit account")
                } catch (_: IllegalArgumentException) { }
            }
            assertTrue(db.transactionDao().getAllTransactions().first().isEmpty())
        } finally { db.close() }
    }

    @Test fun transactionsAndBalanceCorrectionsStayConsistent() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build()
        try {
            val bank = db.bankAccountDao()
            val repository = TransactionRepository(db.transactionDao(), db)
            val firstId = bank.insert(BankAccount(name = "工资卡", bankName = "测试银行", openingBalance = 1000.0))
            val secondId = bank.insert(BankAccount(name = "生活卡", bankName = "测试银行", openingBalance = 2000.0))
            val foreignId = bank.insert(BankAccount(name = "美元卡", bankName = "测试银行", currency = "USD", openingBalance = 500.0))
            fun tx(amount: Double, account: Long?, type: TransactionType = TransactionType.EXPENSE) = Transaction(amount = amount, category = "餐饮", note = "合成记录", date = 1735689600000, type = type, bankAccountId = account)
            suspend fun balance(id: Long) = bank.balances().first().single { it.account.id == id }.balance

            repository.saveManual(tx(100.0, firstId), false)
            assertEquals(900.0, balance(firstId), 0.001)
            val saved = db.transactionDao().getAllTransactions().first().single()
            repository.saveManual(saved.copy(amount = 150.0), true)
            assertEquals(850.0, balance(firstId), 0.001)
            repository.saveManual(saved.copy(amount = 150.0, bankAccountId = secondId), true)
            assertEquals(1000.0, balance(firstId), 0.001)
            assertEquals(1850.0, balance(secondId), 0.001)
            bank.saveBalance(checkNotNull(bank.find(secondId)), 900.0)
            assertEquals(900.0, balance(secondId), 0.001)
            repository.saveManual(tx(10.0, secondId, TransactionType.INCOME), false)
            assertEquals(910.0, balance(secondId), 0.001)
            repository.deleteTransaction(saved.copy(bankAccountId = secondId))
            assertEquals(1060.0, balance(secondId), 0.001)
            try {
                repository.saveManual(tx(1.0, foreignId), false)
                fail("Currency mismatch must be rejected")
            } catch (_: IllegalArgumentException) { }
            bank.deleteAccount(secondId)
            assertTrue(db.transactionDao().getAllTransactions().first().all { it.bankAccountId == null })
            assertEquals(1, db.transactionDao().getAllTransactions().first().size)
        } finally { db.close() }
    }
}

package com.inkqilin.ledger.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.math.RoundingMode

class BankAccountEditConsistencyTest {
    private fun newDb() = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        AppDatabase::class.java,
    ).build()

    private fun tx(amount: Double, accountId: Long, type: TransactionType = TransactionType.EXPENSE) =
        Transaction(amount = amount, category = "其他", note = "合成记录", date = 1735689600000, type = type, currency = "CNY", bankAccountId = accountId)

    @Test fun metadataOnlySaveKeepsOpeningAndPicksUpNewTransactions() = runBlocking {
        val db = newDb()
        try {
            val dao = db.bankAccountDao()
            val id = dao.insert(BankAccount(name = "工资卡", bankName = "测试银行", openingBalance = 1000.0, exportKey = "key-1"))
            // 子分精度：界面 setScale(2) 会显示 987.66，不能被用来反推期初。
            db.transactionDao().insertTransaction(tx(12.345, id))
            val before = dao.balances().first().single { it.account.id == id }
            assertEquals(987.655, before.balance, 1e-9)

            // 编辑页持有旧余额快照期间，又进来一笔新账单。
            db.transactionDao().insertTransaction(tx(0.10, id, TransactionType.INCOME))
            val staleRoundedBalance = BigDecimal.valueOf(before.balance).setScale(2, RoundingMode.HALF_UP).toDouble()
            assertEquals(987.66, staleRoundedBalance, 0.0)

            dao.saveBalance(
                before.account.copy(name = "改名卡", lastFour = "1234"),
                staleRoundedBalance,
                balanceChanged = false,
            )
            val afterMetadata = checkNotNull(dao.find(id))
            assertEquals("改名卡", afterMetadata.name)
            assertEquals("1234", afterMetadata.lastFour)
            assertEquals("key-1", afterMetadata.exportKey)
            assertEquals(1000.0, afterMetadata.openingBalance, 0.0)
            assertEquals(987.755, dao.balances().first().single { it.account.id == id }.balance, 1e-9)

            // 真正改余额时才按最新 netChange 重算期初，并继续沿用 exportKey。
            dao.saveBalance(afterMetadata, 900.0, balanceChanged = true)
            val afterBalanceEdit = checkNotNull(dao.find(id))
            assertEquals(912.245, afterBalanceEdit.openingBalance, 1e-9)
            assertEquals(900.0, dao.balances().first().single { it.account.id == id }.balance, 1e-9)
            assertEquals("key-1", afterBalanceEdit.exportKey)
        } finally {
            db.close()
        }
    }

    @Test fun concurrentMetadataSavesAndNewTransactionsKeepOpeningAndSingleIdentity() = runBlocking {
        val db = newDb()
        try {
            val dao = db.bankAccountDao()
            val id = dao.insert(BankAccount(name = "并发卡", bankName = "测试银行", openingBalance = 500.0, exportKey = "concurrent-key"))
            coroutineScope {
                val metadataA = async(Dispatchers.IO) {
                    repeat(15) { i ->
                        val current = checkNotNull(dao.find(id))
                        dao.saveBalance(current.copy(name = "A$i"), 0.0, balanceChanged = false)
                    }
                }
                val metadataB = async(Dispatchers.IO) {
                    repeat(15) { i ->
                        val current = checkNotNull(dao.find(id))
                        dao.saveBalance(current.copy(name = "B$i"), 0.0, balanceChanged = false)
                    }
                }
                val bills = async(Dispatchers.IO) {
                    repeat(10) { i ->
                        db.transactionDao().insertTransaction(tx(1.0, id, TransactionType.INCOME))
                    }
                }
                listOf(metadataA, metadataB, bills).forEach { it.await() }
            }
            val rows = dao.balances().first()
            assertEquals(1, rows.size)
            val row = rows.single()
            assertEquals(id, row.account.id)
            assertEquals("concurrent-key", row.account.exportKey)
            assertEquals(500.0, row.account.openingBalance, 0.0)
            assertTrue(row.account.name == "A14" || row.account.name == "B14")
            assertEquals(510.0, row.balance, 1e-9)
        } finally {
            db.close()
        }
    }
}

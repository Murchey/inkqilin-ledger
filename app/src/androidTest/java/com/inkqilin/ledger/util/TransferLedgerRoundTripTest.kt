package com.inkqilin.ledger.util

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.inkqilin.ledger.data.AppDatabase
import com.inkqilin.ledger.data.BankAccount
import com.inkqilin.ledger.data.BankAccountType
import com.inkqilin.ledger.data.Transaction
import com.inkqilin.ledger.data.TransactionType
import com.inkqilin.ledger.data.repository.TransactionRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 转账（TRANSFER）经真实 CSV / XLSX 导出、解析、再用仓库导入的端到端回归：
 * 1. 双账户链接与两侧余额都能还原；
 * 2. 删除一侧账户后只剩单边链接，导出/导入后仍保留该链接与余额；
 * 3. 重复导入按 UUID 跳过。
 */
class TransferLedgerRoundTripTest {

    private val sourceKey = "transfer-roundtrip-source"
    private val targetKey = "transfer-roundtrip-target"

    private fun exportTo(
        context: Context,
        file: File,
        excel: Boolean,
        snapshot: TransactionRepository.ExportSnapshot,
    ): Boolean {
        val uri = Uri.fromFile(file)
        return if (excel) {
            ExcelExporter.exportToUri(
                context, uri, snapshot.transactions, snapshot.assets, snapshot.flows,
                snapshot.categories, snapshot.bankAccounts
            )
        } else {
            CsvExporter.exportTransactionsCsv(
                context, uri, snapshot.transactions, snapshot.assets, snapshot.flows,
                snapshot.bankAccounts, snapshot.categories
            )
        }
    }

    private fun transferTransaction(sourceId: Long, targetId: Long) = Transaction(
        amount = 120.0,
        category = "转账",
        note = "内部转账,\"备注\"",
        date = 1_735_689_600_123L,
        type = TransactionType.TRANSFER,
        currency = "CNY",
        uuid = "transfer-roundtrip-1",
        bankAccountId = sourceId,
        transferToAccountId = targetId,
    )

    @Test
    fun csvAndExcelRoundTripPreserveTransferLinksAndBalances() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        for (excel in listOf(false, true)) {
            val file = File.createTempFile("transfer-roundtrip", if (excel) ".xlsx" else ".csv", context.cacheDir)
            val sourceDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
            var importedDb: AppDatabase? = null
            try {
                val bankDao = sourceDb.bankAccountDao()
                val sourceId = bankDao.insert(
                    BankAccount(
                        name = "储蓄卡", bankName = "示例银行", lastFour = "1234",
                        currency = "CNY", openingBalance = 500.0, exportKey = sourceKey
                    )
                )
                val targetId = bankDao.insert(
                    BankAccount(
                        name = "信用卡", bankName = "示例银行", lastFour = "5678",
                        currency = "CNY", openingBalance = -200.0, exportKey = targetKey,
                        type = BankAccountType.CREDIT
                    )
                )
                val sourceRepo = TransactionRepository(sourceDb.transactionDao(), sourceDb)
                sourceRepo.saveManual(transferTransaction(sourceId, targetId), false)

                val snapshot = sourceRepo.exportSnapshot(null)
                val sourceBalances = snapshot.bankAccounts.associateBy { it.account.exportKey }
                assertEquals("转出账户应减少", 380.0, sourceBalances.getValue(sourceKey).balance, 1e-6)
                assertEquals("转入账户应增加", -80.0, sourceBalances.getValue(targetKey).balance, 1e-6)
                assertTrue(exportTo(context, file, excel, snapshot))

                val parsed = BillImporter.parseAppFull(context, Uri.fromFile(file))
                val bill = parsed.bills.single()
                assertEquals(TransactionType.TRANSFER, bill.type)
                assertEquals(120.0, bill.amount, 1e-6)
                assertEquals("CNY", bill.currency)
                assertEquals("transfer-roundtrip-1", bill.uuid)
                assertEquals("内部转账,\"备注\"", bill.note)
                assertEquals(sourceKey, bill.bankAccount?.exportKey)
                assertEquals(targetKey, bill.transferToAccount?.exportKey)

                val parsedAccounts = parsed.bankAccounts.associateBy { it.exportKey }
                assertEquals(500.0, parsedAccounts.getValue(sourceKey).openingBalance, 1e-6)
                assertEquals(-200.0, parsedAccounts.getValue(targetKey).openingBalance, 1e-6)
                assertEquals(BankAccountType.CREDIT, parsedAccounts.getValue(targetKey).type)

                val imported = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
                importedDb = imported
                val importedRepo = TransactionRepository(imported.transactionDao(), imported)
                parsed.bankAccounts.forEach { importedRepo.importBankAccount(it) }
                val importedTx = Transaction(
                    amount = bill.amount, category = bill.category, note = bill.note,
                    date = bill.date.time, type = bill.type, currency = bill.currency, uuid = bill.uuid
                )
                assertTrue(importedRepo.importTransfer(importedTx, bill.bankAccount, bill.transferToAccount))
                assertFalse("同一 UUID 重复导入应跳过", importedRepo.importTransfer(importedTx, bill.bankAccount, bill.transferToAccount))

                val importedBalances = imported.bankAccountDao().balances().first().associateBy { it.account.exportKey }
                val importedSource = importedBalances.getValue(sourceKey)
                val importedTarget = importedBalances.getValue(targetKey)
                assertEquals(380.0, importedSource.balance, 1e-6)
                assertEquals(-80.0, importedTarget.balance, 1e-6)

                val rows = imported.transactionDao().getAllTransactions().first()
                assertEquals(1, rows.size)
                val row = rows.single()
                assertEquals(TransactionType.TRANSFER, row.type)
                assertNotNull(row.bankAccountId)
                assertNotNull(row.transferToAccountId)
                assertEquals(importedSource.account.id, row.bankAccountId)
                assertEquals(importedTarget.account.id, row.transferToAccountId)
                assertTrue(row.bankAccountId != row.transferToAccountId)
            } finally {
                importedDb?.close()
                sourceDb.close()
                file.delete()
            }
        }
    }

    @Test
    fun csvAndExcelRoundTripPreserveRemainingLinkAfterAccountDeletion() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        for (deleteSource in listOf(false, true)) {
            for (excel in listOf(false, true)) {
                val label = (if (deleteSource) "source-deleted" else "target-deleted") + "/" + (if (excel) "xlsx" else "csv")
                val file = File.createTempFile("transfer-partial", if (excel) ".xlsx" else ".csv", context.cacheDir)
                val sourceDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
                var importedDb: AppDatabase? = null
                try {
                    val bankDao = sourceDb.bankAccountDao()
                    val sourceId = bankDao.insert(
                        BankAccount(
                            name = "储蓄卡", bankName = "示例银行", lastFour = "1234",
                            currency = "CNY", openingBalance = 500.0, exportKey = sourceKey
                        )
                    )
                    val targetId = bankDao.insert(
                        BankAccount(
                            name = "信用卡", bankName = "示例银行", lastFour = "5678",
                            currency = "CNY", openingBalance = -200.0, exportKey = targetKey,
                            type = BankAccountType.CREDIT
                        )
                    )
                    val sourceRepo = TransactionRepository(sourceDb.transactionDao(), sourceDb)
                    sourceRepo.saveManual(transferTransaction(sourceId, targetId), false)
                    bankDao.deleteAccount(if (deleteSource) sourceId else targetId)

                    val snapshot = sourceRepo.exportSnapshot(null)
                    assertTrue(label, exportTo(context, file, excel, snapshot))
                    val parsed = BillImporter.parseAppFull(context, Uri.fromFile(file))
                    val bill = parsed.bills.single()
                    assertEquals(label, TransactionType.TRANSFER, bill.type)
                    if (deleteSource) {
                        // 源账户删除后只剩转入链接：目标账户必须落在第 10 列并保留。
                        assertNull(label, bill.bankAccount)
                        assertEquals(label, targetKey, bill.transferToAccount?.exportKey)
                        assertEquals(label, -200.0, parsed.bankAccounts.single().openingBalance, 1e-6)
                    } else {
                        // 转入账户删除后只剩转出链接：第 10 列为空，源账户仍保留。
                        assertEquals(label, sourceKey, bill.bankAccount?.exportKey)
                        assertNull(label, bill.transferToAccount)
                        assertEquals(label, 500.0, parsed.bankAccounts.single().openingBalance, 1e-6)
                    }
                    assertEquals(label, if (deleteSource) targetKey else sourceKey, parsed.bankAccounts.single().exportKey)

                    val imported = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
                    importedDb = imported
                    val importedRepo = TransactionRepository(imported.transactionDao(), imported)
                    parsed.bankAccounts.forEach { importedRepo.importBankAccount(it) }
                    val importedTx = Transaction(
                        amount = bill.amount, category = bill.category, note = bill.note,
                        date = bill.date.time, type = bill.type, currency = bill.currency, uuid = bill.uuid
                    )
                    assertTrue(label, importedRepo.importTransfer(importedTx, bill.bankAccount, bill.transferToAccount))

                    val row = imported.transactionDao().getAllTransactions().first().single()
                    assertEquals(label, TransactionType.TRANSFER, row.type)
                    if (deleteSource) {
                        assertNull(label, row.bankAccountId)
                        assertNotNull(label, row.transferToAccountId)
                    } else {
                        assertNotNull(label, row.bankAccountId)
                        assertNull(label, row.transferToAccountId)
                    }
                    val remaining = imported.bankAccountDao().balances().first().single()
                    assertEquals(label, if (deleteSource) -80.0 else 380.0, remaining.balance, 1e-6)
                } finally {
                    importedDb?.close()
                    sourceDb.close()
                    file.delete()
                }
            }
        }
    }
}

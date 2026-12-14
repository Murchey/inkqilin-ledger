package com.inkqilin.ledger.util

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.inkqilin.ledger.data.*
import com.inkqilin.ledger.data.repository.TransactionRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class LedgerTransferRoundTripTest {
    @Test fun csvAndExcelPreserveLinkedBillsAndSupportRepeatImport() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bank = BankAccount(73, "示例钱包", "示例", "0012", "USD", 100.0, "example-wallet")
        val tx = Transaction(amount = 12.345, category = "测试分类", note = "备注,\n带引号：\"内容\"", date = 1735689600123L,
            type = TransactionType.EXPENSE, currency = "USD", uuid = "test-transfer-1", bankAccountId = 73)
        val category = Category(name = tx.category, type = tx.type, icon = "☕", color = "#123456", sortOrder = 4)
        val accounts = listOf(BankAccountBalance(bank, 87.655))
        val asset = UserAsset(id = 6, name = "USD存款", type = UserAssetType.DEPOSIT, currentValue = 18.765, note = "asset,note", currency = "USD", createdAt = tx.date - 100000, lastUpdated = tx.date)
        val flow = AssetFlow(assetId = 6, assetName = asset.name, flowType = AssetFlowType.INCREASE, amount = 4.321, newValue = 18.765, date = tx.date - 5000, note = "flow,note", uuid = "fixture-flow", currency = "USD")
        for (excel in listOf(false, true)) {
            val file = File.createTempFile("ledger-roundtrip", if (excel) ".xlsx" else ".csv", context.cacheDir)
            val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
            try {
                val uri = Uri.fromFile(file)
                assertTrue(if (excel) ExcelExporter.exportToUri(context, uri, listOf(tx), listOf(asset), listOf(flow), listOf(category), accounts)
                    else CsvExporter.exportTransactionsCsv(context, uri, listOf(tx), listOf(asset), listOf(flow), bankAccounts = accounts, categories = listOf(category)))
                val parsed = BillImporter.parseAppFull(context, uri)
                val bill = parsed.bills.single()
                assertEquals(tx.amount, bill.amount, 0.0000001)
                assertEquals(tx.date, bill.date.time)
                assertEquals(tx.note, bill.note)
                assertEquals(tx.currency, bill.currency)
                assertEquals(category, parsed.categories.single())
                assertEquals("0012", parsed.bankAccounts.single().lastFour)
                val parsedAsset = parsed.assets.single()
                assertEquals(asset.currency, parsedAsset.currency)
                assertEquals(asset.currentValue, parsedAsset.currentValue, 0.000001)
                assertEquals(asset.createdAt, parsedAsset.createdAt)
                assertEquals(asset.lastUpdated, parsedAsset.lastUpdated)
                assertEquals(flow.date, parsed.flows.single().date)
                assertEquals(flow.amount, parsed.flows.single().amount, 0.000001)
                assertEquals(flow.uuid, parsed.flows.single().uuid)
                assertEquals(flow.currency, parsed.flows.single().currency)
                assertEquals(bank.exportKey, bill.bankAccount?.exportKey)
                val repo = TransactionRepository(db.transactionDao(), db)
                parsed.bankAccounts.forEach { repo.importBankAccount(it) }
                val imported = tx.copy(bankAccountId = null)
                assertTrue(repo.importTransfer(imported, bill.bankAccount))
                assertFalse(repo.importTransfer(imported, bill.bankAccount))
                val row = db.bankAccountDao().balances().first().single()
                assertEquals(87.655, row.balance, 0.0001)
                assertEquals(row.account.id, db.transactionDao().getAllTransactions().first().single().bankAccountId)
            } finally { db.close(); file.delete() }
        }
    }

    @Test fun walletOnlyFilesAndLegacyCsvAreReadable() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        for (excel in listOf(false, true)) {
            val file = File.createTempFile("wallet-only-", if (excel) ".xlsx" else ".csv", context.cacheDir)
            try {
                val wallet = BankAccount(name = "微信余额", bankName = "微信", openingBalance = 300.0, exportKey = "wallet-wechat-v1")
                val balances = listOf(BankAccountBalance(wallet, 300.0))
                assertTrue(if (excel) ExcelExporter.exportToUri(context, Uri.fromFile(file), emptyList(), emptyList(), emptyList(), bankAccounts = balances)
                    else CsvExporter.exportTransactionsCsv(context, Uri.fromFile(file), emptyList(), bankAccounts = balances))
                val parsed = BillImporter.parseAppFull(context, Uri.fromFile(file))
                assertTrue(parsed.bills.isEmpty())
                assertEquals(300.0, parsed.bankAccounts.single().openingBalance, 0.0)
            } finally { file.delete() }
        }
        val csv = "日期,类型,分类,金额,币种,备注,UUID\n2020-01-02 03:04,支出,其他,5.25,USD,legacy,old-id\n"
        val legacy = BillImporter.parseAppStream(csv.byteInputStream().buffered()).bills.single()
        assertEquals("USD", legacy.currency)
        assertEquals("legacy", legacy.note)
        assertNull(legacy.bankAccount)
        assertEquals("old-id", legacy.uuid)
    }

    @Test fun partialRangeExportRetainsBalanceAndEmptyWalletCanReceiveIt() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).build()
        try {
            val dao = db.bankAccountDao()
            val id = dao.insert(BankAccount(name = "微信余额", bankName = "微信", openingBalance = 0.0, exportKey = "wallet-wechat-v1"))
            val original = BankAccount(id = 51, name = "微信余额", bankName = "微信", openingBalance = 800.0, exportKey = "wallet-wechat-v1")
            val tx = Transaction(amount = 10.0, category = "其他", note = "", date = 5, type = TransactionType.EXPENSE, uuid = "partial-range", bankAccountId = 51)
            val encoded = bankTransferPayloads(listOf(BankAccountBalance(original, 470.0)), listOf(tx)).getValue(51L)
            val transfer = checkNotNull(decodeBankAccount(encoded))
            assertEquals(480.0, transfer.openingBalance, 0.0)
            val repo = TransactionRepository(db.transactionDao(), db)
            repo.importBankAccount(transfer)
            assertTrue(repo.importTransfer(tx, transfer))
            assertEquals(470.0, dao.balances().first().single().balance, 0.0)
            assertFalse(repo.importTransfer(tx, transfer))
            assertEquals(470.0, dao.balances().first().single().balance, 0.0)
            val snapshot = repo.exportSnapshot(null)
            assertEquals(id, snapshot.transactions.single().bankAccountId)
            assertEquals(470.0, snapshot.bankAccounts.single().balance, 0.0)
        } finally { db.close() }
    }

    @Test fun notificationRouteAppliesOnceAndDeletionClearsRoute() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).build()
        try {
            val dao = db.bankAccountDao()
            val id = dao.insert(BankAccount(name = "微信余额", bankName = "微信", openingBalance = 20.0))
            dao.setNotificationAccount("wechat", id)
            val tx = Transaction(amount = 3.0, category = "其他", note = "fixture", date = 1L, type = TransactionType.EXPENSE, uuid = "notification-fixture")
            val repo = TransactionRepository(db.transactionDao(), db)
            assertTrue(repo.insertNotificationIfAbsent(tx, "wechat"))
            assertFalse(repo.insertNotificationIfAbsent(tx, "wechat"))
            assertEquals(17.0, dao.balances().first().single().balance, 0.001)
            dao.deleteAccount(id)
            assertNull(dao.notificationAccountId("wechat"))
            assertNull(db.transactionDao().getAllTransactions().first().single().bankAccountId)
        } finally { db.close() }
    }
}

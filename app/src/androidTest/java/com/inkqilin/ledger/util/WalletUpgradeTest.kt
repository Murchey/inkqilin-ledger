package com.inkqilin.ledger.util

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import com.inkqilin.ledger.data.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.UUID

class WalletUpgradeTest {
    @Test fun version20UpgradeSeedsWalletsOnceAndKeepsExistingAccount() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File.createTempFile("ledger_v20_", ".db", context.cacheDir)
        try {
            SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
                db.execSQL("CREATE TABLE IF NOT EXISTS `transactions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `amount` REAL NOT NULL, `category` TEXT NOT NULL, `note` TEXT NOT NULL, `date` INTEGER NOT NULL, `type` TEXT NOT NULL, `currency` TEXT NOT NULL, `uuid` TEXT, `cycleBillId` INTEGER, `bankAccountId` INTEGER)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_date` ON `transactions` (`date`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_type` ON `transactions` (`type`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_category` ON `transactions` (`category`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_currency` ON `transactions` (`currency`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_uuid` ON `transactions` (`uuid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_cycleBillId` ON `transactions` (`cycleBillId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_bankAccountId` ON `transactions` (`bankAccountId`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `categories` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `icon` TEXT NOT NULL, `type` TEXT NOT NULL, `color` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_categories_type` ON `categories` (`type`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_categories_sortOrder` ON `categories` (`sortOrder`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `renqing_contacts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `relationship` TEXT NOT NULL, `phone` TEXT NOT NULL, `birthday` INTEGER, `note` TEXT NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `renqing_events` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `contactId` INTEGER NOT NULL, `contactName` TEXT NOT NULL, `eventType` TEXT NOT NULL, `tagId` INTEGER NOT NULL, `tagName` TEXT NOT NULL, `direction` TEXT NOT NULL, `amount` REAL NOT NULL, `giftDescription` TEXT NOT NULL, `date` INTEGER NOT NULL, `location` TEXT NOT NULL, `note` TEXT NOT NULL, `photoUri` TEXT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_renqing_events_contactId` ON `renqing_events` (`contactId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_renqing_events_date` ON `renqing_events` (`date`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `renqing_tags` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `icon` TEXT NOT NULL, `color` TEXT NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `currency_assets` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `code` TEXT NOT NULL, `symbol` TEXT NOT NULL, `name` TEXT NOT NULL, `cardColor` TEXT NOT NULL, `cardColorLight` TEXT, `isDefault` INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `album_photos` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `uri` TEXT NOT NULL, `note` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_album_photos_createdAt` ON `album_photos` (`createdAt`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `keyword_categories` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `keyword` TEXT NOT NULL, `categoryName` TEXT NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_keyword_categories_keyword` ON `keyword_categories` (`keyword`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `user_assets` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, `currentValue` REAL NOT NULL, `note` TEXT NOT NULL, `currency` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `lastUpdated` INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_user_assets_type` ON `user_assets` (`type`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `asset_flows` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `assetId` INTEGER NOT NULL, `assetName` TEXT NOT NULL, `flowType` TEXT NOT NULL, `amount` REAL NOT NULL, `newValue` REAL NOT NULL, `note` TEXT NOT NULL, `date` INTEGER NOT NULL, `uuid` TEXT, `currency` TEXT NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_asset_flows_assetId` ON `asset_flows` (`assetId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_asset_flows_uuid` ON `asset_flows` (`uuid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_asset_flows_date` ON `asset_flows` (`date`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `cycle_bills` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, `amount` REAL NOT NULL, `category` TEXT NOT NULL, `currency` TEXT NOT NULL, `cycleType` TEXT NOT NULL, `startDate` INTEGER NOT NULL, `enabled` INTEGER NOT NULL, `reminderEnabled` INTEGER NOT NULL, `advanceMinutes` INTEGER NOT NULL, `generationMode` TEXT NOT NULL, `note` TEXT NOT NULL, `colorHex` INTEGER, `currentCycleStart` INTEGER NOT NULL, `currentCycleEnd` INTEGER NOT NULL, `lastGeneratedDate` INTEGER, `nextTriggerDate` INTEGER NOT NULL, `overdue` INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cycle_bills_enabled` ON `cycle_bills` (`enabled`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cycle_bills_nextTriggerDate` ON `cycle_bills` (`nextTriggerDate`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `recycled_cycle_bills` (`originalId` INTEGER NOT NULL, `recycleTime` INTEGER NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, `amount` REAL NOT NULL, `category` TEXT NOT NULL, `currency` TEXT NOT NULL, `cycleType` TEXT NOT NULL, `startDate` INTEGER NOT NULL, `enabled` INTEGER NOT NULL, `reminderEnabled` INTEGER NOT NULL, `advanceMinutes` INTEGER NOT NULL, `generationMode` TEXT NOT NULL, `note` TEXT NOT NULL, `colorHex` INTEGER, PRIMARY KEY(`originalId`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `notification_log` (`cycleBillId` INTEGER NOT NULL, `logDate` TEXT NOT NULL, PRIMARY KEY(`cycleBillId`, `logDate`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notification_log_cycleBillId_logDate` ON `notification_log` (`cycleBillId`, `logDate`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `bank_accounts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `bankName` TEXT NOT NULL, `lastFour` TEXT NOT NULL, `currency` TEXT NOT NULL, `openingBalance` REAL NOT NULL)")
                db.execSQL("INSERT INTO bank_accounts VALUES (71, '原银行卡', '银行', '8888', 'CNY', 1234.5)")
                db.execSQL("INSERT INTO transactions (id,amount,category,note,date,type,currency,bankAccountId) VALUES (91,5,'其他','legacy',1735689600000,'EXPENSE','CNY',71)")
                db.version = 20
            }
            file.writeBytes(CloudBackupManager.prepareRestoreDatabase(context, file.readBytes(), null))
            file.writeBytes(CloudBackupManager.prepareRestoreDatabase(context, file.readBytes(), null))
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                assertEquals(22, db.version)
                db.rawQuery("SELECT COUNT(*) FROM bank_accounts", null).use { c -> assertTrue(c.moveToFirst()); assertEquals(3, c.getInt(0)) }
                db.rawQuery("SELECT openingBalance,exportKey,type FROM bank_accounts WHERE id=71", null).use { c ->
                    assertTrue(c.moveToFirst()); assertEquals(1234.5,c.getDouble(0),0.0); assertTrue(c.getString(1).isNotBlank()); assertEquals("DEBIT", c.getString(2))
                }
                db.rawQuery("SELECT bankAccountId FROM transactions WHERE id=91", null).use { c -> assertTrue(c.moveToFirst()); assertEquals(71,c.getInt(0)) }
            }
        } finally { SQLiteDatabase.deleteDatabase(file) }
    }

    @Test fun backupPreservesWalletBalanceAndNotificationRoute() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "wallet_backup_" + UUID.randomUUID()
        val database = Room.databaseBuilder(context, AppDatabase::class.java, name).setJournalMode(RoomDatabase.JournalMode.TRUNCATE).build()
        val copy = File.createTempFile("wallet_copy_", ".db", context.cacheDir)
        try {
            seedDefaultWallets(database.openHelper.writableDatabase)
            val dao = database.bankAccountDao()
            val wallets = dao.balances().first()
            assertEquals(setOf("微信余额", "支付宝余额"), wallets.map { it.account.name }.toSet())
            val wechat = wallets.first { it.account.name == "微信余额" }.account
            dao.saveBalance(wechat, 120.0)
            dao.setNotificationAccount("wechat", wechat.id)
            database.transactionDao().insertTransaction(Transaction(amount=20.0,category="其他",note="fixture",date=1L,type=TransactionType.EXPENSE,bankAccountId=wechat.id))
            database.close()
            copy.writeBytes(CloudBackupManager.prepareRestoreDatabase(context, context.getDatabasePath(name).readBytes(), null))
            SQLiteDatabase.openDatabase(copy.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.rawQuery("SELECT accountId FROM notification_account_routes WHERE source='wechat'", null).use { c -> assertTrue(c.moveToFirst()); assertEquals(wechat.id,c.getLong(0)) }
                db.rawQuery("SELECT bankAccountId FROM transactions", null).use { c -> assertTrue(c.moveToFirst()); assertEquals(wechat.id,c.getLong(0)) }
                db.rawQuery("SELECT openingBalance FROM bank_accounts WHERE id="+wechat.id, null).use { c -> assertTrue(c.moveToFirst()); assertEquals(120.0,c.getDouble(0),0.0) }
            }
        } finally { database.close(); context.deleteDatabase(name); SQLiteDatabase.deleteDatabase(copy) }
    }
}

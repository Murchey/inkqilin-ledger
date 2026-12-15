package com.inkqilin.ledger.util

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.inkqilin.ledger.data.AppDatabase
import com.inkqilin.ledger.data.Transaction
import com.inkqilin.ledger.data.TransactionType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class BackupCompatibilityTest {
    @Test fun validatesDatabaseWithUncheckpointedWalWithoutTouchingLiveData() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "backup_fixture_" + UUID.randomUUID()
        val source = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .setJournalMode(androidx.room.RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING).build()
        try {
            val sqlite = source.openHelper.writableDatabase
            sqlite.query("PRAGMA wal_checkpoint(TRUNCATE)").close()
            val dbFile = context.getDatabasePath(name)
            val mainBeforeWrite = dbFile.readBytes()
            source.transactionDao().insertTransaction(Transaction(date = 1735689600000, amount = 42.75, type = TransactionType.EXPENSE, category = "兼容测试", note = "fixture"))
            val wal = File(dbFile.path + "-wal").readBytes()
            assertTrue(wal.isNotEmpty())
            val prepared = CloudBackupManager.prepareRestoreDatabase(context, mainBeforeWrite, wal)
            val check = File(context.cacheDir, "verified_" + UUID.randomUUID() + ".db")
            try {
                check.writeBytes(prepared)
                SQLiteDatabase.openDatabase(check.path, null, SQLiteDatabase.OPEN_READONLY).use { database ->
                    database.rawQuery("SELECT COUNT(*) FROM transactions WHERE note = ?", arrayOf("fixture")).use { cursor ->
                        assertTrue(cursor.moveToFirst())
                        assertEquals(1, cursor.getInt(0))
                    }
                }
            } finally { check.delete() }
        } finally {
            source.close()
            context.deleteDatabase(name)
        }
    }

    @Test fun restoresEarliestReleasedSchema() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File.createTempFile("ledger_v2_", ".db", context.cacheDir)
        try {
            SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
                db.execSQL("CREATE TABLE transactions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, amount REAL NOT NULL, category TEXT NOT NULL, note TEXT NOT NULL, date INTEGER NOT NULL, type TEXT NOT NULL)")
                db.execSQL("CREATE TABLE categories (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, icon TEXT NOT NULL, type TEXT NOT NULL)")
                db.execSQL("INSERT INTO transactions VALUES (42, 12.75, '餐饮', 'legacy', 1735689600000, 'EXPENSE')")
                db.execSQL("INSERT INTO categories VALUES (17, '餐饮', '餐', 'EXPENSE')")
                db.version = 2
            }
            file.writeBytes(CloudBackupManager.prepareRestoreDatabase(context, file.readBytes(), null))
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                assertEquals(22, db.version)
                db.rawQuery("SELECT id, amount, note, currency FROM transactions", null).use { c ->
                    assertTrue(c.moveToFirst())
                    assertEquals(42L, c.getLong(0))
                    assertEquals(12.75, c.getDouble(1), 0.0)
                    assertEquals("legacy", c.getString(2))
                    assertEquals("CNY", c.getString(3))
                }
                db.rawQuery("SELECT name FROM categories WHERE id = 17", null).use { c ->
                    assertTrue(c.moveToFirst())
                    assertEquals("餐饮", c.getString(0))
                }
            }
        } finally {
            SQLiteDatabase.deleteDatabase(file)
        }
    }

    @Test fun refusesCorruptBackup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        try {
            CloudBackupManager.prepareRestoreDatabase(context, ByteArray(128), null)
            fail("Corrupt database must be rejected")
        } catch (_: Exception) { }
    }
}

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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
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
                assertEquals(23, db.version)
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

    @Test fun liveSnapshotWaitsForTransactionAndKeepsAutoincrementState() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sqlite = AppDatabase.getDatabase(context).openHelper.writableDatabase
        val writerStarted = CountDownLatch(1)
        val snapshotStarted = CountDownLatch(1)
        val tag = UUID.randomUUID().toString()
        val insert = "INSERT INTO transactions (amount, category, note, date, type, currency) VALUES (5, 'snapshot', ?, 1, 'EXPENSE', 'CNY')"
        val writer = async(Dispatchers.IO) {
            sqlite.beginTransactionNonExclusive()
            try {
                sqlite.execSQL(insert, arrayOf("$tag-first"))
                writerStarted.countDown()
                check(snapshotStarted.await(10, TimeUnit.SECONDS))
                sqlite.execSQL(insert, arrayOf("$tag-second"))
                sqlite.execSQL(insert, arrayOf("$tag-deleted"))
                val sequence = sqlite.query("SELECT seq FROM sqlite_sequence WHERE name = 'transactions'").use {
                    check(it.moveToFirst()); it.getLong(0)
                }
                sqlite.execSQL("DELETE FROM transactions WHERE note = ?", arrayOf("$tag-deleted"))
                sqlite.setTransactionSuccessful()
                sequence
            } finally { sqlite.endTransaction() }
        }
        val snapshot = async(Dispatchers.IO) {
            check(writerStarted.await(10, TimeUnit.SECONDS))
            snapshotStarted.countDown()
            CloudBackupManager.captureConsistentDatabase(context)
        }
        val expectedSequence = writer.await()
        val restored = File.createTempFile("snapshot_verified_", ".db", context.cacheDir)
        try {
            restored.writeBytes(snapshot.await())
            SQLiteDatabase.openDatabase(restored.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.rawQuery("SELECT note FROM transactions WHERE note LIKE ? ORDER BY note", arrayOf("$tag%" )).use { cursor ->
                    val notes = buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
                    assertEquals(listOf("$tag-first", "$tag-second"), notes)
                }
                db.rawQuery("SELECT seq FROM sqlite_sequence WHERE name = 'transactions'", null).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(expectedSequence, cursor.getLong(0))
                }
            }
        } finally {
            SQLiteDatabase.deleteDatabase(restored)
        }
    }
}

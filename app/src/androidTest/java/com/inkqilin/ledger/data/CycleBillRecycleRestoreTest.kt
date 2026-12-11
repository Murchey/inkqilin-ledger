package com.inkqilin.ledger.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.inkqilin.ledger.ui.screens.ToRestoredCycleBill
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Calendar
import java.util.TimeZone

/**
 * 回收站恢复的 Room 回归测试（仪器测试，真实内存库 + 真实事务）。
 *
 * 覆盖点：
 * - 写回账单与删除回收记录必须原子：任一步失败，回收记录原样保留、库里不多出账单；
 * - 重复恢复 / 并发恢复不会生成第二条记录；
 * - id 撞车时不得覆盖已有账单，也不得静默吞掉回收记录；
 * - 恢复后的账单确实带着原 currency 与「当前周期」的生命周期日期。
 */
@RunWith(AndroidJUnit4::class)
class CycleBillRecycleRestoreTest {
    private lateinit var database: AppDatabase
    private lateinit var dao: CycleBillDao
    private lateinit var originalZone: TimeZone

    @Before
    fun createDatabase() {
        // ComputeCycleRange 走 TimeZone.getDefault()，这里固定时区，让断言与设备时区无关。
        originalZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Shanghai"))
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(), AppDatabase::class.java
        ).build()
        dao = database.cycleBillDao()
    }

    @After
    fun closeDatabase() {
        database.close()
        TimeZone.setDefault(originalZone)
    }

    private fun day(year: Int, month: Int, dayOfMonth: Int): Long =
        Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply {
            clear()
            set(year, month - 1, dayOfMonth, 9, 0, 0)
        }.timeInMillis

    private fun recycled(
        originalId: Long,
        name: String = "房租",
        currency: String = "CNY",
        startDate: Long = day(2026, 1, 15),
        enabled: Boolean = true,
        reminderEnabled: Boolean = true,
        advanceMinutes: Int = 60,
    ) = RecycledCycleBill(
        originalId = originalId,
        recycleTime = day(2026, 3, 1),
        name = name,
        type = TransactionType.EXPENSE,
        amount = 3200.0,
        category = "居住",
        currency = currency,
        cycleType = CycleType.MONTHLY,
        startDate = startDate,
        enabled = enabled,
        reminderEnabled = reminderEnabled,
        advanceMinutes = advanceMinutes,
    )

    private suspend fun bills() = dao.getAllCycleBills().first()
    private suspend fun recycledRows() = dao.getAllRecycledCycleBills().first()

    @Test
    fun restore_writesBillAndDeletesRecycleRowAtomically() = runBlocking {
        val row = recycled(originalId = 1L, currency = "USD")
        dao.insertRecycledCycleBill(row)

        val restored = row.ToRestoredCycleBill(day(2026, 3, 10))
        assertEquals(CycleBillRestoreResult.RESTORED, dao.restoreRecycledCycleBill(restored))

        val saved = dao.getCycleBillById(1L)
        assertNotNull(saved)
        // 币种没丢（旧实现的头号缺陷）。
        assertEquals("USD", saved!!.currency)
        // 生命周期日期落在当前周期，而不是 1970。
        assertEquals(day(2026, 2, 15), saved.currentCycleStart)
        assertEquals(day(2026, 3, 15), saved.currentCycleEnd)
        assertEquals(saved.currentCycleEnd, saved.nextTriggerDate)
        // 回收记录已删。
        assertNull(dao.getRecycledById(1L))
        assertEquals(1, bills().size)
        assertEquals(0, recycledRows().size)
    }

    @Test
    fun restore_repeatedCallsDoNotDuplicate() = runBlocking {
        val row = recycled(originalId = 2L)
        dao.insertRecycledCycleBill(row)
        val restored = row.ToRestoredCycleBill(day(2026, 3, 10))

        assertEquals(CycleBillRestoreResult.RESTORED, dao.restoreRecycledCycleBill(restored))
        // 第二次点击：回收记录已经没了，同 id 账单在 —— 视为已恢复，不再插入。
        assertEquals(CycleBillRestoreResult.ALREADY_RESTORED, dao.restoreRecycledCycleBill(restored))
        assertEquals(CycleBillRestoreResult.ALREADY_RESTORED, dao.restoreRecycledCycleBill(restored))

        assertEquals(1, bills().size)
        assertEquals(1, bills().count { it.id == 2L })
    }

    @Test
    fun restore_doesNotOverwriteAnotherBillWithSameId() = runBlocking {
        // 已存在一张 id=3 的账单（例如云恢复/导入留下的编号冲突）。
        val occupant = CycleBill(
            id = 3L, name = "原有账单", type = TransactionType.EXPENSE, amount = 99.0,
            category = "其他", cycleType = CycleType.MONTHLY, startDate = day(2026, 1, 1),
        )
        dao.insertCycleBill(occupant)
        dao.insertRecycledCycleBill(recycled(originalId = 3L, name = "要恢复的账单"))

        val restored = recycled(originalId = 3L, name = "要恢复的账单")
            .ToRestoredCycleBill(day(2026, 3, 10))
        assertEquals(CycleBillRestoreResult.ID_CONFLICT, dao.restoreRecycledCycleBill(restored))

        // 原有账单原封不动。
        val saved = dao.getCycleBillById(3L)!!
        assertEquals("原有账单", saved.name)
        assertEquals(99.0, saved.amount, 0.0)
        assertNull(saved.lastGeneratedDate)
        assertEquals(day(2026, 1, 1), saved.startDate)
        // 回收记录同样保留，用户还能看到并处理。
        assertNotNull(dao.getRecycledById(3L))
        assertEquals(1, bills().size)
        assertEquals(1, recycledRows().size)
    }

    @Test
    fun restore_missingRecycleRowIsReported() = runBlocking {
        val restored = recycled(originalId = 4L).ToRestoredCycleBill(day(2026, 3, 10))
        assertEquals(
            CycleBillRestoreResult.RECYCLE_NOT_FOUND,
            dao.restoreRecycledCycleBill(restored)
        )
        assertEquals(0, bills().size)
    }

    @Test
    fun restore_failureKeepsRecycleRowAndRollsBackTheBill() = runBlocking {
        val row = recycled(originalId = 5L)
        dao.insertRecycledCycleBill(row)
        val restored = row.ToRestoredCycleBill(day(2026, 3, 10))

        // 模拟写回账单时底层失败：事务里的插入抛异常。
        val sql = database.openHelper.writableDatabase
        sql.execSQL(
            "CREATE TRIGGER fail_cycle_bill_restore BEFORE INSERT ON cycle_bills " +
                "BEGIN SELECT RAISE(ABORT, 'test failure'); END"
        )

        val failed = runCatching { dao.restoreRecycledCycleBill(restored) }
        assertTrue("插入失败必须向上抛，而不是当作成功", failed.isFailure)
        // 事务回滚：账单没写进去，回收记录还在，用户看得见也能重试。
        assertNull(dao.getCycleBillById(5L))
        assertNotNull(dao.getRecycledById(5L))
        assertEquals(0, bills().size)
        assertEquals(1, recycledRows().size)

        // 失败原因排除后重试，成功且只产生一条记录（不会重复）。
        sql.execSQL("DROP TRIGGER fail_cycle_bill_restore")
        assertEquals(CycleBillRestoreResult.RESTORED, dao.restoreRecycledCycleBill(restored))
        assertEquals(1, bills().size)
        assertEquals(0, recycledRows().size)
        assertNotNull(dao.getCycleBillById(5L))
    }

    @Test
    fun restore_deleteFailureRollsBackTheInsertedBill() = runBlocking {
        val row = recycled(originalId = 8L)
        dao.insertRecycledCycleBill(row)
        val restored = row.ToRestoredCycleBill(day(2026, 3, 10))

        // 反方向的失败：账单插入成功、删回收记录失败。原子性要求账单也必须回滚，
        // 否则用户会看到「回收站里还有，账单列表里也有一份」的重复状态。
        val sql = database.openHelper.writableDatabase
        sql.execSQL(
            "CREATE TRIGGER fail_recycle_delete BEFORE DELETE ON recycled_cycle_bills " +
                "BEGIN SELECT RAISE(ABORT, 'test failure'); END"
        )
        val failed = runCatching { dao.restoreRecycledCycleBill(restored) }
        assertTrue(failed.isFailure)
        assertNull("删除失败时账单必须回滚", dao.getCycleBillById(8L))
        assertNotNull("回收记录必须保留", dao.getRecycledById(8L))
        assertEquals(0, bills().size)

        sql.execSQL("DROP TRIGGER fail_recycle_delete")
        assertEquals(CycleBillRestoreResult.RESTORED, dao.restoreRecycledCycleBill(restored))
        assertEquals(1, bills().size)
        assertEquals(0, recycledRows().size)
    }

    @Test
    fun restore_concurrentAttemptsYieldExactlyOneBill() = runBlocking {
        val row = recycled(originalId = 6L)
        dao.insertRecycledCycleBill(row)
        val restored = row.ToRestoredCycleBill(day(2026, 3, 10))

        // Room 事务可能因并发写升级而抛 SQLiteConstraintException / SQLiteBusy；那属于「失败可重试」，
        // 不该被算成成功，也不该让回收记录消失。这里逐条归类，只断言最终落库结果。
        val results = (1..8).map {
            async(Dispatchers.IO) {
                runCatching { dao.restoreRecycledCycleBill(restored) }
            }
        }.awaitAll()

        val succeeded = results.mapNotNull { it.getOrNull() }
        assertEquals("必须且只能有一次真正写入", 1, succeeded.count { it == CycleBillRestoreResult.RESTORED })
        assertTrue("不得误判为 id 冲突", succeeded.none { it == CycleBillRestoreResult.ID_CONFLICT })
        // 走异常分支的调用必须是「什么都没发生」：账单没有第二份，回收记录也没有被半途删掉。
        assertEquals(1, bills().size)
        assertEquals(0, recycledRows().size)
        assertNotNull(dao.getCycleBillById(6L))
        assertNull(dao.getRecycledById(6L))
    }

    @Test
    fun restore_preservesDisabledAndReminderFlags() = runBlocking {
        val row = recycled(originalId = 7L, currency = "HKD", enabled = false,
            reminderEnabled = false, advanceMinutes = 0)
        dao.insertRecycledCycleBill(row)

        val restored = row.ToRestoredCycleBill(day(2026, 3, 10))
        assertEquals(CycleBillRestoreResult.RESTORED, dao.restoreRecycledCycleBill(restored))

        val saved = dao.getCycleBillById(7L)!!
        assertEquals("HKD", saved.currency)
        assertFalse(saved.enabled)
        assertFalse(saved.reminderEnabled)
        assertEquals(0, saved.advanceMinutes)
    }
}

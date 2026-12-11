package com.inkqilin.ledger.ui.screens

import com.inkqilin.ledger.data.CycleBill
import com.inkqilin.ledger.data.CycleType
import com.inkqilin.ledger.data.GenerationMode
import com.inkqilin.ledger.data.RecycledCycleBill
import com.inkqilin.ledger.data.TransactionType
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/**
 * 回收站恢复的回归测试（JVM，无需设备）。
 *
 * 覆盖三类历史缺陷：
 * 1. 恢复时漏传 currency，非人民币账单被悄悄改成 CNY；
 * 2. 回收记录没有生命周期字段，恢复后 currentCycleStart/End、nextTriggerDate 全落 0（1970 年）；
 * 3. 预先扣减提前量的位置不明确，容易被扣两遍。
 *
 * 全部使用固定时区与固定时间，不依赖运行机器的当前时钟。
 */
class CycleBillRestoreTest {

    private lateinit var originalZone: TimeZone

    private val shanghai: TimeZone = TimeZone.getTimeZone("Asia/Shanghai")

    @Before
    fun fixTimeZone() {
        originalZone = TimeZone.getDefault()
        TimeZone.setDefault(shanghai)
    }

    @After
    fun restoreTimeZone() {
        TimeZone.setDefault(originalZone)
    }

    private fun at(year: Int, month: Int, day: Int, hour: Int = 9, minute: Int = 0): Long =
        Calendar.getInstance(shanghai).apply {
            clear()
            set(year, month - 1, day, hour, minute, 0)
        }.timeInMillis

    private fun recycled(
        id: Long = 42L,
        name: String = "房租",
        amount: Double = 3200.0,
        type: TransactionType = TransactionType.EXPENSE,
        category: String = "居住",
        currency: String = "CNY",
        cycleType: CycleType = CycleType.MONTHLY,
        startDate: Long = at(2026, 1, 15),
        enabled: Boolean = true,
        reminderEnabled: Boolean = true,
        advanceMinutes: Int = 60,
        generationMode: GenerationMode = GenerationMode.AUTO_BEFORE,
        note: String = "",
        colorHex: Int? = null,
    ) = RecycledCycleBill(
        originalId = id,
        recycleTime = at(2026, 3, 1),
        name = name,
        type = type,
        amount = amount,
        category = category,
        currency = currency,
        cycleType = cycleType,
        startDate = startDate,
        enabled = enabled,
        reminderEnabled = reminderEnabled,
        advanceMinutes = advanceMinutes,
        generationMode = generationMode,
        note = note,
        colorHex = colorHex,
    )

    // ── 币种 ──

    @Test
    fun restore_keepsNonDefaultCurrency() {
        val restored = recycled(currency = "USD").ToRestoredCycleBill(at(2026, 3, 10))
        assertEquals("USD", restored.currency)
    }

    @Test
    fun restore_keepsBlankCurrencyVerbatim() {
        // 不做「空串替换成 CNY」的隐式清洗：恢复是还原，不是再次规范化。
        val restored = recycled(currency = "").ToRestoredCycleBill(at(2026, 3, 10))
        assertEquals("", restored.currency)
    }

    // ── 生命周期日期 ──

    @Test
    fun restore_fillsLifecycleDatesInsteadOfLeavingEpochZero() {
        val now = at(2026, 3, 10)
        val restored = recycled(startDate = at(2026, 1, 15)).ToRestoredCycleBill(now)

        assertTrue("currentCycleStart 不应为 0（旧缺陷）", restored.currentCycleStart > 0L)
        assertTrue("currentCycleEnd 不应为 0（旧缺陷）", restored.currentCycleEnd > 0L)
        assertTrue("nextTriggerDate 不应为 0（旧缺陷）", restored.nextTriggerDate > 0L)
        assertEquals(restored.currentCycleEnd, restored.nextTriggerDate)
    }

    @Test
    fun restore_landsOnCycleContainingNow_usingComputeCycleRange() {
        val startDate = at(2026, 1, 15)
        val now = at(2026, 3, 10)
        // 独立地用 ComputeCycleRange 算一遍「以 startDate 为起点、包含 now 的周期」，
        // 再与恢复结果对比：恢复必须复用它，而不是自带另一套周期推算。
        val probe = CycleBill(
            id = 42L, name = "房租", type = TransactionType.EXPENSE, amount = 3200.0,
            category = "居住", cycleType = CycleType.MONTHLY, startDate = startDate,
        )
        val expected = ComputeCycleRange(probe, now)
        val restored = recycled(startDate = startDate).ToRestoredCycleBill(now)

        assertEquals(expected.first, restored.currentCycleStart)
        assertEquals(expected.second, restored.currentCycleEnd)
        assertEquals(expected.third, restored.nextTriggerDate)
        // 3/10 落在 2/15–3/15 这个周期里。
        assertEquals(at(2026, 2, 15), restored.currentCycleStart)
        assertEquals(at(2026, 3, 15), restored.currentCycleEnd)
        assertTrue(restored.currentCycleStart <= now)
        assertTrue(now < restored.currentCycleEnd)
    }

    @Test
    fun restore_doesNotBackfillHistory() {
        val restored = recycled(startDate = at(2026, 1, 15)).ToRestoredCycleBill(at(2026, 3, 10))
        // 不回补回收期间错过的周期：lastGeneratedDate 置空、overdue 归零。
        assertNull(restored.lastGeneratedDate)
        assertFalse(restored.overdue)
    }

    @Test
    fun restore_keepsOriginalStartDateEvenIfInPast() {
        val startDate = at(2025, 6, 1)
        val restored = recycled(startDate = startDate).ToRestoredCycleBill(at(2026, 3, 10))
        // startDate 是用户填的「首次开始日」，恢复必须原样保留，只重算当前周期窗口。
        assertEquals(startDate, restored.startDate)
    }

    @Test
    fun restore_preservesUserEditableFieldsAndOriginalId() {
        val original = recycled(
            id = 777L, name = "车位贷", amount = 1280.55,
            type = TransactionType.INCOME, category = "工资",
            currency = "HKD", cycleType = CycleType.WEEKLY,
            startDate = at(2026, 2, 2), enabled = false, reminderEnabled = false,
            advanceMinutes = 0, generationMode = GenerationMode.NOTIFY_ONLY,
            note = "备注", colorHex = 0xFF336699.toInt(),
        )
        val restored = original.ToRestoredCycleBill(at(2026, 3, 10))

        assertEquals(original.originalId, restored.id)
        assertEquals(original.name, restored.name)
        assertEquals(original.amount, restored.amount, 0.0)
        assertEquals(original.type, restored.type)
        assertEquals(original.category, restored.category)
        assertEquals(original.currency, restored.currency)
        assertEquals(original.cycleType, restored.cycleType)
        assertEquals(original.startDate, restored.startDate)
        assertFalse(restored.enabled)
        assertFalse(restored.reminderEnabled)
        assertEquals(original.advanceMinutes, restored.advanceMinutes)
        assertEquals(original.generationMode, restored.generationMode)
        assertEquals(original.note, restored.note)
        assertEquals(original.colorHex, restored.colorHex)
    }

    @Test
    fun restore_isStableAcrossRepeatedCalls() {
        val now = at(2026, 3, 10)
        val source = recycled()
        // 同一时刻重复调用必须得到完全相同的账单，重试才不会写出两份不同的生命周期。
        assertEquals(source.ToRestoredCycleBill(now), source.ToRestoredCycleBill(now))
    }

    @Test
    fun restore_worksForEveryCycleType() {
        val now = at(2026, 3, 10)
        CycleType.values().forEach { cycleType ->
            val restored = recycled(cycleType = cycleType, startDate = at(2026, 1, 15))
                .ToRestoredCycleBill(now)
            assertTrue("$cycleType 的周期起点不应为 0", restored.currentCycleStart > 0L)
            assertTrue("$cycleType 的周期应包含 now", restored.currentCycleStart <= now)
            assertTrue("$cycleType 的周期应包含 now", now < restored.currentCycleEnd)
        }
    }

    // ── 提醒计划：提前量只能扣一次 ──

    private fun bill(
        enabled: Boolean = true,
        reminderEnabled: Boolean = true,
        advanceMinutes: Int = 60,
        nextTriggerDate: Long,
    ) = CycleBill(
        id = 42L,
        name = "房租",
        type = TransactionType.EXPENSE,
        amount = 3200.0,
        category = "居住",
        cycleType = CycleType.MONTHLY,
        startDate = at(2026, 1, 15),
        enabled = enabled,
        reminderEnabled = reminderEnabled,
        advanceMinutes = advanceMinutes,
        nextTriggerDate = nextTriggerDate,
    )

    @Test
    fun reminder_subtractsAdvanceExactlyOnce() {
        val now = at(2026, 3, 10)
        val nextTrigger = now + 3 * 24 * 60 * 60 * 1000L
        val plan = PlanRestoredReminder(bill(advanceMinutes = 60, nextTriggerDate = nextTrigger), now, true)

        assertEquals(RestoredReminderAction.SCHEDULE, plan.action)
        // 恰好扣一次 60 分钟；若被扣两次这里会差 3_600_000。
        assertEquals(nextTrigger - 60 * 60_000L, plan.triggerAt)
    }

    @Test
    fun reminderTriggerAt_isTheSinglePlaceThatSubtractsAdvance() {
        val nextTrigger = at(2026, 3, 15)
        val b = bill(advanceMinutes = 30, nextTriggerDate = nextTrigger)
        // 排期helper 与权限回调补排都取这一个值，天然不可能扣两次。
        assertEquals(nextTrigger - 30 * 60_000L, RestoredReminderTriggerAt(b))
        assertEquals(RestoredReminderTriggerAt(b), PlanRestoredReminder(b, at(2026, 3, 10), true).triggerAt)
    }

    @Test
    fun reminder_cancelsWhenBillDisabled() {
        val now = at(2026, 3, 10)
        val plan = PlanRestoredReminder(
            bill(enabled = false, nextTriggerDate = now + 86_400_000L), now, true
        )
        assertEquals(RestoredReminderAction.CANCEL, plan.action)
    }

    @Test
    fun reminder_cancelsWhenReminderSwitchedOff() {
        val now = at(2026, 3, 10)
        val plan = PlanRestoredReminder(
            bill(reminderEnabled = false, nextTriggerDate = now + 86_400_000L), now, true
        )
        // 用户本来就不要提醒：不该因为「权限未授予」去弹授权框。
        assertEquals(RestoredReminderAction.CANCEL, plan.action)
    }

    @Test
    fun reminder_requestsPermissionWithoutLosingTheBill() {
        val now = at(2026, 3, 10)
        val plan = PlanRestoredReminder(
            bill(nextTriggerDate = now + 86_400_000L), now, notificationsGranted = false
        )
        // 通知被拒只影响提醒；恢复本身仍然算成功（调用方不会因此回滚已提交的账单）。
        assertEquals(RestoredReminderAction.REQUEST_PERMISSION, plan.action)
    }

    @Test
    fun reminder_skipsWhenTriggerAlreadyPassed() {
        val now = at(2026, 3, 10)
        // 距下次触发只有 30 分钟，但提前量是 60 分钟 → 提醒时刻已过。
        val plan = PlanRestoredReminder(
            bill(advanceMinutes = 60, nextTriggerDate = now + 30 * 60_000L), now, true
        )
        assertEquals(RestoredReminderAction.SKIP_PAST, plan.action)
    }

    @Test
    fun reminder_skipsWhenTriggerIsExactlyNow() {
        val now = at(2026, 3, 10)
        val plan = PlanRestoredReminder(
            bill(advanceMinutes = 60, nextTriggerDate = now + 60 * 60_000L), now, true
        )
        // 边界：triggerAt == now 视为已到点，不再排闹钟。
        assertEquals(RestoredReminderAction.SKIP_PAST, plan.action)
    }

    @Test
    fun reminder_zeroAdvanceSchedulesAtNextTrigger() {
        val now = at(2026, 3, 10)
        val nextTrigger = now + 86_400_000L
        val plan = PlanRestoredReminder(
            bill(advanceMinutes = 0, nextTriggerDate = nextTrigger), now, true
        )
        assertEquals(RestoredReminderAction.SCHEDULE, plan.action)
        assertEquals(nextTrigger, plan.triggerAt)
    }
}

package com.inkqilin.ledger.ui.screens

import com.inkqilin.ledger.data.CycleBill
import com.inkqilin.ledger.data.RecycledCycleBill

/**
 * 回收站恢复的纯转换逻辑：把一条 [RecycledCycleBill] 还原成可写回库的 [CycleBill]。
 *
 * 三个必须在恢复时补齐、而回收记录本身没有保存的字段：
 *
 * 1. **币种**：旧实现构造 [CycleBill] 时漏传 currency，非人民币账单会在恢复后悄悄变回 CNY。
 *    这里显式从回收记录带过去。
 * 2. **生命周期日期**：回收记录只存用户可编辑字段，不含 currentCycleStart / currentCycleEnd /
 *    nextTriggerDate / lastGeneratedDate / overdue。旧实现让它们落在默认值 0，
 *    于是恢复出来的账单日期是 1970、进度条算不出来、也不会再触发提醒。
 *    这里以 startDate + cycleType 为基准，用 [ComputeCycleRange] 从 [now] 重新推算「当前」周期。
 * 3. **不补历史**：恢复只把账单放回时间轴上的当前周期，不会回放回收期间错过的周期，
 *    也不生成任何历史自动交易——历史交易一旦被凭空补出来就无法再与真实账目区分。
 *    因此 lastGeneratedDate 置空、overdue 归零。
 *
 * 该函数是纯函数：不碰数据库、不读时钟（[now] 由调用方注入）、不做 IO，便于 JVM 回归测试。
 */
fun RecycledCycleBill.ToRestoredCycleBill(now: Long): CycleBill {
    val base = CycleBill(
        id = originalId,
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
    // 以 now 为锚点取「包含 now」的那一个周期；ComputeCycleRange 返回 (start, end, nextTrigger)。
    val (cycleStart, cycleEnd, nextTrigger) = ComputeCycleRange(base, now)
    return base.copy(
        currentCycleStart = cycleStart,
        currentCycleEnd = cycleEnd,
        lastGeneratedDate = null,
        nextTriggerDate = nextTrigger,
        overdue = false,
    )
}

/**
 * 恢复成功后「提醒该怎么做」的判定结果。
 *
 * 抽成纯枚举是为了让「不需要提醒 / 时刻已过 / 通知被拒 / 正常排期」这四种分支都能被 JVM 测试覆盖，
 * 而不必真的去碰 AlarmManager。四个语义互斥且穷尽，UI 层据此给出明确提示。
 */
enum class RestoredReminderAction {
    /** 账单被禁用或未开启提醒：不需要提醒，顺手取消该 id 残留的闹钟。 */
    CANCEL,

    /** 需要提醒但通知权限被拒：拉起一次授权申请，账单本身已保存，恢复不算失败。 */
    REQUEST_PERMISSION,

    /** 提醒触发时刻已经过去（提前量大于剩余时间）：本期不再提醒，账单已保存。 */
    SKIP_PAST,

    /** 正常重建提醒，[RestoredReminderPlan.triggerAt] 就是 AlarmManager 该用的时刻。 */
    SCHEDULE,
}

/** triggerAt 是「按 advanceMinutes 扣减一次之后」的提醒时刻；只有 schedule 分支真正使用它。 */
data class RestoredReminderPlan(val action: RestoredReminderAction, val triggerAt: Long)

/**
 * 提醒时刻的**唯一**计算点：nextTriggerDate 减去一次 advanceMinutes。
 *
 * 恢复路径的所有分支（正常排期、授权后补排、授权被拒）都从这里取 triggerAt。
 * [com.inkqilin.ledger.util.NotificationHelper.scheduleCycleBillReminder] 直接使用传入的
 * triggerAt，内部不再二次扣减，所以不可能出现「提前提醒」被扣两遍。
 */
fun RestoredReminderTriggerAt(bill: CycleBill): Long =
    bill.nextTriggerDate - bill.advanceMinutes * 60_000L

/**
 * 纯函数：决定恢复后的提醒动作。
 *
 * **提前量只扣一次**，走 [RestoredReminderTriggerAt]。
 */
fun PlanRestoredReminder(bill: CycleBill, now: Long, notificationsGranted: Boolean): RestoredReminderPlan {
    val triggerAt = RestoredReminderTriggerAt(bill)
    // 用户本来就不要提醒时，不该拿通知权限去骚扰他：直接取消残留闹钟。
    if (!bill.enabled || !bill.reminderEnabled) {
        return RestoredReminderPlan(RestoredReminderAction.CANCEL, triggerAt)
    }
    // 本期提醒时刻已经过去就没什么可排的了：此时再去申请通知权限只会白打扰用户，
    // 所以「时刻已过」优先于「权限未授予」。
    if (triggerAt <= now) {
        return RestoredReminderPlan(RestoredReminderAction.SKIP_PAST, triggerAt)
    }
    if (!notificationsGranted) {
        return RestoredReminderPlan(RestoredReminderAction.REQUEST_PERMISSION, triggerAt)
    }
    return RestoredReminderPlan(RestoredReminderAction.SCHEDULE, triggerAt)
}

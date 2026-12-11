package com.inkqilin.ledger.data.repository

import com.inkqilin.ledger.data.CycleBill
import com.inkqilin.ledger.data.CycleBillDao
import com.inkqilin.ledger.data.CycleBillRestoreResult
import com.inkqilin.ledger.data.NotificationLog
import com.inkqilin.ledger.data.NotificationLogDao
import com.inkqilin.ledger.data.RecycledCycleBill
import kotlinx.coroutines.flow.Flow

/** 周期账单 + 回收站 + 提醒日志。 */
class CycleBillRepository(
    private val dao: CycleBillDao,
    private val logDao: NotificationLogDao,
) {
    fun getAllCycleBills(): Flow<List<CycleBill>> = dao.getAllCycleBills()
    fun getEnabledCycleBills(enabled: Boolean): Flow<List<CycleBill>> = dao.getEnabledCycleBills(enabled)
    suspend fun getCycleBillById(id: Long): CycleBill? = dao.getCycleBillById(id)
    fun getDueSoonBills(now: Long, future: Long): Flow<List<CycleBill>> = dao.getDueSoonBills(now, future)
    fun getOverdueBills(now: Long): Flow<List<CycleBill>> = dao.getOverdueBills(now)
    suspend fun getAllEnabledBillsSync(): List<CycleBill> = dao.getAllEnabledBillsSync()
    suspend fun getDueByToday(currentTime: Long): List<CycleBill> = dao.getDueByToday(currentTime)
    suspend fun insertCycleBill(cycleBill: CycleBill): Long = dao.insertCycleBill(cycleBill)
    suspend fun updateCycleBill(cycleBill: CycleBill) = dao.updateCycleBill(cycleBill)
    suspend fun deleteCycleBill(cycleBill: CycleBill) = dao.deleteCycleBill(cycleBill)

    suspend fun insertRecycledCycleBill(recycled: RecycledCycleBill) = dao.insertRecycledCycleBill(recycled)
    fun getAllRecycledCycleBills(): Flow<List<RecycledCycleBill>> = dao.getAllRecycledCycleBills()
    fun getRecycledSince(since: Long): Flow<List<RecycledCycleBill>> = dao.getRecycledSince(since)
    suspend fun clearAllRecycled() = dao.clearAllRecycled()
    suspend fun getRecycledById(id: Long): RecycledCycleBill? = dao.getRecycledById(id)
    suspend fun deleteRecycledCycleBill(originalId: Long) = dao.deleteRecycledCycleBill(originalId)

    /**
     * 回收站恢复：写回账单与删除回收记录在**同一个 Room 事务**里完成，
     * 要么两者都成功，要么两者都不生效（异常向上抛，回收记录保持原样以便重试）。
     *
     * 通知**不在**这里重建：事务只负责落库。提醒属于「提交成功之后」的外设动作，
     * 它失败（例如系统拒绝通知/闹钟）绝不能把已经提交的账单再回滚掉，也不该让恢复显示为失败。
     *
     * 返回值语义见 [CycleBillRestoreResult]：
     * 重复调用不会插入第二条记录；id 被别的账单占用时既不覆盖也不删除回收记录。
     */
    suspend fun restoreRecycledCycleBill(restored: CycleBill): CycleBillRestoreResult =
        dao.restoreRecycledCycleBill(restored)

    suspend fun updateLifecycleTracking(
        id: Long,
        cycleStart: Long,
        cycleEnd: Long,
        lastGeneratedDate: Long?,
        nextTriggerDate: Long,
        now: Long,
    ) = dao.updateLifecycleTracking(id, cycleStart, cycleEnd, lastGeneratedDate, nextTriggerDate, now)

    suspend fun updateStatusAndNextTrigger(
        id: Long,
        cycleStart: Long,
        cycleEnd: Long,
        nextTriggerDate: Long,
        overdue: Boolean,
    ) = dao.updateStatusAndNextTrigger(id, cycleStart, cycleEnd, nextTriggerDate, overdue)

    suspend fun getWidgetBillsSync(limit: Int): List<CycleBill> = dao.getWidgetBillsSync(limit)

    suspend fun notificationExists(cycleBillId: Long, logDate: String): Boolean =
        logDao.exists(cycleBillId, logDate)

    suspend fun insertNotificationLog(log: NotificationLog) = logDao.insertLog(log)
    suspend fun insertNotificationLogIfNew(log: NotificationLog): Long = logDao.insertLogIfNew(log)
    suspend fun clearNotificationLogs() = logDao.clearAll()
}

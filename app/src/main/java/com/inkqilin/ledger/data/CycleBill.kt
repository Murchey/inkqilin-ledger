package com.inkqilin.ledger.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

enum class CycleType { DAILY, WEEKLY, MONTHLY, YEARLY }
enum class GenerationMode { AUTO_BEFORE, AUTO_START, NOTIFY_ONLY }

@Entity(
    tableName = "cycle_bills",
    indices = [Index("enabled"), Index("nextTriggerDate")]
)
data class CycleBill(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: TransactionType,
    val amount: Double,
    val category: String,
    val currency: String = "CNY",
    val cycleType: CycleType,
    val startDate: Long,
    val enabled: Boolean = true,
    val reminderEnabled: Boolean = true,
    val advanceMinutes: Int = 60,
    val generationMode: GenerationMode = GenerationMode.AUTO_BEFORE,
    val note: String = "",
    val colorHex: Int? = null,
    // Lifecycle tracking fields (updated by Worker)
    val currentCycleStart: Long = 0L,
    val currentCycleEnd: Long = 0L,
    val lastGeneratedDate: Long? = null,
    val nextTriggerDate: Long = 0L,
    val overdue: Boolean = false
)

@Entity(
    tableName = "recycled_cycle_bills",
    primaryKeys = ["originalId"]
)
data class RecycledCycleBill(
    @field: androidx.room.ColumnInfo(name = "originalId") val originalId: Long,
    val recycleTime: Long,
    val name: String,
    val type: TransactionType,
    val amount: Double,
    val category: String,
    val currency: String = "CNY",
    val cycleType: CycleType,
    val startDate: Long,
    val enabled: Boolean = true,
    val reminderEnabled: Boolean = true,
    val advanceMinutes: Int = 60,
    val generationMode: GenerationMode = GenerationMode.AUTO_BEFORE,
    val note: String = "",
    val colorHex: Int? = null
)

/**
 * 回收站恢复的结果。调用方据此区分「成功」「已恢复过」「ID 被占用」「回收记录不存在」，
 * 从而给出明确提示，而不是把一切都吞成静默失败。
 */
enum class CycleBillRestoreResult {
    /** 账单已写回、回收记录已删除（同一事务）。 */
    RESTORED,

    /** 回收记录已不存在但同 id 的账单存在：重复点击 / 上一次已成功，未产生第二条记录。 */
    ALREADY_RESTORED,

    /** 目标 id 已被其他账单占用：未覆盖、未删除回收记录。 */
    ID_CONFLICT,

    /** 回收记录与同 id 账单都不存在。 */
    RECYCLE_NOT_FOUND,
}

@Dao
interface CycleBillDao {
    // ── Queries ──
    @Query("SELECT * FROM cycle_bills ORDER BY enabled DESC, id ASC")
    fun getAllCycleBills(): Flow<List<CycleBill>>

    @Query("SELECT * FROM cycle_bills WHERE enabled = :enabled ORDER BY id ASC")
    fun getEnabledCycleBills(enabled: Boolean): Flow<List<CycleBill>>

    @Query("SELECT * FROM cycle_bills WHERE id = :id")
    suspend fun getCycleBillById(id: Long): CycleBill?

    // 获取即将到期（7天内）的周期账单
    @Query("""
        SELECT * FROM cycle_bills WHERE enabled = 1
        AND nextTriggerDate BETWEEN :now AND :future
        ORDER BY nextTriggerDate ASC
    """)
    fun getDueSoonBills(now: Long, future: Long): Flow<List<CycleBill>>

    // 已过期的周期账单（当前时间已超过当前周期结束但未生成）
    @Query("""
        SELECT * FROM cycle_bills WHERE enabled = 1
        AND nextTriggerDate < :now
        ORDER BY nextTriggerDate DESC
    """)
    fun getOverdueBills(now: Long): Flow<List<CycleBill>>

    // WorkManager 用：每天扫描，获取所有已启用的周期账单
    @Query("SELECT * FROM cycle_bills WHERE enabled = 1")
    suspend fun getAllEnabledBillsSync(): List<CycleBill>

    // 获取当天应该触发的周期账单（用于 App 启动补偿）
    @Query("SELECT * FROM cycle_bills WHERE enabled = 1 AND nextTriggerDate > :currentTime ORDER BY nextTriggerDate ASC LIMIT 50")
    suspend fun getDueByToday(currentTime: Long): List<CycleBill>

    // ── Insert/Update/Delete ──
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCycleBill(cycleBill: CycleBill): Long

    @Update
    suspend fun updateCycleBill(cycleBill: CycleBill)

    @Delete
    suspend fun deleteCycleBill(cycleBill: CycleBill)

    /**
     * 严格插入：主键冲突时抛 [android.database.sqlite.SQLiteConstraintException] 而不是 REPLACE 覆盖。
     * 回收站恢复必须走这条路径，避免 id 撞车时静默顶掉其他账单。
     */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCycleBillStrict(cycleBill: CycleBill): Long

    /**
     * 回收站恢复的原子实现：写回账单 + 删除回收记录在同一事务内完成。
     *
     * 语义约定：
     * - 插入失败（含 id 冲突、约束失败、底层 IO 错误）会抛异常，整个事务回滚，
     *   回收记录原样保留，调用方可以安全重试，不会产生半截数据。
     * - 重复调用（回收记录已消失且同 id 账单存在）返回 [CycleBillRestoreResult.ALREADY_RESTORED]，
     *   不会插入第二条记录。
     * - 目标 id 已被其他账单占用时返回 [CycleBillRestoreResult.ID_CONFLICT]，
     *   既不覆盖那条账单，也不删除回收记录。
     */
    @androidx.room.Transaction
    suspend fun restoreRecycledCycleBill(restored: CycleBill): CycleBillRestoreResult {
        val originalId = restored.id
        check(originalId > 0L) { "恢复的账单必须带原始 id，实际为 ${restored.id}" }

        val recycled = getRecycledById(originalId)
        val occupying = getCycleBillById(originalId)

        // 回收记录已不在：上一次恢复成功（或已被清空）。区分「已恢复」与「彻底不存在」。
        if (recycled == null) {
            return if (occupying != null) {
                CycleBillRestoreResult.ALREADY_RESTORED
            } else {
                CycleBillRestoreResult.RECYCLE_NOT_FOUND
            }
        }

        // 回收记录还在，但 id 已被别的账单占用：绝不覆盖，也不丢回收记录。
        if (occupying != null) return CycleBillRestoreResult.ID_CONFLICT

        // ABORT 语义：万一仍有并发写入撞上主键，这里抛异常并回滚整个事务，
        // 回收记录随之保留，调用方重试即可。
        insertCycleBillStrict(restored)
        deleteRecycledCycleBill(originalId)
        return CycleBillRestoreResult.RESTORED
    }

    // ── Recycle ──
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecycledCycleBill(recycled: RecycledCycleBill)

    @Query("SELECT * FROM recycled_cycle_bills ORDER BY recycleTime DESC")
    fun getAllRecycledCycleBills(): Flow<List<RecycledCycleBill>>

    @Query("SELECT * FROM recycled_cycle_bills WHERE recycleTime >= :since ORDER BY recycleTime DESC")
    fun getRecycledSince(since: Long): Flow<List<RecycledCycleBill>>

    @Query("DELETE FROM recycled_cycle_bills")
    suspend fun clearAllRecycled()

    @Query("SELECT * FROM recycled_cycle_bills WHERE originalId = :id")
    suspend fun getRecycledById(id: Long): RecycledCycleBill?

    @Query("DELETE FROM recycled_cycle_bills WHERE originalId = :originalId")
    suspend fun deleteRecycledCycleBill(originalId: Long)

    // ── Lifecycle tracking (updated from Worker) ──
    @Query("""
        UPDATE cycle_bills SET 
            currentCycleStart = :cycleStart,
            currentCycleEnd = :cycleEnd,
            lastGeneratedDate = :lastGeneratedDate,
            nextTriggerDate = :nextTriggerDate,
            overdue = CASE WHEN :now > :cycleEnd AND (lastGeneratedDate IS NULL OR lastGeneratedDate != :now) THEN 1 ELSE 0 END
        WHERE id = :id
    """)
    suspend fun updateLifecycleTracking(
        id: Long, cycleStart: Long, cycleEnd: Long,
        lastGeneratedDate: Long?, nextTriggerDate: Long, now: Long
    )

    // ── Status update for overdue detection ──
    @Query("""
        UPDATE cycle_bills SET 
            currentCycleStart = :cycleStart,
            currentCycleEnd = :cycleEnd,
            nextTriggerDate = :nextTriggerDate,
            overdue = CASE WHEN :overdue THEN 1 ELSE 0 END
        WHERE id = :id
    """)
    suspend fun updateStatusAndNextTrigger(
        id: Long, cycleStart: Long, cycleEnd: Long,
        nextTriggerDate: Long, overdue: Boolean
    )

    // ── AppWidget 用：同步拉取已启用周期账单（按下次触发时间升序）──
    @Query("SELECT * FROM cycle_bills WHERE enabled = 1 ORDER BY nextTriggerDate ASC, id ASC LIMIT :limit")
    suspend fun getWidgetBillsSync(limit: Int): List<CycleBill>
}

package com.inkqilin.ledger.ui

import com.inkqilin.ledger.util.BillImporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 一次账单导入的可观察状态。
 *
 * 状态由 ViewModel 持有（不是 Composable 的 remember），因此旋转屏幕 / Activity 重建后
 * 进度与失败提示都能原样恢复，也不需要重新触发导入。
 */
sealed interface BillImportState {
    /** 尚未开始（或本次页面从未发起导入）。 */
    object Idle : BillImportState

    /** 写入进行中：0..1 的进度与当前阶段文案。 */
    data class Running(val fraction: Float, val message: String) : BillImportState

    /**
     * 写入中断：已落库的数据不会回滚，文案里带真实已写入数量。
     * 该状态不会自己消失，也不提供重试入口（无 UUID 的账单重试会重复入账）。
     */
    data class Failed(val text: String) : BillImportState

    /** 写入完成：summary 为完成提示文案，导航返回由 [BillImportController.ConsumeDone] 一次性消费。 */
    data class Done(val summary: String) : BillImportState
}

/**
 * 账单 + 资产 + 流转的批量导入执行器。
 *
 * 关键约束：
 * 1. 由 ViewModel 的 scope 驱动（viewModelScope），屏幕重建/旋转不会取消写入；
 * 2. 门闩（[gate]）在这里而不是 Composable 里：重复 Start 直接无操作，且写入非事务，
 *    一旦开始就绝不释放（失败后本页锁定，只能退出核对）；
 * 3. [Done] 的导航返回用一次性消费标志，旋转重建重新订阅状态时不会二次返回。
 *
 * @param importBill 单条账单写入，返回 true 表示实际插入（false = UUID 判重跳过）。
 * @param assetPort 资产/流转写入端口，真实实现走 [AssetImportBinder]。
 */
class BillImportController(
    private val scope: CoroutineScope,
    private val importBill: suspend (BillImporter.ParsedBill) -> Boolean,
    private val assetPort: AssetImportPort,
    /** 中断日志（默认不落日志，保持本类可在纯 JVM 单测中直接构造）。 */
    private val logError: (Throwable) -> Unit = {},
    private val importBank: suspend (com.inkqilin.ledger.data.BankAccount) -> Unit = {},
    private val importCategory: suspend (com.inkqilin.ledger.data.Category) -> Unit = {},
) {
    /** 导入门闩：点击瞬间同步抢占；写入开始后永不释放。 */
    private val gate = AtomicBoolean(false)

    /** Done 的导航消费标志：true 表示已经返回过一次。 */
    private val doneConsumed = AtomicBoolean(false)

    private val _state = MutableStateFlow<BillImportState>(BillImportState.Idle)
    val state: StateFlow<BillImportState> = _state.asStateFlow()

    /**
     * 启动导入。重复调用（连点、重组、旋转后再次触发）直接返回 null 且不改变任何状态。
     *
     * @return 本次写入协程；被门闩拦下时返回 null。
     */
    fun Start(
        bills: List<BillImporter.ParsedBill>,
        assets: List<BillImporter.ParsedAssetData>,
        flows: List<BillImporter.ParsedFlowData>,
        bankAccounts: List<com.inkqilin.ledger.data.BankAccount> = emptyList(),
        categories: List<com.inkqilin.ledger.data.Category> = emptyList(),
    ): Job? {
        // 门闩一旦抢占就只在 BeginSession（真正的新一次进入）时释放：
        // 写入中、Done、中断后的任何重复 start 都在这里被拦成无操作。
        if (!gate.compareAndSet(false, true)) return null
        doneConsumed.set(false)
        _state.value = BillImportState.Running(0f, "准备导入…")
        return scope.launch { Run(bills, assets, flows, bankAccounts, categories) }
    }

    /**
     * 消费一次 [BillImportState.Done]：第一次返回 true（调用方据此导航返回），之后恒为 false。
     * 只有当前状态确实是 Done 时才可能返回 true，避免在别的状态下误导航。
     */
    fun ConsumeDone(): Boolean {
        if (_state.value !is BillImportState.Done) return false
        return doneConsumed.compareAndSet(false, true)
    }

    /**
     * 新一次进入本页（不是旋转重建）时调用：
     * 只有上次导入已成功完成才解锁并回到 Idle，允许下一批导入；
     * 写入中 / 中断态保持原样——旋转不会取消写入，中断后本页继续锁定。
     */
    fun BeginSession() {
        if (_state.value !is BillImportState.Done) return
        gate.set(false)
        doneConsumed.set(false)
        _state.value = BillImportState.Idle
    }

    private suspend fun Run(
        bills: List<BillImporter.ParsedBill>,
        assets: List<BillImporter.ParsedAssetData>,
        flows: List<BillImporter.ParsedFlowData>,
        bankAccounts: List<com.inkqilin.ledger.data.BankAccount>,
        categories: List<com.inkqilin.ledger.data.Category>,
    ) {
        var imported = 0
        var skipped = 0
        var billWritten = 0
        // 资产/流转的累计计数随每次写入刷新：中途失败时拿最后一份对账，
        // 这样“已写入 N 项资产 / N 条流转”是真实落库数，不是提交数。
        var counts = AssetImportCounts()
        try {
            categories.forEach { importCategory(it) }
            bankAccounts.forEach { importBank(it) }
            val billTotal = bills.size.coerceAtLeast(1)
            bills.forEachIndexed { index, bill ->
                if (importBill(bill)) {
                    imported++
                    billWritten++
                } else {
                    skipped++
                }
                if (index % 20 == 0 || index == bills.lastIndex) {
                    _state.value = BillImportState.Running(
                        fraction = ((index + 1).toFloat() / billTotal * 0.7f).coerceIn(0f, 1f),
                        message = "导入账单 ${index + 1} / $billTotal",
                    )
                }
            }

            // 资产/流转交给 AssetImportBinder：快照取仓库 Flow 首帧（不是可能滞后的
            // StateFlow.value），资产插入 await 到行 ID 才继续，流转仅在名称唯一时绑定，
            // 缺失/歧义分别计数并在完成提示里告知用户。
            counts = AssetImportBinder(assetPort).Import(
                assets = assets,
                flows = flows,
                onPhase = { fraction, message ->
                    _state.value = BillImportState.Running(fraction.coerceIn(0f, 1f), message)
                },
                onCounts = { counts = it },
            )

            _state.value = BillImportState.Done(DescribeImportResult(imported, skipped, counts) +
                if (bankAccounts.isNotEmpty() || categories.isNotEmpty()) "；已处理 " + bankAccounts.size + " 张银行卡、" + categories.size + " 个分类" else "")
        } catch (e: CancellationException) {
            // 页面作用域被销毁（ViewModel 清理）时自然退出，不写成“已中断”误导用户。
            throw e
        } catch (e: Exception) {
            // 写入非事务：已落库的行不会回滚。这里绝不提示“已回滚”，也不释放门闩，
            // 因此本页不能再发起第二次导入（无 UUID 的账单重试会重复入账）。
            logError(e)
            _state.value = BillImportState.Failed(DescribeImportFailure(billWritten, counts))
        }
    }
}

/** 中断对账文案：已写入多少、其余为什么没写，必须让用户能看见。 */
internal fun DescribeImportFailure(billWritten: Int, counts: AssetImportCounts): String = buildString {
    append("已写入的数据保留，不会回滚。")
    append("本次已写入 $billWritten 条账单")
    if (counts.assetInserted > 0) append("、已写入 ${counts.assetInserted} 项资产")
    if (counts.flowImported > 0) append("、已写入 ${counts.flowImported} 条流转")
    append("，其余记录未写入。")
    if (counts.flowUnbound > 0) {
        append(
            "另有 ${counts.flowMissingAsset} 条流转未找到资产、" +
                "${counts.flowAmbiguousAsset} 条因资产重名未绑定。"
        )
    }
}

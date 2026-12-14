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
 * 一次文件解析的可观察状态。
 *
 * 与 [BillImportState] 一样由 ViewModel 持有：解析协程跑在 viewModelScope 上，
 * 屏幕旋转 / Activity 重建只会重新订阅状态，不会取消解析，也不会丢掉已解析的预览数据。
 */
sealed interface BillParseState {
    /** 尚未选择文件，或刚进入新一次页面会话。 */
    object Idle : BillParseState

    /** 解析进行中：保留发起解析的格式与文件，便于旋转重建后恢复加载态。 */
    data class Parsing(val format: String, val uri: String) : BillParseState

    /** 解析成功且有记录：预览数据全部由该状态提供，屏幕只读渲染。 */
    data class Parsed(
        val bills: List<BillImporter.ParsedBill>,
        val assets: List<BillImporter.ParsedAssetData>,
        val flows: List<BillImporter.ParsedFlowData>,
        val bankAccounts: List<com.inkqilin.ledger.data.BankAccount> = emptyList(),
        val categories: List<com.inkqilin.ledger.data.Category> = emptyList(),
    ) : BillParseState

    /** 解析成功但三类记录全为空：屏幕展示原有“未识别到可导入记录”空态并提示原文案。 */
    object Empty : BillParseState

    /** 解析抛错：与 Empty 共用原有提示文案，但状态可区分（便于诊断/回归测试）。 */
    data class Failed(val reason: String) : BillParseState
}

/**
 * 文件解析执行器（纯 Kotlin，可直接在 JVM 单测中构造）。
 *
 * 关键约束：
 * 1. 由 ViewModel 的 scope 驱动（viewModelScope），旋转/Activity 重建不会取消解析；
 * 2. 门闩（[gate]）保证一次页面会话只解析一次：连点或旋转后重复回调直接无操作；
 * 3. [Parsed] 预览数据由本控制器持有，屏幕不再用 remember 保存；
 * 4. [BeginSession] 只清理已经结束的旧结果，解析中绝不清除。
 *
 * 实际解析函数由 [Start] 注入（真实实现走 [BillFileParser]，单测里注入假实现），
 * 因此本控制器本身不依赖 Android。
 *
 * @param scope 解析协程作用域（生产为 viewModelScope）。
 * @param logError 解析异常日志（默认不落日志，保持 JVM 单测可直接构造）。
 */
class BillParseController(
    private val scope: CoroutineScope,
    private val logError: (Throwable) -> Unit = {},
) {
    /** 解析门闩：一次页面会话只允许一次解析，BeginSession（真正的新入口）才释放。 */
    private val gate = AtomicBoolean(false)

    /** 空结果/失败提示是否已被消费：旋转重建不会重复弹同一条 Toast。 */
    private val noticeConsumed = AtomicBoolean(true)

    private val _state = MutableStateFlow<BillParseState>(BillParseState.Idle)
    val state: StateFlow<BillParseState> = _state.asStateFlow()

    /**
     * 启动一次解析。本次页面会话内门闩一旦抢占就保持到 [BeginSession]：
     * 解析中、已解析、空结果或失败后的重复调用（连点 / 旋转后重复回调 / 同一文件重复选择）
     * 都直接返回 null，不改变状态、不启动第二个协程。
     *
     * @return 本次解析协程；被门闩拦下时返回 null。
     */
    fun Start(
        format: String,
        uri: String,
        parse: suspend (format: String, uri: String) -> BillImporter.FullImportData,
    ): Job? {
        if (!gate.compareAndSet(false, true)) return null
        noticeConsumed.set(true)
        _state.value = BillParseState.Parsing(format, uri)
        return scope.launch { Run(format, uri, parse) }
    }

    /**
     * 消费一次“空结果/解析失败”的提示：第一次返回原文案，之后恒为 null。
     * 只有当前状态确实为 [BillParseState.Empty] 或 [BillParseState.Failed] 时才可能返回非 null。
     */
    fun ConsumeNotice(): String? {
        val finished = _state.value
        if (finished !is BillParseState.Empty && finished !is BillParseState.Failed) return null
        return if (noticeConsumed.compareAndSet(false, true)) EmptyMessage else null
    }

    /**
     * 新一次进入本页（不是旋转重建）时调用：清理上一次的解析结果与提示、释放门闩，允许下一批解析。
     * 解析仍在进行时保持原样——页面重建不能取消已在 ViewModel 中运行的解析。
     */
    fun BeginSession() {
        if (_state.value is BillParseState.Parsing) return
        gate.set(false)
        noticeConsumed.set(true)
        _state.value = BillParseState.Idle
    }

    /** 预览页删除一条账单：只改 ViewModel 状态，旋转后仍是删除后的结果。 */
    fun RemoveBill(bill: BillImporter.ParsedBill) {
        val current = _state.value as? BillParseState.Parsed ?: return
        _state.value = current.copy(bills = current.bills.filter { it != bill })
    }

    /** 预览页编辑一条账单：同样写回 ViewModel 状态。 */
    fun UpdateBill(original: BillImporter.ParsedBill, updated: BillImporter.ParsedBill) {
        val current = _state.value as? BillParseState.Parsed ?: return
        _state.value = current.copy(
            bills = current.bills.map { if (it == original) updated else it },
        )
    }

    private suspend fun Run(
        format: String,
        uri: String,
        parse: suspend (format: String, uri: String) -> BillImporter.FullImportData,
    ) {
        try {
            val result = parse(format, uri)
            // 只有三类记录全空才算“没识别到”；资产/流转单独有数据时也要进预览页。
            if (result.bills.isEmpty() && result.assets.isEmpty() && result.flows.isEmpty() && result.bankAccounts.isEmpty() && result.categories.isEmpty()) {
                noticeConsumed.set(false)
                _state.value = BillParseState.Empty
            } else {
                _state.value = BillParseState.Parsed(result.bills, result.assets, result.flows, result.bankAccounts, result.categories)
            }
        } catch (e: CancellationException) {
            // ViewModel 清理时自然退出，不写成“解析失败”误导用户。
            throw e
        } catch (e: Exception) {
            logError(e)
            noticeConsumed.set(false)
            _state.value = BillParseState.Failed(e.message ?: e.javaClass.simpleName)
        } finally {
            // 解析一结束就释放门闩：同一页面内选错文件或换格式可以立刻重选。
            // 解析进行中的重复回调（连点、旋转后重放）仍由门闩拦截，不会起第二个协程。
            gate.set(false)
        }
    }

    companion object {
        /** 空结果与解析失败沿用原有 Toast 文案（原逻辑把异常也折算成空结果）。 */
        const val EmptyMessage = "未能识别到可导入的账单、资产或流转记录，请检查文件格式"
    }
}

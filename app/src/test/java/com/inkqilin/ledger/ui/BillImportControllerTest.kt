package com.inkqilin.ledger.ui

import com.inkqilin.ledger.data.AssetFlow
import com.inkqilin.ledger.data.TransactionType
import com.inkqilin.ledger.data.UserAsset
import com.inkqilin.ledger.util.BillImporter
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Date
import java.util.concurrent.atomic.AtomicInteger

/**
 * 账单导入状态机回归（纯 JVM，不需要 Room / Android / Robolectric）：
 * 1. 重复 start 只跑一次（门闩在 ViewModel 侧）；
 * 2. Failed 文案保留，且失败后不能在本页重试；
 * 3. Done 只消费一次（旋转重建不会重复导航返回）。
 */
class BillImportControllerTest {

    private class FakeAssetPort : AssetImportPort {
        val assets = mutableListOf<UserAsset>()
        val flows = mutableListOf<AssetFlow>()
        private var nextId = 100L

        override suspend fun LoadAssetsSnapshot(): List<UserAsset> = assets.toList()

        override suspend fun InsertAsset(asset: UserAsset): Long {
            val id = nextId++
            assets.add(asset.copy(id = id))
            return id
        }

        override suspend fun ImportFlowSkipDuplicates(flow: AssetFlow): Boolean {
            if (flow.uuid != null && flows.any { it.uuid == flow.uuid }) return false
            flows.add(flow)
            return true
        }
    }

    private fun bill(index: Int, uuid: String? = null) = BillImporter.ParsedBill(
        date = Date(1_700_000_000_000L + index * 1_000L),
        amount = 10.0 + index,
        category = "餐饮",
        note = "bill-$index",
        type = TransactionType.EXPENSE,
        uuid = uuid,
    )

    private fun assetSeed(name: String) = BillImporter.ParsedAssetData(
        assetName = name,
        assetType = "存款",
        currentValue = 1_000.0,
        createdAt = 1_700_000_000_000L,
        lastUpdated = 1_700_000_000_000L,
        note = "",
    )

    /** Unconfined 让写入协程同步跑到第一个真正的挂起点，测试结果稳定可断言。 */
    private fun controller(
        port: AssetImportPort = FakeAssetPort(),
        importBill: suspend (BillImporter.ParsedBill) -> Boolean = { true },
    ) = BillImportController(
        scope = CoroutineScope(Dispatchers.Unconfined),
        importBill = importBill,
        assetPort = port,
    )

    private fun awaitState(
        controller: BillImportController,
        timeoutMs: Long = 5_000,
        predicate: (BillImportState) -> Boolean,
    ) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (predicate(controller.state.value)) return
            Thread.sleep(5)
        }
        fail("状态未在 ${timeoutMs}ms 内满足条件，当前 = ${controller.state.value}")
    }

    @Test
    fun repeatedStartOnlyRunsOnce() {
        val calls = AtomicInteger()
        val controller = controller(importBill = { calls.incrementAndGet(); true })

        val first = controller.Start(listOf(bill(0), bill(1)), emptyList(), emptyList())
        assertNotNull(first)
        awaitState(controller) { it is BillImportState.Done }
        assertEquals(2, calls.get())

        // 第二次 start（连点 / 旋转后误触发）必须无操作：不启动协程、不改变已完成状态。
        val second = controller.Start(listOf(bill(2)), emptyList(), emptyList())
        assertNull(second)
        assertEquals(2, calls.get())
        assertTrue(controller.state.value is BillImportState.Done)
    }

    @Test
    fun startWhileRunningIsNoOp() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val calls = AtomicInteger()
        val controller = controller(importBill = {
            calls.incrementAndGet()
            gate.await()
            true
        })

        val first = controller.Start(listOf(bill(0)), emptyList(), emptyList())
        assertNotNull(first)
        awaitState(controller) { it is BillImportState.Running }
        assertEquals(1, calls.get())

        // 写入进行中再次 start：被门闩拦下，仍只有一个写入协程在跑。
        assertNull(controller.Start(listOf(bill(1)), emptyList(), emptyList()))
        assertEquals(1, calls.get())
        assertTrue(controller.state.value is BillImportState.Running)

        // 旋转重建也会触发一次“进入本页”，但写入中绝不能被复位。
        controller.BeginSession()
        assertTrue(controller.state.value is BillImportState.Running)
        assertEquals(1, calls.get())

        gate.complete(Unit)
        first!!.join()
        assertTrue(controller.state.value is BillImportState.Done)
        assertEquals(1, calls.get())
    }

    @Test
    fun failedKeepsReportedTextAndBlocksRetry() {
        val calls = AtomicInteger()
        val controller = controller(importBill = {
            // 第一条写入成功，第二条抛错：模拟非事务写入中途中断。
            if (calls.incrementAndGet() == 2) throw IllegalStateException("disk full")
            true
        })

        assertNotNull(controller.Start(listOf(bill(0), bill(1), bill(2)), emptyList(), emptyList()))
        awaitState(controller) { it is BillImportState.Failed }

        val failed = controller.state.value as BillImportState.Failed
        // 文案明示“不回滚”，并带真实已写入数量；状态不会自己回到 Idle。是屏幕旋转后重建的依据。
        assertTrue(failed.text.contains("已写入的数据保留，不会回滚"))
        assertTrue(failed.text.contains("本次已写入 1 条账单"))
        assertEquals(failed, controller.state.value)
        assertFalse(controller.ConsumeDone())

        // 失败不释放门闩：本页不提供重试，避免无 UUID 账单重复入账
        // （calls 停在第 2 次写入：1 次成功 + 1 次抛错，没有第三次）。
        assertNull(controller.Start(listOf(bill(0)), emptyList(), emptyList()))
        assertEquals(2, calls.get())
        // 重新进入本页（BeginSession 只处理 Done）也不会解锁中断态。
        controller.BeginSession()
        assertEquals(failed, controller.state.value)
        assertNull(controller.Start(listOf(bill(0)), emptyList(), emptyList()))
        assertEquals(2, calls.get())
        assertEquals(failed, controller.state.value)
    }

    @Test
    fun doneIsConsumedExactlyOnce() {
        val controller = controller()
        // 非 Done 状态下不消费，避免误导航。
        assertFalse(controller.ConsumeDone())

        assertNotNull(controller.Start(listOf(bill(0)), emptyList(), emptyList()))
        awaitState(controller) { it is BillImportState.Done }
        assertTrue(controller.ConsumeDone())
        // 旋转重建后重新订阅同一 Done 状态：第二次不会再触发返回。
        assertFalse(controller.ConsumeDone())
    }

    @Test
    fun newPageEntryAfterDoneAllowsExactlyOneNewBatch() {
        val calls = AtomicInteger()
        val controller = controller(importBill = { calls.incrementAndGet(); true })

        controller.Start(listOf(bill(0)), emptyList(), emptyList())
        awaitState(controller) { it is BillImportState.Done }
        assertEquals(1, calls.get())

        // 同一批还没离开本页：Done 未消费前重复 start 仍然无操作。
        assertNull(controller.Start(listOf(bill(1)), emptyList(), emptyList()))
        assertEquals(1, calls.get())

        // 上一次成功导入后重新进入本页（新的页面会话）：复位到 Idle，允许下一批，
        // 且下一批同样只跑一次（否则 ViewModel 存活期间会被永久锁死）。
        assertTrue(controller.ConsumeDone())
        controller.BeginSession()
        assertTrue(controller.state.value is BillImportState.Idle)
        assertNotNull(controller.Start(listOf(bill(1)), emptyList(), emptyList()))
        awaitState(controller) { it is BillImportState.Done }
        assertEquals(2, calls.get())
        assertNull(controller.Start(listOf(bill(2)), emptyList(), emptyList()))
        assertEquals(2, calls.get())
    }

    @Test
    fun doneSummaryCarriesDuplicateSkipsAndAssetCounts() {
        val port = FakeAssetPort()
        val controller = controller(
            port = port,
            importBill = { false },
        )

        controller.Start(
            bills = listOf(bill(0)),
            assets = listOf(assetSeed("招行存款")),
            flows = emptyList(),
        )

        awaitState(controller) { it is BillImportState.Done }
        val summary = (controller.state.value as BillImportState.Done).summary
        assertTrue(summary, summary.contains("跳过 1 条重复账单"))
        assertTrue(summary, summary.contains("1 项资产"))
        assertEquals(1, port.assets.size)
        assertEquals("招行存款", port.assets.single().name)
    }
}

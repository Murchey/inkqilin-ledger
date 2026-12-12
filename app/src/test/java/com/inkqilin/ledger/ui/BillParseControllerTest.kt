package com.inkqilin.ledger.ui

import com.inkqilin.ledger.data.TransactionType
import com.inkqilin.ledger.util.BillImporter
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Date
import java.util.concurrent.atomic.AtomicInteger

/**
 * 文件解析状态机回归（纯 JVM，不需要 Room / Android / Robolectric）：
 * 1. 解析中旋转/重建后状态仍在，解析完成后预览数据不丢；
 * 2. 解析中重复回调同一文件无操作（门闩在 ViewModel 侧）；
 * 3. 空结果/失败沿用原有提示文案，且提示只消费一次；
 * 4. 新一次进入页面清理旧的解析结果，但不打断仍在进行的解析。
 */
class BillParseControllerTest {

    private fun bill(index: Int) = BillImporter.ParsedBill(
        date = Date(1_700_000_000_000L + index * 1_000L),
        amount = 10.0 + index,
        category = "餐饮",
        note = "bill-$index",
        type = TransactionType.EXPENSE,
        uuid = null,
    )

    private fun assetSeed(name: String) = BillImporter.ParsedAssetData(
        assetName = name,
        assetType = "存款",
        currentValue = 1_000.0,
        createdAt = 1_700_000_000_000L,
        lastUpdated = 1_700_000_000_000L,
        note = "",
    )

    private fun flowSeed(assetName: String) = BillImporter.ParsedFlowData(
        assetName = assetName,
        flowType = "收入",
        amount = 100.0,
        newValue = 1_100.0,
        date = 1_700_000_000_000L,
        note = "flow",
        uuid = null,
    )

    /** Unconfined 让解析协程同步跑到第一个真正的挂起点，测试结果稳定可断言。 */
    private fun controller(logError: (Throwable) -> Unit = {}) = BillParseController(
        scope = CoroutineScope(Dispatchers.Unconfined),
        logError = logError,
    )

    private fun awaitState(
        controller: BillParseController,
        timeoutMs: Long = 5_000,
        predicate: (BillParseState) -> Boolean,
    ) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (predicate(controller.state.value)) return
            Thread.sleep(5)
        }
        fail("状态未在 ${timeoutMs}ms 内满足条件，当前 = ${controller.state.value}")
    }

    @Test
    fun parsingSurvivesRebuildAndKeepsPreview() = runBlocking {
        val gate = CompletableDeferred<BillImporter.FullImportData>()
        val controller = controller()
        val calls = AtomicInteger()

        val job = controller.Start("app", "content://bill/one") { _, _ ->
            calls.incrementAndGet()
            gate.await()
        }
        assertNotNull(job)
        awaitState(controller) { it is BillParseState.Parsing }
        assertEquals(1, calls.get())

        // 旋转重建不会重建 ViewModel；即便重放“进入页面”，解析中的状态也不能被清掉。
        controller.BeginSession()
        assertTrue(controller.state.value is BillParseState.Parsing)
        assertEquals(1, calls.get())

        gate.complete(
            BillImporter.FullImportData(
                bills = listOf(bill(0), bill(1)),
                assets = listOf(assetSeed("招行存款")),
                flows = listOf(flowSeed("招行存款")),
            )
        )
        job!!.join()

        // 预览数据留在 ViewModel 状态里：屏幕重建后 collectAsState 仍能拿到同样三份列表。
        val parsed = controller.state.value as BillParseState.Parsed
        assertEquals(2, parsed.bills.size)
        assertEquals(1, parsed.assets.size)
        assertEquals(1, parsed.flows.size)
        assertEquals("招行存款", parsed.assets.single().assetName)
    }

    @Test
    fun repeatedParseOfSameFileIsNoOp() = runBlocking {
        val gate = CompletableDeferred<BillImporter.FullImportData>()
        val controller = controller()
        val calls = AtomicInteger()

        val first = controller.Start("app", "content://bill/same") { _, _ ->
            calls.incrementAndGet()
            gate.await()
        }
        assertNotNull(first)
        awaitState(controller) { it is BillParseState.Parsing }

        // 连点 / 旋转后重复回调同一文件：被门闩拦下，不启动第二个解析协程。
        assertNull(
            controller.Start("app", "content://bill/same") { _, _ ->
                calls.incrementAndGet()
                gate.await()
            }
        )
        // 解析中切换到别的文件也不并发解析，避免旧结果覆盖新结果。
        assertNull(
            controller.Start("app", "content://bill/other") { _, _ ->
                calls.incrementAndGet()
                gate.await()
            }
        )
        assertEquals(1, calls.get())
        assertTrue(controller.state.value is BillParseState.Parsing)

        gate.complete(BillImporter.FullImportData(listOf(bill(0)), emptyList(), emptyList()))
        first!!.join()
        assertTrue(controller.state.value is BillParseState.Parsed)

        // 结果已经留下后再选文件（选错文件/换格式）应当立刻可重选：
        // 门闩在解析结束时释放，新解析替换预览，而不是把整页锁死到下次进入。
        val second = controller.Start("app", "content://bill/same") { _, _ ->
            calls.incrementAndGet()
            BillImporter.FullImportData(listOf(bill(1)), emptyList(), emptyList())
        }
        assertNotNull(second)
        second!!.join()
        assertEquals(2, calls.get())
        assertEquals(
            "bill-1",
            (controller.state.value as BillParseState.Parsed).bills.single().note,
        )

        // 重新进入本页（BeginSession）清空上一次预览，回到可选文件状态。
        controller.BeginSession()
        assertTrue(controller.state.value is BillParseState.Idle)
        val third = controller.Start("app", "content://bill/same") { _, _ ->
            BillImporter.FullImportData(listOf(bill(2)), emptyList(), emptyList())
        }
        assertNotNull(third)
        third!!.join()
        val reparsed = controller.state.value as BillParseState.Parsed
        assertEquals(1, reparsed.bills.size)
        assertEquals("bill-2", reparsed.bills.single().note)
    }

    @Test
    fun emptyResultKeepsOriginalMessageAndConsumesOnce() {
        val controller = controller()

        assertNull(controller.ConsumeNotice())
        controller.Start("app", "content://bill/empty") { _, _ ->
            BillImporter.FullImportData(emptyList(), emptyList(), emptyList())
        }
        awaitState(controller) { it is BillParseState.Empty }

        assertEquals(BillParseController.EmptyMessage, controller.ConsumeNotice())
        // 旋转重建会重新订阅状态，但同一条 Toast 不重复弹。
        assertNull(controller.ConsumeNotice())
    }

    @Test
    fun failedResultUsesSameOriginalMessage() {
        val logged = AtomicInteger()
        val controller = controller(logError = { logged.incrementAndGet() })

        controller.Start("app", "content://bill/broken") { _, _ ->
            throw IllegalStateException("bad workbook")
        }
        awaitState(controller) { it is BillParseState.Failed }

        assertEquals(1, logged.get())
        assertEquals(BillParseController.EmptyMessage, controller.ConsumeNotice())
        assertNull(controller.ConsumeNotice())
    }

    @Test
    fun newSessionClearsSettledParseButNotRunningOne() {
        val controller = controller()

        controller.Start("app", "content://bill/old") { _, _ ->
            BillImporter.FullImportData(listOf(bill(0)), emptyList(), emptyList())
        }
        awaitState(controller) { it is BillParseState.Parsed }

        // 新一次进入本页（不是旋转）：旧的解析结果必须清掉，回到可以选择格式的 Idle。
        controller.BeginSession()
        assertTrue(controller.state.value is BillParseState.Idle)

        // 解析进行中再次进入本页：不能被清掉，协程继续跑完并留下预览。
        val gate = CompletableDeferred<BillImporter.FullImportData>()
        controller.Start("app", "content://bill/running") { _, _ -> gate.await() }
        awaitState(controller) { it is BillParseState.Parsing }
        controller.BeginSession()
        assertTrue(controller.state.value is BillParseState.Parsing)

        gate.complete(BillImporter.FullImportData(listOf(bill(1)), emptyList(), emptyList()))
        awaitState(controller) { it is BillParseState.Parsed }
        assertEquals(1, (controller.state.value as BillParseState.Parsed).bills.size)
    }

    @Test
    fun previewEditsAreKeptInState() {
        val controller = controller()
        controller.Start("app", "content://bill/edit") { _, _ ->
            BillImporter.FullImportData(listOf(bill(0), bill(1)), emptyList(), emptyList())
        }
        awaitState(controller) { it is BillParseState.Parsed }

        val first = (controller.state.value as BillParseState.Parsed).bills.first()
        controller.UpdateBill(first, first.copy(note = "edited"))
        controller.RemoveBill((controller.state.value as BillParseState.Parsed).bills.last())

        val parsed = controller.state.value as BillParseState.Parsed
        assertEquals(1, parsed.bills.size)
        assertEquals("edited", parsed.bills.single().note)
    }
}

package com.inkqilin.ledger.ui

import com.inkqilin.ledger.data.AssetFlow
import com.inkqilin.ledger.data.AssetFlowType
import com.inkqilin.ledger.data.UserAsset
import com.inkqilin.ledger.data.UserAssetType
import com.inkqilin.ledger.util.BillImporter
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 资产/流转导入的绑定回归：
 * 覆盖“刚插入就绑定”“冷启动复用”“同名歧义不猜”三条主线，外加历史类型标签回退。
 * 端口用内存假实现，验证的是 [AssetImportBinder] 的绑定决策，不需要 Room/Android。
 */
class AssetImportBinderTest {

    private class FakeAssetPort(initial: List<UserAsset> = emptyList()) : AssetImportPort {
        val assets = initial.toMutableList()
        val flows = mutableListOf<AssetFlow>()
        var snapshotReads = 0
        private var nextId = 100L

        override suspend fun LoadAssetsSnapshot(): List<UserAsset> {
            snapshotReads++
            return assets.toList()
        }

        override suspend fun InsertAsset(asset: UserAsset): Long {
            val id = nextId++
            // 模拟 Room 自增：写入后库里才出现这一行，快照不会自动带上它。
            assets.add(asset.copy(id = id))
            return id
        }

        override suspend fun ImportFlowSkipDuplicates(flow: AssetFlow): Boolean {
            if (flow.uuid != null && flows.any { it.uuid == flow.uuid }) return false
            flows.add(flow)
            return true
        }
    }

    private fun assetSeed(name: String, type: String, value: Double = 1000.0) =
        BillImporter.ParsedAssetData(
            assetName = name,
            assetType = type,
            currentValue = value,
            createdAt = 1_700_000_000_000,
            lastUpdated = 1_700_000_000_000,
            note = "",
        )

    private fun flowSeed(name: String, uuid: String? = null) =
        BillImporter.ParsedFlowData(
            assetName = name,
            flowType = AssetFlowType.INCREASE.label,
            amount = 100.0,
            newValue = 1100.0,
            date = 1_700_000_000_000,
            note = "",
            uuid = uuid,
        )

    @Test
    fun billsOnlyImportNeverTouchesAssetSnapshot() = runBlocking {
        val port = FakeAssetPort()
        val counts = AssetImportBinder(port).Import(assets = emptyList(), flows = emptyList())

        assertEquals(AssetImportCounts(), counts)
        assertEquals(0, port.snapshotReads)
        assertTrue(port.assets.isEmpty())
        assertTrue(port.flows.isEmpty())
    }

    @Test
    fun justInsertedAssetIsBoundImmediatelyByReturnedId() = runBlocking {
        val port = FakeAssetPort()
        val counts = AssetImportBinder(port).Import(
            assets = listOf(assetSeed("招商银行活期", "存款")),
            flows = listOf(flowSeed("招商银行活期")),
        )

        assertEquals(1, counts.assetInserted)
        assertEquals(1, counts.flowImported)
        assertEquals(0, counts.flowMissingAsset)
        assertEquals(0, counts.flowAmbiguousAsset)
        // 绑定用的是插入返回的 ID，而不是 0 或快照里查不到的名字。
        assertEquals(100L, port.flows.single().assetId)
        assertEquals("招商银行活期", port.flows.single().assetName)
        // 快照只读一次（Flow.first），后续绑定靠本次插入的返回值补进索引。
        assertEquals(1, port.snapshotReads)
        // 完成提示按实际写入项组织，不再固定以“0 条账单”开头。
        assertTrue(DescribeImportResult(0, 0, counts).contains("1 项资产"))
    }

    @Test
    fun coldStartReusesSameNameSameTypeAssetFromSnapshot() = runBlocking {
        val existing = UserAsset(
            id = 7,
            name = "招商银行活期",
            type = UserAssetType.DEPOSIT,
            currentValue = 500.0,
        )
        val port = FakeAssetPort(listOf(existing))

        val counts = AssetImportBinder(port).Import(
            assets = listOf(assetSeed("招商银行活期", "存款")),
            flows = listOf(flowSeed("招商银行活期")),
        )

        assertEquals(1, counts.assetReused)
        assertEquals(0, counts.assetInserted)
        assertEquals(1, port.assets.size)
        assertEquals(7L, port.flows.single().assetId)
    }

    @Test
    fun duplicateNamesAreAmbiguousAndFlowIsNotWritten() = runBlocking {
        val port = FakeAssetPort(
            listOf(
                UserAsset(id = 1, name = "现金", type = UserAssetType.DEPOSIT, currentValue = 100.0),
                UserAsset(id = 2, name = "现金", type = UserAssetType.OTHER, currentValue = 200.0),
            )
        )

        val counts = AssetImportBinder(port).Import(
            assets = emptyList(),
            flows = listOf(flowSeed("现金")),
        )

        assertEquals(1, counts.flowAmbiguousAsset)
        assertEquals(0, counts.flowImported)
        assertTrue(port.flows.isEmpty())
        // 用户提示里必须出现“重名”，否则会误以为流转已全部导入。
        assertTrue(DescribeImportResult(0, 0, counts).contains("重名"))
    }

    @Test
    fun sameNameDifferentTypeIsInsertedThenFlowBecomesAmbiguous() = runBlocking {
        val port = FakeAssetPort(
            listOf(UserAsset(id = 3, name = "现金", type = UserAssetType.DEPOSIT, currentValue = 100.0))
        )

        val counts = AssetImportBinder(port).Import(
            assets = listOf(assetSeed("现金", "数字货币")),
            flows = listOf(flowSeed("现金")),
        )

        // 类型不同 → 不复用，插入新资产；插入后同名资产有两个 → 流转不能猜。
        assertEquals(1, counts.assetInserted)
        assertEquals(0, counts.assetReused)
        assertEquals(1, counts.flowAmbiguousAsset)
        assertTrue(port.flows.isEmpty())
    }

    @Test
    fun missingAssetIsCountedAndSurfacedToUser() = runBlocking {
        val port = FakeAssetPort()

        val counts = AssetImportBinder(port).Import(
            assets = emptyList(),
            flows = listOf(flowSeed("不存在的资产")),
        )

        assertEquals(1, counts.flowMissingAsset)
        assertEquals(0, counts.flowImported)
        assertEquals(0, counts.flowAmbiguousAsset)
        assertTrue(port.flows.isEmpty())
        assertTrue(DescribeImportResult(0, 0, counts).contains("未找到资产"))
    }

    @Test
    fun legacyAssetTypeLabelsResolveAndStillReuseExistingAsset() = runBlocking {
        // 历史导出把 REAL_ESTATE 写成“房产”；冷启动库里是当前标签“房屋”，仍应复用同一资产。
        val existing = UserAsset(
            id = 9,
            name = "老家房子",
            type = UserAssetType.REAL_ESTATE,
            currentValue = 1_000_000.0,
        )
        val port = FakeAssetPort(listOf(existing))

        val counts = AssetImportBinder(port).Import(
            assets = listOf(assetSeed("老家房子", "房产")),
            flows = listOf(flowSeed("老家房子")),
        )

        assertEquals(0, counts.assetInserted)
        assertEquals(1, counts.assetReused)
        assertEquals(9L, port.flows.single().assetId)

        // 类型回退：旧标签、当前标签、枚举名、未知值。
        assertEquals(UserAssetType.REAL_ESTATE, ResolveUserAssetType("房产"))
        assertEquals(UserAssetType.VEHICLE, ResolveUserAssetType("车辆"))
        assertEquals(UserAssetType.DIGITAL, ResolveUserAssetType("数字资产"))
        assertEquals(UserAssetType.DEPOSIT, ResolveUserAssetType("存款"))
        assertEquals(UserAssetType.FUND, ResolveUserAssetType("FUND"))
        assertEquals(UserAssetType.OTHER, ResolveUserAssetType("按揭"))
        assertEquals(UserAssetType.OTHER, ResolveUserAssetType(""))
        assertEquals(AssetFlowType.DECREASE, ResolveAssetFlowType("取出/减值"))
        assertEquals(AssetFlowType.REVALUATION, ResolveAssetFlowType("REVALUATION"))
    }
}

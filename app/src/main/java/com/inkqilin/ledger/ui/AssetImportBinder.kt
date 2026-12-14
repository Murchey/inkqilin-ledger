package com.inkqilin.ledger.ui

import com.inkqilin.ledger.data.AssetFlow
import com.inkqilin.ledger.data.AssetFlowType
import com.inkqilin.ledger.data.UserAsset
import com.inkqilin.ledger.data.UserAssetType
import com.inkqilin.ledger.util.BillImporter

/**
 * 资产类型解析：当前标签 → 枚举，同时兼容历史导出表格里的旧标签与枚举名。
 *
 * 历史标签来自资产管理改版（857d9e4）：房产/车辆/珠宝首饰/收藏品/数字资产。
 * 旧标签没有直接对应项的（珠宝首饰、收藏品）落到 OTHER，与旧版导入的回退行为一致。
 */
private val AssetTypeAliases: Map<String, UserAssetType> = mapOf(
    "房屋" to UserAssetType.REAL_ESTATE,
    "房产" to UserAssetType.REAL_ESTATE,
    "载具" to UserAssetType.VEHICLE,
    "车辆" to UserAssetType.VEHICLE,
    "股票" to UserAssetType.STOCK,
    "基金" to UserAssetType.FUND,
    "保险" to UserAssetType.INSURANCE,
    "存款" to UserAssetType.DEPOSIT,
    "数字货币" to UserAssetType.DIGITAL,
    "数字资产" to UserAssetType.DIGITAL,
    "珠宝首饰" to UserAssetType.OTHER,
    "收藏品" to UserAssetType.OTHER,
    "其他" to UserAssetType.OTHER,
)

/** 流转类型解析：标签 / 枚举名 / 表格里常见的简写，未知值回退 INCREASE（保持旧行为）。 */
private val FlowTypeAliases: Map<String, AssetFlowType> = mapOf(
    "存入/增值" to AssetFlowType.INCREASE,
    "存入" to AssetFlowType.INCREASE,
    "增值" to AssetFlowType.INCREASE,
    "取出/减值" to AssetFlowType.DECREASE,
    "取出" to AssetFlowType.DECREASE,
    "减值" to AssetFlowType.DECREASE,
    "重新估值" to AssetFlowType.REVALUATION,
    "估值" to AssetFlowType.REVALUATION,
)

/** 资产类型回退：历史标签 → 当前标签 → 枚举名（忽略大小写）→ OTHER。 */
fun ResolveUserAssetType(raw: String): UserAssetType {
    val key = raw.trim()
    if (key.isEmpty()) return UserAssetType.OTHER
    AssetTypeAliases[key]?.let { return it }
    return UserAssetType.entries.firstOrNull {
        it.label == key || it.name.equals(key, ignoreCase = true)
    } ?: UserAssetType.OTHER
}

/** 流转类型回退：历史标签 → 枚举名（忽略大小写）→ INCREASE。 */
fun ResolveAssetFlowType(raw: String): AssetFlowType {
    val key = raw.trim()
    if (key.isEmpty()) return AssetFlowType.INCREASE
    FlowTypeAliases[key]?.let { return it }
    return AssetFlowType.entries.firstOrNull { it.name.equals(key, ignoreCase = true) }
        ?: AssetFlowType.INCREASE
}

/** 导入路径的数据端口：真实实现走 [com.inkqilin.ledger.data.repository.AssetRepository]，单测用内存实现。 */
interface AssetImportPort {
    /** 真实 repository Flow 的首帧快照。 */
    suspend fun LoadAssetsSnapshot(): List<UserAsset>

    /** await 写入并返回自增 ID。 */
    suspend fun InsertAsset(asset: UserAsset): Long

    /** 带去重的流转写入，返回 true 表示实际写入。 */
    suspend fun ImportFlowSkipDuplicates(flow: AssetFlow): Boolean
}

/** 一次导入的累计结果；失败中断时调用方拿到的是最后一份，用于“已写入/未写入”对账。 */
data class AssetImportCounts(
    /** 本次实际写入的资产数。 */
    val assetInserted: Int = 0,
    /** 同名同类型已存在、直接复用的资产数。 */
    val assetReused: Int = 0,
    /** 写入后拿不到行 ID 的资产数（不参与流转绑定）。 */
    val assetFailed: Int = 0,
    val flowImported: Int = 0,
    /** UUID 判重命中的流转数。 */
    val flowDuplicateSkipped: Int = 0,
    /** 名称在资产表中完全找不到的流转数。 */
    val flowMissingAsset: Int = 0,
    /** 名称对应多个资产（历史重复 / 同名不同类型）而无法唯一绑定的流转数。 */
    val flowAmbiguousAsset: Int = 0,
) {
    val flowUnbound: Int get() = flowMissingAsset + flowAmbiguousAsset
}

/**
 * 批量导入资产与流转：
 * 1. 先按「同名同类型」复用已有资产，否则 await 插入并**用返回的 ID** 登记进本批索引；
 * 2. 再按名称绑定流转，只有名称在资产表里唯一时才写入，缺失与歧义分别计数，绝不猜。
 *
 * 索引以仓库首帧快照为起点，并随本次插入实时更新，因此“刚插入的资产马上被流转绑定”不依赖
 * StateFlow 的推送时机，也不需要二次查询（二次查询同样受事务/调度时序影响）。
 */
class AssetImportBinder(private val port: AssetImportPort) {

    suspend fun Import(
        assets: List<BillImporter.ParsedAssetData>,
        flows: List<BillImporter.ParsedFlowData>,
        onPhase: ((fraction: Float, message: String) -> Unit)? = null,
        onCounts: ((AssetImportCounts) -> Unit)? = null,
    ): AssetImportCounts {
        var counts = AssetImportCounts()
        // 纯账单导入不碰资产表：保持原有“只写账单”的路径不变，也免掉一次无意义的查询。
        if (assets.isEmpty() && flows.isEmpty()) return counts

        // 真实 repository 的 Flow 首帧：拿到的就是库里当前全部资产，含用户本次会话之前的历史数据。
        val byName = LinkedHashMap<String, MutableList<UserAsset>>()
        port.LoadAssetsSnapshot().forEach { asset ->
            byName.getOrPut(asset.name) { mutableListOf() }.add(asset)
        }

        if (assets.isNotEmpty()) {
            onPhase?.invoke(0.72f, "导入资产…")
            assets.forEachIndexed { index, seed ->
                val type = ResolveUserAssetType(seed.assetType)
                val existing = byName[seed.assetName]?.firstOrNull { it.type == type && it.currency == seed.currency }
                if (existing != null) {
                    counts = counts.copy(assetReused = counts.assetReused + 1)
                } else {
                    val draft = UserAsset(
                        name = seed.assetName,
                        type = type,
                        currentValue = seed.currentValue,
                        note = seed.note,
                        currency = seed.currency,
                        createdAt = seed.createdAt,
                        lastUpdated = seed.lastUpdated,
                    )
                    val id = port.InsertAsset(draft)
                    if (id > 0) {
                        // 用返回值（而不是 0 或回头查列表）登记，紧随其后的流转才能拿到真实 assetId。
                        byName.getOrPut(seed.assetName) { mutableListOf() }.add(draft.copy(id = id))
                        counts = counts.copy(assetInserted = counts.assetInserted + 1)
                    } else {
                        // 没拿到行 ID 就不登记：同名流转按“缺失”处理，避免写出 assetId=0 的孤儿流转。
                        counts = counts.copy(assetFailed = counts.assetFailed + 1)
                    }
                }
                onCounts?.invoke(counts)
                if (index % 20 == 0 || index == assets.lastIndex) {
                    onPhase?.invoke(0.72f, "导入资产 ${index + 1} / ${assets.size}")
                }
            }
        }

        if (flows.isNotEmpty()) {
            onPhase?.invoke(0.85f, "导入流转…")
            flows.forEachIndexed { index, seed ->
                val candidates = byName[seed.assetName].orEmpty().filter { seed.currency == null || it.currency == seed.currency }
                when {
                    candidates.isEmpty() -> {
                        counts = counts.copy(flowMissingAsset = counts.flowMissingAsset + 1)
                    }
                    candidates.size > 1 -> {
                        // 同名多资产：无法判断该记到哪一项，跳过并计数，不猜第一条。
                        counts = counts.copy(flowAmbiguousAsset = counts.flowAmbiguousAsset + 1)
                    }
                    else -> {
                        val target = candidates.single()
                        val inserted = port.ImportFlowSkipDuplicates(
                            AssetFlow(
                                assetId = target.id,
                                assetName = target.name,
                                flowType = ResolveAssetFlowType(seed.flowType),
                                amount = seed.amount,
                                newValue = seed.newValue,
                                note = seed.note,
                                date = seed.date,
                                uuid = seed.uuid,
                                currency = target.currency,
                            )
                        )
                        counts = if (inserted) {
                            counts.copy(flowImported = counts.flowImported + 1)
                        } else {
                            counts.copy(flowDuplicateSkipped = counts.flowDuplicateSkipped + 1)
                        }
                    }
                }
                onCounts?.invoke(counts)
                if (index % 20 == 0 || index == flows.lastIndex) {
                    onPhase?.invoke(0.85f, "导入流转 ${index + 1} / ${flows.size}")
                }
            }
        }

        return counts
    }
}

/** 完成提示文案：缺失/歧义必须让用户看见，否则会误以为流转全部导入。 */
fun DescribeImportResult(
    billsImported: Int,
    billsSkipped: Int,
    counts: AssetImportCounts,
): String {
    val imported = mutableListOf<String>()
    if (billsImported > 0) imported.add("$billsImported 条账单")
    if (counts.assetInserted > 0) imported.add("${counts.assetInserted} 项资产")
    if (counts.flowImported > 0) imported.add("${counts.flowImported} 条流转")

    val notes = mutableListOf<String>()
    if (billsSkipped > 0) notes.add("跳过 $billsSkipped 条重复账单")
    if (counts.assetReused > 0) notes.add("复用 ${counts.assetReused} 项已有资产")
    if (counts.assetFailed > 0) notes.add("${counts.assetFailed} 项资产写入失败")
    if (counts.flowDuplicateSkipped > 0) notes.add("跳过 ${counts.flowDuplicateSkipped} 条重复流转")
    if (counts.flowMissingAsset > 0) notes.add("${counts.flowMissingAsset} 条流转未找到资产")
    if (counts.flowAmbiguousAsset > 0) notes.add("${counts.flowAmbiguousAsset} 条流转因资产重名未导入")

    val head = if (imported.isEmpty()) "没有可写入的记录" else "已导入 " + imported.joinToString("、")
    return if (notes.isEmpty()) head else head + "；" + notes.joinToString("；")
}

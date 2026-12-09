@file:OptIn(ExperimentalMaterial3Api::class)
package com.inkqilin.ledger.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.activity.compose.BackHandler
import com.inkqilin.ledger.data.AssetFlow
import com.inkqilin.ledger.data.AssetFlowType
import com.inkqilin.ledger.data.CurrencyAsset
import com.inkqilin.ledger.data.UserAsset
import com.inkqilin.ledger.data.UserAssetType
import com.inkqilin.ledger.ui.TransactionViewModel
import com.inkqilin.ledger.ui.component.LiquidCard
import com.inkqilin.ledger.ui.component.LiquidMaterial
import com.inkqilin.ledger.ui.component.LiquidSize
import com.inkqilin.ledger.ui.theme.LiquidColors
import com.inkqilin.ledger.ui.theme.LiquidSpace
import com.inkqilin.ledger.ui.theme.LiquidType
import com.inkqilin.ledger.ui.theme.tabularNumbers
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs
import kotlin.math.roundToInt



@Composable
fun AssetManagementScreen(
    viewModel: TransactionViewModel,
    onBack: () -> Unit,
    onUpdateTopBar: (String, (() -> Unit)?) -> Unit = { _, _ -> }
) {
    val allAssets by viewModel.allUserAssets.collectAsState()
    val allFlows by viewModel.allAssetFlows.collectAsState()
    val currencyList by viewModel.allAssets.collectAsState()
    var showAddDialog by remember { mutableStateOf(false) }
    var editingAsset by remember { mutableStateOf<UserAsset?>(null) }
    var selectedAssetForFlow by remember { mutableStateOf<UserAsset?>(null) }
    var sortMode by remember { mutableStateOf(AssetSortMode.BY_VALUE) }
    var sortExpanded by remember { mutableStateOf(false) }

    // 计算每个资产的累计增值
    val assetAppreciation = remember(allFlows, allAssets) {
        val map = mutableMapOf<Long, Double>()
        allFlows.forEach { flow ->
            val change = when (flow.flowType) {
                AssetFlowType.INCREASE -> flow.amount
                AssetFlowType.DECREASE -> -flow.amount
                AssetFlowType.REVALUATION -> {
                    val prevFlow = allFlows
                        .filter { it.assetId == flow.assetId && it.date < flow.date }
                        .maxByOrNull { it.date }
                    val prevValue = prevFlow?.newValue
                        ?: allAssets.find { it.id == flow.assetId }?.currentValue
                        ?: 0.0
                    flow.newValue - prevValue
                }
            }
            map[flow.assetId] = (map[flow.assetId] ?: 0.0) + change
        }
        map
    }

    val grouped = remember(allAssets, sortMode, assetAppreciation) {
        allAssets.groupBy { it.type }.mapValues { (_, assets) ->
            when (sortMode) {
                AssetSortMode.BY_VALUE -> assets.sortedByDescending { it.currentValue }
                AssetSortMode.BY_CHANGE -> assets.sortedByDescending { abs(assetAppreciation[it.id] ?: 0.0) }
            }
        }
    }

    // 统一管理 TopAppBar 标题和返回行为
    LaunchedEffect(selectedAssetForFlow) {
        if (selectedAssetForFlow != null) {
            onUpdateTopBar(selectedAssetForFlow!!.name) { selectedAssetForFlow = null }
        } else {
            onUpdateTopBar("资产管理", onBack)
        }
    }

    // 系统返回：资产流转详情 → 资产列表 → 再退出本页（与顶栏返回一致）
    BackHandler(enabled = selectedAssetForFlow != null) {
        selectedAssetForFlow = null
    }

    // 流转记录子页面（替换整个界面）
    if (selectedAssetForFlow != null) {
        AssetFlowScreen(
            asset = selectedAssetForFlow!!,
            viewModel = viewModel
        )
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (allAssets.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Default.Star,
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        "还没有资产记录",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    )
                    Text(
                        "点击右下角添加你的资产",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize(),
                contentPadding = PaddingValues(top = 12.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // 总资产卡片（多币种分行汇总，不跨币种直接相加）
                item {
                    val symbolOf: (String) -> String = { code -> currencySymbolOf(code, currencyList) }
                    val totalsByCurrency = allAssets.groupBy { it.currency }
                        .mapValues { entry -> entry.value.sumOf { it.currentValue } }
                        .toList()
                        .sortedByDescending { it.second }
                    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                    val palette = LiquidColors.of(isDark)
                    val scheme = MaterialTheme.colorScheme

                    // 主币种沿用上面已算好的分币种汇总（按金额倒序的第一档）。主卡大数字与涨跌幅都只看这一档，
                    // 保持原有"不跨币种直接相加"的口径。
                    val mainCode = totalsByCurrency.firstOrNull()?.first
                    val mainTotal = totalsByCurrency.firstOrNull()?.second ?: 0.0
                    val mainGain = allAssets
                        .filter { it.currency == mainCode }
                        .sumOf { assetAppreciation[it.id] ?: 0.0 }
                    val mainCostBase = mainTotal - mainGain
                    val changePercent = if (mainCostBase > 0.0) mainGain / mainCostBase * 100.0 else 0.0
                    val isChangeUp = changePercent > 0.0001
                    val isChangeDown = changePercent < -0.0001
                    // 语义色：用 palette 的 income / expense，持平时用 onSurfaceVariant
                    val changeColor = when {
                        isChangeUp -> palette.income
                        isChangeDown -> palette.expense
                        else -> scheme.onSurfaceVariant
                    }

                    LiquidCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = LiquidSpace.PagePadding),
                        material = LiquidMaterial.Hero,
                        size = LiquidSize.Lg,
                        isDark = isDark
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (totalsByCurrency.size > 1) "总资产 · 分币种" else "总资产",
                                style = LiquidType.Caption,
                                color = scheme.onSurfaceVariant
                            )
                            // 涨跌幅胶囊：底色为语义色的 14% 透明
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(percent = 50))
                                    .background(changeColor.copy(alpha = 0.14f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isChangeDown) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = changeColor
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                Text(
                                    text = "${if (isChangeUp) "+" else ""}${String.format("%.1f", changePercent)}%",
                                    style = LiquidType.Chip.tabularNumbers(),
                                    color = changeColor
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        // 总金额：等宽数字 + onSurface，是整张卡的视觉主角
                        Text(
                            text = "${symbolOf(mainCode ?: "CNY")} ${amountFormat.format(mainTotal)}",
                            style = LiquidType.DisplayL.tabularNumbers(),
                            color = scheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "共 ${allAssets.size} 项资产",
                            style = LiquidType.Caption,
                            color = scheme.onSurfaceVariant
                        )
                        if (totalsByCurrency.size > 1) {
                            Spacer(modifier = Modifier.height(12.dp))
                            // 卡内分隔线：onSurface 8%
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(scheme.onSurface.copy(alpha = 0.08f))
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            // 分币种两列：币种代码 Caption，金额 ListTitle 等宽
                            totalsByCurrency.chunked(2).forEachIndexed { rowIndex, rowCurrencies ->
                                if (rowIndex > 0) Spacer(modifier = Modifier.height(10.dp))
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    rowCurrencies.forEach { (code, sum) ->
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = code,
                                                style = LiquidType.Caption,
                                                color = scheme.onSurfaceVariant
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = "${symbolOf(code)} ${amountFormat.format(sum)}",
                                                style = LiquidType.ListTitle.tabularNumbers(),
                                                color = scheme.onSurface
                                            )
                                        }
                                    }
                                    if (rowCurrencies.size == 1) Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                // 资产分布：堆叠条 + 两列图例（比例只用于呈现，数据取自既有 allAssets）
                item {
                    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                    val palette = LiquidColors.of(isDark)
                    val scheme = MaterialTheme.colorScheme
                    val typeTotals = allAssets.groupBy { it.type }
                        .map { (type, assets) -> type to assets.sumOf { it.currentValue } }
                        .filter { it.second > 0.0 }
                        .sortedByDescending { it.second }
                    val distributionTotal = typeTotals.sumOf { it.second }
                    if (typeTotals.isNotEmpty() && distributionTotal > 0.0) {
                        LiquidCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = LiquidSpace.PagePadding),
                            material = LiquidMaterial.Glass,
                            size = LiquidSize.Md,
                            isDark = isDark
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "资产分布",
                                    style = LiquidType.CardTitle,
                                    color = scheme.onSurface
                                )
                                Text(
                                    text = "按当前价值",
                                    style = LiquidType.Caption,
                                    color = scheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            // 堆叠条：条高 10dp、圆角 5dp、段间 2dp 间隙；比例按类型占总值的份额
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                typeTotals.forEach { (type, value) ->
                                    Box(
                                        modifier = Modifier
                                            .weight((value / distributionTotal).toFloat().coerceAtLeast(0.0001f))
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(assetTypeColor(type, palette, scheme))
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            // 图例：两列布局，色点 8dp 圆 + 名称 Caption + 占比 ListTitle 等宽
                            typeTotals.chunked(2).forEachIndexed { rowIndex, rowTypes ->
                                if (rowIndex > 0) Spacer(modifier = Modifier.height(8.dp))
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    rowTypes.forEach { (type, value) ->
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(assetTypeColor(type, palette, scheme))
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = type.label,
                                                style = LiquidType.Caption,
                                                color = scheme.onSurfaceVariant,
                                                maxLines = 1,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "${(value / distributionTotal * 100).roundToInt()}%",
                                                style = LiquidType.ListTitle.tabularNumbers(),
                                                color = scheme.onSurface
                                            )
                                        }
                                    }
                                    if (rowTypes.size == 1) Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                // 排序切换
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = LiquidSpace.PagePadding),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Box {
                            TextButton(onClick = { sortExpanded = true }) {
                                Text(
                                    sortMode.label,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Icon(
                                    Icons.Default.ArrowDropDown,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            DropdownMenu(
                                expanded = sortExpanded,
                                onDismissRequest = { sortExpanded = false }
                            ) {
                                AssetSortMode.entries.forEach { mode ->
                                    DropdownMenuItem(
                                        text = { Text(mode.label) },
                                        onClick = {
                                            sortMode = mode
                                            sortExpanded = false
                                        },
                                        leadingIcon = if (mode == sortMode) {
                                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                                        } else null
                                    )
                                }
                            }
                        }
                    }
                }

                // 按类型分组
                UserAssetType.entries.forEach { type ->
                    val assetsOfType = grouped[type] ?: return@forEach
                    if (assetsOfType.isEmpty()) return@forEach

                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = LiquidSpace.PagePadding),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                iconForAssetType(type),
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "${type.label} (${assetsOfType.size})",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    }

                    items(assetsOfType, key = { it.id }) { asset ->
                        // 涨跌幅只做呈现：沿用页面已算好的 assetAppreciation，经 CompositionLocal 传入卡片，
                        // 不改 AssetCard 的函数签名，也不新增任何状态或副作用。
                        val appreciation = assetAppreciation[asset.id] ?: 0.0
                        val costBase = asset.currentValue - appreciation
                        val displayPercent = if (costBase > 0.0) appreciation / costBase * 100.0 else null
                        CompositionLocalProvider(LocalAssetChangePercent provides displayPercent) {
                            AssetCard(
                                asset = asset,
                                currencies = currencyList,
                                onClick = { selectedAssetForFlow = asset },
                                onEdit = { editingAsset = it },
                                onDelete = { viewModel.deleteUserAsset(asset) }
                            )
                        }
                    }
                }

                // 页脚：隐私提示（水平居中）
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = LiquidSpace.PagePadding),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "资产数据仅保存在本机",
                            style = LiquidType.Caption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        // FAB：改为与首页一致的横向渐变药丸（品牌 → 青玉），128x52 / 26dp 圆角
        val fabIsDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
        val fabPalette = LiquidColors.of(fabIsDark)
        val fabShape = RoundedCornerShape(26.dp)
        val fabBrush = remember(fabPalette.brand, fabPalette.brandAlt) {
            Brush.horizontalGradient(listOf(fabPalette.brand, fabPalette.brandAlt))
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(16.dp)
                .size(128.dp, 52.dp)
                .clip(fabShape)
                .background(fabBrush)
                .clickable { showAddDialog = true },
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = "添加资产",
                    tint = ComposeColor.White,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "新增",
                    style = LiquidType.Chip,
                    color = ComposeColor.White
                )
            }
        }
    }

    // 添加/编辑资产对话框
    if (showAddDialog || editingAsset != null) {
        AssetEditDialog(
            asset = editingAsset,
            currencies = currencyList,
            onDismiss = {
                showAddDialog = false
                editingAsset = null
            },
            onSave = { asset ->
                if (editingAsset != null) {
                    viewModel.updateUserAsset(asset.copy(id = editingAsset!!.id, createdAt = editingAsset!!.createdAt))
                } else {
                    viewModel.addUserAsset(asset)
                }
                showAddDialog = false
                editingAsset = null
            }
        )
    }
}

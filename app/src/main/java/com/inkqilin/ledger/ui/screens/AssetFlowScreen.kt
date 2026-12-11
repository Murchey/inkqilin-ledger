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
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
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



@Composable
internal fun AssetFlowScreen(
    asset: UserAsset,
    viewModel: TransactionViewModel
) {
    val flows by viewModel.getAssetFlows(asset.id)
        .collectAsState(initial = emptyList())
    var showAddFlowDialog by remember { mutableStateOf(false) }
    var editingFlow by remember { mutableStateOf<AssetFlow?>(null) }

    // 从 ViewModel 观察最新的资产数据，确保流转操作后价值实时更新
    val allAssets by viewModel.allUserAssets.collectAsState()
    val currencyList by viewModel.allAssets.collectAsState()
    val currentAsset = allAssets.find { it.id == asset.id } ?: asset
    val netChange = flows.sumOf { flow ->
        when (flow.flowType) {
            AssetFlowType.INCREASE -> flow.amount
            AssetFlowType.DECREASE -> -flow.amount
            AssetFlowType.REVALUATION -> flow.amount - (flows
                .filter { it.assetId == flow.assetId && it.date < flow.date }
                .maxByOrNull { it.date }
                ?.newValue ?: flow.newValue)
        }
    }

    // Liquid Ink 视觉层：页面底由 MainScreen 的全局 LiquidBackdrop 提供，本页只做内容层；
    // 颜色一律走 palette / colorScheme，字阶一律 LiquidType，卡片一律 LiquidCard。
    // 查询、合计（netChange）、回调与对话框逻辑完全保持不变。
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme
    // 导航栏安全区只在这里算一次：本页不挂底栏，Scaffold 也没有把底部 inset 下发给页面，
    // 所以列表尾部要自己补上手势导航条的高度。
    val safeAreaBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // 列表尾部留白 = 安全区 + FAB 高度(56dp) + 16dp 间隔。
    // 旧的固定 88dp 是给底栏 dock 让位的补偿，本页是资产管理二级页、底栏已隐藏，这笔补偿去掉；
    // 这里只保留 FAB 自身的悬浮高度，避免最后一条的编辑/删除按钮被 FAB 压住。
    val flowListBottomPadding = safeAreaBottom + 72.dp

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 资产信息卡片：主卡用 Hero（实色底 + 均匀 1dp 中性细边）
            LiquidCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = LiquidSpace.PagePadding, vertical = LiquidSpace.CardGap),
                material = LiquidMaterial.Hero,
                size = LiquidSize.Lg,
                isDark = isDark
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentAsset.name,
                            style = LiquidType.CardTitle,
                            color = scheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = currentAsset.type.label,
                            style = LiquidType.Caption,
                            color = scheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(LiquidSpace.CardGap))
                    Text(
                        text = "${currencySymbolOf(currentAsset.currency, currencyList)} ${amountFormat.format(currentAsset.currentValue)}",
                        // 与改动前 headlineSmall(24sp) 同一量级，避免大额金额把名称挤没
                        style = LiquidType.ScreenTitle.tabularNumbers(),
                        color = scheme.onSurface
                    )
                }
            }

            AssetSummaryCard(
                currentValue = currentAsset.currentValue,
                netChange = netChange,
                flowCount = flows.size,
                trendValues = flows.sortedBy { it.date }.map { it.newValue },
                symbol = currencySymbolOf(currentAsset.currency, currencyList)
            )
            // 汇总卡与下方列表之间的分区间隔（spec：cardGap）
            Spacer(modifier = Modifier.height(LiquidSpace.CardGap))

            if (flows.isEmpty()) {
                // 空态：与设置页 / 回收站同一套模板（38dp 品牌图标容器 + 两行文案）
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(LiquidSpace.PagePadding),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        SettingsLeadingIcon(Icons.Default.DateRange)
                        Spacer(modifier = Modifier.height(LiquidSpace.CardGap))
                        Text(
                            text = "暂无流转记录",
                            style = LiquidType.CardTitle,
                            color = scheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "记录资产的每次价值变动",
                            style = LiquidType.Caption,
                            color = scheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                // 本页由资产管理二级页打开，主界面底栏此时已隐藏（showBottomBar 仅在 main 路由显示），
                // 因此不再保留旧的固定 88dp dock 补偿；底部只留 FAB 悬浮高度 + 系统导航栏安全区。
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = LiquidSpace.PagePadding,
                        end = LiquidSpace.PagePadding,
                        top = 0.dp,
                        bottom = flowListBottomPadding
                    ),
                    verticalArrangement = Arrangement.spacedBy(LiquidSpace.CardGap)
                ) {
                    items(flows, key = { it.id }) { flow ->
                        FlowItem(
                            flow = flow,
                            symbol = currencySymbolOf(flow.currency, currencyList),
                            onEdit = { editingFlow = it },
                            onDelete = { viewModel.deleteAssetFlow(flow) }
                        )
                    }
                }
            }
        }

        // 主操作：品牌实色 FAB（保留原生按压与无障碍角色，仅换配色为 palette.brand）
        // 本页隐藏底栏，不需要再叠 dock 高度；FAB 自身按 navigationBarsPadding 抬起，
        // 与列表尾部的 flowListBottomPadding 各管一处，互不重复计数。
        FloatingActionButton(
            onClick = { showAddFlowDialog = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(16.dp),
            containerColor = palette.brand,
            contentColor = palette.onBrand
        ) {
            Icon(Icons.Default.Add, contentDescription = "添加流转记录")
        }
    }

    if (showAddFlowDialog || editingFlow != null) {
        AssetFlowEditDialog(
            flow = editingFlow,
            assetId = asset.id,
            assetName = asset.name,
            currentValue = currentAsset.currentValue,
            currency = currentAsset.currency,
            symbol = currencySymbolOf(currentAsset.currency, currencyList),
            onDismiss = {
                showAddFlowDialog = false
                editingFlow = null
            },
            onSave = { flow ->
                if (editingFlow != null) {
                    viewModel.updateAssetFlow(flow.copy(id = editingFlow!!.id))
                } else {
                    viewModel.addAssetFlow(flow)
                }
                showAddFlowDialog = false
                editingFlow = null
            }
        )
    }
}

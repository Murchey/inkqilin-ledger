package com.inkqilin.ledger.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.graphics.toColorInt
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.BackHandler
import androidx.navigation.NavController
import com.inkqilin.ledger.data.AssetFlow
import com.inkqilin.ledger.data.AssetFlowType
import com.inkqilin.ledger.data.Category
import com.inkqilin.ledger.data.Transaction
import com.inkqilin.ledger.data.TransactionType
import com.inkqilin.ledger.data.UserAssetType
import com.inkqilin.ledger.ui.TransactionViewModel
import com.inkqilin.ledger.ui.component.LiquidCard
import com.inkqilin.ledger.ui.component.LiquidMaterial
import com.inkqilin.ledger.ui.component.LiquidSize
import com.inkqilin.ledger.ui.motion.*
import com.inkqilin.ledger.ui.theme.*
import com.inkqilin.ledger.util.AppMode
import com.inkqilin.ledger.util.FormatMoney
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.LazyListScope

/**
 * 统计页主体：趋势/占比图 + 分类排行。
 *
 * 这里不再自行重算时间、币种、账户或收支类型——调用方传入的 [barChartData]、
 * [categoryTotals] 和 [detailRange]/[detailFilter] 已经来自同一份筛选结果，
 * 保证图表、排行和点击后的明细口径一致。
 */
internal fun LazyListScope.StatisticsBodyItems(
    totalAmount: Double,
    selectedType: TransactionType,
    expenseColor: Color,
    incomeColor: Color,
    currencySymbol: String,
    categoryTotals: List<Pair<String, Double>>,
    categoryTransactionCounts: Map<String, Int>,
    barChartData: List<Pair<String, Double>>,
    categories: List<Category>,
    categoryToEdit: MutableState<Category?>,
    navController: NavController,
    showPieChart: MutableState<Boolean>,
    selectedPeriod: TimePeriod,
    detailRange: LongRange,
    detailFilter: StatisticsDetailFilter,
) {
    item(key = "chart_section") {
        Spacer(modifier = Modifier.height(24.dp))
        val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
        val palette = LiquidColors.of(isDark)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = LiquidSpace.PagePadding),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = if (showPieChart.value) "分类占比" else "趋势",
                    style = LiquidType.BarTitle,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (selectedPeriod == TimePeriod.CUSTOM) "自定义区间" else selectedPeriod.label,
                    style = LiquidType.Caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            LiquidCard(
                material = LiquidMaterial.Glass,
                size = LiquidSize.Sm,
                isDark = isDark,
                contentPadding = 4.dp
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(false to "趋势", true to "占比").forEach { (isPie, label) ->
                        val selected = showPieChart.value == isPie
                        Box(
                            modifier = Modifier
                                .width(52.dp)
                                .clip(RoundedCornerShape(LiquidRadius.Xs))
                                .background(
                                    if (selected) palette.brand.copy(alpha = 0.14f)
                                    else Color.Transparent
                                )
                                .clickable { showPieChart.value = isPie }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = LiquidType.Chip,
                                color = if (selected) palette.brand
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))

        val accentColor = if (selectedType == TransactionType.EXPENSE) expenseColor else incomeColor
        var tooltipIndex by remember { mutableStateOf<Int?>(null) }
        val hasAnyData = barChartData.any { it.second > 0 }
        val isDarkChart = MaterialTheme.colorScheme.background.luminance() < 0.5f

        LiquidCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = LiquidSpace.PagePadding),
            material = LiquidMaterial.Glass,
            size = LiquidSize.Md,
            isDark = isDarkChart
        ) {
            if (!showPieChart.value) {
                if (hasAnyData) {
                    val chartScrollBoundary = remember {
                        object : NestedScrollConnection {
                            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
                                Offset(available.x, 0f)

                            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
                                Velocity(available.x, 0f)
                        }
                    }
                    Column {
                        AnimatedBarChart(
                            data = barChartData,
                            accentColor = accentColor,
                            onBarLongPress = { index -> tooltipIndex = index },
                            onBarRelease = { tooltipIndex = null },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                                .nestedScroll(chartScrollBoundary)
                                .horizontalScroll(rememberScrollState())
                        )
                        if (tooltipIndex != null && tooltipIndex!! < barChartData.size) {
                            val (label, value) = barChartData[tooltipIndex!!]
                            Spacer(modifier = Modifier.height(8.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.inverseSurface,
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            ) {
                                Text(
                                    text = "$label · $currencySymbol${FormatMoney(value)}",
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    color = MaterialTheme.colorScheme.inverseOnSurface,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(120.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "暂无记录",
                            style = LiquidType.Body,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                if (categoryTotals.isNotEmpty()) {
                    CategoryPieChart(
                        categoryTotals = categoryTotals,
                        currencySymbol = currencySymbol,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(120.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "暂无分类数据",
                            style = LiquidType.Body,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    item(key = "category_rank") {
        Spacer(modifier = Modifier.height(24.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = LiquidSpace.PagePadding),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "分类排行",
                style = LiquidType.BarTitle,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (categoryTotals.isNotEmpty()) {
                Text(
                    text = "共 ${categoryTotals.size} 类",
                    style = LiquidType.Caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))

        val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
        val palette = LiquidColors.of(isDark)
        LiquidCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = LiquidSpace.PagePadding),
            material = LiquidMaterial.Glass,
            size = LiquidSize.Md,
            isDark = isDark,
            contentPadding = 0.dp
        ) {
            if (categoryTotals.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "暂无记录",
                        style = LiquidType.Body,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                val accentColor = if (selectedType == TransactionType.EXPENSE) expenseColor else incomeColor
                val largestCategoryTotal = categoryTotals.maxOf { it.second }
                categoryTotals.forEachIndexed { index, (categoryName, total) ->
                    StatisticsCategoryRow(
                        categoryName = categoryName,
                        total = total,
                        totalAmount = totalAmount,
                        largestCategoryTotal = largestCategoryTotal,
                        transactionCount = categoryTransactionCounts[categoryName] ?: 0,
                        selectedType = selectedType,
                        accentColor = accentColor,
                        currencySymbol = currencySymbol,
                        categories = categories,
                        categoryToEdit = categoryToEdit,
                        onClick = {
                            navController.navigateSingle(
                                statisticsCategoryDetailRoute(
                                    categoryName = categoryName,
                                    type = selectedType,
                                    range = detailRange,
                                    filter = detailFilter,
                                )
                            )
                        },
                        isDark = isDark,
                    )
                    if (index != categoryTotals.lastIndex) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp)
                                .height(1.dp)
                                .background(palette.borderThin)
                        )
                    }
                }
            }
        }
    }
}

/**
 * 分类排行的一行：保留左滑编辑，但不再一行一张卡片，避免首屏被大量描边切碎。
 * 前景用与父卡相同的实色底覆盖，拖动时露出右端编辑按钮。
 */
@Composable
private fun StatisticsCategoryRow(
    categoryName: String,
    total: Double,
    totalAmount: Double,
    largestCategoryTotal: Double,
    transactionCount: Int,
    selectedType: TransactionType,
    accentColor: Color,
    currencySymbol: String,
    categories: List<Category>,
    categoryToEdit: MutableState<Category?>,
    onClick: () -> Unit,
    isDark: Boolean,
) {
    val percentage = if (totalAmount > 0) (total / totalAmount).toFloat() else 0f
    val barFraction = if (largestCategoryTotal > 0) {
        (total / largestCategoryTotal).toFloat().coerceIn(0f, 1f)
    } else 0f
    val category = categories.find { it.name == categoryName && it.type == selectedType }
    val displayColor = category?.color?.let {
        runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull()
    } ?: accentColor
    val palette = LiquidColors.of(isDark)

    val density = LocalDensity.current
    val menuWidth = 80.dp
    val menuWidthPx = with(density) { menuWidth.toPx() }
    var offsetX by remember(categoryName, selectedType) { mutableFloatStateOf(0f) }
    val draggableState = rememberDraggableState { delta ->
        offsetX = (offsetX + delta).coerceIn(-menuWidthPx, 0f)
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        // 背后的编辑按钮：只在左滑后露出。
        Box(modifier = Modifier.matchParentSize()) {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(menuWidth)
                    .fillMaxHeight()
                    .clickable {
                        offsetX = 0f
                        if (category != null) categoryToEdit.value = category
                    },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (category != null) {
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = "编辑分类",
                        tint = palette.brand,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("编辑", style = LiquidType.Chip, color = palette.brand)
                }
            }
        }

        Column(
            modifier = Modifier
                .offset { IntOffset(offsetX.roundToInt(), 0) }
                .fillMaxWidth()
                .background(palette.cardGlass)
                .draggable(
                    state = draggableState,
                    orientation = Orientation.Horizontal,
                    onDragStopped = {
                        val target = if (offsetX < -menuWidthPx / 2) -menuWidthPx else 0f
                        animate(
                            initialValue = offsetX,
                            targetValue = target,
                            animationSpec = MotionSprings.interactive()
                        ) { value, _ -> offsetX = value }
                    }
                )
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(displayColor.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(category?.icon ?: "📋", fontSize = 17.sp)
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = categoryName,
                    style = LiquidType.ListTitle,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "$currencySymbol${FormatMoney(total)}",
                    style = LiquidType.ListTitle.tabularNumbers(),
                    fontWeight = FontWeight.SemiBold,
                    color = accentColor,
                    maxLines = 1
                )
            }
            Spacer(modifier = Modifier.height(7.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(fraction = barFraction)
                        .clip(RoundedCornerShape(3.dp))
                        .background(displayColor)
                )
            }
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = "${String.format(Locale.getDefault(), "%.1f", percentage * 100)}% · $transactionCount 笔",
                style = LiquidType.Caption.tabularNumbers(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

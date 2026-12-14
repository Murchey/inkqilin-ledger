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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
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
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.LazyListScope

fun LazyListScope.StatisticsBodyItems(
    totalAmount: Double,
    selectedType: com.inkqilin.ledger.data.TransactionType,
    expenseColor: Color,
    incomeColor: Color,
    currencySymbol: String,
    categoryTotals: List<Pair<String, Double>>,
    /** 与 filteredTransactions 对应的分类笔数聚合，调用方一次性构建后下传 */
    categoryTransactionCounts: Map<String, Int>,
    barChartData: List<Pair<String, Double>>,
    previousTotal: Double,
    periodComparison: PeriodComparison,
    selectedPeriod: TimePeriod,
    monthStartDay: Int,
    periodRange: LongRange,
    startDate: Long,
    endDate: Long,
    categories: List<com.inkqilin.ledger.data.Category>,
    categoryToEdit: androidx.compose.runtime.MutableState<com.inkqilin.ledger.data.Category?>,
    aiAnalysisResult: com.inkqilin.ledger.service.AiAnalysisResult?,
    aiAnalysisFailed: Boolean,
    aiAnalysisLoading: Boolean,
    onRefreshAi: () -> Unit,
    filteredTransactions: List<com.inkqilin.ledger.data.Transaction>,
    navController: NavController,
    viewModel: TransactionViewModel,
    showPieChart: androidx.compose.runtime.MutableState<Boolean>,
    appMode: com.inkqilin.ledger.util.AppMode,
    subFiltered: List<com.inkqilin.ledger.data.Transaction>,
    monthlyBudget: Double,
    budgetExpense: Double,
) {
        item(key = "total_card") {
            Spacer(modifier = Modifier.height(24.dp))
            val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
            val totalInteractionSource = remember { MutableInteractionSource() }
            // 卡片容器统一走 LiquidCard(Glass, Md)：材质 / 圆角 / 内边距全部由组件内部决定
            LiquidCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = LiquidSpace.PagePadding)
                    .pressScale(totalInteractionSource),
                material = LiquidMaterial.Glass,
                size = LiquidSize.Md,
                isDark = isDark
            ) {
                Text(
                    text = selectedPeriod.label + "总" + if (selectedType == TransactionType.EXPENSE) "支出" else "收入",
                    style = LiquidType.Caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "$currencySymbol${com.inkqilin.ledger.util.FormatMoney(totalAmount)}",
                    style = LiquidType.DisplayM.tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "共 ${filteredTransactions.size} 笔记录",
                    style = LiquidType.Caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            Spacer(modifier = Modifier.height(12.dp))
            val isDarkComp = MaterialTheme.colorScheme.background.luminance() < 0.5f
            val compInteractionSource = remember { MutableInteractionSource() }
            LiquidCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = LiquidSpace.PagePadding)
                    .pressScale(compInteractionSource),
                material = LiquidMaterial.Glass,
                size = LiquidSize.Md,
                isDark = isDarkComp
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "环比上期",
                            style = LiquidType.CardTitle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            when (periodComparison) {
                                // 上期没有记录时百分比没有意义，只陈述事实，避免 +100% 这类误导数字。
                                PeriodComparison.NoPreviousData -> Text(
                                    text = "上期无记录",
                                    style = LiquidType.Caption,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                is PeriodComparison.Change -> {
                                    val changePercent = periodComparison.percent
                                    val isUp = changePercent >= 0
                                    Icon(
                                        imageVector = if (isUp) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = if (isUp) expenseColor else incomeColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "${if (isUp) "+" else ""}${String.format("%.1f", changePercent)}%",
                                        style = LiquidType.ListTitle.tabularNumbers(),
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isUp) expenseColor else incomeColor
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "上期 $currencySymbol${com.inkqilin.ledger.util.FormatMoney(previousTotal)}",
                                        style = LiquidType.Caption.tabularNumbers(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    val avgDailyExpense = remember(totalAmount, selectedPeriod, periodRange, startDate, endDate) {
                        val days = when (selectedPeriod) {
                            TimePeriod.WEEK -> 7
                            TimePeriod.MONTH -> {
                                val zone = java.time.ZoneId.systemDefault()
                                val first = java.time.Instant.ofEpochMilli(periodRange.first).atZone(zone).toLocalDate()
                                val last = java.time.Instant.ofEpochMilli(periodRange.last).atZone(zone).toLocalDate()
                                (java.time.temporal.ChronoUnit.DAYS.between(first, last) + 1).toInt()
                            }
                            TimePeriod.YEAR -> 365
                            TimePeriod.CUSTOM -> {
                                val diff = endDate - startDate
                                (diff / 86400000L).toInt().coerceAtLeast(1)
                            }
                        }
                        if (days > 0) totalAmount / days else 0.0
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (selectedType == TransactionType.EXPENSE) "日均支出" else "日均收入",
                            style = LiquidType.Caption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "$currencySymbol${com.inkqilin.ledger.util.FormatMoney(avgDailyExpense)}",
                            style = LiquidType.ListTitle.tabularNumbers(),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        if (barChartData.isNotEmpty()) {
            item(key = "chart_section") {
                Spacer(modifier = Modifier.height(16.dp))

                // Title + toggle buttons
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = LiquidSpace.PagePadding),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (showPieChart.value) "分类占比" else "趋势图",
                        style = LiquidType.BarTitle,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    // 趋势 / 占比 切换：与全站分段控件同款（玻璃外框 + 品牌 16% 选中块）
                    val chartIsDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                    val chartPalette = LiquidColors.of(chartIsDark)
                    LiquidCard(
                        material = LiquidMaterial.Glass,
                        size = LiquidSize.Sm,
                        isDark = chartIsDark,
                        contentPadding = 4.dp
                    ) {
                        Row(
                            modifier = Modifier,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(false to "趋势", true to "占比").forEach { (isPie, label) ->
                                val selected = showPieChart.value == isPie
                                Box(
                                    modifier = Modifier
                                        .width(52.dp)
                                        .clip(RoundedCornerShape(LiquidRadius.Xs))
                                        .background(
                                            if (selected) chartPalette.brand.copy(alpha = 0.16f)
                                            else Color.Transparent
                                        )
                                        .clickable { showPieChart.value = isPie }
                                        .padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = LiquidType.Chip,
                                        color = if (selected) chartPalette.brand
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))

                val accentColor = if (selectedType == TransactionType.EXPENSE) expenseColor else incomeColor
                var tooltipIndex by remember { mutableStateOf<Int?>(null) }
                val hasAnyData = barChartData.any { it.second > 0 }

                val isDarkChart = MaterialTheme.colorScheme.background.luminance() < 0.5f
                val chartInteractionSource = remember { MutableInteractionSource() }
                LiquidCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = LiquidSpace.PagePadding)
                        .pressScale(chartInteractionSource),
                    material = LiquidMaterial.Glass,
                    size = LiquidSize.Md,
                    isDark = isDarkChart
                ) {
                    if (!showPieChart.value) {
                        // Bar chart mode
                        if (hasAnyData) {
                            Column {
                                AnimatedBarChart(
                                    data = barChartData,
                                    accentColor = accentColor,
                                    onBarLongPress = { index -> tooltipIndex = index },
                                    onBarRelease = { tooltipIndex = null },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(200.dp)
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
                                            text = "$label · $currencySymbol${com.inkqilin.ledger.util.FormatMoney(value)}",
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
                                    text = "暂无数据",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        // Pie chart mode
                        if (categoryTotals.isNotEmpty()) {
                            CategoryPieChart(
                                categoryTotals = categoryTotals,
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            Box(
                                modifier = Modifier.fillMaxWidth().height(120.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "暂无数据",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        if (appMode == AppMode.SMART) {
            item(key = "score_card") {
                Spacer(modifier = Modifier.height(16.dp))
                if (aiAnalysisResult != null) {
                    AiFinancialScoreCard(
                        result = aiAnalysisResult!!,
                        isFailed = false
                    )
                } else if (aiAnalysisFailed) {
                    AiFinancialScoreCard(
                        result = null,
                        isFailed = true
                    )
                } else {
                    FinancialScoreCard(
                        income = subFiltered.filter { it.type == TransactionType.INCOME }.sumOf { it.amount },
                        expense = subFiltered.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount },
                        transactions = subFiltered,
                        monthlyBudget = monthlyBudget,
                        budgetExpense = budgetExpense
                    )
                }
            }
        }

        item(key = "category_rank_title") {
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = "分类排行",
                style = LiquidType.BarTitle,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = LiquidSpace.PagePadding)
            )
            Spacer(modifier = Modifier.height(12.dp))
        }

        if (categoryTotals.isEmpty()) {
            item(key = "category_empty") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "暂无数据",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            val largestCategoryTotal = categoryTotals.maxOf { it.second }
            items(categoryTotals, key = { "cat_${selectedType.name}_${it.first}" }) { (categoryName, total) ->
                val percentage = if (totalAmount > 0) (total / totalAmount).toFloat() else 0f
                val barFraction = if (largestCategoryTotal > 0) {
                    (total / largestCategoryTotal).toFloat().coerceIn(0f, 1f)
                } else 0f
                val accentColor = if (selectedType == TransactionType.EXPENSE) expenseColor else incomeColor
                val category = categories.find { it.name == categoryName && it.type == selectedType }
                val displayColor = category?.color?.let { runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull() } ?: accentColor

                val density = LocalDensity.current
                val menuWidth = 80.dp
                val menuWidthPx = with(density) { menuWidth.toPx() }
                var offsetX by remember(categoryName, selectedType) { mutableFloatStateOf(0f) }
                val draggableState = rememberDraggableState { delta ->
                    val newOffset = (offsetX + delta).coerceIn(-menuWidthPx, 0f)
                    offsetX = newOffset
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = LiquidSpace.PagePadding, vertical = 2.dp)
                        .clip(RoundedCornerShape(LiquidRadius.Sm))
                ) {
                    // 滑动展示的编辑按钮
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .width(menuWidth)
                            .fillMaxHeight()
                            .clickable {
                                offsetX = 0f
                                categoryToEdit.value = category
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit", tint = MaterialTheme.colorScheme.primary)
                            Text("编辑", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }

                    // 前景内容
                    val cardInteractionSource = remember { MutableInteractionSource() }
                    LiquidCard(
                        modifier = Modifier
                            .offset { IntOffset(offsetX.roundToInt(), 0) }
                            .fillMaxWidth()
                            .pressScale(cardInteractionSource) // iOS-style interactive feedback
                            .draggable(
                                state = draggableState,
                                orientation = Orientation.Horizontal,
                                onDragStopped = {
                                    val target = if (offsetX < -menuWidthPx / 2) -menuWidthPx else 0f
                                    animate(
                                        initialValue = offsetX,
                                        targetValue = target,
                                        animationSpec = MotionSprings.interactive() // iOS-like bouncy menu snap
                                    ) { value, _ -> offsetX = value }
                                }
                            )
                            .clickable(
                                interactionSource = cardInteractionSource,
                                indication = null
                            ) {
                                val dateRange = getDateRangeForPeriod(selectedPeriod, startDate, endDate, monthStartDay)
                                navController.navigateSingle("category_transactions/$categoryName/${selectedType.name}?startDate=${dateRange.first}&endDate=${dateRange.second}")
                            },
                        material = LiquidMaterial.Glass,
                        size = LiquidSize.Sm,
                        contentPadding = 10.dp,
                        isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                    ) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                    Text(category?.icon ?: "📋", modifier = Modifier.padding(end = 8.dp))
                                    Text(
                                        text = categoryName,
                                        style = LiquidType.ListTitle,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "$currencySymbol${com.inkqilin.ledger.util.FormatMoney(total)}",
                                    style = LiquidType.ListTitle.tabularNumbers(),
                                    fontWeight = FontWeight.SemiBold,
                                    color = accentColor
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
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
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${String.format("%.1f", percentage * 100)}% · ${categoryTransactionCounts[categoryName] ?: 0} 笔",
                                style = LiquidType.Caption.tabularNumbers(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
}

@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@file:Suppress("AssignedValueIsNeverRead")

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


@Composable
fun StatisticsScreen(viewModel: TransactionViewModel, navController: NavController, isActive: Boolean = true) {
    val transactions by viewModel.allTransactions.collectAsState()
    val categories by viewModel.allCategories.collectAsState()
    val incomeColorHex by viewModel.incomeColor.collectAsState()
    val expenseColorHex by viewModel.expenseColor.collectAsState()
    val incomeColor = Color(incomeColorHex.toColorInt())
    val expenseColor = Color(expenseColorHex.toColorInt())
    val multiCurrencyEnabled by viewModel.multiCurrencyEnabled.collectAsState()
    val allAssets by viewModel.allAssets.collectAsState()
    val defaultAsset = allAssets.firstOrNull { it.isDefault }
    val appMode by viewModel.appMode.collectAsState()
    val monthlyBudget by viewModel.monthlyBudget.collectAsState()
    val aiAnalysisResult by viewModel.aiAnalysisResult.collectAsState()
    val aiAnalysisFailed by viewModel.aiAnalysisFailed.collectAsState()
    val aiAnalysisLoading by viewModel.aiAnalysisLoading.collectAsState()
    val bodyShowPieChart = remember { mutableStateOf(false) }
    val bodyCategoryToEdit = remember { mutableStateOf<com.inkqilin.ledger.data.Category?>(null) }
    val allUserAssets by viewModel.allUserAssets.collectAsState()
    val userAssetTotalValue by viewModel.userAssetTotalValue.collectAsState()
    val allAssetFlows by viewModel.allAssetFlows.collectAsState()
    val dataLoaded by viewModel.dataLoaded.collectAsState()

    var selectedType by rememberSaveable { mutableStateOf(TransactionType.EXPENSE) }
    var selectedPeriod by rememberSaveable { mutableStateOf(TimePeriod.MONTH) }
    // 子筛选：年→月(1-12)、月→周(1-5)、周→上周/本周
    var selectedSubFilter by rememberSaveable { mutableStateOf<Int?>(null) }
    var selectedWeekOffset by rememberSaveable { mutableStateOf<Int?>(null) } // 0=本周, -1=上周
    var showSubFilterBar by rememberSaveable { mutableStateOf(false) }
    var selectedCurrencyCode by rememberSaveable { mutableStateOf<String?>(null) }
    
    var categoryToEdit by remember { mutableStateOf<Category?>(null) }
    
    var startDate by rememberSaveable { mutableStateOf(
        Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0) }.timeInMillis
    ) }
    var endDate by rememberSaveable { mutableStateOf(System.currentTimeMillis()) }
    
    var showStartDatePicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }
    var showPieChart by rememberSaveable { mutableStateOf(false) }
    val statisticsListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }

    BackHandler(enabled = isActive && showSubFilterBar) {
        showSubFilterBar = false
        selectedSubFilter = null
        selectedWeekOffset = null
    }

    // 非当前页只保留占位内容，避免 Pager 过渡期间执行全量统计计算。
    if (!isActive) {
        StatisticsLoadingSkeleton()
        return
    }

    if (showStartDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = startDate)
        AppleDatePickerDialog(
            onDismissRequest = { showStartDatePicker = false },
            state = datePickerState,
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { startDate = it }
                    showStartDatePicker = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showStartDatePicker = false }) { Text("取消") }
            }
        )
    }

    if (showEndDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = endDate)
        AppleDatePickerDialog(
            onDismissRequest = { showEndDatePicker = false },
            state = datePickerState,
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { endDate = it }
                    showEndDatePicker = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showEndDatePicker = false }) { Text("取消") }
            }
        )
    }

    // 数据库首帧未就绪：只渲染骨架，下面的区间聚合、分类排行与图表全部后移一帧，
    // 避免「空列表闪断 → 满列表重建」的重复渲染。
    if (!dataLoaded) {
        StatisticsLoadingSkeleton()
        return
    }

    val filteredByPeriod = remember(transactions, selectedPeriod, startDate, endDate) {
        if (selectedPeriod == TimePeriod.CUSTOM) {
            val effectiveEnd = endDate + 86400000L - 1
            transactions.filter { it.date in startDate..effectiveEnd }
        } else {
            filterByPeriod(transactions, selectedPeriod, Calendar.getInstance())
        }
    }

    // ── 计算当前时间段的起止毫秒 ──
    val (periodStartMs, periodEndMs) = remember(selectedPeriod, startDate, endDate) {
        when (selectedPeriod) {
            TimePeriod.WEEK -> {
                val c = Calendar.getInstance().apply {
                    set(Calendar.DAY_OF_WEEK, firstDayOfWeek)
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }
                c.timeInMillis to (c.timeInMillis + 7 * 86400000L - 1)
            }
            TimePeriod.MONTH -> {
                val c = Calendar.getInstance().apply {
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }
                val end = Calendar.getInstance().apply {
                    add(Calendar.MONTH, 1)
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }.timeInMillis - 1
                c.timeInMillis to end
            }
            TimePeriod.YEAR -> {
                val c = Calendar.getInstance().apply {
                    set(Calendar.MONTH, Calendar.JANUARY)
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }
                val end = Calendar.getInstance().apply {
                    set(Calendar.MONTH, Calendar.JANUARY)
                    add(Calendar.YEAR, 1)
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }.timeInMillis - 1
                c.timeInMillis to end
            }
            TimePeriod.CUSTOM -> startDate to (endDate + 86400000L - 1)
        }
    }

    // ── 时间段内资产价值变动 ──
    val (assetValueChange, assetChangePercent, assetPeriodEndValue) = remember(
        allAssetFlows, allUserAssets, periodStartMs, periodEndMs, userAssetTotalValue
    ) {
        val currentValueByAsset = allUserAssets.associate { it.id to it.currentValue }
        val latestFlowByAsset = mutableMapOf<Long, AssetFlow>()
        var netChange = 0.0

        allAssetFlows
            .sortedBy { it.date }
            .groupBy { it.date }
            .forEach { (date, flowsAtDate) ->
                if (date in periodStartMs..periodEndMs) {
                    flowsAtDate.forEach { flow ->
                        netChange += when (flow.flowType) {
                            AssetFlowType.INCREASE -> flow.amount
                            AssetFlowType.DECREASE -> -flow.amount
                            AssetFlowType.REVALUATION -> {
                                val previousValue = latestFlowByAsset[flow.assetId]?.newValue
                                    ?: currentValueByAsset[flow.assetId]
                                    ?: 0.0
                                flow.newValue - previousValue
                            }
                        }
                    }
                }
                flowsAtDate.groupBy { it.assetId }.forEach { (assetId, sameAssetFlows) ->
                    latestFlowByAsset[assetId] = sameAssetFlows.first()
                }
            }

        val endValue = userAssetTotalValue
        val startValue = endValue - netChange
        val percent = if (startValue != 0.0) (netChange / startValue * 100) else 0.0
        Triple(netChange, percent, endValue)
    }

    // 切换时间段时重置子筛选；仅在用户真正切换时段时触发，
    // 避免从子页返回 / 页面重组时把已恢复的筛选清掉
    var lastAppliedPeriod by rememberSaveable { mutableStateOf(selectedPeriod) }
    LaunchedEffect(selectedPeriod) {
        if (selectedPeriod != lastAppliedPeriod) {
            selectedSubFilter = null
            selectedWeekOffset = null
            lastAppliedPeriod = selectedPeriod
        }
    }

    // ── 子筛选数据 ──
    val subFiltered = remember(filteredByPeriod, selectedPeriod, selectedSubFilter, selectedWeekOffset) {
        val now = Calendar.getInstance()
        when {
            // 本年 → 选择某月
            selectedPeriod == TimePeriod.YEAR && selectedSubFilter != null -> {
                val month = selectedSubFilter!!
                val start = Calendar.getInstance().apply {
                    set(Calendar.MONTH, month - 1); set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                val end = Calendar.getInstance().apply {
                    set(Calendar.MONTH, month); set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                filteredByPeriod.filter { it.date in start until end }
            }
            // 本月 → 选择某周
            selectedPeriod == TimePeriod.MONTH && selectedSubFilter != null -> {
                val weekNum = selectedSubFilter!! // 1-based
                val monthStart = Calendar.getInstance().apply {
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }
                val weekStart = Calendar.getInstance().apply {
                    time = monthStart.time
                    add(Calendar.DAY_OF_MONTH, (weekNum - 1) * 7)
                }
                val daysInMonth = now.getActualMaximum(Calendar.DAY_OF_MONTH)
                val weekEnd = Calendar.getInstance().apply {
                    time = monthStart.time
                    add(Calendar.DAY_OF_MONTH, minOf(weekNum * 7, daysInMonth))
                }
                filteredByPeriod.filter { it.date in weekStart.timeInMillis until weekEnd.timeInMillis }
            }
            // 本周 → 上周/本周
            selectedPeriod == TimePeriod.WEEK && selectedWeekOffset != null -> {
                val offset = selectedWeekOffset!! // -1=上周, 0=本周
                val weekStart = Calendar.getInstance().apply {
                    set(Calendar.DAY_OF_WEEK, firstDayOfWeek)
                    add(Calendar.DAY_OF_YEAR, offset * 7)
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                val weekEnd = weekStart + 7 * 86400000L
                filteredByPeriod.filter { it.date in weekStart until weekEnd }
            }
            else -> filteredByPeriod
        }
    }

    val effectiveCurrencyCode = if (multiCurrencyEnabled) {
        selectedCurrencyCode ?: defaultAsset?.code
    } else {
        defaultAsset?.code ?: "CNY"
    }

    val currencySymbol = if (multiCurrencyEnabled) {
        allAssets.firstOrNull { it.code == effectiveCurrencyCode }?.symbol ?: defaultAsset?.symbol ?: "¥"
    } else {
        defaultAsset?.symbol ?: "¥"
    }

    val filteredByCurrency = remember(subFiltered, effectiveCurrencyCode) {
        if (effectiveCurrencyCode != null) subFiltered.filter { it.currency == effectiveCurrencyCode }
        else subFiltered
    }
    // 月预算只适用于当前整月和默认币种，周、年及自定义范围不参与预算评分。
    val defaultBudgetCurrency = defaultAsset?.code?.trim()?.takeIf { it.isNotBlank() } ?: "CNY"
    val scoreBudget = if (selectedPeriod == TimePeriod.MONTH && selectedSubFilter == null &&
        selectedWeekOffset == null && effectiveCurrencyCode != null &&
        effectiveCurrencyCode.trim().equals(defaultBudgetCurrency, ignoreCase = true)
    ) monthlyBudget else 0.0
    val budgetMonth = CurrentBudgetMonth()
    val scoreBudgetExpense = remember(transactions, budgetMonth, defaultBudgetCurrency, scoreBudget > 0.0) {
        if (scoreBudget > 0.0) {
            BuildBudgetMonthExpense(transactions, budgetMonth.year, budgetMonth.monthIndex, defaultBudgetCurrency)
        } else {
            0.0
        }
    }

    val filteredTransactions = remember(filteredByCurrency, selectedType) {
        filteredByCurrency.filter { it.type == selectedType }
    }
    val totalAmount = remember(filteredTransactions) { filteredTransactions.sumOf { it.amount } }
    val categoryTotals = remember(filteredTransactions) {
        filteredTransactions.groupBy { it.category }
            .mapValues { it.value.sumOf { t -> t.amount } }
            .toList()
            .sortedByDescending { it.second }
    }
    // 分类笔数：一次遍历聚合，避免分类排行每个条目再对全量事务做一次 O(N) 计数
    val categoryTransactionCounts = remember(filteredTransactions) {
        BuildCategoryTransactionCounts(filteredTransactions)
    }

    val previousPeriodTransactions = remember(transactions, selectedPeriod, effectiveCurrencyCode, startDate, endDate) {
        val prevRange = when (selectedPeriod) {
            TimePeriod.WEEK -> {
                val c = Calendar.getInstance().apply {
                    add(Calendar.WEEK_OF_YEAR, -1)
                    set(Calendar.DAY_OF_WEEK, firstDayOfWeek)
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }
                c.timeInMillis to (c.timeInMillis + 7 * 86400000L)
            }
            TimePeriod.MONTH -> {
                val c = Calendar.getInstance().apply {
                    add(Calendar.MONTH, -1)
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }
                val end = Calendar.getInstance().apply {
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                c.timeInMillis to end
            }
            TimePeriod.YEAR -> {
                val c = Calendar.getInstance().apply {
                    add(Calendar.YEAR, -1)
                    set(Calendar.MONTH, Calendar.JANUARY); set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }
                val end = Calendar.getInstance().apply {
                    set(Calendar.MONTH, Calendar.JANUARY); set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                c.timeInMillis to end
            }
            TimePeriod.CUSTOM -> startDate to endDate
        }
        buildList {
            transactions.forEach { transaction ->
                if (transaction.date !in prevRange.first..prevRange.second) return@forEach
                if (effectiveCurrencyCode != null && transaction.currency != effectiveCurrencyCode) return@forEach
                if (transaction.type == selectedType) add(transaction)
            }
        }
    }

    val previousTotal = previousPeriodTransactions.sumOf { it.amount }
    val changePercent = if (previousTotal > 0) ((totalAmount - previousTotal) / previousTotal * 100) else if (totalAmount > 0) 100.0 else 0.0

    val barChartData = remember(subFiltered, selectedPeriod, selectedType, selectedCurrencyCode, multiCurrencyEnabled, effectiveCurrencyCode, selectedSubFilter, selectedWeekOffset) {
        val currencyFilter: (Transaction) -> Boolean = { t ->
            effectiveCurrencyCode == null || t.currency == effectiveCurrencyCode
        }
        val groups = mutableListOf<Pair<String, Double>>()
        val isSubFiltered = selectedSubFilter != null || selectedWeekOffset != null
        val chartTransactions = if (isSubFiltered) subFiltered else filteredByPeriod
        val amountByDay = mutableMapOf<Int, Double>()
        val amountByMonth = mutableMapOf<Int, Double>()
        val transactionCalendar = Calendar.getInstance()
        chartTransactions.forEach { transaction ->
            if (transaction.type == selectedType && currencyFilter(transaction)) {
                transactionCalendar.timeInMillis = transaction.date
                val dayKey = transactionCalendar.get(Calendar.YEAR) * 1000 +
                    transactionCalendar.get(Calendar.DAY_OF_YEAR)
                val monthKey = transactionCalendar.get(Calendar.YEAR) * 100 +
                    transactionCalendar.get(Calendar.MONTH)
                amountByDay[dayKey] = (amountByDay[dayKey] ?: 0.0) + transaction.amount
                amountByMonth[monthKey] = (amountByMonth[monthKey] ?: 0.0) + transaction.amount
            }
        }

        fun amountForDay(start: Long): Double {
            transactionCalendar.timeInMillis = start
            val dayKey = transactionCalendar.get(Calendar.YEAR) * 1000 +
                transactionCalendar.get(Calendar.DAY_OF_YEAR)
            return amountByDay[dayKey] ?: 0.0
        }

        fun amountForMonth(year: Int, month: Int): Double {
            return amountByMonth[year * 100 + month] ?: 0.0
        }

        when {
            // 本年 + 子筛选某月 → 该月每日
            selectedSubFilter != null && selectedPeriod == TimePeriod.YEAR -> {
                val month = selectedSubFilter!!
                val cal = Calendar.getInstance()
                cal.set(Calendar.MONTH, month - 1)
                val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                for (day in 1..daysInMonth) {
                    val c = Calendar.getInstance().apply {
                        set(Calendar.MONTH, month - 1)
                        set(Calendar.DAY_OF_MONTH, day)
                        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                    }
                    val start = c.timeInMillis
                    val sum = amountForDay(start)
                    groups.add("$day" to sum)
                }
            }
            // 本月 + 子筛选某周 / 本周 + 子筛选 → 该周每日
            isSubFiltered && (selectedPeriod == TimePeriod.MONTH || selectedPeriod == TimePeriod.WEEK) -> {
                val dayNames = listOf("日", "一", "二", "三", "四", "五", "六")
                // 取 subFiltered 中最早的交易日期所在周的周一
                val firstDate = subFiltered.map { it.date }.minOrNull() ?: System.currentTimeMillis()
                val weekStart = Calendar.getInstance().apply {
                    timeInMillis = firstDate
                    set(Calendar.DAY_OF_WEEK, firstDayOfWeek)
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }
                val startMs = weekStart.timeInMillis
                for (i in 0..6) {
                    val start = startMs + i * 86400000L
                    val sum = amountForDay(start)
                    val dayOfWeek = Calendar.getInstance().apply { timeInMillis = start }.get(Calendar.DAY_OF_WEEK)
                    val dayIdx = if (dayOfWeek == Calendar.SUNDAY) 0 else dayOfWeek - Calendar.SUNDAY
                    groups.add(dayNames[dayIdx] to sum)
                }
            }
            // 无子筛选时使用原有的完整数据
            !isSubFiltered -> when (selectedPeriod) {
                TimePeriod.WEEK -> {
                val dayNames = listOf("日", "一", "二", "三", "四", "五", "六")
                val c = Calendar.getInstance().apply {
                    set(Calendar.DAY_OF_WEEK, firstDayOfWeek)
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }
                for (i in 0..6) {
                    val start = c.timeInMillis
                    val sum = amountForDay(start)
                    groups.add(dayNames[i] to sum)
                    c.add(Calendar.DAY_OF_YEAR, 1)
                }
            }
            TimePeriod.MONTH -> {
                val cal = Calendar.getInstance()
                val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                for (day in 1..daysInMonth) {
                    val c = Calendar.getInstance().apply {
                        set(Calendar.DAY_OF_MONTH, day)
                        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                    }
                    val start = c.timeInMillis
                    val sum = amountForDay(start)
                    groups.add("$day" to sum)
                }
            }
            TimePeriod.YEAR -> {
                for (month in 1..12) {
                    val c = Calendar.getInstance().apply {
                        set(Calendar.MONTH, month - 1); set(Calendar.DAY_OF_MONTH, 1)
                        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                    }
                    val sum = amountForMonth(c.get(Calendar.YEAR), month - 1)
                    c.set(Calendar.MONTH, month)
                    groups.add("${month}月" to sum)
                }
            }
            TimePeriod.CUSTOM -> {
                val sdf = SimpleDateFormat("MM/dd", Locale.getDefault())
                val cal = Calendar.getInstance()
                cal.timeInMillis = startDate
                cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
                while (cal.timeInMillis <= endDate) {
                    val start = cal.timeInMillis
                    val sum = amountForDay(start)
                    groups.add(sdf.format(Date(start)) to sum)
                    cal.add(Calendar.DAY_OF_YEAR, 1)
                }
            }
        }
        }
        groups
    }

    val safeAreaBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyColumn(
        state = statisticsListState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = maxOf(safeAreaBottom, LocalBottomOverlayHeight.current) + 16.dp)
    ) {
        item(key = "period_tabs") {
            // 区间分段控件：LiquidCard(Glass, Sm) 作外框，内部四个选项等分；
            // 选中块为品牌色 16% 底 + Xs 圆角，文字品牌色 SemiBold。onClick 与文案保持不变。
            val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
            val palette = LiquidColors.of(isDark)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = LiquidSpace.PagePadding, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidCard(
                    modifier = Modifier.weight(1f),
                    material = LiquidMaterial.Glass,
                    size = LiquidSize.Sm,
                    contentPadding = 4.dp,
                    isDark = isDark
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        TimePeriod.entries.forEach { period ->
                            val selected = selectedPeriod == period
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(LiquidRadius.Xs))
                                    .background(
                                        if (selected) palette.brand.copy(alpha = 0.16f)
                                        else Color.Transparent
                                    )
                                    .clickable { selectedPeriod = period }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = period.label,
                                    style = LiquidType.CardTitle,
                                    color = if (selected) palette.brand
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (selected) FontWeight.SemiBold
                                    else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
                IconButton(
                    onClick = {
                        showSubFilterBar = !showSubFilterBar
                        if (!showSubFilterBar) {
                            selectedSubFilter = null
                            selectedWeekOffset = null
                        }
                    }
                ) {
                    Icon(
                        FilterListIcon,
                        contentDescription = "筛选",
                        tint = if (showSubFilterBar) MaterialTheme.colorScheme.primary
                               else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // ── 子筛选 Bar ──
        item(key = "sub_filter_bar") {
            AnimatedVisibility(
                visible = selectedPeriod != TimePeriod.CUSTOM && showSubFilterBar,
                enter = expandVertically(
                    animationSpec = tween(MotionDurations.FAST)
                ) + fadeIn(animationSpec = tween(MotionDurations.FAST)),
                exit = shrinkVertically(
                    animationSpec = tween(MotionDurations.FAST)
                ) + fadeOut()
            ) {
                Column {
                    Spacer(modifier = Modifier.height(12.dp))
                    val subOptions = when (selectedPeriod) {
                        TimePeriod.YEAR -> (1..12).map { "${it}月" }
                        TimePeriod.MONTH -> {
                            val daysInMonth = Calendar.getInstance().getActualMaximum(Calendar.DAY_OF_MONTH)
                            (1..((daysInMonth + 6) / 7)).map { "第${it}周" }
                        }
                        TimePeriod.WEEK -> listOf("上周", "本周")
                        TimePeriod.CUSTOM -> emptyList()
                    }
                    if (subOptions.isNotEmpty()) {
                        // 子筛选分段控件：与区间条同一套 LiquidCard(Glass, Sm) 外框 + 品牌色 16% 选中块；
                        // 选项数量不定，保持横向滚动、按内容宽度排布。onClick 与文案保持不变。
                        val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                        val palette = LiquidColors.of(isDark)
                        LiquidCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = LiquidSpace.PagePadding),
                            material = LiquidMaterial.Glass,
                            size = LiquidSize.Sm,
                            contentPadding = 4.dp,
                            isDark = isDark
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                subOptions.forEachIndexed { index, label ->
                                    val isSelected = when (selectedPeriod) {
                                        TimePeriod.YEAR -> selectedSubFilter == index + 1
                                        TimePeriod.MONTH -> selectedSubFilter == index + 1
                                        TimePeriod.WEEK -> selectedWeekOffset == (index - 1)
                                        else -> false
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(LiquidRadius.Xs))
                                            .background(
                                                if (isSelected) palette.brand.copy(alpha = 0.16f)
                                                else Color.Transparent
                                            )
                                            .clickable {
                                                when (selectedPeriod) {
                                                    TimePeriod.YEAR -> {
                                                        selectedSubFilter = if (isSelected) null else index + 1
                                                    }
                                                    TimePeriod.MONTH -> {
                                                        selectedSubFilter = if (isSelected) null else index + 1
                                                    }
                                                    TimePeriod.WEEK -> {
                                                        selectedWeekOffset = if (isSelected) null else (index - 1)
                                                    }
                                                    else -> {}
                                                }
                                            }
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            style = LiquidType.CardTitle,
                                            color = if (isSelected) palette.brand
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontWeight = if (isSelected) FontWeight.SemiBold
                                            else FontWeight.Normal
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (selectedPeriod == TimePeriod.CUSTOM) {
            item {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = LiquidSpace.PagePadding),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                    AssistChip(
                        onClick = { showStartDatePicker = true },
                        label = { Text(sdf.format(Date(startDate))) },
                        modifier = Modifier.weight(1f)
                    )
                    Text("至", style = MaterialTheme.typography.bodySmall)
                    AssistChip(
                        onClick = { showEndDatePicker = true },
                        label = { Text(sdf.format(Date(endDate))) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item(key = "type_toggle") {
            Spacer(modifier = Modifier.height(16.dp))
            // 收支切换：与区间条同一套分段样式，但选中色沿用设置里的自定义收支色
            // （本文件已 collect 的 viewModel.incomeColor / expenseColor），不写死颜色。
            val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
            LiquidCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = LiquidSpace.PagePadding),
                material = LiquidMaterial.Glass,
                size = LiquidSize.Sm,
                contentPadding = 4.dp,
                isDark = isDark
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(TransactionType.EXPENSE to "支出", TransactionType.INCOME to "收入").forEach { (type, label) ->
                        val selected = selectedType == type
                        val accentColor = if (type == TransactionType.EXPENSE) expenseColor else incomeColor
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(LiquidRadius.Xs))
                                .background(
                                    if (selected) accentColor.copy(alpha = 0.16f)
                                    else Color.Transparent
                                )
                                .clickable { selectedType = type }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = LiquidType.ListTitle,
                                color = if (selected) accentColor
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        }

        if (allUserAssets.isNotEmpty()) {
        StatisticsAssetSummaryItem(
            allUserAssets = allUserAssets,
            userAssetTotalValue = userAssetTotalValue,
            assetValueChange = assetValueChange,
            assetChangePercent = assetChangePercent,
            assetPeriodEndValue = assetPeriodEndValue,
            onNavigateAssets = { navController.navigateSingle("asset_management") },
            allAssetFlows = allAssetFlows,
            periodStartMs = periodStartMs,
            periodEndMs = periodEndMs,
        )
        }

        if (multiCurrencyEnabled && allAssets.size > 1) {
            item(key = "currency_filter") {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = LiquidSpace.PagePadding),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val currencyIsDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                    val currencyPalette = LiquidColors.of(currencyIsDark)
                    Text(
                        text = "币种：",
                        style = LiquidType.Caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    var currencyMenuExpanded by remember { mutableStateOf(false) }
                    Box {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(LiquidRadius.Xs))
                                .background(currencyPalette.brand.copy(alpha = 0.16f))
                                .clickable { currencyMenuExpanded = true }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val selectedAsset = allAssets.firstOrNull { it.code == selectedCurrencyCode }
                            Text(
                                text = selectedAsset?.name ?: (defaultAsset?.name ?: "全部"),
                                style = LiquidType.Chip,
                                color = currencyPalette.brand
                            )
                            Icon(
                                Icons.Default.ArrowDropDown,
                                contentDescription = null,
                                tint = currencyPalette.brand,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = currencyMenuExpanded,
                            onDismissRequest = { currencyMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("全部") },
                                onClick = {
                                    selectedCurrencyCode = null
                                    currencyMenuExpanded = false
                                }
                            )
                            allAssets.forEach { asset ->
                                DropdownMenuItem(
                                    text = { Text("${asset.name} (${asset.code})") },
                                    onClick = {
                                        selectedCurrencyCode = asset.code
                                        currencyMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        StatisticsBodyItems(
            totalAmount = totalAmount,
            selectedType = selectedType,
            expenseColor = expenseColor,
            incomeColor = incomeColor,
            currencySymbol = currencySymbol,
            categoryTotals = categoryTotals,
            categoryTransactionCounts = categoryTransactionCounts,
            barChartData = barChartData,
            previousTotal = previousTotal,
            changePercent = changePercent,
            selectedPeriod = selectedPeriod,
            startDate = startDate,
            endDate = endDate,
            categories = categories,
            categoryToEdit = bodyCategoryToEdit,
            aiAnalysisResult = aiAnalysisResult,
            aiAnalysisFailed = aiAnalysisFailed,
            aiAnalysisLoading = aiAnalysisLoading,
            onRefreshAi = { },
            filteredTransactions = filteredTransactions,
            navController = navController,
            viewModel = viewModel,
            showPieChart = bodyShowPieChart,
            appMode = appMode,
            subFiltered = filteredByCurrency,
            monthlyBudget = scoreBudget,
            budgetExpense = scoreBudgetExpense,
        )
    }

    categoryToEdit?.let { category ->
        CategoryEditDialog(
            category = category,
            type = category.type,
            onDismiss = { categoryToEdit = null },
            onConfirm = { name, icon, color ->
                viewModel.updateCategory(category.copy(name = name, icon = icon, color = color))
                categoryToEdit = null
            }
        )
    }
}

/**
 * 按分类聚合交易笔数，供「分类排行」条目展示使用。
 * 只做一次线性遍历，避免每个分类条目各自对全量列表再做一次 O(N) 计数。
 */
internal fun BuildCategoryTransactionCounts(
    transactions: List<Transaction>
): Map<String, Int> {
    val counts = HashMap<String, Int>()
    transactions.forEach { transaction ->
        counts[transaction.category] = (counts[transaction.category] ?: 0) + 1
    }
    return counts
}

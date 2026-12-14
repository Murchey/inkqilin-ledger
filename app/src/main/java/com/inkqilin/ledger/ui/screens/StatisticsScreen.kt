@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@file:Suppress("AssignedValueIsNeverRead")

package com.inkqilin.ledger.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler
import androidx.navigation.NavController
import androidx.core.graphics.toColorInt
import com.inkqilin.ledger.data.AssetFlow
import com.inkqilin.ledger.data.AssetFlowType
import com.inkqilin.ledger.data.BankAccountBalance
import com.inkqilin.ledger.data.Category
import com.inkqilin.ledger.data.CurrencyAsset
import com.inkqilin.ledger.data.Transaction
import com.inkqilin.ledger.data.TransactionType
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

/**
 * 统计页。
 *
 * 首屏只保留三件事：时间范围、账户范围、本期总额。币种、细分周/月、自定义日期
 * 都收进「筛选」展开区；分类排行合并成一张卡；资产与智能分析放到「更多统计」
 * 折叠区，需要时再展开。
 *
 * 所有金额、图表、分类排行和分类明细导航共用 [filterStatisticsTransactions]
 * 的同一份筛选结果，账户/币种/账期变化时不会出现「总额变了、图表没变」。
 */
@Composable
fun StatisticsScreen(viewModel: TransactionViewModel, navController: NavController, isActive: Boolean = true) {
    val monthStartDay by viewModel.monthStartDay.collectAsState()
    val transactions by viewModel.allTransactions.collectAsState()
    val categories by viewModel.allCategories.collectAsState()
    val incomeColorHex by viewModel.incomeColor.collectAsState()
    val expenseColorHex by viewModel.expenseColor.collectAsState()
    val incomeColor = Color(incomeColorHex.toColorInt())
    val expenseColor = Color(expenseColorHex.toColorInt())
    val multiCurrencyEnabled by viewModel.multiCurrencyEnabled.collectAsState()
    val allAssets by viewModel.allAssets.collectAsState()
    val defaultAsset = allAssets.firstOrNull { it.isDefault } ?: allAssets.firstOrNull()
    val bankAccounts by viewModel.bankAccounts.collectAsState()
    val appMode by viewModel.appMode.collectAsState()
    val bodyShowPieChart = remember { mutableStateOf(false) }
    val allUserAssets by viewModel.allUserAssets.collectAsState()
    val allAssetFlows by viewModel.allAssetFlows.collectAsState()
    val dataLoaded by viewModel.dataLoaded.collectAsState()

    var selectedType by rememberSaveable { mutableStateOf(TransactionType.EXPENSE) }
    var selectedPeriod by rememberSaveable { mutableStateOf(TimePeriod.MONTH) }
    // 子筛选：年→月(1-12)、月→账期内第几周、周→上周/本周
    var selectedSubFilter by rememberSaveable { mutableStateOf<Int?>(null) }
    var selectedWeekOffset by rememberSaveable { mutableStateOf<Int?>(null) } // 0=本周, -1=上周
    var showAdvancedFilters by rememberSaveable { mutableStateOf(false) }
    var accountScopeKey by rememberSaveable { mutableStateOf(StatisticsScopeAllKey) }
    var selectedCurrencyCode by rememberSaveable { mutableStateOf<String?>(null) }
    var showMoreStatistics by rememberSaveable { mutableStateOf(false) }

    val categoryToEdit = remember { mutableStateOf<Category?>(null) }

    var startDate by rememberSaveable { mutableStateOf(
        Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0) }.timeInMillis
    ) }
    var endDate by rememberSaveable { mutableStateOf(System.currentTimeMillis()) }

    var showStartDatePicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }
    val statisticsListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }

    BackHandler(enabled = isActive && showAdvancedFilters) {
        showAdvancedFilters = false
    }

    // 首次停稳后才构建统计内容；相邻页仍驻留时保留内容和计算缓存。
    var hasLoadedContent by remember { mutableStateOf(isActive) }
    LaunchedEffect(isActive) { if (isActive) hasLoadedContent = true }
    if (!isActive && !hasLoadedContent) {
        StatisticsLoadingSkeleton(isAnimating = false)
        return
    }

    if (showStartDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = statisticsLocalDateToPickerDate(startDate))
        AppleDatePickerDialog(
            onDismissRequest = { showStartDatePicker = false },
            state = datePickerState,
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { startDate = statisticsPickerDateToLocalStart(it) }
                    showStartDatePicker = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showStartDatePicker = false }) { Text("取消") }
            }
        )
    }

    if (showEndDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = statisticsLocalDateToPickerDate(endDate))
        AppleDatePickerDialog(
            onDismissRequest = { showEndDatePicker = false },
            state = datePickerState,
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { endDate = statisticsPickerDateToLocalStart(it) }
                    showEndDatePicker = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showEndDatePicker = false }) { Text("取消") }
            }
        )
    }

    if (!dataLoaded) {
        StatisticsLoadingSkeleton()
        return
    }

    // 切换时间段时重置子筛选；恢复页面时不清掉 rememberSaveable 的选择。
    var lastAppliedPeriod by rememberSaveable { mutableStateOf(selectedPeriod) }
    LaunchedEffect(selectedPeriod) {
        if (selectedPeriod != lastAppliedPeriod) {
            selectedSubFilter = null
            selectedWeekOffset = null
            lastAppliedPeriod = selectedPeriod
        }
        if (selectedPeriod == TimePeriod.CUSTOM) showAdvancedFilters = true
    }

    val resolvedScope = remember(accountScopeKey, bankAccounts) {
        resolveStatisticsAccountScope(accountScopeKey, bankAccounts)
    }
    val defaultCurrencyCode = defaultAsset?.code?.takeIf { it.isNotBlank() }
        ?: allAssets.firstOrNull()?.code?.takeIf { it.isNotBlank() }
        ?: "CNY"
    val validSelectedCurrency = remember(selectedCurrencyCode, allAssets) {
        selectedCurrencyCode?.takeIf { code -> allAssets.any { it.code == code } }
    }
    val effectiveCurrencyCode = remember(
        resolvedScope,
        bankAccounts,
        multiCurrencyEnabled,
        validSelectedCurrency,
        defaultCurrencyCode,
    ) {
        resolveStatisticsCurrencyCode(
            scope = resolvedScope,
            accounts = bankAccounts,
            multiCurrencyEnabled = multiCurrencyEnabled,
            selectedCurrencyCode = validSelectedCurrency,
            defaultCurrencyCode = defaultCurrencyCode,
        )
    }
    val currencySymbol = remember(effectiveCurrencyCode, allAssets) {
        statisticsCurrencySymbol(effectiveCurrencyCode, allAssets)
    }
    val scopeLabel = remember(resolvedScope, bankAccounts) {
        statisticsScopeLabel(resolvedScope, bankAccounts)
    }

    val periodRange = remember(selectedPeriod, startDate, endDate, monthStartDay) {
        statisticsPeriodRange(selectedPeriod, startDate, endDate, monthStartDay)
    }
    val effectiveRange = remember(selectedPeriod, periodRange, selectedSubFilter, selectedWeekOffset) {
        statisticsEffectiveRange(
            period = selectedPeriod,
            baseRange = periodRange,
            selectedSubFilter = selectedSubFilter,
            selectedWeekOffset = selectedWeekOffset,
        )
    }

    val subFilterActive = selectedSubFilter != null || selectedWeekOffset != null
    val previousRange = remember(selectedPeriod, effectiveRange, subFilterActive, monthStartDay) {
        previousStatisticsRange(
            period = selectedPeriod,
            effectiveRange = effectiveRange,
            subFilterActive = subFilterActive,
            monthStartDay = monthStartDay,
        )
    }

    // 唯一的统计筛选结果：区间 + 账户范围 + 币种 + 收支类型。
    val filteredTransactions = remember(
        transactions, effectiveRange, resolvedScope, effectiveCurrencyCode, selectedType
    ) {
        filterStatisticsTransactions(
            transactions = transactions,
            range = effectiveRange,
            scope = resolvedScope,
            currencyCode = effectiveCurrencyCode,
            type = selectedType,
        )
    }
    val previousTransactions = remember(
        transactions, previousRange, resolvedScope, effectiveCurrencyCode, selectedType
    ) {
        filterStatisticsTransactions(
            transactions = transactions,
            range = previousRange,
            scope = resolvedScope,
            currencyCode = effectiveCurrencyCode,
            type = selectedType,
        )
    }

    val totalAmount = remember(filteredTransactions) { filteredTransactions.sumOf { it.amount } }
    val previousTotal = remember(previousTransactions) { previousTransactions.sumOf { it.amount } }
    val periodComparison = ComparePeriods(totalAmount, previousTotal)
    val categoryTotals = remember(filteredTransactions) {
        filteredTransactions.groupBy { it.category }
            .mapValues { (_, items) -> items.sumOf { it.amount } }
            .toList()
            .sortedByDescending { it.second }
    }
    val categoryTransactionCounts = remember(filteredTransactions) {
        BuildCategoryTransactionCounts(filteredTransactions)
    }
    val chartMonthly = selectedPeriod == TimePeriod.YEAR && selectedSubFilter == null
    val barChartData = remember(filteredTransactions, selectedPeriod, effectiveRange, chartMonthly) {
        buildStatisticsChartData(filteredTransactions, selectedPeriod, effectiveRange, chartMonthly)
    }
    val dayCount = remember(effectiveRange) { statisticsRangeDayCount(effectiveRange) }
    val avgDaily = if (dayCount > 0) totalAmount / dayCount else 0.0

    val subOptions = remember(selectedPeriod, periodRange) {
        when (selectedPeriod) {
            TimePeriod.YEAR -> (1..12).map { "${it}月" }
            TimePeriod.MONTH -> {
                val weeks = (statisticsRangeDayCount(periodRange) + 6) / 7
                (1..weeks).map { "第${it}周" }
            }
            TimePeriod.WEEK -> listOf("上周", "本周")
            TimePeriod.CUSTOM -> emptyList()
        }
    }
    val selectedSubIndex = when (selectedPeriod) {
        TimePeriod.YEAR, TimePeriod.MONTH -> selectedSubFilter?.minus(1)
        TimePeriod.WEEK -> selectedWeekOffset?.plus(1)
        TimePeriod.CUSTOM -> null
    }?.takeIf { it in subOptions.indices }

    // 月份天数变化（如 2 月只有 4 个账期周）时清掉已不存在的细分选择，避免统计到半周。
    LaunchedEffect(selectedPeriod, subOptions.size) {
        if ((selectedSubFilter != null || selectedWeekOffset != null) && selectedSubIndex == null) {
            selectedSubFilter = null
            selectedWeekOffset = null
        }
    }

    // 资产统计只与统计币种联动，不按银行卡过滤（资产不是某个账户的账单）。
    val currencyAssets = remember(allUserAssets, effectiveCurrencyCode) {
        allUserAssets.filter { it.currency == effectiveCurrencyCode }
    }
    val currencyAssetIds = remember(currencyAssets) { currencyAssets.mapTo(HashSet()) { it.id } }
    val currencyAssetFlows = remember(allAssetFlows, currencyAssetIds) {
        if (currencyAssetIds.isEmpty()) emptyList() else allAssetFlows.filter { it.assetId in currencyAssetIds }
    }
    val currencyAssetTotal = remember(currencyAssets) { currencyAssets.sumOf { it.currentValue } }
    val (assetValueChange, assetChangePercent) = remember(
        currencyAssetFlows, currencyAssets, effectiveRange, currencyAssetTotal
    ) {
        val currentValueByAsset = currencyAssets.associate { it.id to it.currentValue }
        val latestFlowByAsset = mutableMapOf<Long, AssetFlow>()
        var netChange = 0.0
        currencyAssetFlows
            .sortedBy { it.date }
            .groupBy { it.date }
            .forEach { (date, flowsAtDate) ->
                if (date in effectiveRange) {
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
        val startValue = currencyAssetTotal - netChange
        val percent = if (startValue != 0.0) netChange / startValue * 100 else 0.0
        netChange to percent
    }

    val detailFilter = remember(resolvedScope, effectiveCurrencyCode) {
        StatisticsDetailFilter(
            currencyCode = effectiveCurrencyCode,
            bankAccountId = (resolvedScope as? StatisticsAccountScope.Account)?.id,
            unlinkedOnly = resolvedScope == StatisticsAccountScope.Unlinked,
        )
    }
    val hasRefinements = selectedSubFilter != null || selectedWeekOffset != null ||
        (resolvedScope !is StatisticsAccountScope.Account && multiCurrencyEnabled &&
            validSelectedCurrency != null && validSelectedCurrency != defaultCurrencyCode)

    val safeAreaBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Box(
        Modifier
            .fillMaxSize()
            .padding(bottom = maxOf(safeAreaBottom, LocalBottomOverlayHeight.current))
            .clipToBounds()
    ) {
        LazyColumn(
            state = statisticsListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            item(key = "statistics_controls") {
                Spacer(modifier = Modifier.height(8.dp))
                StatisticsControlsCard(
                    period = selectedPeriod,
                    onPeriodChange = { selectedPeriod = it },
                    showAdvanced = showAdvancedFilters,
                    onToggleAdvanced = { showAdvancedFilters = !showAdvancedFilters },
                    hasRefinements = hasRefinements,
                    accounts = bankAccounts,
                    scope = resolvedScope,
                    multiCurrencyEnabled = multiCurrencyEnabled,
                    onScopeSelected = { scope ->
                        accountScopeKey = statisticsAccountScopeKey(scope)
                        if (scope is StatisticsAccountScope.Account) {
                            bankAccounts.firstOrNull { it.account.id == scope.id }
                                ?.account?.currency
                                ?.takeIf { it.isNotBlank() }
                                ?.let { selectedCurrencyCode = it }
                        }
                    },
                    assets = allAssets,
                    currencyCode = effectiveCurrencyCode,
                    onCurrencySelected = { selectedCurrencyCode = it },
                    subOptions = subOptions,
                    selectedSubIndex = selectedSubIndex,
                    onSubSelected = { index ->
                        when (selectedPeriod) {
                            TimePeriod.YEAR, TimePeriod.MONTH -> {
                                selectedSubFilter = if (index == null) null else index + 1
                            }
                            TimePeriod.WEEK -> {
                                selectedWeekOffset = if (index == null) null else index - 1
                            }
                            TimePeriod.CUSTOM -> Unit
                        }
                    },
                    isCustomPeriod = selectedPeriod == TimePeriod.CUSTOM,
                    startDate = startDate,
                    endDate = endDate,
                    onPickStart = { showStartDatePicker = true },
                    onPickEnd = { showEndDatePicker = true },
                )
            }

            item(key = "statistics_hero") {
                Spacer(modifier = Modifier.height(12.dp))
                StatisticsHeroCard(
                    totalAmount = totalAmount,
                    selectedType = selectedType,
                    onTypeChange = { selectedType = it },
                    expenseColor = expenseColor,
                    incomeColor = incomeColor,
                    currencySymbol = currencySymbol,
                    periodLabel = if (selectedPeriod == TimePeriod.CUSTOM) {
                        "自定义"
                    } else {
                        selectedPeriod.label
                    },
                    scopeLabel = scopeLabel,
                    currencyCode = effectiveCurrencyCode,
                    recordCount = filteredTransactions.size,
                    avgDaily = avgDaily,
                    comparison = periodComparison,
                    previousTotal = previousTotal,
                )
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
                categories = categories,
                categoryToEdit = categoryToEdit,
                navController = navController,
                showPieChart = bodyShowPieChart,
                selectedPeriod = selectedPeriod,
                detailRange = effectiveRange,
                detailFilter = detailFilter,
            )

            if (allUserAssets.isNotEmpty() || appMode == AppMode.SMART) {
                item(key = "more_statistics") {
                    Spacer(modifier = Modifier.height(24.dp))
                    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                    val palette = LiquidColors.of(isDark)
                    LiquidCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = LiquidSpace.PagePadding),
                        material = LiquidMaterial.Glass,
                        size = LiquidSize.Sm,
                        isDark = isDark,
                        onClick = { showMoreStatistics = !showMoreStatistics }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "资产与智能分析",
                                    style = LiquidType.CardTitle,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (currencyAssets.isNotEmpty()) {
                                        "资产变动、AI 解读 · $effectiveCurrencyCode"
                                    } else if (allUserAssets.isNotEmpty()) {
                                        "当前币种 $effectiveCurrencyCode 下暂无资产"
                                    } else {
                                        "AI 解读"
                                    },
                                    style = LiquidType.Caption,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = if (showMoreStatistics) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = if (showMoreStatistics) "收起" else "展开",
                                tint = palette.brand
                            )
                        }
                    }
                    AnimatedVisibility(
                        visible = showMoreStatistics,
                        enter = expandVertically(animationSpec = tween(MotionDurations.FAST)) + fadeIn(),
                        exit = shrinkVertically(animationSpec = tween(MotionDurations.FAST)) + fadeOut()
                    ) {
                        Column {
                            if (currencyAssets.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(12.dp))
                                StatisticsAssetSummaryCard(
                                    allUserAssets = currencyAssets,
                                    userAssetTotalValue = currencyAssetTotal,
                                    assetValueChange = assetValueChange,
                                    assetChangePercent = assetChangePercent,
                                    assetPeriodEndValue = currencyAssetTotal,
                                    onNavigateAssets = { navController.navigateSingle("asset_management") },
                                    allAssetFlows = currencyAssetFlows,
                                    periodStartMs = effectiveRange.first,
                                    periodEndMs = effectiveRange.last,
                                    currencyCode = effectiveCurrencyCode,
                                    currencySymbol = currencySymbol,
                                    modifier = Modifier.padding(horizontal = LiquidSpace.PagePadding),
                                )
                            } else if (allUserAssets.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(12.dp))
                                LiquidCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = LiquidSpace.PagePadding),
                                    material = LiquidMaterial.Glass,
                                    size = LiquidSize.Sm,
                                    isDark = isDark,
                                    onClick = { navController.navigateSingle("asset_management") }
                                ) {
                                    Text(
                                        text = "资产统计",
                                        style = LiquidType.CardTitle,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = "当前统计币种下没有资产，点击查看资产管理",
                                        style = LiquidType.Caption,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (appMode == AppMode.SMART) {
                                Spacer(modifier = Modifier.height(12.dp))
                                LiquidCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = LiquidSpace.PagePadding),
                                    material = LiquidMaterial.Glass,
                                    size = LiquidSize.Sm,
                                    isDark = isDark,
                                    onClick = { navController.navigateSingle("smart_analysis") }
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "智能分析",
                                                style = LiquidType.CardTitle,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "查看收支汇总与消费提示",
                                                style = LiquidType.Caption,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = "打开",
                                            style = LiquidType.Chip,
                                            color = palette.brand
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    categoryToEdit.value?.let { category ->
        CategoryEditDialog(
            category = category,
            type = category.type,
            onDismiss = { categoryToEdit.value = null },
            onConfirm = { name, icon, color ->
                viewModel.updateCategory(category.copy(name = name, icon = icon, color = color))
                categoryToEdit.value = null
            }
        )
    }
}

@Composable
private fun StatisticsControlsCard(
    period: TimePeriod,
    onPeriodChange: (TimePeriod) -> Unit,
    showAdvanced: Boolean,
    onToggleAdvanced: () -> Unit,
    hasRefinements: Boolean,
    accounts: List<BankAccountBalance>,
    scope: StatisticsAccountScope,
    multiCurrencyEnabled: Boolean,
    onScopeSelected: (StatisticsAccountScope) -> Unit,
    assets: List<CurrencyAsset>,
    currencyCode: String,
    onCurrencySelected: (String) -> Unit,
    subOptions: List<String>,
    selectedSubIndex: Int?,
    onSubSelected: (Int?) -> Unit,
    isCustomPeriod: Boolean,
    startDate: Long,
    endDate: Long,
    onPickStart: () -> Unit,
    onPickEnd: () -> Unit,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val filterScrollBoundary = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
                Offset(available.x, 0f)

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
                Velocity(available.x, 0f)
        }
    }
    LiquidCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = LiquidSpace.PagePadding),
        material = LiquidMaterial.Glass,
        size = LiquidSize.Md,
        isDark = isDark,
        contentPadding = 12.dp
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TimePeriod.entries.forEach { option ->
                        val selected = period == option
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(LiquidRadius.Xs))
                                .background(
                                    if (selected) palette.brand.copy(alpha = 0.14f)
                                    else Color.Transparent
                                )
                                .clickable { onPeriodChange(option) }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = option.label,
                                style = LiquidType.CardTitle,
                                color = if (selected) palette.brand
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(4.dp))
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(LiquidRadius.Xs))
                        .background(
                            if (showAdvanced) palette.brand.copy(alpha = 0.12f)
                            else Color.Transparent
                        )
                        .clickable(onClick = onToggleAdvanced),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = FilterListIcon,
                        contentDescription = if (showAdvanced) "收起筛选" else "更多筛选",
                        tint = if (showAdvanced) palette.brand else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (hasRefinements) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 8.dp, end = 8.dp)
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(palette.brand)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(palette.borderThin)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .nestedScroll(filterScrollBoundary)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatisticsScopeChip(
                    selected = scope == StatisticsAccountScope.All,
                    label = "全部账户",
                    onClick = { onScopeSelected(StatisticsAccountScope.All) },
                    isDark = isDark,
                ) {
                    Icon(
                        Icons.Default.AccountBalanceWallet,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = if (scope == StatisticsAccountScope.All) palette.brand
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                accounts.forEach { row ->
                    val accountScope = StatisticsAccountScope.Account(row.account.id)
                    val selected = scope == accountScope
                    StatisticsScopeChip(
                        selected = selected,
                        label = statisticsBankAccountLabel(row, includeCurrency = multiCurrencyEnabled),
                        onClick = { onScopeSelected(accountScope) },
                        isDark = isDark,
                    ) {
                        BankBrandIcon(
                            brand = bankBrandFor(row.account),
                            modifier = Modifier.size(19.dp),
                            fallbackTint = if (selected) palette.brand else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                StatisticsScopeChip(
                    selected = scope == StatisticsAccountScope.Unlinked,
                    label = "未关联账单",
                    onClick = { onScopeSelected(StatisticsAccountScope.Unlinked) },
                    isDark = isDark,
                ) {
                    Icon(
                        Icons.Default.LinkOff,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = if (scope == StatisticsAccountScope.Unlinked) palette.brand
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isCustomPeriod) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatisticsDateChip(
                        date = startDate,
                        modifier = Modifier.weight(1f),
                        onClick = onPickStart,
                        isDark = isDark,
                    )
                    Text(
                        text = "至",
                        style = LiquidType.Caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    StatisticsDateChip(
                        date = endDate,
                        modifier = Modifier.weight(1f),
                        onClick = onPickEnd,
                        isDark = isDark,
                    )
                }
            }

            AnimatedVisibility(
                visible = showAdvanced,
                enter = expandVertically(animationSpec = tween(MotionDurations.FAST)) + fadeIn(),
                exit = shrinkVertically(animationSpec = tween(MotionDurations.FAST)) + fadeOut()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (multiCurrencyEnabled && assets.size > 1 && scope !is StatisticsAccountScope.Account) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "币种",
                                style = LiquidType.Caption,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            StatisticsCurrencyPicker(
                                assets = assets,
                                currencyCode = currencyCode,
                                onSelected = onCurrencySelected,
                                isDark = isDark,
                            )
                        }
                    }
                    if (subOptions.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = when (period) {
                                    TimePeriod.YEAR -> "月份"
                                    TimePeriod.MONTH -> "账期内周"
                                    TimePeriod.WEEK -> "周"
                                    TimePeriod.CUSTOM -> ""
                                },
                                style = LiquidType.Caption,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .nestedScroll(filterScrollBoundary)
                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                subOptions.forEachIndexed { index, label ->
                                    val selected = selectedSubIndex == index
                                    StatisticsFilterPill(
                                        label = label,
                                        selected = selected,
                                        isDark = isDark,
                                        onClick = {
                                            onSubSelected(if (selected) null else index)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatisticsScopeChip(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    isDark: Boolean,
    icon: @Composable () -> Unit,
) {
    val palette = LiquidColors.of(isDark)
    val shape = RoundedCornerShape(LiquidRadius.Xs)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(if (selected) palette.brand.copy(alpha = 0.13f) else Color.Transparent)
            .border(
                width = 1.dp,
                color = if (selected) palette.brand.copy(alpha = 0.32f) else palette.borderThin,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        icon()
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = LiquidType.Chip,
            color = if (selected) palette.brand else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
    }
}

@Composable
private fun StatisticsFilterPill(
    label: String,
    selected: Boolean,
    isDark: Boolean,
    onClick: () -> Unit,
) {
    val palette = LiquidColors.of(isDark)
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(LiquidRadius.Xs))
            .background(if (selected) palette.brand.copy(alpha = 0.13f) else Color.Transparent)
            .border(
                width = 1.dp,
                color = if (selected) palette.brand.copy(alpha = 0.30f) else palette.borderThin,
                shape = RoundedCornerShape(LiquidRadius.Xs)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = LiquidType.Chip,
            color = if (selected) palette.brand else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@Composable
private fun StatisticsDateChip(
    date: Long,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    isDark: Boolean,
) {
    val formatter = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()) }
    LiquidCard(
        modifier = modifier,
        material = LiquidMaterial.Glass,
        size = LiquidSize.Sm,
        isDark = isDark,
        contentPadding = 10.dp,
        onClick = onClick
    ) {
        Text(
            text = formatter.format(Date(date)),
            style = LiquidType.Chip.tabularNumbers(),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
    }
}

@Composable
private fun StatisticsCurrencyPicker(
    assets: List<CurrencyAsset>,
    currencyCode: String,
    onSelected: (String) -> Unit,
    isDark: Boolean,
) {
    val palette = LiquidColors.of(isDark)
    var expanded by remember { mutableStateOf(false) }
    val selected = assets.firstOrNull { it.code == currencyCode }
    Box {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(LiquidRadius.Xs))
                .background(palette.brand.copy(alpha = 0.13f))
                .clickable { expanded = true }
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = selected?.let { "${it.name} (${it.code})" } ?: currencyCode,
                style = LiquidType.Chip,
                color = palette.brand
            )
            Icon(
                Icons.Default.ArrowDropDown,
                contentDescription = null,
                tint = palette.brand,
                modifier = Modifier.size(18.dp)
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            assets.forEach { asset ->
                DropdownMenuItem(
                    text = { Text("${asset.name} (${asset.code})") },
                    onClick = {
                        onSelected(asset.code)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun StatisticsHeroCard(
    totalAmount: Double,
    selectedType: TransactionType,
    onTypeChange: (TransactionType) -> Unit,
    expenseColor: Color,
    incomeColor: Color,
    currencySymbol: String,
    periodLabel: String,
    scopeLabel: String,
    currencyCode: String,
    recordCount: Int,
    avgDaily: Double,
    comparison: PeriodComparison,
    previousTotal: Double,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val typeLabel = if (selectedType == TransactionType.EXPENSE) "支出" else "收入"

    LiquidCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = LiquidSpace.PagePadding),
        material = LiquidMaterial.Hero,
        size = LiquidSize.Lg,
        isDark = isDark,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "总$typeLabel",
                    style = LiquidType.Caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "$periodLabel · $scopeLabel · $currencyCode",
                    style = LiquidType.Caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(LiquidRadius.Xs))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                listOf(TransactionType.EXPENSE to "支出", TransactionType.INCOME to "收入").forEach { (type, label) ->
                    val selected = selectedType == type
                    val color = if (type == TransactionType.EXPENSE) expenseColor else incomeColor
                    Box(
                        modifier = Modifier
                            .width(50.dp)
                            .clip(RoundedCornerShape(LiquidRadius.Xs))
                            .background(if (selected) color.copy(alpha = 0.14f) else Color.Transparent)
                            .clickable { onTypeChange(type) }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = LiquidType.Chip,
                            color = if (selected) color else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "$currencySymbol${FormatMoney(totalAmount)}",
            style = LiquidType.DisplayM.tabularNumbers(),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = "共 $recordCount 笔记录",
            style = LiquidType.Caption,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(14.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(palette.borderThin)
        )
        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "环比上期",
                    style = LiquidType.Caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(3.dp))
                when (comparison) {
                    PeriodComparison.NoPreviousData -> Text(
                        text = "上期无记录",
                        style = LiquidType.Caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    is PeriodComparison.Change -> {
                        val isUp = comparison.percent >= 0
                        val favorable = if (selectedType == TransactionType.EXPENSE) !isUp else isUp
                        val changeColor = if (favorable) incomeColor else expenseColor
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (isUp) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                tint = changeColor,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = "${if (isUp) "+" else ""}${String.format(Locale.getDefault(), "%.1f", comparison.percent)}%",
                                style = LiquidType.ListTitle.tabularNumbers(),
                                fontWeight = FontWeight.SemiBold,
                                color = changeColor
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "上期 $currencySymbol${FormatMoney(previousTotal)}",
                            style = LiquidType.Caption.tabularNumbers(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "日均$typeLabel",
                    style = LiquidType.Caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "$currencySymbol${FormatMoney(avgDaily)}",
                    style = LiquidType.ListTitle.tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
            }
        }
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

@file:Suppress("AssignedValueIsNeverRead")

package com.inkqilin.ledger.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.ripple.rememberRipple
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import com.inkqilin.ledger.data.CurrencyAsset
import com.inkqilin.ledger.data.Transaction
import com.inkqilin.ledger.data.TransactionType
import com.inkqilin.ledger.ui.TransactionViewModel
import com.inkqilin.ledger.ui.motion.*
import com.inkqilin.ledger.ui.theme.*
import com.inkqilin.ledger.util.AppMode
import androidx.core.graphics.toColorInt
import java.text.SimpleDateFormat
import java.util.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.inkqilin.ledger.ui.component.LiquidCard
import com.inkqilin.ledger.ui.component.LiquidMaterial
import com.inkqilin.ledger.ui.component.LiquidSize

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: TransactionViewModel,
    showStartupSkeleton: Boolean = false,
    onNavigateToAddTransaction: () -> Unit = {},
    onNavigateToAnalysis: () -> Unit = {},
    onNavigateToStatistics: () -> Unit = {},
    onNavigateToEditTransaction: (Transaction) -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onNavigateToSearch: () -> Unit = {},
    onNavigateToOcrRecognition: () -> Unit = {},
    onNavigateToAssetManagement: () -> Unit = {}
) {
    // StateFlow 已有缓存值，不要再用 emptyList 当 initial，否则返回首页时会闪一帧空列表
    val bankAccounts by viewModel.bankAccounts.collectAsState()
    val allTransactions by viewModel.allTransactions.collectAsState()
    // 冷启动时数据库首帧可能晚于首屏布局：此时继续用骨架，避免"空态 → 满列表"闪断
    val dataLoaded by viewModel.dataLoaded.collectAsState()
    val monthlyBudget by viewModel.monthlyBudget.collectAsState()
    val multiCurrencyEnabled by viewModel.multiCurrencyEnabled.collectAsState()
    val allAssets by viewModel.allAssets.collectAsState()
    val ocrEnabled by viewModel.ocrEnabled.collectAsState()
    val appMode by viewModel.appMode.collectAsState()
    val expenseColorHex by viewModel.expenseColor.collectAsState()
    val expenseColor = Color(expenseColorHex.toColorInt())
    val incomeColorHex by viewModel.incomeColor.collectAsState()
    val incomeColor = Color(incomeColorHex.toColorInt())
    val allCategories by viewModel.allCategories.collectAsState()
    val homeCardColorHex by viewModel.homeCardColor.collectAsState()
    val homeBgImagePath by viewModel.homeBgImagePath.collectAsState()
    val homeBgOpacity by viewModel.homeBgOpacity.collectAsState()
    val homeTxCardOpacity by viewModel.homeTxCardOpacity.collectAsState()
    val monthStartDay by viewModel.monthStartDay.collectAsState()
    val budgetMonth = CurrentBudgetMonth(monthStartDay = monthStartDay)
    var pickedMonth by rememberSaveable { mutableStateOf<Int?>(null) }
    val selectedYearMonth = pickedMonth?.let { it / 12 to it % 12 }
        ?: (budgetMonth.year to budgetMonth.monthIndex)
    var showMonthPicker by remember { mutableStateOf(false) }
    var showBudgetDialog by remember { mutableStateOf(false) }
    var enableCardAnimations by remember { mutableStateOf(false) }
    // 列表入场动画闸门：只在首次进入时打开，返回首页不重放
    var hasPlayedListEntry by rememberSaveable { mutableStateOf(false) }

    val defaultAsset = remember(allAssets) { allAssets.firstOrNull { it.isDefault } }
    val categoryIcons = remember(allCategories) { allCategories.associate { (it.name to it.type) to it.icon } }
    val currencySymbols = remember(allAssets) { allAssets.associate { it.code to it.symbol } }
    // 转账行的「转出 → 转入」复用已加载的账户列表一次性解析，不在每个行项目里订阅账户表
    val transferAccountLabels = remember(bankAccounts) { bankAccountLabels(bankAccounts) }

    // 预算口径：金额与统计都固定取“当前记账月 + 默认资产币种”，不跟随首页月份选择器，也不做汇率换算。

    val budgetCurrencyCode = defaultAsset?.code?.takeIf { it.isNotBlank() } ?: "CNY"
    val budgetCurrencySymbol = defaultAsset?.symbol?.takeIf { it.isNotBlank() } ?: "¥"
    val isViewingCurrentMonth = selectedYearMonth.first == budgetMonth.year &&
        selectedYearMonth.second == budgetMonth.monthIndex

    if (showBudgetDialog) {
        BudgetEditDialog(
            monthLabel = budgetMonth.label,
            currencySymbol = budgetCurrencySymbol,
            currencyCode = budgetCurrencyCode,
            currentBudget = monthlyBudget,
            onDismiss = { showBudgetDialog = false },
            onSave = { amount ->
                viewModel.setMonthlyBudget(amount)
                showBudgetDialog = false
            },
            onClear = {
                viewModel.setMonthlyBudget(0.0)
                showBudgetDialog = false
            }
        )
    }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        enableCardAnimations = true
        if (!hasPlayedListEntry) {
            kotlinx.coroutines.delay(STAGGER_MAX_DELAY_MS + STAGGER_DURATION_MS + 80L)
            hasPlayedListEntry = true
        }
    }

    if (showMonthPicker) {
        var pickerYear by remember { mutableIntStateOf(selectedYearMonth.first) }
        AppleAlertDialog(
            onDismissRequest = { showMonthPicker = false },
            title = "${pickerYear}年",
            content = {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { pickerYear-- }) {
                            Icon(Icons.Default.KeyboardArrowLeft, contentDescription = "上一年")
                        }
                        IconButton(onClick = { pickerYear++ }) {
                            Icon(Icons.Default.KeyboardArrowRight, contentDescription = "下一年")
                        }
                    }
                    val months = listOf("1月","2月","3月","4月","5月","6月","7月","8月","9月","10月","11月","12月")
                    val currentYM = budgetMonth.year to budgetMonth.monthIndex
                    for (row in 0..3) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            for (col in 0..2) {
                                val monthIndex = row * 3 + col
                                val isSelected = pickerYear == selectedYearMonth.first && monthIndex == selectedYearMonth.second
                                val isCurrent = pickerYear == currentYM.first && monthIndex == currentYM.second
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(4.dp)
                                        .clickable {
                                            pickedMonth = if (isCurrent) null else pickerYear * 12 + monthIndex
                                            showMonthPicker = false
                                        },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isSelected) MaterialTheme.colorScheme.primary
                                    else if (isCurrent) MaterialTheme.colorScheme.primaryContainer
                                    else Color.Transparent
                                ) {
                                    Text(
                                        text = months[monthIndex],
                                        modifier = Modifier.padding(vertical = 12.dp),
                                        textAlign = TextAlign.Center,
                                        fontWeight = if (isSelected || isCurrent) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) Color.White
                                        else if (isCurrent) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurface,
                                        fontSize = 14.sp
                                    )
                                }
                            }
                        }
                    }
                }
            },
            buttons = listOf(
                AppleDialogButton("取消", AppleDialogButtonStyle.CANCEL) { showMonthPicker = false }
            )
        )
    }

    var transactionToDelete by remember { mutableStateOf<Transaction?>(null) }

    if (transactionToDelete != null) {
        AppleAlertDialog(
            onDismissRequest = { transactionToDelete = null },
            title = "确认删除",
            message = "确定要删除这条账单吗？此操作不可撤销。",
            buttons = listOf(
                AppleDialogButton("取消", AppleDialogButtonStyle.CANCEL) { transactionToDelete = null },
                AppleDialogButton("删除", AppleDialogButtonStyle.DESTRUCTIVE) {
                    transactionToDelete?.let { viewModel.deleteTransaction(it) }
                    transactionToDelete = null
                }
            )
        )
    }

    val displayCalendar = remember(selectedYearMonth) {
        Calendar.getInstance().apply {
            set(selectedYearMonth.first, selectedYearMonth.second, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }

    // 骨架阶段只保留轻量占位数据，避免首帧在主线程聚合全量账单。
    val displayLocale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val startupLoading = showStartupSkeleton || !dataLoaded
    // 首帧就先给出 7 个日期刻度：空账本时后台计算虽然瞬时完成，
    // 但直接 HomeData() 会先渲染一行空白再补上标签，出现可见的闪断。
    var homeData by remember {
        mutableStateOf(HomeData(recentDays = BuildRecentExpenseTrend(emptyList(), budgetCurrencyCode)))
    }
    // 预算支出单独保存，但和首页汇总在同一次后台计算里产出，避免首帧出现“预算已设置、支出却是 0”的假进度。
    var budgetExpense by remember { mutableStateOf(0.0) }

    // 首页汇总可能遍历全部账单，放到 Default 避免阻塞 Compose 主线程。
    // 计算期间保留上一份结果，只有首次无结果时才显示骨架。
    // 空账本也走同一条计算路径：近 7 日趋势必须始终产出 7 个日期刻度，
    // 否则趋势卡在空账本下连“七天标签”都不显示。
    LaunchedEffect(allTransactions, selectedYearMonth, startupLoading, budgetMonth, budgetCurrencyCode, monthStartDay, displayLocale) {
        if (!startupLoading) {
            val snapshot = withContext(Dispatchers.Default) {
                val periodSummary = BuildPeriodSummary(allTransactions, 2, selectedYearMonth, monthStartDay)
                // 近 7 日柱与柱顶合计同口径：只算默认资产币种，不做汇率换算。
                val recentDays = BuildRecentExpenseTrend(allTransactions, budgetCurrencyCode)
                val groupedTransactions = BuildDayTransactionGroups(allTransactions, selectedYearMonth, monthStartDay)
                val currencySummaries = BuildCurrencySummaries(periodSummary.transactions)
                // 预算固定按当前自然月 + 默认资产币种汇总，不复用所选月份/全部币种的合计。
                val currentMonthBudgetExpense = BuildBudgetMonthExpense(
                    allTransactions,
                    budgetMonth.year,
                    budgetMonth.monthIndex,
                    budgetCurrencyCode,
                    monthStartDay,
                )
                HomeData(
                    periodSummary = periodSummary,
                    recentDays = recentDays,
                    groupedTransactions = groupedTransactions,
                    currencySummaries = currencySummaries,
                    transactionText = BuildHomeTransactionText(periodSummary.transactions, displayLocale),
                    isLoaded = true
                ) to currentMonthBudgetExpense
            }
            homeData = snapshot.first
            budgetExpense = snapshot.second
        }
    }

    val isDataLoading = startupLoading ||
        (allTransactions.isNotEmpty() && !homeData.isLoaded)
    val bankGuideSeen by viewModel.bankGuideSeen.collectAsState()
    var guideDismissed by remember { mutableStateOf(false) }
    if (bankGuideSeen == false && !isDataLoading && !guideDismissed) {
        AlertDialog(
            onDismissRequest = { guideDismissed = true; viewModel.dismissBankGuide() },
            title = { Text("新增银行卡记账") },
            text = { Text("在资产管理中设置每张银行卡的名称、币种和当前余额。首页上下滑动切换银行卡，记账时选择支付账户即可联动本地余额。原币种卡仍显示本月结余，历史账单不会自动扣减新账户。") },
            confirmButton = { TextButton(onClick = { guideDismissed = true; viewModel.dismissBankGuide(); onNavigateToAssetManagement() }) { Text("设置银行卡") } },
            dismissButton = { TextButton(onClick = { guideDismissed = true; viewModel.dismissBankGuide() }) { Text("稍后设置") } },
        )
    }
    val maxTrendValue = remember(homeData.recentDays) { homeData.recentDays.maxOfOrNull { it.second } ?: 1.0 }
    val listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    // 共享 shimmer 进度：骨架块不再各自开无限动画
    // The normal home screen has no skeletons; avoid starting an infinite GPU
    // animation just because the shimmer modifier is available below.
    val shimmerProgress = rememberShimmerProgress(enabled = isDataLoading)
    val staggerGate = !hasPlayedListEntry

    CompositionLocalProvider(LocalShimmerProgress provides shimmerProgress) {
    Box(modifier = Modifier.fillMaxSize()) {
        // 首页自定义背景（设置里导入，可调不透明度）
        val bgFile = homeBgImagePath?.let { java.io.File(it) }
        if (bgFile != null && bgFile.exists()) {
            coil.compose.AsyncImage(
                model = bgFile,
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                alpha = homeBgOpacity.coerceIn(0.05f, 1f),
                modifier = Modifier
                    .fillMaxSize()
                    .matchParentSize()
            )
        }

        val safeAreaBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        LazyColumn(
            state = listState,
            modifier = Modifier
                // 不再铺不透明底：无自定义背景图时透出 MainScreen 的全局 LiquidBackdrop；有背景图时由上方 AsyncImage 提供底
                .fillMaxSize(),
            contentPadding = PaddingValues(bottom = maxOf(safeAreaBottom, LocalBottomOverlayHeight.current) + 16.dp)
        ) {
            item(key = "overview") {
                if (isDataLoading) {
                    OverviewCardSkeleton()
                } else {
                    val translucent = bgFile != null && bgFile.exists()
                    val currencyCards = if (multiCurrencyEnabled) allAssets.sortedByDescending { it.isDefault } else emptyList()
                    val singleCard: @Composable () -> Unit = {
                        SingleCurrencyOverviewCard(
                            periodIncome = homeData.periodSummary.income,
                            periodExpense = homeData.periodSummary.expense,
                            monthlyBudget = monthlyBudget,
                            displayCalendar = displayCalendar,
                            defaultAsset = defaultAsset,
                            onMonthClick = { showMonthPicker = true },
                            enableAnimations = enableCardAnimations,
                            customColorHex = homeCardColorHex,
                            translucent = translucent,
                            stackMode = bankAccounts.isNotEmpty(),
                        )
                    }
                    if (bankAccounts.isEmpty()) {
                        if (currencyCards.isEmpty()) singleCard() else MultiCurrencyOverviewCards(
                            allAssets, homeData.currencySummaries, displayCalendar,
                            { showMonthPicker = true }, enableCardAnimations, translucent,
                        )
                    } else {
                        BankCardStack(bankAccounts, currencyCards.map { it.code }.ifEmpty { listOf("") }, onNavigateToAssetManagement) { code ->
                            val asset = currencyCards.firstOrNull { it.code == code }
                            if (asset == null) singleCard() else MultiCurrencyOverviewCards(
                                listOf(asset), homeData.currencySummaries, displayCalendar,
                                { showMonthPicker = true }, enableCardAnimations, translucent, stackMode = true,
                            )
                        }
                    }
                }
            }

            // Bento 第二行：左「本月预算」半宽卡 + 右「近 7 日」半宽趋势卡
            item(key = "trend") {
                Spacer(modifier = Modifier.height(16.dp))

                val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                val palette = LiquidColors.of(isDark)
                val totalWeekExpense = homeData.recentDays.sumOf { it.second }
                val lastBarIndex = homeData.recentDays.lastIndex
                // 非今日柱：暗色一层极淡白、亮色品牌色 16%，纯色直接给 background(color)。
                val idleBarColor = if (isDark) {
                    Color.White.copy(alpha = 0.13f)
                } else {
                    palette.brand.copy(alpha = 0.16f)
                }
                val todayBarColor = palette.brand

                Row(
                    // 高度取较高一张的固有高度，两张半宽卡等高（效果图里两张卡同为 122dp 高）。
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .padding(horizontal = LiquidSpace.PagePadding),
                    horizontalArrangement = Arrangement.spacedBy(LiquidSpace.CardGap),
                    verticalAlignment = Alignment.Top
                ) {
                    // 左：预算卡。固定按“当前自然月 + 默认资产币种”统计，不复用所选月份的支出。
                    BudgetHalfCard(
                        budgetExpense = budgetExpense,
                        monthlyBudget = monthlyBudget,
                        symbol = budgetCurrencySymbol,
                        currencyCode = budgetCurrencyCode,
                        monthLabel = budgetMonth.label,
                        isViewingCurrentMonth = isViewingCurrentMonth,
                        isLoading = isDataLoading,
                        isDark = isDark,
                        onEditBudget = { showBudgetDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )

                    // 右：近 7 日趋势卡（点击进统计）。加载态沿用未改造的 TrendChartSkeleton，
                    // 用一个带 weight 的 Box 占住右半宽，避免它 fillMaxWidth 把左卡挤成 0 宽。
                    if (isDataLoading) {
                        Box(modifier = Modifier.weight(1f)) {
                            TrendChartSkeleton()
                        }
                    } else {
                        LiquidCard(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            material = LiquidMaterial.Glass,
                            size = LiquidSize.Md,
                            onClick = { onNavigateToStatistics() },
                            isDark = isDark
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // 币种代码跟在标题后（Micro），金额用该币种符号：口径与同一行的预算卡一致，
                                // 避免写死 ¥ 时把人民币 / 日元等同符号币种混为一谈。
                                // weight(1f, fill = false)：币种代码较长时左组可以被压缩，
                                // 而不是把右侧金额顶出卡片。
                                Row(
                                    modifier = Modifier.weight(1f, fill = false),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "近7日",
                                        style = LiquidType.CardTitle,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = budgetCurrencyCode,
                                        style = LiquidType.Micro,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                // 仍用原来的“取整不保留小数”格式，只是把写死的 ¥ 换成默认资产符号：
                                // 半宽卡可用宽度约 133dp，带两位小数会把金额挤到换行。
                                Text(
                                    text = "$budgetCurrencySymbol${String.format("%.0f", totalWeekExpense)}",
                                    style = LiquidType.Caption.tabularNumbers(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.height(LiquidSpace.CardGap))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                homeData.recentDays.forEachIndexed { index, day ->
                                    val label = day.first
                                    val value = day.second
                                    val isToday = index == lastBarIndex
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        val barHeight = if (maxTrendValue > 0) {
                                            (value / maxTrendValue * 48).toFloat().dp
                                        } else {
                                            0.dp
                                        }
                                        val resolvedBarHeight = barHeight.coerceAtLeast(2.dp)
                                        // 四角全圆角；柱身矮于 12dp 时圆角退化为 高/2，避免圆角撑变形。
                                        val barShape = remember(resolvedBarHeight) {
                                            RoundedCornerShape(minOf(6.dp, resolvedBarHeight / 2))
                                        }
                                        Box(
                                            modifier = Modifier
                                                .width(12.dp)
                                                .height(resolvedBarHeight)
                                                .clip(barShape)
                                                .then(
                                                    if (isToday) {
                                                        Modifier.background(todayBarColor)
                                                    } else {
                                                        Modifier.background(idleBarColor)
                                                    }
                                                )
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = label,
                                            style = LiquidType.Micro,
                                            color = if (isToday) {
                                                palette.brand
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (appMode == AppMode.SMART && !isDataLoading) {
                item(key = "smart_analysis_entry") { SmartAnalysisEntry(onNavigateToAnalysis) }
            }

            if (isDataLoading) {
                items(5, key = { "skeleton_$it" }) {
                    TransactionItemSkeleton()
                }
            } else if (homeData.groupedTransactions.isEmpty()) {
                item(key = "empty") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(text = "\uD83D\uDCDD", fontSize = 36.sp)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (allTransactions.isEmpty()) "还没有账单记录" else "所选月份暂无账单",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            } else {
                val todayCal = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }
                val todayStart = todayCal.timeInMillis
                val yesterdayStart = todayStart - 86400000L
                val shortSdf = SimpleDateFormat("MM月dd日", Locale.getDefault())
                // 跨日分组的全局条目序号
                var globalTxIndex = 0
                homeData.groupedTransactions.forEach { group ->
                    val groupStartIndex = globalTxIndex
                    globalTxIndex += group.transactions.size
                    itemsIndexed(
                        items = group.transactions,
                        key = { _, transaction -> "tx_${transaction.id}" },
                        contentType = { index, _ -> if (index == 0) "day_first_transaction" else "transaction" }
                    ) { index, transaction ->
                        val globalIndex = groupStartIndex + index
                        // 首次进入对前 N 条 stagger；二级页返回/滚动复用不重放
                        Column {
                            if (index == 0) {
                                val symbol = defaultAsset?.symbol ?: "¥"
                                val dateLabel = when {
                                    group.dateKey >= todayStart -> "今天"
                                    group.dateKey >= yesterdayStart -> "昨天"
                                    else -> shortSdf.format(Date(group.dateKey))
                                }
                                val balanceColor = when {
                                    group.balance > 0 -> incomeColor
                                    group.balance < 0 -> expenseColor
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                val balanceText = when {
                                    group.balance > 0 -> "+$symbol${String.format("%.2f", group.balance)}"
                                    group.balance < 0 -> "-$symbol${String.format("%.2f", -group.balance)}"
                                    else -> "${symbol}0.00"
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(dateLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f))
                                    Text(balanceText, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium, color = balanceColor.copy(alpha = 0.75f))
                                }
                            }
                            Box(modifier = Modifier.staggeredAppearance(globalIndex, visible = staggerGate)) {
                                SwipeableTransactionItem(
                                    transaction = transaction,
                                    viewModel = viewModel,
                                    onDelete = { transactionToDelete = transaction },
                                    onEdit = { onNavigateToEditTransaction(transaction) },
                                    onClick = { onNavigateToEditTransaction(transaction) },
                                    cardOpacity = homeTxCardOpacity,
                                    resolvedDateText = homeData.transactionText[transaction.id]?.date,
                                    resolvedAmountText = homeData.transactionText[transaction.id]?.amount,
                                    resolvedCategoryIcon = categoryIcons[transaction.category to transaction.type]
                                        ?: when (transaction.type) {
                                            TransactionType.REPAYMENT -> creditRepaymentCategory.icon
                                            TransactionType.TRANSFER -> transferCategory.icon
                                            else -> "📋"
                                        },
                                    resolvedCurrencySymbol = currencySymbols[transaction.currency] ?: "¥",
                                    resolvedIncomeColor = incomeColor,
                                    resolvedExpenseColor = expenseColor,
                                    transferAccountLabels = transferAccountLabels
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

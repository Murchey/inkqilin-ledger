package com.inkqilin.ledger.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.inkqilin.ledger.data.SearchSummary
import com.inkqilin.ledger.data.Transaction
import com.inkqilin.ledger.ui.TransactionViewModel
import com.inkqilin.ledger.ui.component.LiquidCard
import com.inkqilin.ledger.ui.component.LiquidMaterial
import com.inkqilin.ledger.ui.component.LiquidSize
import com.inkqilin.ledger.ui.theme.InkQilinLedgerTheme
import com.inkqilin.ledger.ui.theme.LiquidColors
import com.inkqilin.ledger.ui.theme.LiquidRadius
import com.inkqilin.ledger.ui.theme.LiquidSpace
import com.inkqilin.ledger.ui.theme.LiquidType
import com.inkqilin.ledger.ui.theme.tabularNumbers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** 搜索日期筛选模式 */
private enum class SearchDateMode(val label: String) {
    ALL("全部"),
    SINGLE_DAY("单日"),
    WEEK("本周"),
    MONTH("本月"),
    YEAR("本年"),
    CUSTOM("自定义")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    viewModel: TransactionViewModel,
    onEditTransaction: (Transaction) -> Unit = {}
) {
    var query by rememberSaveable { mutableStateOf("") }
    var submittedQuery by rememberSaveable { mutableStateOf("") }
    val keyboardController = LocalSoftwareKeyboardController.current

    var dateMode by rememberSaveable { mutableStateOf(SearchDateMode.ALL.name) }
    var customStart by rememberSaveable { mutableStateOf(0L) }
    var customEnd by rememberSaveable { mutableStateOf(0L) }
    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }
    var submittedDateMode by rememberSaveable { mutableStateOf(SearchDateMode.ALL.name) }
    var submittedStart by rememberSaveable { mutableStateOf(0L) }
    var submittedEnd by rememberSaveable { mutableStateOf(0L) }

    val mode = remember(dateMode) { SearchDateMode.valueOf(dateMode) }
    val submittedMode = remember(submittedDateMode) { SearchDateMode.valueOf(submittedDateMode) }

    val submittedRange = remember(submittedMode, submittedStart, submittedEnd) {
        resolveDateRange(submittedMode, submittedStart, submittedEnd)
    }
    val hasSearched = submittedQuery.isNotBlank() || submittedMode != SearchDateMode.ALL
    val dateFilterActive = submittedMode != SearchDateMode.ALL
    val daySdf = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()) }
    val shortSdf = remember { SimpleDateFormat("MM-dd", Locale.getDefault()) }

    val resultsFlow: Flow<List<Transaction>> = remember(submittedQuery, submittedMode, submittedStart, submittedEnd) {
        val range = submittedRange
        if (!hasSearched) flowOf(emptyList())
        else viewModel.searchTransactionsFiltered(submittedQuery, range?.first, range?.second)
    }
    val summaryFlow: Flow<SearchSummary> = remember(submittedQuery, submittedMode, submittedStart, submittedEnd) {
        val range = submittedRange
        if (!hasSearched) flowOf(SearchSummary(0.0, 0.0))
        else viewModel.searchSummaryFiltered(submittedQuery, range?.first, range?.second)
    }

    // 查询结果 + 首帧就绪标记：未就绪时先渲染骨架，避免空列表 → 满列表的闪断
    val resultsState by produceState(
        initialValue = emptyList<Transaction>() to false,
        resultsFlow
    ) {
        value = emptyList<Transaction>() to false
        resultsFlow.collect { value = it to true }
    }
    val searchResults = resultsState.first
    val resultsReady = resultsState.second
    val summary by summaryFlow.collectAsState(initial = SearchSummary(0.0, 0.0))

    val incomeColorHex by viewModel.incomeColor.collectAsState()
    val expenseColorHex by viewModel.expenseColor.collectAsState()
    val incomeColor = Color(android.graphics.Color.parseColor(incomeColorHex))
    val expenseColor = Color(android.graphics.Color.parseColor(expenseColorHex))
    val bankAccounts by viewModel.bankAccounts.collectAsState()
    // 搜索结果里的转账行同样需要账户名；只在页面解析一次，行项目不各自订阅
    val transferAccountLabels = remember(bankAccounts) { bankAccountLabels(bankAccounts) }

    // Liquid Ink 视觉层：暗色判断与调色板（只影响绘制，不参与任何业务数据）
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)

    fun performSearch() {
        submittedQuery = query.trim()
        submittedDateMode = dateMode
        submittedStart = customStart
        submittedEnd = customEnd
        keyboardController?.hide()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = LiquidSpace.PagePadding)
    ) {
        Spacer(modifier = Modifier.height(8.dp))

        // 页头：标题 + 本次检索的收支合计（金额等宽数字）
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (hasSearched) "结果 ${searchResults.size} 条" else "搜索交易",
                style = LiquidType.BarTitle,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (hasSearched) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "支 ¥${money(summary.expenseTotal)}",
                        style = LiquidType.CardTitle.tabularNumbers(),
                        color = expenseColor
                    )
                    Text(
                        text = "收 ¥${money(summary.incomeTotal)}",
                        style = LiquidType.CardTitle.tabularNumbers(),
                        color = incomeColor
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))

        // 搜索框：玻璃卡作外框（4dp 内边距），输入框自身去边框、去填充
        LiquidCard(
            modifier = Modifier.fillMaxWidth(),
            material = LiquidMaterial.Glass,
            size = LiquidSize.Sm,
            isDark = isDark,
            contentPadding = 4.dp
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text(
                        text = "搜索分类或备注...",
                        style = LiquidType.Body,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                leadingIcon = {
                    // 与设置页同款：38dp 圆形 + 品牌色 14% 底 + 品牌色图标
                    SettingsLeadingIcon(Icons.Default.Search)
                },
                trailingIcon = {
                    if (query.isNotBlank() || mode != SearchDateMode.ALL) {
                        IconButton(onClick = { performSearch() }) {
                            Icon(Icons.Default.Search, contentDescription = "搜索", tint = palette.brand)
                        }
                    }
                },
                singleLine = true,
                textStyle = LiquidType.Body,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { performSearch() }),
                shape = RoundedCornerShape(LiquidRadius.Xs),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                )
            )
        }

        Spacer(modifier = Modifier.height(LiquidSpace.CardGap))

        // ── 日期筛选：分段控件 ──
        SearchDateSegmented(
            selected = mode,
            onSelect = { m ->
                dateMode = m.name
                if (m == SearchDateMode.SINGLE_DAY && customStart <= 0) {
                    customStart = startOfDay(System.currentTimeMillis())
                    customEnd = customStart
                }
                if (m != SearchDateMode.CUSTOM && !(m == SearchDateMode.SINGLE_DAY && customStart <= 0)) {
                    performSearch()
                }
            }
        )

        // ── 单日：一次点选日期即可查询 ──
        if (mode == SearchDateMode.SINGLE_DAY) {
            Spacer(Modifier.height(LiquidSpace.CardGap))
            LiquidCard(
                modifier = Modifier.fillMaxWidth(),
                material = LiquidMaterial.Glass,
                size = LiquidSize.Sm,
                isDark = isDark,
                contentPadding = 12.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SettingsLeadingIcon(Icons.Default.DateRange)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "日期",
                            style = LiquidType.Caption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (customStart > 0) daySdf.format(Date(customStart)) else "未选择",
                            style = LiquidType.ListTitle.tabularNumbers(),
                            color = if (customStart > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(LiquidRadius.Xs))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { showStartPicker = true }
                                .padding(horizontal = 2.dp, vertical = 2.dp)
                        )
                    }
                    TextButton(onClick = { showStartPicker = true }) {
                        Text("更换日期", style = LiquidType.Body, color = palette.brand)
                    }
                    if (customStart > 0) {
                        Spacer(modifier = Modifier.width(4.dp))
                        TextButton(onClick = { performSearch() }) {
                            Text("查询", style = LiquidType.Body, color = palette.brand)
                        }
                    }
                }
            }
        }

        // ── 自定义区间 ──
        if (mode == SearchDateMode.CUSTOM) {
            Spacer(Modifier.height(LiquidSpace.CardGap))
            LiquidCard(
                modifier = Modifier.fillMaxWidth(),
                material = LiquidMaterial.Glass,
                size = LiquidSize.Sm,
                isDark = isDark,
                contentPadding = 12.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("起", style = LiquidType.Caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(6.dp))
                    DateTextCell(
                        value = if (customStart > 0) daySdf.format(Date(customStart)) else "—",
                        onClick = { showStartPicker = true }
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("止", style = LiquidType.Caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(6.dp))
                    DateTextCell(
                        value = if (customEnd > 0) daySdf.format(Date(customEnd)) else "—",
                        onClick = { showEndPicker = true }
                    )
                    Spacer(Modifier.weight(1f))
                    TextButton(
                        onClick = { performSearch() },
                        enabled = customStart > 0 && customEnd > 0 && customEnd >= customStart
                    ) { Text("查询", style = LiquidType.Body) }
                }
            }
        }

        // ── 已提交的筛选条件 ──
        if (hasSearched && dateFilterActive) {
            submittedRange?.let { (s, e) ->
                // 与原来的 `ifBlank { return@let }` 等价：区间文案为空则不显示这一行
                val rangeLabel = when (submittedMode) {
                    SearchDateMode.SINGLE_DAY -> "单日 ${daySdf.format(Date(s))}"
                    SearchDateMode.WEEK -> "本周 ${shortSdf.format(Date(s))}–${shortSdf.format(Date(e))}"
                    SearchDateMode.MONTH -> "本月 ${shortSdf.format(Date(s))}–${shortSdf.format(Date(e))}"
                    SearchDateMode.YEAR -> "本年 ${shortSdf.format(Date(s))}–${shortSdf.format(Date(e))}"
                    SearchDateMode.CUSTOM -> "${shortSdf.format(Date(s))}–${shortSdf.format(Date(e))}"
                    else -> ""
                }
                if (rangeLabel.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(LiquidRadius.Sm))
                            .background(palette.brand.copy(alpha = 0.10f))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.DateRange,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            tint = palette.brand
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = rangeLabel,
                            style = LiquidType.Caption.tabularNumbers(),
                            color = palette.brand
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        when {
            !hasSearched -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    SettingsLeadingIcon(Icons.Default.Search)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        "输入关键词或选择日期范围后搜索",
                        style = LiquidType.Body,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            !resultsReady -> TransactionListSkeleton(itemCount = 6)
            searchResults.isEmpty() -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    SettingsLeadingIcon(Icons.Default.DateRange)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        if (dateFilterActive && submittedQuery.isBlank()) "该日期范围内没有账单"
                        else "没有找到相关账单",
                        style = LiquidType.Body,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(LiquidSpace.CardGap)
            ) {
                items(searchResults, key = { it.id }) { transaction ->
                    TransactionItem(
                        transaction = transaction,
                        viewModel = viewModel,
                        onClick = { onEditTransaction(transaction) },
                        transferAccountLabels = transferAccountLabels
                    )
                }
                item { Spacer(modifier = Modifier.height(12.dp)) }
            }
        }
    }

    if (showStartPicker) {
        val initial = if (customStart > 0) customStart else System.currentTimeMillis()
        val state = rememberDatePickerState(initialSelectedDateMillis = initial)
        AppleDatePickerDialog(
            onDismissRequest = { showStartPicker = false },
            state = state,
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { ms ->
                        val day = startOfDay(ms)
                        customStart = day
                        if (mode == SearchDateMode.SINGLE_DAY) {
                            customEnd = day
                        } else if (customEnd in 1 until day) {
                            customEnd = endOfDay(day)
                        }
                    }
                    showStartPicker = false
                    if (mode == SearchDateMode.SINGLE_DAY || mode == SearchDateMode.CUSTOM) {
                        // 单日选完即查；自定义在起止都有效时也直接查
                        if (customStart > 0 && (mode == SearchDateMode.SINGLE_DAY || (customEnd > 0 && customEnd >= customStart))) {
                            performSearch()
                        }
                    }
                }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { showStartPicker = false }) { Text("取消") } }
        )
    }

    if (showEndPicker) {
        val initial = if (customEnd > 0) customEnd else if (customStart > 0) customStart else System.currentTimeMillis()
        val state = rememberDatePickerState(initialSelectedDateMillis = initial)
        AppleDatePickerDialog(
            onDismissRequest = { showEndPicker = false },
            state = state,
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { ms ->
                        customEnd = endOfDay(ms)
                        if (customStart in 1 until customEnd && customStart > customEnd) customStart = startOfDay(ms)
                    }
                    showEndPicker = false
                    if (customStart > 0 && customEnd >= customStart) performSearch()
                }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { showEndPicker = false }) { Text("取消") } }
        )
    }
}

/**
 * 日期筛选分段控件：LiquidCard(Glass, Sm) 作外框（4dp 内边距），
 * 内部六项等分，选中块为品牌色 16% 底 + Xs 方形圆角 + 品牌色文字。
 * 选择回调与文案保持不变。
 */
@Composable
private fun SearchDateSegmented(
    selected: SearchDateMode,
    onSelect: (SearchDateMode) -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    LiquidCard(
        modifier = Modifier.fillMaxWidth(),
        material = LiquidMaterial.Glass,
        size = LiquidSize.Sm,
        isDark = isDark,
        contentPadding = 4.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SearchDateMode.entries.forEach { m ->
                val isSelected = m == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(LiquidRadius.Xs))
                        .background(
                            if (isSelected) palette.brand.copy(alpha = 0.16f)
                            else Color.Transparent
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelect(m) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = m.label,
                        style = LiquidType.Chip,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isSelected) palette.brand
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/** 自定义区间里的日期单元格：品牌色 10% 底 + Xs 方形圆角 + 等宽数字。 */
@Composable
private fun DateTextCell(value: String, onClick: () -> Unit) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(LiquidRadius.Xs))
            .background(palette.brand.copy(alpha = 0.10f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClick() }
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Default.DateRange,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = palette.brand
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = value,
            style = LiquidType.Caption.tabularNumbers(),
            fontWeight = FontWeight.Medium,
            color = palette.brand
        )
    }
}

private fun startOfDay(millis: Long): Long {
    val cal = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return cal.timeInMillis
}

private fun endOfDay(millis: Long): Long {
    val cal = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }
    return cal.timeInMillis
}

private fun resolveDateRange(mode: SearchDateMode, start: Long, end: Long): Pair<Long, Long>? {
    return when (mode) {
        SearchDateMode.ALL -> null
        SearchDateMode.SINGLE_DAY -> {
            if (start > 0) startOfDay(start) to endOfDay(start)
            else null
        }
        SearchDateMode.WEEK -> {
            val c = Calendar.getInstance()
            c.firstDayOfWeek = Calendar.MONDAY
            c.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
            val s = startOfDay(c.timeInMillis)
            c.add(Calendar.DAY_OF_YEAR, 6)
            s to endOfDay(c.timeInMillis)
        }
        SearchDateMode.MONTH -> {
            val c = Calendar.getInstance()
            c.set(Calendar.DAY_OF_MONTH, 1)
            val s = startOfDay(c.timeInMillis)
            c.set(Calendar.DAY_OF_MONTH, c.getActualMaximum(Calendar.DAY_OF_MONTH))
            s to endOfDay(c.timeInMillis)
        }
        SearchDateMode.YEAR -> {
            val c = Calendar.getInstance()
            c.set(Calendar.MONTH, Calendar.JANUARY)
            c.set(Calendar.DAY_OF_MONTH, 1)
            val s = startOfDay(c.timeInMillis)
            c.set(Calendar.MONTH, Calendar.DECEMBER)
            c.set(Calendar.DAY_OF_MONTH, 31)
            s to endOfDay(c.timeInMillis)
        }
        SearchDateMode.CUSTOM -> {
            if (start > 0 && end > 0 && end >= start) startOfDay(start) to endOfDay(end)
            else null
        }
    }
}

private fun money(value: Double): String = String.format(Locale.CHINA, "%,.2f", value)

@Preview(showBackground = true)
@Composable
private fun SearchScreenPreview() {
    InkQilinLedgerTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
                OutlinedTextField(
                    value = "餐饮",
                    onValueChange = {},
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("搜索分类或备注...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "输入关键词后点击搜索",
                        style = LiquidType.Body,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

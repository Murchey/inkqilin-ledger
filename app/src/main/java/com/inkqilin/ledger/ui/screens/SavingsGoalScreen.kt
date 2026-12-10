package com.inkqilin.ledger.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.inkqilin.ledger.ui.component.LiquidCard
import com.inkqilin.ledger.ui.component.LiquidMaterial
import com.inkqilin.ledger.ui.component.LiquidSize
import com.inkqilin.ledger.ui.theme.LiquidColors
import com.inkqilin.ledger.ui.theme.LiquidRadius
import com.inkqilin.ledger.ui.theme.LiquidSpace
import com.inkqilin.ledger.ui.theme.LiquidType
import com.inkqilin.ledger.ui.theme.tabularNumbers
import java.math.BigDecimal
import java.math.RoundingMode

private enum class SavingsMode(val label: String, val desc: String) {
    MONTHLY("算月存", "目标 → 每月存多少"),
    TIMELINE("算达标", "每月存 → 多久达标"),
    FORWARD("正向预测", "每月存 → 到期多少")
}

@Composable
fun SavingsGoalScreen() {
    var mode by remember { mutableStateOf(SavingsMode.MONTHLY) }
    var rateText by remember { mutableStateOf("2.0") }
    var savedText by remember { mutableStateOf("0") }
    var goalText by remember { mutableStateOf("50000") }
    var monthsText by remember { mutableStateOf("12") }
    var monthlyText by remember { mutableStateOf("3000") }
    var fwdMonthlyText by remember { mutableStateOf("2000") }
    var fwdMonthsText by remember { mutableStateOf("24") }

    // Liquid Ink 视觉：页面底由 MainScreen 的全局 LiquidBackdrop 提供，本页只做内容层玻璃化，不再重复铺底。
    // 颜色一律走 palette / MaterialTheme.colorScheme，字阶一律 LiquidType，卡片一律 LiquidCard，金额等宽数字。
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme
    val fieldShape = remember { RoundedCornerShape(LiquidRadius.Xs) }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = palette.brand,
        cursorColor = palette.brand,
        focusedLabelColor = palette.brand
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(LiquidSpace.PagePadding),
        verticalArrangement = Arrangement.spacedBy(LiquidSpace.CardGap)
    ) {
        SavingsModeTabs(mode) { mode = it }

        LiquidCard(
            modifier = Modifier.fillMaxWidth(),
            material = LiquidMaterial.Glass,
            size = LiquidSize.Md,
            isDark = isDark
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (mode) {
                    SavingsMode.MONTHLY -> {
                        LabelField("目标金额"); MoneyInput(goalText, { goalText = it }, "¥", palette.brand)
                        LabelField("计划期限"); MonthsInput(monthsText, { monthsText = it })
                    }
                    SavingsMode.TIMELINE -> {
                        LabelField("目标金额"); MoneyInput(goalText, { goalText = it }, "¥", palette.brand)
                        LabelField("每月可存"); MoneyInput(monthlyText, { monthlyText = it }, "¥", palette.warn)
                    }
                    SavingsMode.FORWARD -> {
                        LabelField("每月存入"); MoneyInput(fwdMonthlyText, { fwdMonthlyText = it }, "¥", palette.income)
                        LabelField("计划期限"); MonthsInput(fwdMonthsText, { fwdMonthsText = it })
                    }
                }
                HorizontalDivider()
                LabelField("已有存款"); MoneyInput(savedText, { savedText = it }, "¥", scheme.onSurfaceVariant)
                LabelField("预估年化")
                OutlinedTextField(value = rateText, onValueChange = { rateText = it },
                    trailingIcon = { Text("%", style = LiquidType.Caption, color = scheme.onSurfaceVariant) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                    shape = fieldShape,
                    textStyle = LiquidType.ListTitle.tabularNumbers(),
                    colors = fieldColors)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("0" to "不计息", "2" to "货币基金", "3" to "定期").forEach { (v, l) ->
                        QuickChip(v, l, rateText) { rateText = v }
                    }
                }
            }
        }

        // 结果分区：与输入卡之间保持 SectionGap（外层已提供 CardGap，这里补足差值）
        Column(
            modifier = Modifier.padding(top = LiquidSpace.SectionGap - LiquidSpace.CardGap),
            verticalArrangement = Arrangement.spacedBy(LiquidSpace.CardGap)
        ) {
            when (mode) {
                SavingsMode.MONTHLY -> MonthlyResult(goalText, monthsText, savedText, rateText)
                SavingsMode.TIMELINE -> TimelineResult(goalText, monthlyText, savedText, rateText)
                SavingsMode.FORWARD -> ForwardResult(fwdMonthlyText, fwdMonthsText, savedText, rateText)
            }
        }
        Spacer(modifier = Modifier.height(76.dp))
    }
}
// ════ Results ════

@Composable
private fun MonthlyResult(goalText: String, monthsText: String, savedText: String, rateText: String) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val goal = goalText.toBigDecimalOrNull() ?: return
    val n = monthsText.toIntOrNull()?.coerceIn(1, 600) ?: return
    val saved = savedText.toBigDecimalOrNull() ?: BigDecimal.ZERO
    val rate = (rateText.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 30.0) / 100; val mr = rate / 12
    val futureSaved = if (mr == 0.0) saved else saved.multiply(BigDecimal.ONE.add(BigDecimal.valueOf(mr)).pow(n)).setScale(2, RoundingMode.HALF_UP)
    val remaining = (goal - futureSaved).coerceAtLeast(BigDecimal.ZERO)
    val monthly = if (mr == 0.0) remaining.divide(BigDecimal(n), 2, RoundingMode.CEILING) else {
        val factor = BigDecimal.ONE.add(BigDecimal.valueOf(mr)).pow(n)
        val annuity = factor.subtract(BigDecimal.ONE).divide(BigDecimal.valueOf(mr), 10, RoundingMode.HALF_UP)
        remaining.divide(annuity, 2, RoundingMode.CEILING)
    }
    val daily = monthly.divide(BigDecimal(30), 0, RoundingMode.CEILING)
    val totalInterest = goal.subtract(monthly.multiply(BigDecimal(n)).add(saved)).coerceAtLeast(BigDecimal.ZERO)

    BigResult("每月需存", "¥${monthly.toPlainString()}", palette.brand) {
        InfoRow("每天约", "¥${daily.toPlainString()}")
        InfoRow("目标金额", "¥${smartFmt(goal)}")
        InfoRow("期限", "${n}个月（${futureDate(n)}）")
        if (rate > 0) InfoRow("预计利息", "¥${smartFmt(totalInterest)}")
    }
}

@Composable
private fun TimelineResult(goalText: String, monthlyText: String, savedText: String, rateText: String) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme
    val goal = goalText.toBigDecimalOrNull() ?: return
    val monthly = monthlyText.toBigDecimalOrNull() ?: return; if (monthly <= BigDecimal.ZERO) return
    val saved = savedText.toBigDecimalOrNull() ?: BigDecimal.ZERO
    val rate = (rateText.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 30.0) / 100; val mr = rate / 12
    var bal = saved; var m = 0
    while (bal < goal && m < 600) { bal = bal.multiply(BigDecimal.ONE.add(BigDecimal.valueOf(mr))).add(monthly).setScale(2, RoundingMode.HALF_UP); m++ }
    val reached = bal >= goal
    val years = m / 12; val rem = m % 12
    val timeStr = if (years > 0) "${years}年${rem}个月" else "${m}个月"
    val totalIn = monthly.multiply(BigDecimal(m)).add(saved)
    val totalInt = (bal - totalIn).coerceAtLeast(BigDecimal.ZERO)

    if (reached) {
        BigResult("预计达标", timeStr, palette.warn) {
            InfoRow("达标日期", futureDate(m)); InfoRow("届时总额", "¥${smartFmt(bal)}")
            InfoRow("累计投入", "¥${smartFmt(totalIn)}"); if (rate > 0) InfoRow("累计利息", "¥${smartFmt(totalInt)}")
        }
    } else {
        LiquidCard(
            modifier = Modifier.fillMaxWidth(),
            material = LiquidMaterial.Glass,
            size = LiquidSize.Sm,
            isDark = isDark
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // 未达标提示：38dp 圆形容器 + error 危险语义色
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .background(color = scheme.error.copy(alpha = 0.14f), shape = CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Warning,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = scheme.error
                    )
                }
                Spacer(modifier = Modifier.width(LiquidSpace.CardGap))
                Text("按当前存款和利率，50年内无法达成目标。请提高月存金额。", style = LiquidType.Body, color = scheme.error)
            }
        }
    }
}

@Composable
private fun ForwardResult(monthlyText: String, monthsText: String, savedText: String, rateText: String) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme
    val monthly = monthlyText.toBigDecimalOrNull() ?: return
    val n = monthsText.toIntOrNull()?.coerceIn(1, 600) ?: return
    val saved = savedText.toBigDecimalOrNull() ?: BigDecimal.ZERO
    val rate = (rateText.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 30.0) / 100; val mr = rate / 12
    var bal = saved; var totalIn = saved
    val records = mutableListOf<Triple<Int, BigDecimal, BigDecimal>>()
    for (i in 1..n) {
        bal = bal.multiply(BigDecimal.ONE.add(BigDecimal.valueOf(mr))).add(monthly).setScale(2, RoundingMode.HALF_UP)
        totalIn = totalIn.add(monthly)
        if (i % 12 == 0 || i == n) records.add(Triple(i, bal, totalIn))
    }
    val totalInvested = monthly.multiply(BigDecimal(n)).add(saved)
    val profit = bal - totalInvested
    val profitPct = if (totalInvested > BigDecimal.ZERO) profit.multiply(BigDecimal(100)).divide(totalInvested, 1, RoundingMode.HALF_UP) else BigDecimal.ZERO

    BigResult("到期总额", "¥${smartFmt(bal)}", palette.income) {
        InfoRow("到期日期", futureDate(n)); InfoRow("累计投入", "¥${smartFmt(totalInvested)}")
        if (rate > 0) InfoRow("累计收益", "+¥${smartFmt(profit)}（+${profitPct}%）")
    }

    if (records.size > 1) {
        LiquidCard(
            modifier = Modifier.fillMaxWidth(),
            material = LiquidMaterial.Glass,
            size = LiquidSize.Md,
            isDark = isDark
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("增长明细", style = LiquidType.CardTitle, color = scheme.onSurface); Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth()) {
                    Text("时间", style = LiquidType.Caption, color = scheme.onSurfaceVariant, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                    Text("总额", style = LiquidType.Caption, color = scheme.onSurfaceVariant, modifier = Modifier.weight(1.5f), textAlign = TextAlign.Center)
                    Text("投入", style = LiquidType.Caption, color = scheme.onSurfaceVariant, modifier = Modifier.weight(1.3f), textAlign = TextAlign.Center)
                    Text("收益", style = LiquidType.Caption, color = scheme.onSurfaceVariant, modifier = Modifier.weight(1.2f), textAlign = TextAlign.Center)
                }
                HorizontalDivider()
                records.forEach { (months, balance, invested) ->
                    val pft = balance - invested
                    val label = if (months % 12 == 0) "第${months / 12}年" else "第${months}月"
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                        Text(label, style = LiquidType.Caption, color = scheme.onSurface, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                        Text("¥${smartFmt(balance)}", style = LiquidType.Caption.copy(fontWeight = FontWeight.Medium).tabularNumbers(), color = scheme.onSurface, modifier = Modifier.weight(1.5f), textAlign = TextAlign.Center)
                        Text("¥${smartFmt(invested)}", style = LiquidType.Caption.tabularNumbers(), color = scheme.onSurfaceVariant, modifier = Modifier.weight(1.3f), textAlign = TextAlign.Center)
                        Text(if (rate > 0) "+¥${smartFmt(pft)}" else "—", style = LiquidType.Caption.tabularNumbers(),
                            color = if (pft > BigDecimal.ZERO) palette.income else scheme.onSurfaceVariant,
                            modifier = Modifier.weight(1.2f), textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}
// ════ UI Helpers ════

/**
 * 模式分段控件：LiquidCard(Glass, Sm) 作外框（contentPadding = 4.dp），内部三项等分；
 * 选中块为品牌色 16% 底 + Xs 方形圆角，文字品牌色。选择回调与文案保持不变。
 */
@Composable
private fun SavingsModeTabs(current: SavingsMode, onSelect: (SavingsMode) -> Unit) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme
    LiquidCard(
        modifier = Modifier.fillMaxWidth(),
        material = LiquidMaterial.Glass,
        size = LiquidSize.Sm,
        contentPadding = 4.dp,
        isDark = isDark
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SavingsMode.entries.forEach { m ->
                val selected = current == m
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(LiquidRadius.Xs))
                        .background(if (selected) palette.brand.copy(alpha = 0.16f) else Color.Transparent)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelect(m) }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = m.label,
                        style = LiquidType.Chip,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) palette.brand else scheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    Text(
                        text = m.desc,
                        style = LiquidType.Micro,
                        color = if (selected) palette.brand.copy(alpha = 0.75f)
                        else scheme.onSurfaceVariant.copy(alpha = 0.7f),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun LabelField(t: String) {
    Text(t, style = LiquidType.Caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun MoneyInput(value: String, onChange: (String) -> Unit, prefix: String, tint: Color) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val fieldShape = remember { RoundedCornerShape(LiquidRadius.Xs) }
    OutlinedTextField(value = value, onValueChange = onChange,
        leadingIcon = { Text(prefix, style = LiquidType.ListTitle, color = tint) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        shape = fieldShape,
        textStyle = LiquidType.ListTitle.tabularNumbers(),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = palette.brand,
            cursorColor = palette.brand,
            focusedLabelColor = palette.brand
        ))
}

@Composable
private fun MonthsInput(value: String, onChange: (String) -> Unit) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val fieldShape = remember { RoundedCornerShape(LiquidRadius.Xs) }
    OutlinedTextField(value = value, onValueChange = { v -> if (v.all { it.isDigit() } && v.length <= 3) onChange(v) },
        trailingIcon = { Text("个月", style = LiquidType.Caption, color = MaterialTheme.colorScheme.onSurfaceVariant) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        shape = fieldShape,
        textStyle = LiquidType.ListTitle.tabularNumbers(),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = palette.brand,
            cursorColor = palette.brand,
            focusedLabelColor = palette.brand
        ))
}

/** 利率预设：方形品牌 chip（LiquidRadius.Xs + 品牌 14% 底），选中品牌色文字。 */
@Composable
private fun QuickChip(value: String, label: String, current: String, onSelect: () -> Unit) {
    val sel = current == value
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(LiquidRadius.Xs))
            .background(
                if (sel) palette.brand.copy(alpha = 0.14f)
                else scheme.onSurface.copy(alpha = 0.06f)
            )
            .clickable(onClick = onSelect)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = LiquidType.Chip,
            color = if (sel) palette.brand else scheme.onSurfaceVariant
        )
    }
}

@Composable
private fun BigResult(title: String, value: String, color: Color, details: @Composable ColumnScope.() -> Unit) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val scheme = MaterialTheme.colorScheme
    LiquidCard(
        modifier = Modifier.fillMaxWidth(),
        material = LiquidMaterial.Glass,
        size = LiquidSize.Md,
        isDark = isDark
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = LiquidType.Caption, color = scheme.onSurfaceVariant)
            Text(value, style = LiquidType.DisplayM.tabularNumbers(), color = color)
            HorizontalDivider()
            details()
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = LiquidType.Caption, color = scheme.onSurfaceVariant)
        Text(value, style = LiquidType.Caption.copy(fontWeight = FontWeight.SemiBold).tabularNumbers(), color = scheme.onSurface)
    }
}

// ════ Utils ════

private fun smartFmt(v: BigDecimal): String {
    val d = v.setScale(2, RoundingMode.HALF_UP); val a = d.abs()
    return when {
        a >= BigDecimal("100000000") -> String.format("%.2f", d.toDouble() / 100000000) + "亿"
        a >= BigDecimal("10000") -> String.format("%.2f", d.toDouble() / 10000) + "万"
        else -> String.format("%,.2f", d.toDouble())
    }
}

private fun futureDate(months: Int): String {
    val cal = java.util.Calendar.getInstance()
    cal.add(java.util.Calendar.MONTH, months)
    return "${cal.get(java.util.Calendar.YEAR)}年${cal.get(java.util.Calendar.MONTH) + 1}月"
}

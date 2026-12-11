package com.inkqilin.ledger.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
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
import kotlinx.coroutines.delay

@Composable
fun DcaScreen() {
    var amountText by remember { mutableStateOf("1000") };
    var yearsSlider by remember { mutableFloatStateOf(10f) };
    var rateText by remember { mutableStateOf("6") }
    var frequency by remember { mutableStateOf(DcaFrequency.MONTHLY) };
    var showAdvanced by remember { mutableStateOf(false) };
    var initialText by remember { mutableStateOf("0") }
    var schedule by remember { mutableStateOf<List<DcaYearRecord>>(emptyList()) };
    var showAllYears by remember { mutableStateOf(false) }
    var isGoalMode by remember { mutableStateOf(false) };
    var goalAmountText by remember { mutableStateOf("1000000") }
    var requiredPMT by remember { mutableStateOf<BigDecimal?>(null) };
    var goalSchedule by remember {
        mutableStateOf<List<DcaYearRecord>>(
            emptyList()
        )
    }

    fun triggerCalc() {
        val rate =
            (rateText.toDoubleOrNull() ?: return).coerceIn(0.0, 20.0) / 100;
        val y = yearsSlider.toInt().coerceIn(1, 50);
        val init = if (showAdvanced) initialText.toBigDecimalOrNull()
            ?: BigDecimal.ZERO else BigDecimal.ZERO
        if (isGoalMode) {
            val goal = goalAmountText.toBigDecimalOrNull() ?: return;
            val pmt = dcaCalcRequiredPMT(
                goal,
                rate,
                y,
                frequency,
                init
            ); requiredPMT =
                pmt; if (pmt != null && pmt >= BigDecimal.ZERO) goalSchedule =
                dcaCalculate(
                    pmt,
                    rate,
                    y,
                    frequency,
                    init
                ) else goalSchedule = emptyList(); schedule = emptyList()
        } else {
            val amt = amountText.toBigDecimalOrNull() ?: return; schedule =
                dcaCalculate(amt, rate, y, frequency, init); requiredPMT =
                null; goalSchedule = emptyList()
        }
    }
    LaunchedEffect(
        amountText,
        yearsSlider,
        rateText,
        frequency,
        showAdvanced,
        initialText,
        isGoalMode,
        goalAmountText
    ) { delay(150); triggerCalc() }

    // Liquid Ink 视觉（spec 2026-12-10 覆盖）：页面底由 MainScreen 的全局 LiquidBackdrop 提供，本页只透出、不铺底。
    // 纯色实心卡 + 1dp 细边、16dp 页边距、12dp 卡间距，字阶一律 LiquidType，金额等宽数字。
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme
    val fieldShape = remember { RoundedCornerShape(LiquidRadius.Xs) }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = Color.Transparent,
        unfocusedContainerColor = Color.Transparent,
        focusedBorderColor = palette.brand,
        unfocusedBorderColor = scheme.outlineVariant,
        cursorColor = palette.brand
    )
    val numericInput = LiquidType.ListTitle.tabularNumbers()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(LiquidSpace.PagePadding),
        verticalArrangement = Arrangement.spacedBy(LiquidSpace.CardGap)
    ) {
        LiquidCard(
            modifier = Modifier.fillMaxWidth(),
            material = LiquidMaterial.Glass,
            size = LiquidSize.Md,
            isDark = isDark
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!isGoalMode) OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("每期投入金额") },
                    leadingIcon = { Text("¥", style = LiquidType.ListTitle, color = palette.brand) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = fieldShape,
                    textStyle = numericInput,
                    colors = fieldColors
                )
                else OutlinedTextField(
                    value = goalAmountText,
                    onValueChange = { goalAmountText = it },
                    label = { Text("目标金额") },
                    leadingIcon = { Text("¥", style = LiquidType.ListTitle, color = palette.warn) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = fieldShape,
                    textStyle = numericInput,
                    colors = fieldColors
                )
                Column {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("投资年限", style = LiquidType.Caption, color = scheme.onSurfaceVariant)
                        Text(
                            yearsSlider.toInt().toString() + " 年",
                            style = LiquidType.ListTitle.tabularNumbers(),
                            color = palette.brand
                        )
                    }
                    Slider(
                        value = yearsSlider,
                        onValueChange = { yearsSlider = it },
                        valueRange = 1f..50f,
                        steps = 48,
                        colors = SliderDefaults.colors(
                            thumbColor = palette.brand,
                            activeTrackColor = palette.brand,
                            inactiveTrackColor = scheme.onSurface.copy(alpha = 0.12f)
                        )
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = rateText,
                        onValueChange = { rateText = it },
                        label = { Text("预期年化收益率") },
                        trailingIcon = { Text("%", style = LiquidType.Caption, color = scheme.onSurfaceVariant) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = fieldShape,
                        textStyle = numericInput,
                        colors = fieldColors
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "4" to "保守",
                            "6" to "稳健",
                            "8" to "积极"
                        ).forEach { (v, l) ->
                            val sel = rateText == v
                            // 选择类按钮：方形 radiusXs；选中品牌实色 + onBrand 文字，未选中中性底 + 细边。
                            Surface(
                                onClick = { rateText = v },
                                shape = fieldShape,
                                color = if (sel) palette.brand else scheme.onSurface.copy(alpha = 0.06f),
                                contentColor = if (sel) palette.onBrand else scheme.onSurfaceVariant,
                                border = if (sel) null else BorderStroke(1.dp, palette.borderThin)
                            ) {
                                Text(
                                    l + " " + v + "%",
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    style = LiquidType.Caption
                                )
                            }
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("定投频率", style = LiquidType.Caption, color = scheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DcaFrequency.entries.forEach { f ->
                            val sel = frequency == f
                            Surface(
                                onClick = { frequency = f },
                                shape = fieldShape,
                                color = if (sel) palette.brand else scheme.onSurface.copy(alpha = 0.06f),
                                contentColor = if (sel) palette.onBrand else scheme.onSurfaceVariant,
                                border = if (sel) null else BorderStroke(1.dp, palette.borderThin)
                            ) {
                                Text(
                                    f.label,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                    style = LiquidType.ListTitle
                                )
                            }
                        }
                    }
                }
                TextButton(onClick = {
                    showAdvanced =
                        !showAdvanced; if (!showAdvanced) initialText = "0"
                }) {
                    Text(
                        if (showAdvanced) "收起高级选项" else "高级选项：初始本金",
                        style = LiquidType.Chip,
                        color = palette.brand
                    )
                }
                if (showAdvanced) OutlinedTextField(
                    value = initialText,
                    onValueChange = { initialText = it },
                    label = { Text("初始本金") },
                    leadingIcon = { Text("¥", style = LiquidType.ListTitle, color = scheme.onSurfaceVariant) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = fieldShape,
                    textStyle = numericInput,
                    colors = fieldColors
                )
            }
        }

        // 模式切换：正向模式为品牌实色主操作；目标模式改为品牌 14% 底的次级操作，靠文案区分当前状态。
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            Surface(
                onClick = { isGoalMode = !isGoalMode },
                shape = fieldShape,
                color = if (isGoalMode) palette.brand.copy(alpha = 0.14f) else palette.brand,
                contentColor = if (isGoalMode) palette.brand else palette.onBrand,
                border = if (isGoalMode) BorderStroke(1.dp, palette.brand.copy(alpha = 0.35f)) else null
            ) {
                Text(
                    if (isGoalMode) "切换到正向计算" else "设定目标",
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    style = LiquidType.ListTitle.copy(fontWeight = FontWeight.SemiBold)
                )
            }
        }

        if (!isGoalMode && schedule.isNotEmpty()) {
            val last = schedule.last();
            val totalFmt = dcaSmartFormat(last.balance);
            val profitFmt = dcaSmartFormat(last.totalProfit);
            val ratePct =
                if (last.totalInvested > BigDecimal.ZERO) last.totalProfit.divide(
                    last.totalInvested,
                    4,
                    RoundingMode.HALF_UP
                ).multiply(BigDecimal(100))
                    .setScale(1, RoundingMode.HALF_UP)
                    .toPlainString() else "0"
            LiquidCard(
                modifier = Modifier.fillMaxWidth(),
                material = LiquidMaterial.Glass,
                size = LiquidSize.Lg,
                isDark = isDark
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("最终总资产", style = LiquidType.Caption, color = scheme.onSurfaceVariant)
                    Text(
                        "¥$totalFmt",
                        style = LiquidType.DisplayM.tabularNumbers(),
                        color = palette.brand
                    )
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    DcaRow("总收益", "+¥$profitFmt", palette.income)
                    DcaRow("收益率", "+$ratePct%", palette.income)
                }
            }
            LiquidCard(
                modifier = Modifier.fillMaxWidth(),
                material = LiquidMaterial.Glass,
                size = LiquidSize.Md,
                isDark = isDark
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("资产增长曲线", style = LiquidType.CardTitle, color = scheme.onSurface)
                    DcaStackedChart(
                        schedule,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        DcaLegend("累计投入", palette.brandAlt)
                        DcaLegend("累计收益", palette.income)
                    }
                }
            }
            LiquidCard(
                modifier = Modifier.fillMaxWidth(),
                material = LiquidMaterial.Glass,
                size = LiquidSize.Md,
                isDark = isDark
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("年度明细", style = LiquidType.CardTitle, color = scheme.onSurface)
                    Spacer(Modifier.height(2.dp))
                    Row(Modifier.fillMaxWidth()) {
                        listOf(
                            "年份" to 1f,
                            "年末资产" to 1.3f,
                            "累计投入" to 1.2f,
                            "累计收益" to 1.2f
                        ).forEach { (h, w) ->
                            Text(
                                h,
                                style = LiquidType.Caption,
                                color = scheme.onSurfaceVariant,
                                modifier = Modifier.weight(w),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    HorizontalDivider()
                    val display =
                        if (showAllYears) schedule else schedule.filterIndexed { i, r -> i == 0 || r.year == 5 || r.year == 10 || r.year == schedule.last().year || (schedule.size > 20 && r.year % 10 == 0) }
                    display.forEach { r ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                        ) {
                            Text(
                                "第" + r.year + "年",
                                style = LiquidType.Caption,
                                color = scheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center
                            )
                            Text(
                                "¥" + dcaSmartFormat(r.balance),
                                style = LiquidType.Caption.tabularNumbers().copy(fontWeight = FontWeight.Medium),
                                color = scheme.onSurface,
                                modifier = Modifier.weight(1.3f),
                                textAlign = TextAlign.Center
                            )
                            Text(
                                "¥" + dcaSmartFormat(r.totalInvested),
                                style = LiquidType.Caption.tabularNumbers(),
                                color = scheme.onSurfaceVariant,
                                modifier = Modifier.weight(1.2f),
                                textAlign = TextAlign.Center
                            )
                            Text(
                                "¥" + dcaSmartFormat(r.totalProfit),
                                style = LiquidType.Caption.tabularNumbers(),
                                color = palette.income,
                                modifier = Modifier.weight(1.2f),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    if (schedule.size > 2 && !showAllYears) TextButton(
                        onClick = { showAllYears = true },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text("展开详细", style = LiquidType.Chip, color = palette.brand)
                    }
                }
            }
        }

        if (isGoalMode && requiredPMT != null) {
            val pmt = requiredPMT!!;
            val goal =
                goalAmountText.toBigDecimalOrNull() ?: BigDecimal.ZERO;
            val init = if (showAdvanced) initialText.toBigDecimalOrNull()
                ?: BigDecimal.ZERO else BigDecimal.ZERO;
            val y = yearsSlider.toInt().coerceIn(1, 50);
            val ppy = frequency.periodsPerYear
            if (pmt < BigDecimal.ZERO || goal <= init) {
                LiquidCard(
                    modifier = Modifier.fillMaxWidth(),
                    material = LiquidMaterial.Glass,
                    size = LiquidSize.Sm,
                    isDark = isDark
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "现有本金已足够达成目标",
                            style = LiquidType.ListTitle,
                            color = palette.income
                        )
                        Text(
                            "无需额外定投",
                            style = LiquidType.Caption,
                            color = scheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                val pmtR = pmt.setScale(0, RoundingMode.CEILING)
                    .divide(BigDecimal.TEN).multiply(BigDecimal.TEN)
                    .setScale(0, RoundingMode.CEILING)
                val wk = pmtR.multiply(BigDecimal(ppy.toLong()))
                    .divide(BigDecimal(52), 0, RoundingMode.CEILING);
                val dy = pmtR.multiply(BigDecimal(ppy.toLong()))
                    .divide(BigDecimal(365), 0, RoundingMode.CEILING)
                val cal = java.util.Calendar.getInstance(); cal.add(
                    java.util.Calendar.YEAR,
                    y
                );
                val tY = cal.get(java.util.Calendar.YEAR);
                val tM = cal.get(java.util.Calendar.MONTH) + 1
                val tInv =
                    pmt.multiply(BigDecimal((y * ppy).toLong())).add(init);
                val ratio = if (goal > BigDecimal.ZERO) tInv.divide(
                    goal,
                    4,
                    RoundingMode.HALF_UP
                ).multiply(BigDecimal(100))
                    .setScale(1, RoundingMode.HALF_UP) else BigDecimal.ZERO
                LiquidCard(
                    modifier = Modifier.fillMaxWidth(),
                    material = LiquidMaterial.Glass,
                    size = LiquidSize.Lg,
                    isDark = isDark
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("当月应投", style = LiquidType.Caption, color = scheme.onSurfaceVariant)
                        Text(
                            "¥$pmtR",
                            style = LiquidType.DisplayM.tabularNumbers(),
                            color = palette.warn
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("约 ¥$wk/周", style = LiquidType.Caption, color = scheme.onSurfaceVariant)
                            Text("约 ¥$dy/天", style = LiquidType.Caption, color = scheme.onSurfaceVariant)
                        }
                    }
                }
                LiquidCard(
                    modifier = Modifier.fillMaxWidth(),
                    material = LiquidMaterial.Glass,
                    size = LiquidSize.Md,
                    isDark = isDark
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DcaRow("目标金额", "¥" + dcaSmartFormat(goal))
                        DcaRow("预计达标", tY.toString() + "年" + tM + "月")
                        DcaRow("累计投入", "¥" + dcaSmartFormat(tInv) + "（占" + ratio + "%）")
                    }
                }
            }
        }
        Text(
            "注：未考虑通胀与交易费用",
            style = LiquidType.Caption,
            color = scheme.onSurfaceVariant.copy(alpha = 0.8f),
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )

        // 底部导航栏留白
        Spacer(modifier = Modifier.height(76.dp))
    }
}

/** 结果行：标签中性色，数值等宽数字 + 半粗。 */
@Composable
private fun DcaRow(label: String, value: String, color: Color = Color.Unspecified) {
    val scheme = MaterialTheme.colorScheme
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = LiquidType.Body, color = scheme.onSurfaceVariant)
        Text(
            value,
            style = LiquidType.Body.tabularNumbers().copy(fontWeight = FontWeight.SemiBold),
            color = if (color != Color.Unspecified) color else scheme.onSurface
        )
    }
}

/** 图表图例：12dp 圆角色块 + 说明文字（尺寸与改动前一致）。 */
@Composable
private fun DcaLegend(label: String, color: Color) {
    val scheme = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(12.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(color)
        )
        Spacer(Modifier.width(6.dp))
        Text(label, style = LiquidType.Chip, color = scheme.onSurfaceVariant)
    }
}


fun dcaCalculate(
    p: BigDecimal,
    r: Double,
    y: Int,
    f: DcaFrequency,
    init: BigDecimal
): List<DcaYearRecord> {
    val ppy = f.periodsPerYear;
    val t = y * ppy;
    val pr = BigDecimal.valueOf(r)
        .divide(BigDecimal.valueOf(ppy.toLong()), 10, RoundingMode.HALF_UP);
    var bal = init.setScale(10, RoundingMode.HALF_UP);
    var inv = init.setScale(10, RoundingMode.HALF_UP);
    val res = mutableListOf<DcaYearRecord>(); for (i in 1..t) {
        val interest =
            bal.multiply(pr).setScale(10, RoundingMode.HALF_UP); bal =
            bal.add(interest).add(p)
                .setScale(10, RoundingMode.HALF_UP); inv = inv.add(p)
            .setScale(
                10,
                RoundingMode.HALF_UP
            ); if (i % ppy == 0 || i == t) res.add(
            DcaYearRecord(
                year = (i + ppy - 1) / ppy,
                balance = bal.setScale(2, RoundingMode.HALF_UP),
                totalInvested = inv.setScale(2, RoundingMode.HALF_UP),
                totalProfit = bal.subtract(inv)
                    .setScale(2, RoundingMode.HALF_UP)
            )
        )
    }; return res
}


fun dcaSmartFormat(v: BigDecimal): String {
    val d = v.setScale(2, RoundingMode.HALF_UP);
    val a = d.abs(); return when {
        a >= BigDecimal("100000000") -> String.format(
            "%.2f",
            d.toDouble() / 100000000
        ) + "亿"; a >= BigDecimal("10000") -> String.format(
            "%.2f",
            d.toDouble() / 10000
        ) + "万"; else -> String.format("%,.2f", d.toDouble())
    }
}


fun dcaCalcRequiredPMT(
    fv: BigDecimal,
    r: Double,
    y: Int,
    f: DcaFrequency,
    init: BigDecimal
): BigDecimal? {
    val ppy = f.periodsPerYear;
    val t = y * ppy;
    val i = BigDecimal.valueOf(r)
        .divide(BigDecimal.valueOf(ppy.toLong()), 10, RoundingMode.HALF_UP);
    val fvFactor =
        if (r == 0.0) BigDecimal.ONE else BigDecimal.ONE.add(i).pow(t);
    val pvFV = init.multiply(fvFactor).setScale(10, RoundingMode.HALF_UP);
    val num = fv.subtract(pvFV)
        .setScale(10, RoundingMode.HALF_UP); if (r == 0.0) {
        val d =
            BigDecimal(t.toLong()); return if (d > BigDecimal.ZERO) num.divide(
            d,
            2,
            RoundingMode.CEILING
        ) else null
    };
    val den = fvFactor.subtract(BigDecimal.ONE).divide(
        i,
        10,
        RoundingMode.HALF_UP
    ); if (den <= BigDecimal.ZERO) return null; return num.divide(
        den,
        2,
        RoundingMode.CEILING
    )
}


@Composable
fun DcaStackedChart(
    schedule: List<DcaYearRecord>,
    modifier: Modifier = Modifier
) {
    if (schedule.size < 2) return;
    // 图表色沿用语义：累计投入 = 品牌辅助色，累计收益 / 净值线 = 收入色（数据与折线几何不变）。
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val ic = palette.brandAlt;
    val pc = palette.income;
    val mv =
        schedule.last().balance.toFloat(); if (mv <= 0f) return; Canvas(
        modifier = modifier
    ) {
        val w = size.width;
        val h = size.height;
        val n = schedule.size;
        val dx = w / (n - 1); drawPath(
        Path().apply {
            moveTo(
                0f,
                h
            ); schedule.forEachIndexed { idx, r ->
            lineTo(
                idx * dx,
                h - (r.totalInvested.toFloat() / mv) * h
            )
        }; lineTo((n - 1) * dx, h); close()
        },
        color = ic.copy(alpha = 0.35f),
        style = Fill
    ); drawPath(
        Path().apply {
            moveTo(
                0f,
                h
            ); schedule.forEachIndexed { idx, r ->
            lineTo(
                idx * dx,
                h - (r.balance.toFloat() / mv) * h
            )
        }; lineTo((n - 1) * dx, h); close()
        },
        color = pc.copy(alpha = 0.25f),
        style = Fill
    ); drawPath(Path().apply {
        moveTo(
            0f,
            h - (schedule[0].balance.toFloat() / mv) * h
        ); for (idx in 1 until n) lineTo(
        idx * dx,
        h - (schedule[idx].balance.toFloat() / mv) * h
    )
    }, color = pc, style = Stroke(width = 3f))
    }
}

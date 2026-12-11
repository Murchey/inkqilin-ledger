package com.inkqilin.ledger.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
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
fun InstallmentScreen() {
    var amountText by remember { mutableStateOf("5000") };
    var periods by remember { mutableIntStateOf(12) };
    var monthlyText by remember { mutableStateOf("") }
    var showAdvanced by remember { mutableStateOf(false) };
    var feeText by remember { mutableStateOf("0") };
    var feeMode by remember { mutableStateOf(0) }
    var resultAPR by remember { mutableStateOf<BigDecimal?>(null) };
    var resultMonthly by remember { mutableStateOf<BigDecimal?>(null) };
    var resultTotalInterest by remember { mutableStateOf<BigDecimal?>(null) };
    var resultTotal by remember { mutableStateOf<BigDecimal?>(null) };
    var errorMsg by remember { mutableStateOf<String?>(null) }
    fun calc() {
        val P = amountText.toBigDecimalOrNull() ?: return;
        val n = periods;
        val M = monthlyText.toBigDecimalOrNull();
        val fee =
            feeText.toBigDecimalOrNull() ?: BigDecimal.ZERO; errorMsg = null
        if (M != null && M > BigDecimal.ZERO) {
            val eP = if (feeMode == 1) P.subtract(fee)
                .coerceAtLeast(BigDecimal.ONE) else P;
            val eM = if (feeMode == 0) M.add(fee) else M
            if (eM.multiply(BigDecimal(n)) < eP) {
                errorMsg = "月供*期数 < 本金"; resultAPR =
                    null; resultMonthly = null; return
            }
            val apr = solveAPR(eP, eM, n); if (apr == null) {
                errorMsg = "无法收敛"; resultAPR = null; resultMonthly =
                    null; return
            }
            resultAPR = apr.multiply(BigDecimal(1200))
                .setScale(2, RoundingMode.HALF_UP); resultMonthly =
                M.setScale(2, RoundingMode.HALF_UP); resultTotal =
                M.multiply(BigDecimal(n)).setScale(
                    2,
                    RoundingMode.HALF_UP
                ); resultTotalInterest =
                resultTotal!!.subtract(P).setScale(2, RoundingMode.HALF_UP)
        } else {
            val linear = P.divide(
                BigDecimal(n),
                2,
                RoundingMode.CEILING
            ); resultMonthly = linear; resultTotal =
                linear.multiply(BigDecimal(n)).setScale(
                    2,
                    RoundingMode.HALF_UP
                ); resultTotalInterest = resultTotal!!.subtract(P)
                .setScale(2, RoundingMode.HALF_UP); resultAPR = null
        }
    }
    LaunchedEffect(
        amountText,
        periods,
        monthlyText,
        feeText,
        feeMode
    ) { delay(150); calc() }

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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // 38dp 圆形容器 + 品牌 14% 底 + 品牌 tint（与设置页 / 复利页同一规格）
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .background(color = palette.brand.copy(alpha = 0.14f), shape = CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.ShoppingCart,
                            contentDescription = null,
                            tint = palette.brand,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(LiquidSpace.CardGap))
                    Text("分期信息", style = LiquidType.CardTitle, color = scheme.onSurface)
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("分期总金额") },
                    leadingIcon = { Text("¥", style = LiquidType.ListTitle, color = palette.brand) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = fieldShape,
                    textStyle = numericInput,
                    colors = fieldColors
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("分期期数", style = LiquidType.Caption, color = scheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(3, 6, 12, 24).forEach { v ->
                            val sel = periods == v
                            // 选择类按钮：方形 radiusXs；选中走品牌实色 + onBrand 文字，未选中中性底 + 细边。
                            Surface(
                                onClick = { periods = v },
                                shape = fieldShape,
                                color = if (sel) palette.brand else scheme.onSurface.copy(alpha = 0.06f),
                                contentColor = if (sel) palette.onBrand else scheme.onSurfaceVariant,
                                border = if (sel) null else BorderStroke(1.dp, palette.borderThin)
                            ) {
                                Text(
                                    v.toString() + "期",
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                    style = LiquidType.ListTitle
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = monthlyText,
                    onValueChange = { monthlyText = it },
                    label = { Text("每期还款额（必填）") },
                    leadingIcon = { Text("¥", style = LiquidType.ListTitle, color = palette.warn) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = fieldShape,
                    textStyle = numericInput,
                    colors = fieldColors
                )
                TextButton(onClick = { showAdvanced = !showAdvanced }) {
                    Text(
                        if (showAdvanced) "收起高级选项" else "高级选项：手续费",
                        style = LiquidType.Chip,
                        color = palette.brand
                    )
                }
                if (showAdvanced) {
                    OutlinedTextField(
                        value = feeText,
                        onValueChange = { feeText = it },
                        label = { Text("手续费/服务费") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = fieldShape,
                        textStyle = numericInput,
                        colors = fieldColors
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "每期收取", 1 to "一次性收取").forEach { (v, l) ->
                            val sel = feeMode == v
                            Surface(
                                onClick = { feeMode = v },
                                shape = fieldShape,
                                color = if (sel) palette.brand else scheme.onSurface.copy(alpha = 0.06f),
                                contentColor = if (sel) palette.onBrand else scheme.onSurfaceVariant,
                                border = if (sel) null else BorderStroke(1.dp, palette.borderThin)
                            ) {
                                Text(
                                    l,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    style = LiquidType.Caption
                                )
                            }
                        }
                    }
                }
            }
        }

        if (errorMsg != null) {
            LiquidCard(
                modifier = Modifier.fillMaxWidth(),
                material = LiquidMaterial.Glass,
                size = LiquidSize.Sm,
                isDark = isDark
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .background(color = scheme.error.copy(alpha = 0.14f), shape = CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = scheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(LiquidSpace.CardGap))
                    Text(
                        errorMsg!!,
                        style = LiquidType.Body.copy(fontWeight = FontWeight.SemiBold),
                        color = scheme.error
                    )
                }
            }
        } else if (resultAPR != null) {
            val ir =
                if (resultTotal!! > BigDecimal.ZERO) resultTotalInterest!!.multiply(
                    BigDecimal(100)
                ).divide(
                    resultTotal!!,
                    1,
                    RoundingMode.HALF_UP
                ) else BigDecimal.ZERO
            LiquidCard(
                modifier = Modifier.fillMaxWidth(),
                material = LiquidMaterial.Glass,
                size = LiquidSize.Lg,
                isDark = isDark
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("真实年化利率", style = LiquidType.Caption, color = scheme.onSurfaceVariant)
                    Text(
                        resultAPR!!.toPlainString() + "%",
                        style = LiquidType.DisplayM.tabularNumbers(),
                        color = palette.warn
                    )
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    InstallmentRow(
                        "总利息",
                        "¥" + resultTotalInterest!!.toPlainString(),
                        palette.expense
                    )
                    InstallmentRow("利息占比", ir.toPlainString() + "%")
                }
            }
        } else if (resultMonthly != null) {
            LiquidCard(
                modifier = Modifier.fillMaxWidth(),
                material = LiquidMaterial.Glass,
                size = LiquidSize.Lg,
                isDark = isDark
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("每期还款", style = LiquidType.Caption, color = scheme.onSurfaceVariant)
                    Text(
                        "¥" + resultMonthly!!.toPlainString(),
                        style = LiquidType.DisplayM.tabularNumbers(),
                        color = palette.brand
                    )
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    InstallmentRow("还款总额", "¥" + resultTotal!!.toPlainString())
                    InstallmentRow("总利息", "¥" + resultTotalInterest!!.toPlainString())
                }
            }
        }

        if (resultMonthly != null && errorMsg == null) {
            LiquidCard(
                modifier = Modifier.fillMaxWidth(),
                material = LiquidMaterial.Glass,
                size = LiquidSize.Sm,
                isDark = isDark
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    InstallmentRow("每月还款", "¥" + resultMonthly!!.toPlainString())
                    InstallmentRow("还款期数", periods.toString() + "期")
                    InstallmentRow("到期总还款", "¥" + resultTotal!!.toPlainString())
                }
            }
        }

        Text(
            "提示：输入每期还款额可反推真实年化利率",
            style = LiquidType.Caption,
            color = scheme.onSurfaceVariant.copy(alpha = 0.8f),
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )

        // 底部导航栏留白
        Spacer(modifier = Modifier.height(76.dp))
    }
}

/** 结果行：标签用中性色，数值等宽数字 + 半粗（spec §3 金额一律 tabular numbers）。 */
@Composable
private fun InstallmentRow(label: String, value: String, color: Color = Color.Unspecified) {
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


fun solveAPR(P: BigDecimal, M: BigDecimal, n: Int): BigDecimal? {
    if (M.multiply(BigDecimal(n)).compareTo(P) < 0) return null;
    val lin =
        P.divide(BigDecimal(n), 10, RoundingMode.HALF_UP); if (M.compareTo(
            lin
        ) <= 0
    ) return BigDecimal.ZERO;
    var lo = BigDecimal.ZERO;
    var hi = BigDecimal("0.1"); for (i in 1..100) {
        val mid = lo.add(hi)
            .divide(BigDecimal.valueOf(2), 10, RoundingMode.HALF_UP);
        val f = aprFunc(
            P,
            mid,
            n,
            M
        ); if (f.abs() < BigDecimal("0.00000001")) return mid; if (f > BigDecimal.ZERO) hi =
            mid else lo = mid
    }; return lo.add(hi)
        .divide(BigDecimal.valueOf(2), 10, RoundingMode.HALF_UP)
}


fun aprFunc(
    P: BigDecimal,
    r: BigDecimal,
    n: Int,
    M: BigDecimal
): BigDecimal {
    if (r.compareTo(BigDecimal.ZERO) == 0) return P.divide(
        BigDecimal(n),
        10,
        RoundingMode.HALF_UP
    ).subtract(M);
    val op = BigDecimal.ONE.add(r);
    val pw = op.pow(n); return P.multiply(r).multiply(pw)
        .divide(pw.subtract(BigDecimal.ONE), 10, RoundingMode.HALF_UP)
        .subtract(M)
}

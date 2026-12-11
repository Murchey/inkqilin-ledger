package com.inkqilin.ledger.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.BackHandler
import java.math.BigDecimal
import java.math.RoundingMode
import kotlinx.coroutines.delay
import kotlin.math.pow
import kotlin.math.roundToInt
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.luminance
import com.inkqilin.ledger.ui.component.LiquidCard
import com.inkqilin.ledger.ui.component.LiquidMaterial
import com.inkqilin.ledger.ui.component.LiquidSize
import com.inkqilin.ledger.ui.motion.pressScale
import com.inkqilin.ledger.ui.theme.LiquidColors
import com.inkqilin.ledger.ui.theme.LiquidSpace
import com.inkqilin.ledger.ui.theme.LiquidType
import com.inkqilin.ledger.ui.theme.tabularNumbers
enum class CalcType { COMPOUND_INTEREST, INCOME_TAX, SAVINGS_GOAL, INSTALLMENT, DCA, MATH_DOCS }
enum class DcaFrequency(val label: String, val periodsPerYear: Int) {
    WEEKLY(
        "每周",
        52
    ),
    BIWEEKLY("每两周", 26), MONTHLY("每月", 12)
}

data class DcaYearRecord(
    val year: Int,
    val balance: BigDecimal,
    val totalInvested: BigDecimal,
    val totalProfit: BigDecimal
)

internal val calcItems = listOf(
    Triple(CalcType.COMPOUND_INTEREST, "复利计算器", "计算投资收益和复利增长"),
    Triple(CalcType.INCOME_TAX, "个人所得税", "计算中国个税和税后收入"),
    Triple(CalcType.SAVINGS_GOAL, "储蓄目标", "算进度与管现金流"),
    Triple(CalcType.INSTALLMENT, "分期付款", "揭穿低息幻觉，反推真实APR"),
    Triple(CalcType.DCA, "定投计算器", "长期复利增值与目标规划"),
    Triple(CalcType.MATH_DOCS, "数学原理", "查看所有计算器的公式与算法说明")
)

@Composable
fun CalculatorScreen(
    initialType: String?,
    onUpdateTopBar: (String, (() -> Unit)?) -> Unit = { _, _ -> }
) {
    val initialSelectedCalc = remember(initialType) {
        when (initialType) {
            "compound_interest" -> CalcType.COMPOUND_INTEREST
            "income_tax" -> CalcType.INCOME_TAX
            "savings_goal" -> CalcType.SAVINGS_GOAL
            "installment" -> CalcType.INSTALLMENT
            "dca" -> CalcType.DCA
            else -> null
        }
    }

    var selectedCalc by remember { mutableStateOf<CalcType?>(initialSelectedCalc) }

    // 安全更新 top bar，避免在 compose 树中直接修改导致递归 recomposition
    val currentOnUpdateTopBar by rememberUpdatedState(onUpdateTopBar)
    LaunchedEffect(selectedCalc) {
        val title = when (selectedCalc) {
            null -> "多功能计算"
            CalcType.COMPOUND_INTEREST -> "复利计算器"
            CalcType.INCOME_TAX -> "个人所得税"
            CalcType.SAVINGS_GOAL -> "储蓄目标"
            CalcType.INSTALLMENT -> "分期付款"
            CalcType.DCA -> "定投计算器"
            CalcType.MATH_DOCS -> "数学原理"
        }
        val onBack = selectedCalc?.let { { selectedCalc = null } }
        try {
            currentOnUpdateTopBar(title, onBack)
        } catch (_: Exception) {
            // 忽略 top bar 更新失败，不影响页面渲染
        }
    }

    // 系统返回：计算器详情 → 计算器列表 → 再退出本页
    BackHandler(enabled = selectedCalc != null) {
        selectedCalc = null
    }

    AnimatedContent(
        targetState = selectedCalc,
        transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(200)) },
        label = "CalculatorContent"
    ) { calc ->
        when (calc) {
            null -> CalculatorHubScreen(onSelect = { selectedCalc = it })
            CalcType.COMPOUND_INTEREST -> CompoundInterestScreen()
            CalcType.INCOME_TAX -> PersonalIncomeTaxScreen()
            CalcType.SAVINGS_GOAL -> SavingsGoalScreen()
            CalcType.INSTALLMENT -> InstallmentScreen()
            CalcType.DCA -> DcaScreen()
            CalcType.MATH_DOCS -> MathDocsScreen()
        }
    }
}


@Composable
fun CalculatorHubScreen(onSelect: (CalcType) -> Unit) {
    // Liquid Ink 视觉：页面底由 MainScreen 的全局 LiquidBackdrop 提供，本页只做内容层玻璃化。
    // 颜色一律走 palette / colorScheme，字阶一律 LiquidType，卡片一律 LiquidCard。
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = LiquidSpace.PagePadding, vertical = LiquidSpace.PagePadding),
        verticalArrangement = Arrangement.spacedBy(LiquidSpace.CardGap)
    ) {
        calcItems.forEach { (type, title, desc) ->
            val icon = when (type) {
                CalcType.COMPOUND_INTEREST -> Icons.Default.Star
                CalcType.INCOME_TAX -> Icons.Default.Info
                CalcType.SAVINGS_GOAL -> Icons.Default.Favorite
                CalcType.INSTALLMENT -> Icons.Default.ShoppingCart
                CalcType.DCA -> Icons.Default.Refresh
                CalcType.MATH_DOCS -> Icons.Default.Info
            }
            val interactionSource = remember { MutableInteractionSource() }
            // 圆角 / 内边距 / 实色底 / 细边交给 LiquidCard；
            // pressScale 与 LiquidCard 必须共用同一个 interactionSource，按压动画才收得到事件。
            LiquidCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .pressScale(interactionSource),
                material = LiquidMaterial.Glass,
                size = LiquidSize.Sm,
                onClick = { onSelect(type) },
                interactionSource = interactionSource,
                isDark = isDark
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 38dp 圆形容器 + 品牌 14% 底 + 品牌 tint（与设置页 SettingsLeadingIcon 同一规格）
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .background(color = palette.brand.copy(alpha = 0.14f), shape = CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = palette.brand,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(LiquidSpace.CardGap))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title, style = LiquidType.ListTitle, color = scheme.onSurface)
                        Text(desc, style = LiquidType.Caption, color = scheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}


@Composable
fun OutputRow(label: String, value: String, isHighlight: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            label,
            color = if (isHighlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            value,
            fontWeight = if (isHighlight) FontWeight.Bold else FontWeight.Medium,
            color = if (isHighlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
    }
}


@Composable
fun ResultRow(label: String, value: String, color: Color = Color.Unspecified, bold: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = LiquidType.Body, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            // 金额 / 数字一律等宽数字（spec §3）
            style = LiquidType.Body.tabularNumbers().copy(fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium),
            color = if (color != Color.Unspecified) color else MaterialTheme.colorScheme.onSurface
        )
    }
}


@Composable
fun SelectionContainer(content: @Composable () -> Unit) {
    androidx.compose.foundation.text.selection.SelectionContainer(content = content)
}


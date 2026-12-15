@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.inkqilin.ledger.ui.screens

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.activity.compose.BackHandler
import com.inkqilin.ledger.data.Transaction
import com.inkqilin.ledger.data.TransactionType
import com.inkqilin.ledger.ui.TransactionViewModel
import com.inkqilin.ledger.ui.component.LiquidCard
import com.inkqilin.ledger.ui.component.LiquidMaterial
import com.inkqilin.ledger.ui.component.LiquidSize
import com.inkqilin.ledger.ui.motion.*
import com.inkqilin.ledger.ui.theme.*
import androidx.core.graphics.toColorInt
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToInt

@Composable
fun SwipeableTransactionItem(
    transaction: Transaction,
    viewModel: TransactionViewModel,
    onDelete: () -> Unit,
    onEdit: () -> Unit,
    onClick: () -> Unit = onEdit,
    /** 卡片不透明度 0.08–1；配合首页背景图使用 */
    cardOpacity: Float = 0.8f,
    resolvedCategoryIcon: String? = null,
    resolvedCurrencySymbol: String? = null,
    resolvedIncomeColor: Color? = null,
    resolvedExpenseColor: Color? = null,
    resolvedDateText: String? = null,
    resolvedAmountText: String? = null,
    /** 账户 ID → 展示名；由页面一次性从已加载账户列表解析，避免每行订阅账户表。 */
    transferAccountLabels: Map<Long, String> = emptyMap(),
) {
    val density = LocalDensity.current
    val menuWidth = 120.dp
    val menuWidthPx = with(density) { menuWidth.toPx() }

    var offsetX by remember(transaction.id) { mutableFloatStateOf(0f) }
    val draggableState = rememberDraggableState { delta ->
        val newOffset = (offsetX + delta).coerceIn(-menuWidthPx, 0f)
        offsetX = newOffset
    }

    val expenseColor = resolvedExpenseColor ?: Color(viewModel.expenseColor.collectAsState().value.toColorInt())
    val cardAlpha = cardOpacity.coerceIn(0.08f, 1f)
    val trackAlpha = (cardAlpha * 0.45f).coerceIn(0.06f, 0.55f)
    // 未滑开时不组合操作按钮，避免半透明卡片下图标透出重叠
    val menuProgress = if (menuWidthPx <= 0f) 0f else (-offsetX / menuWidthPx).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            // 滑动轨道的圆角跟随卡片：LiquidCard(Sm) = LiquidRadius.Sm，避免轨道底衬从卡片圆角外露出
            .clip(RoundedCornerShape(LiquidRadius.Sm))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = trackAlpha))
    ) {
        if (menuProgress > 0.02f) {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(menuWidth)
                    .fillMaxHeight()
                    // 操作区用接近不透明底，滑开后不与背景图/上层内容混叠
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f))
                    .graphicsLayer { alpha = menuProgress },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                IconButton(
                    onClick = {
                        offsetX = 0f
                        onEdit()
                    }
                ) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit", tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(
                    onClick = {
                        offsetX = 0f
                        onDelete()
                    }
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = expenseColor)
                }
            }
        }

        Box(
            modifier = Modifier
                .offset { IntOffset(offsetX.roundToInt(), 0) }
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface.copy(alpha = cardAlpha))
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
        ) {
            TransactionItem(
                transaction = transaction,
                viewModel = viewModel,
                onClick = onClick,
                translucent = cardAlpha < 0.95f,
                cardAlpha = cardAlpha,
                resolvedCategoryIcon = resolvedCategoryIcon,
                resolvedCurrencySymbol = resolvedCurrencySymbol,
                resolvedIncomeColor = resolvedIncomeColor,
                resolvedExpenseColor = resolvedExpenseColor,
                resolvedDateText = resolvedDateText,
                resolvedAmountText = resolvedAmountText,
                transferAccountLabels = transferAccountLabels,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
// translucent 保留为调用方的透明度契约（上层底衬 + 这里下发给 LiquidCard.fillAlpha）。
// 卡片本身仍是纯色，只是允许按用户偏好调不透明度，不引入渐变 / 高光。
@Suppress("UNUSED_PARAMETER")

@Composable
fun TransactionItem(
    transaction: Transaction,
    viewModel: TransactionViewModel,
    onClick: () -> Unit = {},
    translucent: Boolean = false,
    /** 卡片实色底的不透明度（用户偏好）；1f = 完全实心 */
    cardAlpha: Float = 1f,
    resolvedCategoryIcon: String? = null,
    resolvedCurrencySymbol: String? = null,
    resolvedIncomeColor: Color? = null,
    resolvedExpenseColor: Color? = null,
    resolvedDateText: String? = null,
    resolvedAmountText: String? = null,
    /** 账户 ID → 展示名；转账行据此显示「转出 → 转入」，未提供时退回分类名。 */
    transferAccountLabels: Map<Long, String> = emptyMap(),
) {
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val dateStr = resolvedDateText ?: remember(transaction.date, locale) {
        SimpleDateFormat("MM月dd日", locale).format(Date(transaction.date))
    }
    val amountText = resolvedAmountText ?: remember(transaction.amount, locale) { String.format(locale, "%.2f", transaction.amount) }
    val icon = resolvedCategoryIcon ?: when (transaction.type) {
        TransactionType.REPAYMENT -> creditRepaymentCategory.icon
        // 转账是内置分类，不依赖分类表；避免每一行再订阅一次分类状态
        TransactionType.TRANSFER -> transferCategory.icon
        else -> viewModel.allCategories.collectAsState().value.firstOrNull {
            it.name == transaction.category && it.type == transaction.type
        }?.icon ?: "📋"
    }
    val currencySymbol = resolvedCurrencySymbol ?: viewModel.allAssets.collectAsState().value.firstOrNull {
        it.code == transaction.currency
    }?.symbol ?: "¥"
    val incomeColor = resolvedIncomeColor ?: Color(viewModel.incomeColor.collectAsState().value.toColorInt())
    val expenseColor = resolvedExpenseColor ?: Color(viewModel.expenseColor.collectAsState().value.toColorInt())

    val interactionSource = remember { MutableInteractionSource() }
    // 卡片材质统一交给 LiquidCard（Glass）：实色底 + 细边、圆角 / 内边距都由组件按 size 决定，
    // 这里不再自写 shape、elevation 与 padding。用户可调的卡片不透明度经 fillAlpha 下发，
    // 透明度低的场景由上层 SwipeableTransactionItem 的底衬透出背景图。
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val transferLabel = remember(transaction, transferAccountLabels) {
        transferAccountsLabel(transaction, transferAccountLabels)
    }
    val displayTitle = if (transaction.type == TransactionType.TRANSFER) {
        transferLabel ?: transaction.category.ifBlank { "转账" }
    } else {
        transaction.category
    }
    val typeBadge = when (transaction.type) {
        TransactionType.REPAYMENT -> "还款"
        TransactionType.TRANSFER -> "转账"
        else -> null
    }
    val badgeColor = if (transaction.type == TransactionType.TRANSFER) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        palette.brand
    }
    // 还款不计入收支，但作为信用卡余额回补以「+」和品牌色单独呈现，避免被看成收入或支出；
    // 转账只是账户间挪动，金额不带正负号并用中性色，避免被读成收入或支出。
    val amountStyle = transactionAmountStyle(
        type = transaction.type,
        incomeColor = incomeColor,
        expenseColor = expenseColor,
        repaymentColor = palette.brand,
        transferColor = MaterialTheme.colorScheme.onSurfaceVariant
    )

    LiquidCard(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interactionSource),
        material = LiquidMaterial.Glass,
        size = LiquidSize.Sm,
        onClick = onClick,
        // 传入外部交互源，pressScale 才能收到按压事件（否则按压缩放动画不生效）
        interactionSource = interactionSource,
        isDark = isDark,
        fillAlpha = cardAlpha.coerceIn(0.08f, 1f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 分类图标：38dp 圆形 + 品牌色 14% 底（与设置页 SettingsLeadingIcon 同一规格）
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(color = palette.brand.copy(alpha = 0.14f), shape = CircleShape),
                contentAlignment = Alignment.Center
            ) {
                // emoji 字形尺寸（非文本字阶），保持图标视觉大小
                Text(text = icon, fontSize = 20.sp)
            }
            Spacer(modifier = Modifier.width(LiquidSpace.CardGap))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = displayTitle,
                        style = LiquidType.ListTitle,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f, fill = false),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (typeBadge != null) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = typeBadge,
                            style = LiquidType.Micro,
                            color = badgeColor,
                            modifier = Modifier
                                .background(badgeColor.copy(alpha = 0.14f), RoundedCornerShape(LiquidRadius.Xs))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
                if (transaction.note.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = transaction.note,
                        style = LiquidType.Caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${amountStyle.sign}${currencySymbol}${amountText}",
                    style = LiquidType.CardTitle.tabularNumbers(),
                    color = amountStyle.color
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = dateStr,
                    style = LiquidType.Micro.tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

internal const val TransferUnknownAccountLabel = "未知账户"
internal const val TransferLabelArrow = " → "

/**
 * 转账行的「转出 → 转入」描述。
 * 账户名由调用方从已加载的账户列表一次性解析后传入；只缺一侧时用占位名，不猜方向。
 * 非转账或两侧都查不到时返回 null，由调用方退回分类名。
 */
internal fun transferAccountsLabel(
    transaction: Transaction,
    accountLabels: Map<Long, String>,
): String? {
    if (transaction.type != TransactionType.TRANSFER) return null
    val source = transaction.bankAccountId
        ?.let { accountLabels[it] }
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
    val destination = transaction.transferToAccountId
        ?.let { accountLabels[it] }
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
    return when {
        source != null && destination != null -> source + TransferLabelArrow + destination
        source != null -> source + TransferLabelArrow + TransferUnknownAccountLabel
        destination != null -> TransferUnknownAccountLabel + TransferLabelArrow + destination
        else -> null
    }
}

/** 账单行的金额符号与颜色：还款用「+」和独立品牌色，转账用无符号中性色，与收入/支出区分。 */
internal data class TransactionAmountStyle(val sign: String, val color: Color)

internal fun transactionAmountStyle(
    type: TransactionType,
    incomeColor: Color,
    expenseColor: Color,
    repaymentColor: Color,
    transferColor: Color = Color.Unspecified,
): TransactionAmountStyle = when (type) {
    TransactionType.INCOME -> TransactionAmountStyle("+", incomeColor)
    TransactionType.EXPENSE -> TransactionAmountStyle("-", expenseColor)
    TransactionType.REPAYMENT -> TransactionAmountStyle("+", repaymentColor)
    TransactionType.TRANSFER -> TransactionAmountStyle("", transferColor)
}

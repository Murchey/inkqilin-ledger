package com.inkqilin.ledger.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.ripple.rememberRipple
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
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
import androidx.core.graphics.toColorInt
import java.text.SimpleDateFormat
import java.util.*


@Composable
internal fun SingleCurrencyOverviewCard(
    periodIncome: Double,
    periodExpense: Double,
    monthlyBudget: Double,
    displayCalendar: Calendar,
    defaultAsset: CurrencyAsset?,
    onMonthClick: () -> Unit,
    enableAnimations: Boolean,
    customColorHex: String? = null,
    translucent: Boolean = false
) {
    val symbol = defaultAsset?.symbol ?: "¥"
    val balance = periodIncome - periodExpense
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val scheme = MaterialTheme.colorScheme
    val assetAccent = if (customColorHex != null) {
        try { Color(android.graphics.Color.parseColor(customColorHex)) } catch (_: Exception) {
            Color(android.graphics.Color.parseColor(com.inkqilin.ledger.util.DEFAULT_HOME_CARD_COLOR_HEX))
        }
    } else {
        Color(android.graphics.Color.parseColor(com.inkqilin.ledger.util.DEFAULT_HOME_CARD_COLOR_HEX))
    }
    val accentColor by animateColorAsState(
        targetValue = assetAccent,
        animationSpec = if (enableAnimations) {
            tween(durationMillis = 180, easing = MotionCurves.FastOutSlowIn)
        } else snap(),
        label = "singleCardColor"
    )

    // Hero 材质：底色 / 顶部高光 / 描边全部由 LiquidCard 提供。
    // 用户自定义色不再铺整卡，只落在币种名旁的小圆点上。
    LiquidCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = LiquidSpace.PagePadding),
        material = LiquidMaterial.Hero,
        size = LiquidSize.Lg,
        isDark = isDark
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AccentDotLabel(
                text = defaultAsset?.name ?: "个人",
                accent = accentColor,
                color = scheme.onSurfaceVariant
            )
            MonthPickerChip(
                displayCalendar = displayCalendar,
                onMonthClick = onMonthClick,
                translucent = translucent
            )
        }

        Spacer(modifier = Modifier.height(LiquidSpace.CardGap))

        // 余额是本卡的视觉主角，纯 onSurface，不用彩色
        Text(
            text = "${symbol}${String.format("%.2f", balance)}",
            style = LiquidType.DisplayL.tabularNumbers(),
            color = scheme.onSurface
        )

        // Budget progress bar (if budget set)
        if (monthlyBudget > 0) {
            Spacer(modifier = Modifier.height(LiquidSpace.CardGap))
            val progress = (periodExpense / monthlyBudget).coerceIn(0.0, 1.0).toFloat()
            val remaining = monthlyBudget - periodExpense
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "预算剩余 ${symbol}${String.format("%.0f", remaining.coerceAtLeast(0.0))}",
                    style = LiquidType.Caption,
                    color = scheme.onSurfaceVariant
                )
                Text(
                    text = "${String.format("%.0f", progress * 100)}%",
                    style = LiquidType.Caption,
                    color = scheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            BudgetBar(progress = progress, isDark = isDark)
        }

        Spacer(modifier = Modifier.height(LiquidSpace.CardPaddingCompact))

        IncomeExpenseRow(
            symbol = symbol,
            income = periodIncome,
            expense = periodExpense,
            isDark = isDark
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MultiCurrencyOverviewCards(
    allAssets: List<CurrencyAsset>,
    currencySummaries: Map<String, CurrencyPeriodSummary>,
    displayCalendar: Calendar,
    onMonthClick: () -> Unit,
    enableAnimations: Boolean,
    translucent: Boolean = false
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    LazyRow(
        contentPadding = PaddingValues(horizontal = LiquidSpace.PagePadding),
        horizontalArrangement = Arrangement.spacedBy(LiquidSpace.CardGap)
    ) {
        items(allAssets, key = { it.id }) { asset ->
            val resolvedColor = resolveCardColor(asset, isDark)
            val accentColor by animateColorAsState(
                targetValue = resolvedColor,
                animationSpec = if (enableAnimations) {
                    tween(durationMillis = 180, easing = MotionCurves.FastOutSlowIn)
                } else snap(),
                label = "multiCardColor_${asset.id}"
            )
            val summary = currencySummaries[asset.code] ?: CurrencyPeriodSummary()
            val income = summary.income
            val expense = summary.expense
            val isDefault = asset.isDefault

            val interactionSource = remember { MutableInteractionSource() }
            val scheme = MaterialTheme.colorScheme

            // Glass 材质：每张卡中性，币种色只做小圆点强调
            LiquidCard(
                modifier = Modifier
                    .width(300.dp)
                    .pressScale(interactionSource)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = {}
                    ),
                material = LiquidMaterial.Glass,
                size = LiquidSize.Md,
                isDark = isDark
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AccentDotLabel(
                            text = asset.name,
                            accent = accentColor,
                            color = scheme.onSurfaceVariant
                        )
                        if (isDefault) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "默认",
                                style = LiquidType.Micro,
                                color = scheme.onSurfaceVariant,
                                modifier = Modifier
                                    .background(
                                        color = scheme.onSurface.copy(alpha = 0.06f),
                                        shape = RoundedCornerShape(LiquidRadius.Xs)
                                    )
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    MonthPickerChip(
                        displayCalendar = displayCalendar,
                        onMonthClick = onMonthClick,
                        translucent = translucent
                    )
                }

                Spacer(modifier = Modifier.height(LiquidSpace.CardGap))

                Text(
                    text = "${asset.symbol}${String.format("%.2f", income - expense)}",
                    style = LiquidType.DisplayL.tabularNumbers(),
                    color = scheme.onSurface
                )

                Spacer(modifier = Modifier.height(LiquidSpace.CardPaddingCompact))

                IncomeExpenseRow(
                    symbol = asset.symbol,
                    income = income,
                    expense = expense,
                    isDark = isDark
                )
            }
        }
    }
}

/**
 * 月份选择控件：首页总览卡里唯一的交互入口，点击回调 [onMonthClick]。
 * 容器用 onSurface 的极低透明度，[translucent] 时略微加强以保证压在背景图上仍可读。
 */
@Composable
private fun MonthPickerChip(
    displayCalendar: Calendar,
    onMonthClick: () -> Unit,
    translucent: Boolean
) {
    Surface(
        shape = RoundedCornerShape(LiquidRadius.Xs),
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (translucent) 0.10f else 0.06f),
        onClick = onMonthClick
    ) {
        Text(
            text = "${displayCalendar.get(Calendar.YEAR)}.${String.format("%02d", displayCalendar.get(Calendar.MONTH) + 1)} ▾",
            style = LiquidType.Caption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

/** 币种名 + 用户自定义色的小圆点（色只做强调，不铺面）。 */
@Composable
private fun AccentDotLabel(
    text: String,
    accent: Color,
    color: Color
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(14.dp)
                .background(color = accent.copy(alpha = 0.18f), shape = CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(color = accent, shape = CircleShape)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = text, style = LiquidType.Caption, color = color)
    }
}

/** 预算进度条：轨道 onSurface 6%，进度 primary，超阈值改用 expense。 */
@Composable
private fun BudgetBar(progress: Float, isDark: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val barShape = remember { RoundedCornerShape(2.dp) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(barShape)
            .background(scheme.onSurface.copy(alpha = 0.06f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress)
                .fillMaxHeight()
                .clip(barShape)
                .background(
                    if (progress > 0.9f) LiquidColors.of(isDark).expense else scheme.primary
                )
        )
    }
}

/** 收入 / 支出两列：标签走 Caption，数字走 ListTitle + 等宽数字与语义色。 */
@Composable
private fun IncomeExpenseRow(
    symbol: String,
    income: Double,
    expense: Double,
    isDark: Boolean
) {
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(32.dp)
    ) {
        Column {
            Text(text = "收入", style = LiquidType.Caption, color = scheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "${symbol}${String.format("%.2f", income)}",
                style = LiquidType.ListTitle.tabularNumbers(),
                color = palette.income
            )
        }
        Column {
            Text(text = "支出", style = LiquidType.Caption, color = scheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "${symbol}${String.format("%.2f", expense)}",
                style = LiquidType.ListTitle.tabularNumbers(),
                color = palette.expense
            )
        }
    }
}

@Composable
internal fun OverviewCardSkeleton() {
    // 与真实总览卡同材质、同圆角（Hero / Lg），加载完成时卡片外形不跳变
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    LiquidCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = LiquidSpace.PagePadding),
        material = LiquidMaterial.Hero,
        size = LiquidSize.Lg,
        isDark = isDark
    ) {
        Box(modifier = Modifier.fillMaxWidth(0.5f).height(20.dp).clip(RoundedCornerShape(4.dp)).shimmer())
        Spacer(modifier = Modifier.height(16.dp))
        Box(modifier = Modifier.fillMaxWidth(0.7f).height(40.dp).clip(RoundedCornerShape(8.dp)).shimmer())
        Spacer(modifier = Modifier.height(16.dp))
        Box(modifier = Modifier.fillMaxWidth().height(16.dp).clip(RoundedCornerShape(4.dp)).shimmer())
    }
}

@Composable
internal fun TrendChartSkeleton() {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = com.inkqilin.ledger.ui.theme.Corners.Lg,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth().frostedGlass(com.inkqilin.ledger.ui.theme.Corners.Lg, isDark)) {
            Column(modifier = Modifier.padding(20.dp)) {
                Box(modifier = Modifier.fillMaxWidth(0.4f).height(18.dp).clip(RoundedCornerShape(4.dp)).shimmer())
                Spacer(modifier = Modifier.height(24.dp))
                Box(modifier = Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(8.dp)).shimmer())
            }
        }
    }
}

@Composable
internal fun TransactionItemSkeleton() {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = com.inkqilin.ledger.ui.theme.Corners.Md,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .shimmer()
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.5f)
                        .height(18.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .shimmer()
                )
            }
        }
    }
}

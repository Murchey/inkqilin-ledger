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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
    // 预算已由首页独立的预算卡（BudgetHalfCard）展示，本卡不再绘制预算区，
    // 参数仅为保持调用点签名不变而保留。
    @Suppress("UNUSED_PARAMETER") monthlyBudget: Double,
    displayCalendar: Calendar,
    defaultAsset: CurrencyAsset?,
    onMonthClick: () -> Unit,
    enableAnimations: Boolean,
    customColorHex: String? = null,
    translucent: Boolean = false,
    stackMode: Boolean = false,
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
            .padding(horizontal = LiquidSpace.PagePadding)
            .then(if (stackMode) Modifier.fillMaxHeight() else Modifier),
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

        // 预算区已迁出：首页第二行的独立预算卡（BudgetHalfCard）负责展示。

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
    translucent: Boolean = false,
    stackMode: Boolean = false,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    LazyRow(
        userScrollEnabled = !stackMode,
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
                    .then(if (stackMode) Modifier.fillParentMaxWidth().fillParentMaxHeight() else Modifier.width(300.dp))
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

// 预算圆环尺寸（对齐效果图 r=26 / stroke-width=6）
private val BudgetRingSize = 52.dp
private val BudgetRingStroke = 6.dp

/**
 * 首页 Bento 布局第二行左侧的**半宽预算卡**。
 *
 * 口径（避免月份 / 币种混算）：
 * - 金额只属于**当前自然月**（[monthLabel]），不随首页月份选择器切换；
 * - 只统计 [currencyCode] 的支出；[budgetExpense] 已由调用方按同月、同币种过滤；
 * - 当首页正在查看其它月份时，卡内标注「仅本月」，不会把所选月份支出套到本月预算上。
 *
 * 结构（贴 [LiquidCard] material = Glass / size = Sm，本组件只负责给外层 Modifier）：
 * - 第一行：标题「本月预算」+ 编辑图标；整卡点击打开预算编辑对话框
 * - 第二行：预算月份 + 币种（非当前所选月份时追加「仅本月」）
 * - 中部：52dp 圆环（轨道 onSurface 6%，进度 brand，>= 90% 转 expense）+ 环心百分比 + 右侧金额
 * - 超支时右侧改为红色「超支 ¥X」；[monthlyBudget] <= 0 或非有限值时退化为「未设置预算 / 点击设置」
 *
 * @param budgetExpense 当前自然月 + [currencyCode] 的支出（已过滤）
 * @param monthlyBudget 月度预算，<= 0 表示未设置
 * @param symbol 币种符号前缀
 * @param currencyCode 币种代码（如 CNY），与默认资产一致
 * @param monthLabel 预算所属月份（如 2026.12）
 * @param isViewingCurrentMonth 首页所选月份是否就是预算所属月份
 * @param isLoading 汇总尚未完成时只显示预算金额，避免用 0 支出画出错误的进度
 * @param isDark 是否暗色（决定取哪套 [LiquidColors]）
 * @param onEditBudget 点击卡片打开预算编辑对话框
 * @param modifier 外层修饰符（Row 里传 weight(1f)）；卡片材质 / 圆角 / 内边距由本组件内部决定
 */
@Composable
internal fun BudgetHalfCard(
    budgetExpense: Double,
    monthlyBudget: Double,
    symbol: String,
    currencyCode: String,
    monthLabel: String,
    isViewingCurrentMonth: Boolean,
    isLoading: Boolean,
    isDark: Boolean,
    onEditBudget: () -> Unit,
    // 只暴露外层 Modifier（用于 Row 里的 weight(1f)），卡片的材质 / 圆角 / 内边距全部由本组件内部决定
    modifier: Modifier = Modifier
) {
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme
    // 非当前所选月份时明确标注预算只统计本月，避免把所选月份支出误读成预算口径。
    val hasBudget = monthlyBudget.isFinite() && monthlyBudget > 0.0
    val monthCaption = if (isViewingCurrentMonth) {
        "$monthLabel · $currencyCode"
    } else {
        "$monthLabel · $currencyCode · 仅本月"
    }

    LiquidCard(
        modifier = modifier.fillMaxWidth(),
        material = LiquidMaterial.Glass,
        size = LiquidSize.Sm,
        onClick = onEditBudget,
        isDark = isDark
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "本月预算",
                style = LiquidType.Caption,
                color = scheme.onSurfaceVariant
            )
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = "编辑本月预算",
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp)
            )
        }

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = monthCaption,
            style = LiquidType.Micro,
            color = scheme.onSurfaceVariant.copy(alpha = 0.8f)
        )

        Spacer(modifier = Modifier.height(8.dp))

        when {
            !hasBudget -> {
                Text(
                    text = "未设置预算",
                    style = LiquidType.Caption,
                    color = scheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "点击设置",
                    style = LiquidType.Caption,
                    color = palette.brand
                )
            }

            isLoading -> {
                Text(
                    text = "预算 ${symbol}${FormatBudgetAmount(monthlyBudget)}",
                    style = LiquidType.CardTitle.tabularNumbers(),
                    color = scheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "统计中…",
                    style = LiquidType.Caption,
                    color = scheme.onSurfaceVariant
                )
            }

            else -> {
                val snapshot = CalculateBudgetSnapshot(monthlyBudget, budgetExpense)
                // 轨道 6% onSurface；进度 brand，接近/超出预算时改用 expense。
                // 两者都是纯色（本卡不画任何 Brush），仍按依赖 remember，避免重组时重复构造。
                val trackColor = remember(scheme.onSurface) { scheme.onSurface.copy(alpha = 0.06f) }
                val progressColor = remember(palette, snapshot.isNearLimit) {
                    if (snapshot.isNearLimit) palette.expense else palette.brand
                }
                val percentLabel = if (snapshot.percent > 999) "999+" else "${snapshot.percent}%"

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(BudgetRingSize),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val strokePx = BudgetRingStroke.toPx()
                            val diameter = this.size.minDimension - strokePx
                            val topLeft = androidx.compose.ui.geometry.Offset(
                                x = (this.size.width - diameter) / 2f,
                                y = (this.size.height - diameter) / 2f
                            )
                            val arcSize = androidx.compose.ui.geometry.Size(diameter, diameter)
                            // 轨道
                            drawArc(
                                color = trackColor,
                                startAngle = -90f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokePx)
                            )
                            // 进度：从 -90° 起画 0..progress，圆角端点
                            if (snapshot.progress > 0f) {
                                drawArc(
                                    color = progressColor,
                                    startAngle = -90f,
                                    sweepAngle = 360f * snapshot.progress,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                                )
                            }
                        }
                        Text(
                            text = percentLabel,
                            style = LiquidType.Micro,
                            color = if (snapshot.isOver) palette.expense else scheme.onSurface
                        )
                    }

                    // 半宽卡横向空间紧张：390dp 机型上环右侧只剩约 70dp，
                    // 间距取 8dp 而非 CardGap(12dp)，把宽度尽量留给金额文字。
                    Spacer(modifier = Modifier.width(8.dp))

                    // 这里**不设** maxLines / ellipsis：390dp 机型上两行金额各占一行（与效果图一致），
                    // 更窄的 360dp 机型会自然折成两行；宁可折行，也不要把金额截成「¥1,8…」。
                    Column(modifier = Modifier.weight(1f)) {
                        if (snapshot.isOver) {
                            Text(
                                text = "超支 ${symbol}${FormatBudgetAmount(snapshot.overBy)}",
                                style = LiquidType.CardTitle.tabularNumbers(),
                                color = palette.expense
                            )
                        } else {
                            Text(
                                text = "剩余 ${symbol}${FormatBudgetAmount(snapshot.remaining)}",
                                style = LiquidType.CardTitle.tabularNumbers(),
                                color = scheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${FormatBudgetAmount(snapshot.expense)} / ${FormatBudgetAmount(snapshot.budget)}",
                            style = LiquidType.Caption.tabularNumbers(),
                            color = scheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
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

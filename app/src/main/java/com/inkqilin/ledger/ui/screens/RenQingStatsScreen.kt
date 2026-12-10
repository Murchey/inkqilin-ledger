@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.inkqilin.ledger.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inkqilin.ledger.data.*
import com.inkqilin.ledger.ui.RenQingViewModel
import com.inkqilin.ledger.ui.component.LiquidCard
import com.inkqilin.ledger.ui.component.LiquidMaterial
import com.inkqilin.ledger.ui.component.LiquidSize
import com.inkqilin.ledger.ui.motion.*
import com.inkqilin.ledger.ui.theme.LiquidColors
import com.inkqilin.ledger.ui.theme.LiquidRadius
import com.inkqilin.ledger.ui.theme.LiquidSpace
import com.inkqilin.ledger.ui.theme.LiquidType
import com.inkqilin.ledger.ui.theme.appButtonElevation
import com.inkqilin.ledger.ui.theme.InkQilinLedgerTheme
import com.inkqilin.ledger.ui.theme.tabularNumbers
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size

@Composable
fun RenQingStatsScreen(
    viewModel: RenQingViewModel,
    tags: List<RenQingTag>,
    onNavigateToMonthDetail: (Int, Int) -> Unit,
    onNavigateToTagStats: (Int) -> Unit = {},
    onNavigateToContactAnalysis: (Int) -> Unit = {}
) {
    val dataLoaded by viewModel.dataLoaded.collectAsState()
    val currentYear = Calendar.getInstance().get(Calendar.YEAR)
    var selectedYear by remember { mutableIntStateOf(currentYear) }
    val allEvents by viewModel.allEvents.collectAsState()
    val allContacts by viewModel.allContacts.collectAsState()
    val yearRange = remember(selectedYear) { viewModel.getYearRange(selectedYear) }
    val yearEvents = remember(allEvents, selectedYear) {
        allEvents.filter { it.date in yearRange.first..yearRange.second }
    }
    val yearGiven = remember(yearEvents) {
        yearEvents.filter { it.direction == RenQingDirection.GIVEN }.sumOf { it.amount }
    }
    val yearReceived = remember(yearEvents) {
        yearEvents.filter { it.direction == RenQingDirection.RECEIVED }.sumOf { it.amount }
    }

    if (!dataLoaded) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            AppleLoadingIndicator()
        }
        return
    }

    val navBarPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().coerceAtLeast(6.dp)

    // Liquid Ink 视觉：页面底由 MainScreen 的全局 LiquidBackdrop 提供，本页只透出、不再铺底。
    // 颜色一律走 palette / colorScheme，字阶一律 LiquidType，卡片一律 LiquidCard。
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = LiquidSpace.PagePadding)
            .padding(top = 8.dp, bottom = navBarPadding + 76.dp)
    ) {
        // 年份切换：玻璃分段条（外框 4dp 内边距），左右箭头为 38dp 品牌圆形图标容器
        LiquidCard(
            modifier = Modifier.fillMaxWidth(),
            material = LiquidMaterial.Glass,
            size = LiquidSize.Sm,
            isDark = isDark,
            contentPadding = 4.dp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatsYearArrow(Icons.Default.KeyboardArrowLeft, "上一年") { selectedYear-- }
                Text(
                    text = "${selectedYear} 年",
                    style = LiquidType.BarTitle.tabularNumbers(),
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center
                )
                StatsYearArrow(Icons.Default.KeyboardArrowRight, "下一年") { selectedYear++ }
            }
        }

        Spacer(modifier = Modifier.height(LiquidSpace.CardGap))

        // 总览
        LiquidCard(
            modifier = Modifier.fillMaxWidth(),
            material = LiquidMaterial.Hero,
            size = LiquidSize.Md,
            isDark = isDark
        ) {
            Text("年度总览", style = LiquidType.BarTitle, color = scheme.onSurface)
            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                StatColumn("收到", yearReceived, palette.income)
                StatColumn("送出", yearGiven, palette.expense)
                val net = yearReceived - yearGiven
                StatColumn(
                    "净额",
                    net,
                    if (net >= 0) palette.income else palette.expense,
                    showSign = true
                )
            }
            if (yearEvents.isEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    "该年还没有人情记录",
                    style = LiquidType.Caption,
                    color = scheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(LiquidSpace.CardGap))

        // 月度趋势
        LiquidCard(
            modifier = Modifier.fillMaxWidth(),
            material = LiquidMaterial.Glass,
            size = LiquidSize.Md,
            isDark = isDark
        ) {
            Text("月度趋势", style = LiquidType.BarTitle, color = scheme.onSurface)
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                "点柱状图看当月明细",
                style = LiquidType.Caption,
                color = scheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))

            val monthlyData = remember(yearEvents) {
                (0..11).map { month ->
                    val mEvents = yearEvents.filter {
                        Calendar.getInstance().apply { timeInMillis = it.date }.get(Calendar.MONTH) == month
                    }
                    Triple(
                        month,
                        mEvents.filter { it.direction == RenQingDirection.GIVEN }.sumOf { it.amount },
                        mEvents.filter { it.direction == RenQingDirection.RECEIVED }.sumOf { it.amount }
                    )
                }
            }
            val maxAmount = remember(monthlyData) {
                monthlyData.maxOf { maxOf(it.second, it.third) }.coerceAtLeast(1.0)
            }
            // 柱体圆角：只换圆角与配色，正负/高度比例沿用原计算
            val barShape = remember { RoundedCornerShape(4.dp) }
            Row(
                modifier = Modifier.fillMaxWidth().height(130.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.Bottom
            ) {
                monthlyData.forEach { (month, given, received) ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(130.dp)
                            .clickable { onNavigateToMonthDetail(selectedYear, month) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(104.dp),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.Bottom,
                                modifier = Modifier.fillMaxHeight()
                            ) {
                                if (given > 0) {
                                    Box(
                                        modifier = Modifier
                                            .width(9.dp)
                                            .height(((given / maxAmount) * 96).dp)
                                            .background(palette.expense, barShape)
                                    )
                                }
                                if (received > 0) {
                                    Box(
                                        modifier = Modifier
                                            .width(9.dp)
                                            .height(((received / maxAmount) * 96).dp)
                                            .background(palette.income, barShape)
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${month + 1}",
                            style = LiquidType.Micro.tabularNumbers(),
                            color = scheme.onSurfaceVariant
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .background(palette.expense, RoundedCornerShape(3.dp))
                )
                Text("  送出", style = LiquidType.Caption, color = scheme.onSurfaceVariant)
                Spacer(modifier = Modifier.width(16.dp))
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .background(palette.income, RoundedCornerShape(3.dp))
                )
                Text("  收到", style = LiquidType.Caption, color = scheme.onSurfaceVariant)
            }
        }

        Spacer(modifier = Modifier.height(LiquidSpace.CardGap))

        // 标签 Top
        val tagStats = remember(yearEvents, tags) {
            tags.mapNotNull { tag ->
                val list = yearEvents.filter { it.tagId == tag.id }
                if (list.isEmpty()) null
                else Triple(tag, list.size, list.sumOf { it.amount })
            }.sortedByDescending { it.third }.take(5)
        }
        LiquidCard(
            modifier = Modifier.fillMaxWidth(),
            material = LiquidMaterial.Glass,
            size = LiquidSize.Md,
            isDark = isDark
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("标签 Top 5", style = LiquidType.BarTitle, color = scheme.onSurface)
                // 次操作：方形品牌 chip（LiquidRadius.Xs + 品牌 14% 底），回调沿用原 TextButton
                StatsSecondaryChip("全部") { onNavigateToTagStats(selectedYear) }
            }
            if (tagStats.isEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text("暂无数据", style = LiquidType.Caption, color = scheme.onSurfaceVariant)
            } else {
                val maxAmount = tagStats.maxOf { it.third }.coerceAtLeast(1.0)
                tagStats.forEach { (tag, count, total) ->
                    val tagColor = try {
                        Color(android.graphics.Color.parseColor(tag.color))
                    } catch (_: Exception) {
                        palette.brand
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 图标沿用 38dp 圆形容器 + 14% 同色底，tint 取标签自带色（数据驱动，非写死）
                        StatsIconBadge(
                            icon = RenQingIcons.iconForTagIconValue(tag.icon),
                            tint = tagColor
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            tag.name,
                            style = LiquidType.ListTitle,
                            color = scheme.onSurface,
                            modifier = Modifier.width(76.dp),
                            maxLines = 1
                        )
                        LinearProgressIndicator(
                            progress = (total / maxAmount).toFloat().coerceIn(0f, 1f),
                            modifier = Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)),
                            color = tagColor,
                            trackColor = scheme.surfaceVariant.copy(alpha = 0.6f)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "¥${String.format(Locale.US, "%.0f", total)}",
                            style = LiquidType.Caption.tabularNumbers(),
                            color = scheme.onSurface
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(LiquidSpace.CardGap))

        // 联系人 Top
        val contactStats = remember(yearEvents, allContacts) {
            yearEvents.groupBy { it.contactName }.map { (name, events) ->
                val contact = allContacts.find { it.name == name }
                Triple(name, contact?.relationship?.label ?: "未知", events.sumOf { it.amount })
            }.sortedByDescending { it.third }.take(5)
        }
        LiquidCard(
            modifier = Modifier.fillMaxWidth(),
            material = LiquidMaterial.Glass,
            size = LiquidSize.Md,
            isDark = isDark
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("联系人 Top 5", style = LiquidType.BarTitle, color = scheme.onSurface)
                StatsSecondaryChip("全部") { onNavigateToContactAnalysis(selectedYear) }
            }
            if (contactStats.isEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text("暂无数据", style = LiquidType.Caption, color = scheme.onSurfaceVariant)
            } else {
                contactStats.forEach { (name, relation, total) ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 首字头像：38dp 品牌圆形 + 品牌 14% 底 + 品牌字
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(color = palette.brand.copy(alpha = 0.14f), shape = CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                name.take(1),
                                style = LiquidType.CardTitle,
                                color = palette.brand
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                name,
                                style = LiquidType.ListTitle,
                                color = scheme.onSurface,
                                maxLines = 1
                            )
                            Text(
                                relation,
                                style = LiquidType.Caption,
                                color = scheme.onSurfaceVariant
                            )
                        }
                        Text(
                            "¥${String.format(Locale.US, "%.0f", total)}",
                            style = LiquidType.ListTitle.tabularNumbers(),
                            color = scheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun StatColumn(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = LiquidType.Caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = LiquidType.ListTitle.tabularNumbers(),
            color = color
        )
    }
}

@Composable
internal fun StatColumn(
    label: String,
    value: Double,
    color: Color,
    showSign: Boolean = false
) {
    StatColumn(
        label = label,
        value = buildString {
            if (showSign && value >= 0) append("+")
            append("¥")
            append(String.format(Locale.US, "%.2f", value))
        },
        color = color
    )
}

/** 年份切换箭头：38dp 品牌圆形图标容器（品牌 14% 底 + 品牌 tint + 20dp 图标）。 */
@Composable
private fun StatsYearArrow(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    // 同一个 interactionSource 同时交给 pressScale 与 clickable，按压缩放才收得到事件
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(color = palette.brand.copy(alpha = 0.14f), shape = CircleShape)
            .pressScale(interactionSource)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(20.dp),
            tint = palette.brand
        )
    }
}

/** 次操作：方形品牌 chip（LiquidRadius.Xs + 品牌 14% 底 + 品牌字）。 */
@Composable
private fun StatsSecondaryChip(label: String, onClick: () -> Unit) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(LiquidRadius.Xs))
            .background(palette.brand.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(label, style = LiquidType.Chip, color = palette.brand)
    }
}

/** 标签/统计行首图标：38dp 圆形容器 + 同色 14% 底 + 20dp 图标。 */
@Composable
private fun StatsIconBadge(
    icon: ImageVector,
    tint: Color,
    contentDescription: String? = null
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(color = tint.copy(alpha = 0.14f), shape = CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(20.dp),
            tint = tint
        )
    }
}

package com.inkqilin.ledger.ui.screens

import android.content.Context
import android.Manifest
import android.app.Activity
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inkqilin.ledger.data.*
import com.inkqilin.ledger.ui.component.LiquidCard
import com.inkqilin.ledger.ui.component.LiquidMaterial
import com.inkqilin.ledger.ui.component.LiquidSize
import com.inkqilin.ledger.ui.motion.pressScale
import com.inkqilin.ledger.ui.theme.LiquidColors
import com.inkqilin.ledger.ui.theme.LiquidRadius
import com.inkqilin.ledger.ui.theme.LiquidSpace
import com.inkqilin.ledger.ui.theme.LiquidType
import com.inkqilin.ledger.ui.theme.tabularNumbers
import com.inkqilin.ledger.util.NotificationHelper
import com.inkqilin.ledger.ui.screens.AppleDatePickerDialog
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BouncyTabItem(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    // 语义里用局部别名，避免 `selected = selected` 这种右侧重名歧义。
    val isSelected = selected
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme
    // pressScale 与 LiquidCard 必须共用同一个 interactionSource，否则按压动画收不到事件。
    val interactionSource = remember { MutableInteractionSource() }

    // 筛选胶囊：LiquidCard(Glass, Sm) 作外框（contentPadding 4.dp 贴边），
    // 内部选中块为品牌色 16% 底 + LiquidRadius.Xs 圆角的方形分段，不用 CircleShape。
    //
    // 交互语义：点击落在卡片自身（LiquidCard 的 onClick 置空），改由下面的 clickable 承担，
    // 这样 role / selected / 点击动作在同一个语义节点上——读屏一次播报「全部，已选中，标签」，
    // 而不是拆成两个可聚焦节点。pressScale 与 clickable 共用同一个 interactionSource，
    // 按压动画照旧触发；indication 置空以保持纯色 Liquid 视觉（无波纹）。
    LiquidCard(
        modifier = modifier
            .heightIn(min = 48.dp)
            .pressScale(interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .semantics { this.selected = isSelected },
        material = LiquidMaterial.Glass,
        size = LiquidSize.Sm,
        onClick = null,
        interactionSource = interactionSource,
        isDark = isDark,
        contentPadding = 4.dp
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(LiquidRadius.Xs))
                .background(if (selected) palette.brand.copy(alpha = 0.16f) else Color.Transparent)
                .padding(horizontal = 14.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                style = LiquidType.CardTitle,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) palette.brand else scheme.onSurfaceVariant
            )
        }
    }
}

// ═══════════════════════════════ Bill List View ═══════════════════════════════

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmptyCycleBillState() {
    val scheme = MaterialTheme.colorScheme
    // 空态与回收站/设置页同一套模板：38dp 品牌色圆形图标容器 + 三级文案。
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            SettingsLeadingIcon(Icons.Default.DateRange)
            Spacer(Modifier.height(LiquidSpace.CardGap))
            Text("还没有周期账单", style = LiquidType.ListTitle, fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface)
            Spacer(Modifier.height(6.dp))
            Text("点击右下角 + 号添加你的第一个周期账单", style = LiquidType.Caption,
                color = scheme.onSurfaceVariant)
            Spacer(Modifier.height(2.dp))
            Text("自动记录周期性支出，轻松管理账单", style = LiquidType.Micro,
                color = scheme.onSurfaceVariant.copy(alpha = 0.7f))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BillListView(
    bills: List<CycleBill>, 
    onGenerate: (CycleBill) -> Unit, 
    onToggle: (CycleBill) -> Unit,
    onEdit: (Long) -> Unit,
    onRecycle: (CycleBill) -> Unit
) {
    if (bills.isEmpty()) {
        EmptyCycleBillState()
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = LiquidSpace.PagePadding,
            end = LiquidSpace.PagePadding,
            top = 4.dp,
            bottom = LiquidSpace.PagePadding
        ),
        verticalArrangement = Arrangement.spacedBy(LiquidSpace.CardGap)
    ) {
        items(bills, key = { it.id }) { bill ->
            CycleBillCard(
                bill, 
                onGenerate = { onGenerate(bill) }, 
                onToggle = { onToggle(bill) },
                onEdit = { onEdit(bill.id) },
                onRecycle = { onRecycle(bill) }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CycleBillCard(
    bill: CycleBill, 
    onGenerate: () -> Unit, 
    onToggle: () -> Unit, 
    onEdit: () -> Unit, 
    onRecycle: () -> Unit
) {
    val context = LocalContext.current
    val now = System.currentTimeMillis()
    val progress = CalculateProgress(bill, now)
    val isOverdue = bill.overdue || now > bill.currentCycleEnd && (bill.lastGeneratedDate == null || bill.lastGeneratedDate!! < bill.currentCycleStart)

    // Liquid Ink：卡片一律 LiquidCard(Glass, Sm)，图标 38dp 圆形容器，字阶一律 LiquidType。
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme
    val icon = if (bill.type == TransactionType.EXPENSE) Icons.Default.KeyboardArrowDown
               else Icons.Default.KeyboardArrowUp

    LiquidCard(
        modifier = Modifier.fillMaxWidth(),
        material = LiquidMaterial.Glass,
        size = LiquidSize.Sm,
        isDark = isDark
    ) {
        // Row 1: 图标 + 名称/分类 + 金额/周期
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SettingsLeadingIcon(icon)
            Spacer(Modifier.width(LiquidSpace.CardGap))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = bill.name,
                    style = LiquidType.ListTitle,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = bill.category,
                    style = LiquidType.Caption,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = FormatAmount(bill.amount),
                    style = LiquidType.CardTitle.tabularNumbers(),
                    color = scheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = when (bill.cycleType) {
                        CycleType.DAILY -> "每日"
                        CycleType.WEEKLY -> "每周"
                        CycleType.MONTHLY -> "每月"
                        CycleType.YEARLY -> "每年"
                    },
                    style = LiquidType.Micro,
                    color = palette.brand
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // 进度条：轨道 onSurface 6%，进度品牌色；进度值仍用原 CalculateProgress 表达式。
        Canvas(modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))) {
            drawRect(scheme.onSurface.copy(alpha = 0.06f))
            drawRect(palette.brand, size = androidx.compose.ui.geometry.Size(size.width * progress, size.height))
        }
        Spacer(Modifier.height(6.dp))

        // 进度百分比 + 下次触发 / 逾期操作
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${String.format("%.0f%%", progress * 100)}",
                style = LiquidType.Caption.tabularNumbers(),
                color = if (isOverdue) scheme.error else scheme.onSurfaceVariant
            )
            if (isOverdue) {
                CycleBillActionPill(
                    text = "逾期 - 点击生成",
                    onClick = onGenerate,
                    contentColor = scheme.error,
                    containerColor = scheme.error.copy(alpha = 0.14f)
                )
            } else {
                Text(
                    text = "下次: ${FormatDate(bill.nextTriggerDate)}",
                    style = LiquidType.Caption.tabularNumbers(),
                    color = scheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // 操作行：编辑 / 生成 / 暂停(恢复) + 移入回收站（危险操作 → error 色）
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            CycleBillActionPill(
                text = "编辑",
                onClick = onEdit,
                modifier = Modifier.weight(1f),
                contentColor = palette.brand,
                containerColor = palette.brand.copy(alpha = 0.14f)
            )
            CycleBillActionPill(
                text = "生成",
                onClick = onGenerate,
                modifier = Modifier.weight(1f),
                contentColor = scheme.onSurface,
                containerColor = scheme.onSurface.copy(alpha = 0.06f)
            )
            CycleBillActionPill(
                text = if (bill.enabled) "暂停" else "恢复",
                onClick = onToggle,
                modifier = Modifier.weight(1f),
                contentColor = scheme.onSurface,
                containerColor = scheme.onSurface.copy(alpha = 0.06f)
            )
            IconButton(onClick = onRecycle, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Delete, contentDescription = "移入回收站", 
                     modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/**
 * 卡片底部操作胶囊：方形（LiquidRadius.Xs）小按钮，pressScale 与 clickable 共用同一个
 * [MutableInteractionSource]，只做呈现与按压反馈，[onClick] 由调用点原样传入。
 */
@Composable
private fun CycleBillActionPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentColor: Color,
    containerColor: Color
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .pressScale(interactionSource)
            .clip(RoundedCornerShape(LiquidRadius.Xs))
            .background(containerColor)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = LiquidType.Chip,
            color = contentColor,
            maxLines = 1
        )
    }
}

/**
 * 列表页顶部的「回收站」入口（页面级常驻，不依赖设置面板）。
 *
 * 只做导航：把调用点给的 [onNavigateRecycleBin] 原样透传（导航图里就是
 * `navController.navigateSingle("recycle_bin")`），不读写任何全局设置、不做持久化。
 * 文案：回收站为空时「回收站」，有内容时「回收站 · N」；点击热区 ≥ 48dp，
 * 语义角色 [Role.Button]，图标仅装饰（contentDescription 为 null，避免读屏重复播报）。
 */
@Composable
fun CycleBillRecycleBinEntry(
    recycleCount: Int,
    onNavigateRecycleBin: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = LiquidSpace.PagePadding)
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(LiquidRadius.Sm))
                .background(scheme.onSurface.copy(alpha = 0.06f))
                .clickable(role = Role.Button, onClick = onNavigateRecycleBin)
                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (recycleCount > 0) "回收站 · $recycleCount" else "回收站",
                    style = LiquidType.Chip,
                    color = scheme.onSurface
                )
            }
        }
    }
}

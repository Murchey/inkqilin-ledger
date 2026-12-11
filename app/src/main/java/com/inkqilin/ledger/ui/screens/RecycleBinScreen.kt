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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inkqilin.ledger.data.*
import com.inkqilin.ledger.util.NotificationHelper
import com.inkqilin.ledger.ui.component.LiquidCard
import com.inkqilin.ledger.ui.component.LiquidMaterial
import com.inkqilin.ledger.ui.component.LiquidSize
import com.inkqilin.ledger.ui.screens.AppleDatePickerDialog
import com.inkqilin.ledger.ui.theme.LiquidColors
import com.inkqilin.ledger.ui.theme.LiquidRadius
import com.inkqilin.ledger.ui.theme.LiquidSpace
import com.inkqilin.ledger.ui.theme.LiquidType
import com.inkqilin.ledger.ui.theme.tabularNumbers
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecycleBinScreen(
    onBack: () -> Unit, 
    onUpdateTopBar: ((String?, (() -> Unit)?) -> Unit)? = null,
    context: Context = LocalContext.current
) {
    val repos = com.inkqilin.ledger.data.repository.LedgerRepositories.get(context)
    val cycleBillDao by remember { derivedStateOf { repos.cycleBills } }
    val recycledBills by cycleBillDao.getAllRecycledCycleBills().collectAsState(initial = emptyList())
    var filterDays by remember { mutableIntStateOf(0) }
    var showConfirmClear by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // Set top bar title
    DisposableEffect(Unit) {
        onUpdateTopBar?.invoke("回收站", onBack)
        onDispose {
            onUpdateTopBar?.invoke(null, null)
        }
    }

    // Liquid Ink 视觉：页面底由外层 MainScreen 的全局 LiquidBackdrop 提供，本页只透出、不再铺底。
    // 颜色一律走 palette / colorScheme，字阶一律 LiquidType，卡片一律 LiquidCard。
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme

    Column(modifier = Modifier.fillMaxSize()) {
            // 筛选分段控件：LiquidCard(Glass, Sm) 作外框，内部两等分；
            // 选中块为品牌色 16% 底 + Xs 圆角，文字品牌色 SemiBold。onClick 与文案保持不变。
            LiquidCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = LiquidSpace.PagePadding)
                    .padding(top = 8.dp),
                material = LiquidMaterial.Glass,
                size = LiquidSize.Sm,
                contentPadding = 4.dp,
                isDark = isDark
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(Pair(0, "全部"), Pair(7, "近7天")).forEach {(days, label) ->
                        val isActive = filterDays == days
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(LiquidRadius.Xs))
                                .background(
                                    if (isActive) palette.brand.copy(alpha = 0.16f) else Color.Transparent
                                )
                                .clickable { filterDays = days }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = LiquidType.CardTitle,
                                color = if (isActive) palette.brand else scheme.onSurfaceVariant,
                                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
            }

            val filtered = if (filterDays == 0) recycledBills
                           else recycledBills.filter { System.currentTimeMillis() - it.recycleTime <= 7 * 86_400_000L }

            if (filtered.isEmpty()) {
                // 空态：38dp 品牌色圆形图标容器 + Body 文案，与设置页图标容器同一套模板。
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        SettingsLeadingIcon(Icons.Default.DeleteOutline)
                        Spacer(modifier = Modifier.height(LiquidSpace.CardGap))
                        Text("回收站为空", style = LiquidType.Body, color = scheme.onSurfaceVariant)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = LiquidSpace.PagePadding,
                        end = LiquidSpace.PagePadding,
                        top = 12.dp,
                        bottom = LiquidSpace.PagePadding
                    ),
                    verticalArrangement = Arrangement.spacedBy(LiquidSpace.CardGap)
                ) {
                    items(filtered, key = { it.originalId }) { recycled ->
                        // 条目模板：LiquidCard(Glass, Sm) + 38dp 品牌色图标容器 + ListTitle / Caption + 恢复胶囊。
                        // 恢复逻辑与调用顺序完全沿用原实现。
                        LiquidCard(
                            modifier = Modifier.fillMaxWidth(),
                            material = LiquidMaterial.Glass,
                            size = LiquidSize.Sm,
                            isDark = isDark
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SettingsLeadingIcon(Icons.Default.DeleteOutline)
                                Spacer(modifier = Modifier.width(LiquidSpace.CardGap))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = recycled.name,
                                        style = LiquidType.ListTitle,
                                        color = scheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "被回收于 ${FormatDate(recycled.recycleTime)}",
                                        style = LiquidType.Caption.tabularNumbers(),
                                        color = scheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(LiquidRadius.Xs))
                                        .background(palette.brand.copy(alpha = 0.14f))
                                        .clickable(role = Role.Button) {
                                            scope.launch {
                                                try {
                                                    cycleBillDao.deleteRecycledCycleBill(recycled.originalId)
                                                    val restored = CycleBill(
                                                        id = recycled.originalId, name = recycled.name, type = recycled.type,
                                                        amount = recycled.amount, category = recycled.category, cycleType = recycled.cycleType,
                                                        startDate = recycled.startDate, enabled = recycled.enabled,
                                                        reminderEnabled = recycled.reminderEnabled, advanceMinutes = recycled.advanceMinutes,
                                                        generationMode = recycled.generationMode, note = recycled.note, colorHex = recycled.colorHex
                                                    )
                                                    cycleBillDao.insertCycleBill(restored)
                                                } catch (e: Exception) {}
                                            }
                                        }
                                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "恢复",
                                        style = LiquidType.Chip,
                                        color = palette.brand
                                    )
                                }
                            }
                        }
                    }
                }
            }
    }
    
    // Confirmation dialog for clearing recycle bin
    if (showConfirmClear) {
        AlertDialog(
            onDismissRequest = { showConfirmClear = false },
            title = { Text("确认清空回收站？") },
            text = { Text("此操作将永久删除所有已回收的周期账单，且无法恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        try {
                            recycledBills.forEach { cycleBillDao.deleteRecycledCycleBill(it.originalId) }
                        } catch (e: Exception) {}
                        showConfirmClear = false
                    }
                }) {
                    Text("确认清空", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { showConfirmClear = false }) { Text("取消") } }
        )
    }
}

package com.inkqilin.ledger.ui.screens

import android.content.Context
import android.Manifest
import android.app.Activity
import android.os.Build
import android.content.pm.PackageManager
import android.widget.Toast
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
import androidx.core.content.ContextCompat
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
import kotlinx.coroutines.CancellationException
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
    // 正在恢复中的回收记录 id：连点时按钮禁用，避免两次恢复并发撞主键。
    val restoringIds = remember { mutableStateListOf<Long>() }

    // 已恢复成功、但因通知权限被拒而暂时没排上提醒的账单 id。
    // 授权回调里用它们重新读库并排期——否则会出现「授权成功但提醒其实没生效」的假象。
    val pendingReminderIds = remember { mutableStateListOf<Long>() }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            val pending = pendingReminderIds.toList()
            pendingReminderIds.clear()
            if (pending.isEmpty()) return@rememberLauncherForActivityResult
            if (!granted) {
                // 明确告知「没排上」，而不是让用户以为提醒已经生效。
                Toast.makeText(
                    context,
                    "未授予通知权限：账单已恢复，提醒暂未开启；可稍后在系统设置里开启通知，再打开该账单的提醒",
                    Toast.LENGTH_LONG
                ).show()
                return@rememberLauncherForActivityResult
            }
            // 授权成功：按 id 重新读库，只给「仍然 enabled 且开着提醒」的账单补排。
            // 回调可能晚于用户的后续操作（例如又把账单停用/回收了），所以不能直接用恢复时的快照。
            scope.launch {
                var scheduled = 0
                var failure: String? = null
                pending.forEach { id ->
                    val current = runCatching { repos.cycleBills.getCycleBillById(id) }
                        .onFailure { if (it is CancellationException) throw it }
                        .getOrNull()
                        ?: return@forEach
                    // 回调可能晚于用户的后续操作，这里按当前状态重新判定，而不是复用恢复时的快照。
                    val plan = PlanRestoredReminder(current, System.currentTimeMillis(), true)
                    when (plan.action) {
                        RestoredReminderAction.SCHEDULE -> {
                            val note = ScheduleRestoredReminder(context, current)
                            if (note == null) scheduled++ else failure = note
                        }
                        RestoredReminderAction.CANCEL ->
                            NotificationHelper.cancelCycleBillNotification(context, current.id)
                        RestoredReminderAction.SKIP_PAST ->
                            NotificationHelper.cancelCycleBillReminder(context, current.id)
                        // 授权回调里 granted=true，不会走到这里；留作穷尽分支。
                        RestoredReminderAction.REQUEST_PERMISSION -> Unit
                    }
                }
                val message = when {
                    failure != null ->
                        "通知权限已授予，但提醒未能排上（" + failure + "）；账单已恢复"
                    scheduled > 0 -> "通知权限已授予，提醒已排上"
                    else -> "通知权限已授予；该账单当前不需要提醒，未排期"
                }
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            }
        }
    )

    /**
     * 回收站恢复：先原子落库（写账单 + 删回收记录同一事务），提交成功后再重建提醒。
     *
     * 关键语义：
     * - 落库失败 → 事务回滚，回收记录仍在，界面明确提示失败并可重试，不会丢数据。
     * - 提醒重建/通知权限失败 → 只影响提醒，绝不回滚已提交的账单，也不会让恢复显示为失败。
     * - 重复点击 / id 撞车 → 不产生重复账单、不覆盖其他账单（见 CycleBillRestoreResult）。
     */
    fun restoreFromRecycleBin(recycled: RecycledCycleBill) {
        if (recycled.originalId in restoringIds) return
        restoringIds.add(recycled.originalId)
        scope.launch {
            try {
                // 回收记录只存用户可编辑字段，生命周期日期无从还原：
                // 统一把账单放回「包含当前时间」的那个周期，不回补历史自动交易。
                val restored = recycled.ToRestoredCycleBill(System.currentTimeMillis())
                val result = try {
                    repos.cycleBills.restoreRecycledCycleBill(restored)
                } catch (e: CancellationException) {
                    // 协程取消（离开页面等）不是写入失败：原样抛出，不伪装成 Toast 里的数据错误。
                    throw e
                } catch (e: Exception) {
                    Toast.makeText(
                        context,
                        "恢复失败：${recycled.name} 未能写回，回收记录已保留，可重试",
                        Toast.LENGTH_LONG
                    ).show()
                    return@launch
                }
                when (result) {
                    CycleBillRestoreResult.RESTORED -> {
                        // 事务已提交。之后的提醒动作全部与数据库解耦：失败只提示，不回滚。
                        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                            PackageManager.PERMISSION_GRANTED
                        val reminderNote = RebuildRestoredReminder(context, restored, granted) { needsPermission ->
                            // 权限未授予：登记 id，授权成功后由回调在「账单已落库」的前提下重排提醒。
                            if (needsPermission.id !in pendingReminderIds) {
                                pendingReminderIds.add(needsPermission.id)
                            }
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            "提醒待授权，授予后将自动排期"
                        }
                        Toast.makeText(
                            context,
                            if (reminderNote == null) "已恢复「${restored.name}」到当前周期"
                            else "已恢复「${restored.name}」到当前周期；$reminderNote",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    CycleBillRestoreResult.ALREADY_RESTORED ->
                        Toast.makeText(context, "「${recycled.name}」已恢复过，未重复创建", Toast.LENGTH_SHORT).show()
                    CycleBillRestoreResult.ID_CONFLICT ->
                        Toast.makeText(
                            context,
                            "恢复失败：账单编号已被其他账单占用，未覆盖对方；回收记录已保留",
                            Toast.LENGTH_LONG
                        ).show()
                    CycleBillRestoreResult.RECYCLE_NOT_FOUND ->
                        Toast.makeText(context, "该回收记录已不存在", Toast.LENGTH_SHORT).show()
                }
            } finally {
                restoringIds.remove(recycled.originalId)
            }
        }
    }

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
                                        .clickable(
                                            role = Role.Button,
                                            enabled = recycled.originalId !in restoringIds
                                        ) { restoreFromRecycleBin(recycled) }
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

/**
 * 真正把一条账单的提醒排进 AlarmManager。**在数据库事务提交之后**调用，
 * 因此这里无论发生什么都只影响提醒，绝不会回滚已落库的账单。
 *
 * 返回 null 表示「提醒已经处理到位」；返回非 null 是给用户看的原因说明。
 * 注意：advanceMinutes 只在 [PlanRestoredReminder] 里扣一次；
 * [NotificationHelper.scheduleCycleBillReminder] 直接使用传入的 triggerAt，内部不再二次扣减。
 */
private fun ScheduleRestoredReminder(context: Context, restored: CycleBill): String? {
    return try {
        NotificationHelper.scheduleCycleBillReminder(
            context,
            restored.id,
            restored.name,
            restored.amount,
            if (restored.type == TransactionType.INCOME) "收入" else "支出",
            RestoredReminderTriggerAt(restored),
            restored.advanceMinutes
        )
        null
    } catch (e: Exception) {
        "提醒未能重建"
    }
}

/**
 * 恢复成功后的提醒处理入口。返回值会拼进 Toast，用户能看见提醒到底有没有生效。
 *
 * 语义：
 * - 账单被禁用 / 未开启提醒 → 取消该 id 残留闹钟，静默处理（用户本来就不要提醒）。
 * - 提醒时刻已过 → 取消残留闹钟并说明，账单已保存。
 * - 通知权限被拒 → **不**在这里假装成功：把账单交给 [onNeedsPermission]，
 *   由调用方决定是拉起授权并在回调里重排，还是明确提示「稍后开启」。
 * - 其他异常 → 吞掉并说明，绝不向上抛（事务已提交，抛出去会误导成恢复失败）。
 */
private fun RebuildRestoredReminder(
    context: Context,
    restored: CycleBill,
    notificationsGranted: Boolean,
    onNeedsPermission: (CycleBill) -> String?
): String? {
    val plan = PlanRestoredReminder(restored, System.currentTimeMillis(), notificationsGranted)
    return try {
        when (plan.action) {
            RestoredReminderAction.CANCEL -> {
                NotificationHelper.cancelCycleBillNotification(context, restored.id)
                null
            }
            RestoredReminderAction.SKIP_PAST -> {
                // 记账已提交，这里只是没有可排的闹钟：取消可能残留的旧闹钟即可。
                NotificationHelper.cancelCycleBillReminder(context, restored.id)
                "提醒时刻已过，本期不再提醒"
            }
            RestoredReminderAction.REQUEST_PERMISSION -> onNeedsPermission(restored)
            RestoredReminderAction.SCHEDULE -> ScheduleRestoredReminder(context, restored)
        }
    } catch (e: Exception) {
        "提醒未能重建，账单本身已保存"
    }
}

package com.inkqilin.ledger.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.inkqilin.ledger.ui.TransactionViewModel
import com.inkqilin.ledger.ui.component.LiquidCard
import com.inkqilin.ledger.ui.component.LiquidMaterial
import com.inkqilin.ledger.ui.component.LiquidSize
import com.inkqilin.ledger.ui.theme.LiquidColors
import com.inkqilin.ledger.ui.theme.LiquidRadius
import com.inkqilin.ledger.ui.theme.LiquidSpace
import com.inkqilin.ledger.ui.theme.LiquidType
import com.inkqilin.ledger.ui.theme.tabularNumbers
import com.inkqilin.ledger.util.AutoBackupStatus
import com.inkqilin.ledger.util.BackupFrequency
import com.inkqilin.ledger.util.BackupSchedule
import com.inkqilin.ledger.util.CloudBackupManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 自动备份计划二级页：本地 / 云端各一份。
 * [target] = "local" | "cloud"
 */
@Composable
fun BackupAutoScheduleScreen(
    viewModel: TransactionViewModel,
    target: String
) {
    val isLocal = target != "cloud"
    val schedule by if (isLocal) {
        viewModel.localBackupSchedule.collectAsState()
    } else {
        viewModel.cloudBackupSchedule.collectAsState()
    }
    val cloudProvider by viewModel.cloudBackupProvider.collectAsState()
    val status by if (isLocal) {
        viewModel.localBackupStatus.collectAsState()
    } else {
        viewModel.cloudBackupStatus.collectAsState()
    }

    // Liquid Ink 视觉：页面底由 MainScreen 的全局 LiquidBackdrop 提供，本页只透出、不再铺底。
    val scheme = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(horizontal = LiquidSpace.PagePadding, vertical = 12.dp)
    ) {
        Text(
            if (isLocal) "自动备份（本地）" else "自动备份（云端）",
            style = LiquidType.ScreenTitle,
            color = scheme.onSurface
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "自动备份文件名以 auto_backup 开头，与手动备份区分。" +
                if (!isLocal) "\n自动备份使用所选云端服务：${cloudProvider.label}。" else "",
            style = LiquidType.Body,
            color = scheme.onSurfaceVariant
        )
        Spacer(Modifier.height(LiquidSpace.SectionGap))

        AutoBackupScheduleForm(
            schedule = schedule,
            onChange = { transform ->
                if (isLocal) viewModel.updateLocalBackupSchedule(transform)
                else viewModel.updateCloudBackupSchedule(transform)
            }
        )

        Spacer(Modifier.height(LiquidSpace.CardGap))
        AutoBackupStatusCard(status)
    }
}

@Composable
private fun AutoBackupStatusCard(status: AutoBackupStatus) {
    val formatter = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val scheme = MaterialTheme.colorScheme
    LiquidCard(
        modifier = Modifier.fillMaxWidth(),
        material = LiquidMaterial.Glass,
        size = LiquidSize.Sm,
        isDark = isDark
    ) {
        Text("最近状态", style = LiquidType.CardTitle, color = scheme.onSurface)
        Spacer(Modifier.height(4.dp))
        if (status.lastSuccessAt > 0L) {
            Text(
                "最近成功：${formatter.format(Date(status.lastSuccessAt))}" +
                    (status.lastSuccessName?.let { "（$it" } ?: "") +
                    if (status.lastSuccessName != null && status.lastSuccessSize > 0L) {
                        "，${CloudBackupManager.formatSize(status.lastSuccessSize)}）"
                    } else if (status.lastSuccessName != null) {
                        "）"
                    } else {
                        ""
                    },
                style = LiquidType.Caption.tabularNumbers(),
                color = scheme.onSurface
            )
        } else {
            Text("最近成功：暂无记录", style = LiquidType.Caption, color = scheme.onSurface)
        }
        status.lastError?.takeIf { it.isNotBlank() }?.let { error ->
            Spacer(Modifier.height(2.dp))
            Text(
                "最近失败：$error",
                style = LiquidType.Caption,
                color = scheme.error
            )
        }
        status.cleanupWarning?.takeIf { it.isNotBlank() }?.let { warning ->
            Spacer(Modifier.height(2.dp))
            Text(
                "清理提示：$warning",
                style = LiquidType.Caption,
                color = scheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun AutoBackupScheduleForm(
    schedule: BackupSchedule,
    onChange: ((BackupSchedule) -> BackupSchedule) -> Unit
) {
    // 密钥用本地草稿：避免 DataStore 异步回写导致光标前移/丢字
    var passwordDraft by remember { mutableStateOf(schedule.autoPassword) }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme
    val xsShape = remember { RoundedCornerShape(LiquidRadius.Xs) }

    LiquidCard(
        modifier = Modifier.fillMaxWidth(),
        material = LiquidMaterial.Glass,
        size = LiquidSize.Sm,
        isDark = isDark
    ) {
        Text("备份时机", style = LiquidType.CardTitle, color = scheme.onSurface)
        Spacer(Modifier.height(8.dp))
        FrequencyOptions(
            selected = schedule.frequency,
            onSelected = { frequency ->
                onChange { it.copy(frequency = frequency) }
            }
        )

        when (schedule.frequency) {
            BackupFrequency.WEEKLY -> {
                Spacer(Modifier.height(16.dp))
                WeeklyDayOptions(
                    selectedWeekday = schedule.weekday,
                    onSelected = { weekday -> onChange { it.copy(weekday = weekday) } }
                )
            }

            BackupFrequency.MONTHLY -> {
                Spacer(Modifier.height(16.dp))
                MonthlyDayOptions(
                    selectedDay = schedule.dayOfMonth,
                    onSelected = { day -> onChange { it.copy(dayOfMonth = day) } }
                )
            }

            else -> Unit
        }

        Spacer(Modifier.height(16.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.weight(1f)) {
                Text("删除上次自动备份", style = LiquidType.ListTitle, color = scheme.onSurface)
                Text(
                    "仅删除 auto_backup 文件，手动备份保留",
                    style = LiquidType.Caption,
                    color = scheme.onSurfaceVariant
                )
            }
            Switch(
                checked = schedule.deletePreviousAuto,
                onCheckedChange = { checked ->
                    onChange { it.copy(deletePreviousAuto = checked) }
                }
            )
        }

        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = passwordDraft,
            onValueChange = { new ->
                passwordDraft = new
                onChange { it.copy(autoPassword = new) }
            },
            label = { Text("自动备份密钥（可选）", style = LiquidType.Caption) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            supportingText = {
                Text("填入后自动备份将加密；留空则不加密", style = LiquidType.Caption)
            },
            modifier = Modifier.fillMaxWidth(),
            shape = xsShape,
            textStyle = LiquidType.Body,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = palette.brand,
                cursorColor = palette.brand,
                focusedLabelColor = palette.brand
            )
        )
    }
}

/** 所有频率同时可见，最后一项横跨整行避免留下半格空白。 */
@Composable
private fun FrequencyOptions(
    selected: BackupFrequency,
    onSelected: (BackupFrequency) -> Unit
) {
    val frequencies = BackupFrequency.entries
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        frequencies.take(4).chunked(2).forEach { rowFrequencies ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowFrequencies.forEach { frequency ->
                    FrequencyOptionCard(
                        frequency = frequency,
                        selected = frequency == selected,
                        onClick = { onSelected(frequency) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        frequencies.getOrNull(4)?.let { frequency ->
            FrequencyOptionCard(
                frequency = frequency,
                selected = frequency == selected,
                onClick = { onSelected(frequency) },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * 频次选择按钮：分类/选择类按钮一律方角（LiquidRadius.Xs），不用 CircleShape。
 * 选中 = 品牌 14% 底 + 品牌描边 + 品牌字色 + 勾选图标；未选中透出卡片玻璃底。
 */
@Composable
private fun FrequencyOptionCard(
    frequency: BackupFrequency,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme
    val shape = remember { RoundedCornerShape(LiquidRadius.Xs) }
    Box(
        modifier = modifier
            .heightIn(min = 58.dp)
            .clip(shape)
            .background(if (selected) palette.brand.copy(alpha = 0.14f) else Color.Transparent)
            .border(
                width = 1.dp,
                color = if (selected) {
                    palette.brand.copy(alpha = 0.55f)
                } else {
                    scheme.outlineVariant.copy(alpha = 0.55f)
                },
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = frequency.label,
                modifier = Modifier.weight(1f),
                style = LiquidType.ListTitle,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) palette.brand else scheme.onSurface
            )
            if (selected) {
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "已选择",
                    modifier = Modifier.size(18.dp),
                    tint = palette.brand
                )
            }
        }
    }
}

@Composable
private fun WeeklyDayOptions(
    selectedWeekday: Int,
    onSelected: (Int) -> Unit
) {
    val weekLabels = listOf("日", "一", "二", "三", "四", "五", "六")
    Column {
        Text(
            "每周备份日",
            style = LiquidType.Chip,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            weekLabels.forEachIndexed { index, label ->
                DateOption(
                    label = label,
                    selected = selectedWeekday == index + 1,
                    onClick = { onSelected(index + 1) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun MonthlyDayOptions(
    selectedDay: Int,
    onSelected: (Int) -> Unit
) {
    val days = (1..31).toList()
    val listState = rememberLazyListState()
    val selectedIndex = (selectedDay - 1).coerceIn(0, days.lastIndex)

    // 页面重新进入或外部配置加载完成时，让当前日期落在可见区域。
    LaunchedEffect(selectedIndex) {
        listState.animateScrollToItem(selectedIndex)
    }

    Column {
        Text(
            "每月备份日",
            style = LiquidType.Chip,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        LazyRow(
            state = listState,
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(horizontal = 2.dp)
        ) {
            items(days) { day ->
                DateOption(
                    label = "${day}日",
                    selected = day == selectedDay,
                    onClick = { onSelected(day) },
                    modifier = Modifier.width(48.dp)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "超过当月天数则按月末执行",
            style = LiquidType.Caption,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** 日期选择按钮：方角（LiquidRadius.Xs）+ 品牌 14% 选底色，数字用等宽数字。 */
@Composable
private fun DateOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme
    val shape = remember { RoundedCornerShape(LiquidRadius.Xs) }
    Box(
        modifier = modifier
            .height(40.dp)
            .clip(shape)
            .background(if (selected) palette.brand.copy(alpha = 0.14f) else Color.Transparent)
            .border(
                width = 1.dp,
                color = if (selected) {
                    palette.brand.copy(alpha = 0.55f)
                } else {
                    scheme.outlineVariant.copy(alpha = 0.55f)
                },
                shape = shape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = LiquidType.Chip.tabularNumbers(),
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) palette.brand else scheme.onSurface
        )
    }
}

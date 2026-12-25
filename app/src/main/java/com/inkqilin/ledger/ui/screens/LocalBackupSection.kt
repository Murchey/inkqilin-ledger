@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.inkqilin.ledger.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.inkqilin.ledger.ui.component.LiquidCard
import com.inkqilin.ledger.ui.component.LiquidMaterial
import com.inkqilin.ledger.ui.component.LiquidSize
import com.inkqilin.ledger.ui.theme.LiquidColors
import com.inkqilin.ledger.ui.theme.LiquidSpace
import com.inkqilin.ledger.ui.theme.LiquidType
import com.inkqilin.ledger.util.CloudBackupManager
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 本地备份分区（纯视觉层）：向页面级 LazyColumn 追加设置卡、历史标题与记录 items。
 *
 * 九个回调、全部启用条件、上次备份文案、安全副本判定与文件列表信息都保持原样：
 * - 立即备份 / 刷新 / 导入文件：`!working` 才可点；
 * - 文件信息：始终可点（与改造前一致，不参与 working 判定）；
 * - 从安全副本恢复：`hasSafetyCopy && !working` 才可点，无副本时按钮文案降级为「无安全副本」；
 * - 记录的导出 / 恢复 / 删除：`!working` 才可点，避免与正在进行的备份 / 恢复冲突。
 *
 * 设置卡与历史标题各占一个普通 item（随页面滚出视口）；每条记录是独立的 lazy item，
 * 使用文件绝对路径作为稳定 key，长列表只组合视口附近的条目。
 */
internal fun LazyListScope.LocalBackupSection(
    lastInfo: String?,
    backups: List<File>,
    working: Boolean,
    hasSafetyCopy: Boolean,
    onBackupNow: () -> Unit,
    onRefresh: () -> Unit,
    onRestore: (File) -> Unit,
    onDelete: (File) -> Unit,
    onExport: (File) -> Unit,
    onRestoreSafety: () -> Unit,
    onShowFileInfo: () -> Unit,
    onImport: () -> Unit
) {
    item(key = "local-settings", contentType = "backup-settings") {
        LocalBackupSettingsCard(
            lastInfo = lastInfo,
            working = working,
            hasSafetyCopy = hasSafetyCopy,
            onBackupNow = onBackupNow,
            onRefresh = onRefresh,
            onRestoreSafety = onRestoreSafety,
            onShowFileInfo = onShowFileInfo,
            onImport = onImport
        )
    }

    item(key = "local-history-heading", contentType = "backup-heading") {
        Column(modifier = Modifier.fillMaxWidth()) {
            Spacer(Modifier.height(LiquidSpace.SectionGap))
            Text(
                "本地备份历史",
                style = LiquidType.BarTitle,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(8.dp))
        }
    }

    if (backups.isEmpty()) {
        item(key = "local-empty", contentType = "backup-empty") {
            BackupEmptyStateCard(
                text = "还没有本地备份，点「立即本地备份」创建。",
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 160.dp)
            )
        }
    } else {
        // 记录是真正的 lazy items：key = 文件绝对路径（应用私有 backups 目录内唯一且稳定）。
        // 每条记录单独成卡，不再把所有 File 塞进外层 Column.forEach 一次性组合。
        items(
            items = backups,
            key = { file -> "local-record:${file.absolutePath}" },
            contentType = { "backup-record" }
        ) { file ->
            LocalBackupRecordCard(
                file = file,
                working = working,
                onRestore = { onRestore(file) },
                onDelete = { onDelete(file) },
                onExport = { onExport(file) }
            )
        }
    }
}

/** 本地备份设置卡：按钮与安全副本提示保持原样，仅把主题读取放在 composable 内。 */
@Composable
private fun LocalBackupSettingsCard(
    lastInfo: String?,
    working: Boolean,
    hasSafetyCopy: Boolean,
    onBackupNow: () -> Unit,
    onRefresh: () -> Unit,
    onRestoreSafety: () -> Unit,
    onShowFileInfo: () -> Unit,
    onImport: () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme

    LiquidCard(
        modifier = Modifier.fillMaxWidth(),
        material = LiquidMaterial.Glass,
        size = LiquidSize.Md,
        isDark = isDark
    ) {
        Text("本地备份", style = LiquidType.CardTitle, color = scheme.onSurface)
        Spacer(Modifier.height(6.dp))
        Text(
            "完整打包账本数据库、相册图片、首页背景图与应用设置，保存在应用私有目录。卸载应用会丢失，重要备份请「导出」到文件；换机无损迁移请使用加密备份。",
            style = LiquidType.Caption,
            color = scheme.onSurfaceVariant
        )
        if (lastInfo != null) {
            Spacer(Modifier.height(6.dp))
            Text(lastInfo, style = LiquidType.Caption, color = palette.brand)
        }
        Spacer(Modifier.height(14.dp))
        // 主操作：等宽两列，避免挤在一行
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BackupPrimaryButton(
                text = "立即备份",
                onClick = onBackupNow,
                modifier = Modifier.weight(1f),
                enabled = !working
            )
            BackupSecondaryButton(
                text = "刷新",
                onClick = onRefresh,
                modifier = Modifier.weight(1f),
                enabled = !working
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BackupSecondaryButton(
                text = "导入文件",
                onClick = onImport,
                modifier = Modifier.weight(1f),
                enabled = !working
            )
            BackupSecondaryButton(
                text = "文件信息",
                onClick = onShowFileInfo,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(8.dp))
        BackupSecondaryButton(
            text = if (hasSafetyCopy) "从安全副本恢复" else "无安全副本",
            onClick = onRestoreSafety,
            modifier = Modifier.fillMaxWidth(),
            enabled = hasSafetyCopy && !working
        )
        if (hasSafetyCopy) {
            Spacer(Modifier.height(6.dp))
            Text(
                "检测到「恢复前安全副本」，若当前账本异常可用它回滚。",
                style = LiquidType.Caption,
                color = palette.brand
            )
        }
    }
}

/** 一条本地备份记录卡：导出 / 恢复 / 删除在 working 时全部禁用，避免并发冲突。 */
@Composable
private fun LocalBackupRecordCard(
    file: File,
    working: Boolean,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
    onExport: () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme

    LiquidCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        material = LiquidMaterial.Glass,
        size = LiquidSize.Sm,
        isDark = isDark,
        contentPadding = 0.dp
    ) {
        ListItem(
            headlineContent = {
                Text(
                    file.name,
                    style = LiquidType.ListTitle,
                    color = scheme.onSurface,
                    softWrap = true
                )
            },
            supportingContent = {
                Text(
                    buildString {
                        append(CloudBackupManager.formatSize(file.length()))
                        append(" · ")
                        append(SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(file.lastModified())))
                        if (file.name.contains("_enc")) {
                            append(" · 已加密")
                        }
                    },
                    style = LiquidType.Caption,
                    color = scheme.onSurfaceVariant
                )
            },
            trailingContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // 导出 / 恢复 / 删除：working 为真（备份、恢复、导入、删除等处理中）时全部禁用。
                    TextButton(
                        onClick = onExport,
                        enabled = !working,
                        colors = ButtonDefaults.textButtonColors(contentColor = palette.brand)
                    ) {
                        Text("导出", style = LiquidType.ListTitle, maxLines = 1)
                    }
                    TextButton(
                        onClick = onRestore,
                        enabled = !working,
                        colors = ButtonDefaults.textButtonColors(contentColor = palette.brand)
                    ) {
                        Text("恢复", style = LiquidType.ListTitle, maxLines = 1)
                    }
                    IconButton(onClick = onDelete, enabled = !working) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "删除",
                            modifier = Modifier.size(20.dp),
                            tint = scheme.error
                        )
                    }
                }
            },
            colors = settingsListItemColors()
        )
    }
}

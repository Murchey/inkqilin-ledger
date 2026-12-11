@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.inkqilin.ledger.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.inkqilin.ledger.ui.component.LiquidCard
import com.inkqilin.ledger.ui.component.LiquidMaterial
import com.inkqilin.ledger.ui.component.LiquidSize
import com.inkqilin.ledger.ui.theme.LiquidColors
import com.inkqilin.ledger.ui.theme.LiquidRadius
import com.inkqilin.ledger.ui.theme.LiquidSpace
import com.inkqilin.ledger.ui.theme.LiquidType
import com.inkqilin.ledger.util.CloudBackupManager
import com.inkqilin.ledger.util.CosConfig
import com.inkqilin.ledger.util.CosObjectMeta

@Composable
internal fun ColumnScope.CloudBackupSection(
    cosConfig: CosConfig,
    lastInfo: String?,
    backups: List<CosObjectMeta>,
    isLoadingList: Boolean,
    working: Boolean,
    onBackupNow: () -> Unit,
    onRefresh: () -> Unit,
    onRestore: (CosObjectMeta) -> Unit,
    onDelete: (CosObjectMeta) -> Unit,
    onConfigure: () -> Unit
) {
    CloudBackupDisplaySection(
        configured = cosConfig.isConfigured,
        subtitle = if (cosConfig.isConfigured) "腾讯云 COS · ${cosConfig.host}" else "未配置 COS，请填写密钥与存储桶 URL。",
        unconfiguredText = "尚未配置对象存储，请点「配置云备份」设置。",
        lastInfo = lastInfo,
        backups = backups,
        describe = {
            CloudBackupDisplayItem(it.key, it.size, it.lastModified.take(19).replace('T', ' '))
        },
        isLoadingList = isLoadingList,
        working = working,
        onBackupNow = onBackupNow,
        onRefresh = onRefresh,
        onRestore = onRestore,
        onDelete = onDelete,
        onConfigure = onConfigure
    )
}

internal data class CloudBackupDisplayItem(
    val path: String,
    val size: Long,
    val lastModified: String
)

/**
 * 云端 / WebDAV 备份共用版式（纯视觉层）：LiquidCard 实色卡 + LiquidType 字阶 +
 * 品牌实色主操作 / 品牌描边次操作。
 *
 * 所有回调、启用条件、凭据与文件信息文案、空态文案都与改造前逐字一致，只换表面与字阶。
 */
@Composable
internal fun <T> ColumnScope.CloudBackupDisplaySection(
    configured: Boolean,
    subtitle: String,
    unconfiguredText: String,
    lastInfo: String?,
    backups: List<T>,
    describe: (T) -> CloudBackupDisplayItem,
    isLoadingList: Boolean,
    working: Boolean,
    onBackupNow: () -> Unit,
    onRefresh: () -> Unit,
    onRestore: (T) -> Unit,
    onDelete: (T) -> Unit,
    onConfigure: () -> Unit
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
        Text("云端备份", style = LiquidType.CardTitle, color = scheme.onSurface)
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = LiquidType.Caption,
            color = scheme.onSurfaceVariant
        )
        if (lastInfo != null) {
            Spacer(Modifier.height(6.dp))
            Text(lastInfo, style = LiquidType.Caption, color = palette.brand)
        }
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 未配置时主操作改为「配置云备份」，与改造前的 onClick 分支完全一致。
            BackupPrimaryButton(
                text = if (configured) "立即云备份" else "配置云备份",
                onClick = if (configured) onBackupNow else onConfigure,
                modifier = Modifier.weight(1f),
                enabled = !working
            )
            // 列表加载中仍用按钮内的小号进度环，禁用条件保持 configured && !working && !isLoadingList。
            BackupSecondaryButton(
                text = "刷新",
                onClick = onRefresh,
                modifier = Modifier.weight(1f),
                enabled = configured && !working && !isLoadingList,
                loading = isLoadingList
            )
        }
    }

    Spacer(Modifier.height(LiquidSpace.SectionGap))
    Text("云端备份历史", style = LiquidType.BarTitle, color = scheme.onSurface)
    Spacer(Modifier.height(8.dp))

    if (!configured) {
        BackupEmptyStateCard(
            text = unconfiguredText,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        )
    } else if (backups.isEmpty() && !isLoadingList) {
        BackupEmptyStateCard(
            text = "还没有云备份，点「立即云备份」创建第一份。",
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 360.dp)
                .weight(1f)
        )
    } else {
        LiquidCard(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 360.dp)
                .weight(1f),
            material = LiquidMaterial.Glass,
            size = LiquidSize.Sm,
            isDark = isDark,
            contentPadding = 0.dp
        ) {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(backups, key = { describe(it).path }) { item ->
                    val displayItem = describe(item)
                    ListItem(
                        headlineContent = {
                            Text(
                                displayItem.path.substringAfterLast('/'),
                                style = LiquidType.ListTitle,
                                color = scheme.onSurface,
                                softWrap = true
                            )
                        },
                        supportingContent = {
                            Text(
                                buildString {
                                    append(CloudBackupManager.formatSize(displayItem.size))
                                    append(" · ")
                                    append(displayItem.lastModified)
                                    if (displayItem.path.contains("_enc")) {
                                        append(" · 已加密")
                                    }
                                },
                                style = LiquidType.Caption,
                                color = scheme.onSurfaceVariant
                            )
                        },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = { onRestore(item) },
                                    enabled = !working && !isLoadingList,
                                    colors = ButtonDefaults.textButtonColors(contentColor = palette.brand)
                                ) {
                                    Text("恢复", style = LiquidType.ListTitle, maxLines = 1)
                                }
                                IconButton(
                                    onClick = { onDelete(item) },
                                    enabled = !working && !isLoadingList
                                ) {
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
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = scheme.outlineVariant.copy(alpha = 0.6f)
                    )
                }
            }
        }
    }
}

/**
 * 备份页主操作：品牌实色底 + 品牌前景色，文字走 [LiquidType.BarTitle]。
 *
 * 只做外观；[onClick] / [enabled] 由调用点原样传入，语义与改造前一致。
 * 不覆写高度与内边距，沿用 Material3 默认 40dp / 48dp 触控区，保持既有可点击尺寸。
 */
@Composable
internal fun BackupPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme
    val shape = remember { RoundedCornerShape(LiquidRadius.Xs) }

    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = shape,
        colors = ButtonDefaults.buttonColors(
            containerColor = palette.brand,
            contentColor = palette.onBrand,
            disabledContainerColor = scheme.onSurface.copy(alpha = 0.12f),
            disabledContentColor = scheme.onSurfaceVariant
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        elevation = null
    ) {
        Text(text = text, style = LiquidType.BarTitle, maxLines = 1)
    }
}

/**
 * 备份页次操作：品牌色细描边 + 品牌色文字，高度同样沿用 Material3 默认值。
 *
 * [loading] 为真时按钮内容换成小号品牌色进度环（用于云备份列表加载态），
 * 文字与禁用条件仍由调用点决定。
 */
@Composable
internal fun BackupSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme
    val shape = remember { RoundedCornerShape(LiquidRadius.Xs) }

    OutlinedButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = shape,
        border = BorderStroke(
            width = 1.dp,
            color = if (enabled) {
                palette.brand.copy(alpha = 0.45f)
            } else {
                scheme.onSurface.copy(alpha = 0.12f)
            }
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = palette.brand,
            disabledContentColor = scheme.onSurfaceVariant
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = palette.brand
            )
        } else {
            Text(text = text, style = LiquidType.BarTitle, maxLines = 1)
        }
    }
}

/**
 * 备份页空态卡：与列表卡同材质同圆角，只显示一行居中说明文案。
 *
 * [modifier] 由调用点决定高度与权重，保持改造前的占位行为。
 */
@Composable
internal fun BackupEmptyStateCard(
    text: String,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val scheme = MaterialTheme.colorScheme

    LiquidCard(
        modifier = modifier,
        material = LiquidMaterial.Glass,
        size = LiquidSize.Sm,
        isDark = isDark,
        contentPadding = 0.dp
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = text,
                style = LiquidType.Body,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(24.dp)
            )
        }
    }
}

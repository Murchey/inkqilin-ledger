package com.inkqilin.ledger.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.ripple.rememberRipple
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
internal fun AnomalyAlertCard(
    transactions: List<Transaction>,
    allTransactions: List<Transaction>,
    isLoading: Boolean = false,
    onRefresh: () -> Unit = {}
) {
    val anomalies = remember(transactions, allTransactions) {
        DetectAnomalies(transactions, allTransactions)
    }

    if (anomalies.isEmpty()) return

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    LiquidCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = LiquidSpace.PagePadding),
        material = LiquidMaterial.Glass,
        size = LiquidSize.Md,
        isDark = isDark
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AnomalyLeadingIcon(Icons.Default.Notifications)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "消费提醒",
                        style = LiquidType.CardTitle,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${anomalies.size}",
                        style = LiquidType.Micro.tabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onRefresh,
                    enabled = !isLoading,
                    modifier = Modifier.size(32.dp)
                ) {
                    if (isLoading) {
                        AppleLoadingIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2f,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "刷新",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            anomalies.forEach { anomaly ->
                AnomalyAlertItem(anomaly)
                if (anomaly != anomalies.last()) {
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
internal fun AnomalyAlertCard(
    aiAlerts: List<com.inkqilin.ledger.service.AiAlert>,
    isFailed: Boolean,
    isLoading: Boolean = false,
    onRefresh: () -> Unit = {}
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    LiquidCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = LiquidSpace.PagePadding),
        material = LiquidMaterial.Glass,
        size = LiquidSize.Md,
        isDark = isDark
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AnomalyLeadingIcon(
                        icon = Icons.Default.Notifications,
                        tint = if (isFailed) MaterialTheme.colorScheme.error else null
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "消费提醒",
                        style = LiquidType.CardTitle,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!isFailed && aiAlerts.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${aiAlerts.size}",
                            style = LiquidType.Micro.tabularNumbers(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isFailed) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = "分析失败",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onRefresh,
                    enabled = !isLoading,
                    modifier = Modifier.size(32.dp)
                ) {
                    if (isLoading) {
                        AppleLoadingIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2f,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "刷新",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (isFailed) {
                Text(
                    text = "AI 分析暂不可用，请检查 API 配置或点击刷新按钮重试",
                    style = LiquidType.Body,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (aiAlerts.isEmpty()) {
                Text(
                    text = "暂无消费提醒，继续保持良好习惯！",
                    style = LiquidType.Body,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                aiAlerts.forEachIndexed { index, alert ->
                    AiAnomalyAlertItem(alert)
                    if (index < aiAlerts.size - 1) {
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }
        }
    }
}

@Composable
internal fun AiAnomalyAlertItem(alert: com.inkqilin.ledger.service.AiAlert) {
    var expanded by remember { mutableStateOf(false) }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    // 严重度色走 token 层（原先为写死 hex），条目本身的点击行为不变
    val alertColor = when (alert.severity) {
        "warning" -> palette.expense
        else -> palette.warn
    }
    val alertIcon = when (alert.severity) {
        "warning" -> Icons.Default.Warning
        else -> Icons.Default.Info
    }

    LiquidCard(
        modifier = Modifier.fillMaxWidth(),
        material = LiquidMaterial.Glass,
        size = LiquidSize.Sm,
        onClick = { expanded = !expanded },
        isDark = isDark
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                AnomalyLeadingIcon(alertIcon)
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = alert.title,
                    style = LiquidType.ListTitle,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                text = alert.percent,
                style = LiquidType.CardTitle.tabularNumbers(),
                color = alertColor
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(top = 8.dp)) {
                Text(
                    text = alert.detail,
                    style = LiquidType.Caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun AnomalyAlertItem(anomaly: AnomalyInfo) {
    var expanded by remember { mutableStateOf(false) }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    LiquidCard(
        modifier = Modifier.fillMaxWidth(),
        material = LiquidMaterial.Glass,
        size = LiquidSize.Sm,
        onClick = { expanded = !expanded },
        isDark = isDark
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                AnomalyLeadingIcon(anomaly.icon)
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = anomaly.title,
                    style = LiquidType.ListTitle,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                text = anomaly.changePercent,
                style = LiquidType.CardTitle.tabularNumbers(),
                color = anomaly.color
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(top = 8.dp)) {
                Text(
                    text = anomaly.detail,
                    style = LiquidType.Caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * 卡片内图标容器：38dp 圆形 + 品牌色 14% 底，图标 20dp、品牌色 tint。
 * 与设置页 SettingsLeadingIcon 同一套视觉规格；[tint] 仅在需要语义色（如失败态）时覆盖。
 */
@Composable
private fun AnomalyLeadingIcon(icon: ImageVector, tint: Color? = null) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val iconTint = tint ?: palette.brand
    Box(
        modifier = Modifier
            .size(38.dp)
            .background(color = iconTint.copy(alpha = 0.14f), shape = CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(20.dp)
        )
    }
}

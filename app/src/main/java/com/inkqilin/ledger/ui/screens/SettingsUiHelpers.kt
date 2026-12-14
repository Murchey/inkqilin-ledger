@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.inkqilin.ledger.ui.screens

import android.content.Context
import android.content.Intent
import android.Manifest
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inkqilin.ledger.data.*
import com.inkqilin.ledger.ui.*
import com.inkqilin.ledger.ui.motion.*
import com.inkqilin.ledger.ui.theme.*
import com.inkqilin.ledger.util.*
import com.inkqilin.ledger.util.NotificationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

internal fun isNotificationServiceEnabled(context: Context): Boolean {
    return runCatching { NotificationCaptureMonitor.hasPermission(context) }.getOrDefault(false)
}

/**
 * 设置抽屉统一展开/收起动画。
 * 进入与退出使用同一 spring（与「从收起展开」一致），避免展开/收起手感不一致。
 */
@Composable
internal fun SettingsDrawer(
    visible: Boolean,
    content: @Composable () -> Unit,
) {
    val sizeSpec = spring<IntSize>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )
    val alphaSpec = tween<Float>(durationMillis = 200)
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(animationSpec = sizeSpec) + fadeIn(animationSpec = alphaSpec),
        exit = shrinkVertically(animationSpec = sizeSpec) + fadeOut(animationSpec = alphaSpec),
    ) {
        // AnimatedVisibility 的内容槽会把多个直接子元素叠放（类似 Box）。
        // 抽屉里现在可能有多张卡，统一用 Column 纵向排布，避免相互覆盖。
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

@Composable
internal fun SettingsSectionHeader(
    title: String,
    summary: String,
    expanded: Boolean,
    onClick: () -> Unit
) {
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "settingsDrawerArrow",
    )
    ListItem(
        headlineContent = { Text(title, style = MaterialTheme.typography.titleMedium) },
        supportingContent = { Text(summary) },
        trailingContent = {
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                modifier = Modifier.rotate(arrowRotation),
            )
        },
        colors = settingsListItemColors(),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = LiquidSpace.PagePadding, vertical = 4.dp)
            .semantics { stateDescription = if (expanded) "已展开" else "已收起" }
            .settingsRowClickable(onClick),
    )
}

/**
 * 设置项左侧图标容器：38dp 圆形容器 + 品牌色 14% 底，图标 20dp、品牌色 tint。
 *
 * 只换容器与配色，不参与任何交互；[contentDescription] 沿用调用点原来的取值。
 */
@Composable
internal fun SettingsLeadingIcon(icon: ImageVector, contentDescription: String? = null) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    Box(
        modifier = Modifier
            .size(38.dp)
            .background(color = palette.brand.copy(alpha = 0.14f), shape = CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = palette.brand,
            modifier = Modifier.size(20.dp)
        )
    }
}

internal fun Modifier.settingsRowClickable(onClick: () -> Unit): Modifier =
    fillMaxWidth()
        .heightIn(min = 48.dp)
        .clip(RoundedCornerShape(4.dp))
        .clickable(role = Role.Button, onClick = onClick)

@Composable
internal fun SettingsGroupCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    OutlinedCard(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        content = content,
    )
}

@Composable
internal fun settingsListItemColors(): ListItemColors =
    ListItemDefaults.colors(containerColor = Color.Transparent)

@Composable
internal fun SettingsAppHeroCard(appMode: AppMode, versionName: String) {
    val scheme = MaterialTheme.colorScheme

    SettingsGroupCard(
        modifier = Modifier.fillMaxWidth().padding(horizontal = LiquidSpace.PagePadding),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 40.dp, minHeight = 40.dp)
                    .background(color = scheme.primaryContainer, shape = CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "墨",
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onPrimaryContainer
                )
            }
            Spacer(modifier = Modifier.width(LiquidSpace.CardGap))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "墨麒麟记账",
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface
                )
                Text(
                    text = if (appMode == AppMode.SMART) "智能版 · 本机数据 + AI 分析" else "基础版 · 数据仅存本机",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant
                )
            }
            Text(
                text = versionName,
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
        }
    }
}

@Composable
internal fun AnimatedPressButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }

    Button(
        onClick = onClick,
        modifier = modifier.pressScale(interactionSource),
        interactionSource = interactionSource,
        elevation = appButtonElevation(),
        content = content
    )
}

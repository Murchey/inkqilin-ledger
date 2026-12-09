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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inkqilin.ledger.data.*
import com.inkqilin.ledger.ui.*
import com.inkqilin.ledger.ui.component.LiquidCard
import com.inkqilin.ledger.ui.component.LiquidMaterial
import com.inkqilin.ledger.ui.component.LiquidSize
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
    // 分区标题与卡片同一条左边缘：水平边距由标题自己持有（LazyColumn 不再加页面边距），
    // 上 24dp（LiquidSpace.SectionGap）/ 下 8dp 为 spec 的分区间距。
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = LiquidSpace.PagePadding)
            .padding(top = LiquidSpace.SectionGap, bottom = 8.dp)
            .clip(RoundedCornerShape(LiquidRadius.Xs))
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = LiquidType.BarTitle, color = MaterialTheme.colorScheme.onSurface)
            Text(summary, style = LiquidType.Caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(
            imageVector = Icons.Default.KeyboardArrowDown,
            contentDescription = if (expanded) "收起" else "展开",
            modifier = Modifier.rotate(arrowRotation).size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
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

/** 设置项 ListItem 配色：容器透明，让 LiquidCard 的玻璃材质透出来。 */
@Composable
internal fun settingsListItemColors(): ListItemColors =
    ListItemDefaults.colors(containerColor = Color.Transparent)

/**
 * 「应用版本」分区顶部的模式卡（spec D）：Hero 材质 + 品牌渐变圆形 App 图标 + 名称 / 副标题 / 版本号。
 *
 * 纯展示，无点击、无状态；[appMode] 只用于决定副标题文案，[versionName] 由调用点读取。
 */
@Composable
internal fun SettingsAppHeroCard(appMode: AppMode, versionName: String) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme
    // 品牌渐变按 palette 缓存，重组时不重建 Brush
    val iconBrush = remember(palette) {
        Brush.linearGradient(listOf(palette.brand, palette.brandAlt))
    }

    LiquidCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = LiquidSpace.PagePadding),
        material = LiquidMaterial.Hero,
        size = LiquidSize.Lg,
        isDark = isDark
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(brush = iconBrush, shape = CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "墨",
                    style = LiquidType.BarTitle,
                    color = Color.White
                )
            }
            Spacer(modifier = Modifier.width(LiquidSpace.CardGap))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "墨麒麟记账",
                    style = LiquidType.CardTitle,
                    color = scheme.onSurface
                )
                Text(
                    text = if (appMode == AppMode.SMART) "智能版 · 本机数据 + AI 分析" else "基础版 · 数据仅存本机",
                    style = LiquidType.Caption,
                    color = scheme.onSurfaceVariant
                )
            }
            Text(
                text = versionName,
                style = LiquidType.Micro.tabularNumbers(),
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

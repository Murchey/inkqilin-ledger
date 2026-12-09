@file:OptIn(ExperimentalMaterial3Api::class)
package com.inkqilin.ledger.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.activity.compose.BackHandler
import com.inkqilin.ledger.data.AssetFlow
import com.inkqilin.ledger.data.AssetFlowType
import com.inkqilin.ledger.data.CurrencyAsset
import com.inkqilin.ledger.data.UserAsset
import com.inkqilin.ledger.data.UserAssetType
import com.inkqilin.ledger.ui.TransactionViewModel
import com.inkqilin.ledger.ui.component.LiquidCard
import com.inkqilin.ledger.ui.component.LiquidMaterial
import com.inkqilin.ledger.ui.component.LiquidSize
import com.inkqilin.ledger.ui.theme.LiquidColors
import com.inkqilin.ledger.ui.theme.LiquidPalette
import com.inkqilin.ledger.ui.theme.LiquidSpace
import com.inkqilin.ledger.ui.theme.LiquidType
import com.inkqilin.ledger.ui.theme.tabularNumbers
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs



@Composable
internal fun AssetCard(
    asset: UserAsset,
    currencies: List<CurrencyAsset>,
    onClick: () -> Unit,
    onEdit: (UserAsset) -> Unit,
    onDelete: () -> Unit
) {
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme
    // 资产类型色：只决定图标的呈现色，映射本身在文件末尾维护
    val typeColor = assetTypeColor(asset.type, palette, scheme)
    // 涨跌幅由列表页通过 CompositionLocal 传入（只做呈现）；没有数据时回退到"修改于"日期
    val changePercent = LocalAssetChangePercent.current
    // 持平（含无变动）用 onSurfaceVariant，不用绿色
    val changeColor = when {
        changePercent == null -> scheme.onSurfaceVariant
        changePercent > 0.0001 -> palette.income
        changePercent < -0.0001 -> palette.expense
        else -> scheme.onSurfaceVariant
    }

    LiquidCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = LiquidSpace.PagePadding),
        material = LiquidMaterial.Glass,
        size = LiquidSize.Sm,
        isDark = isDark,
        onClick = { onClick() }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 类型图标：38dp 圆形，底色为类型色 16%，图标同色 20dp
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(typeColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    iconForAssetType(asset.type),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = typeColor
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    asset.name,
                    style = LiquidType.ListTitle,
                    color = scheme.onSurface
                )
                if (asset.note.isNotBlank()) {
                    Text(
                        asset.note,
                        style = LiquidType.Caption,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    "${currencySymbolOf(asset.currency, currencies)} ${amountFormat.format(asset.currentValue)}",
                    style = LiquidType.ListTitle.tabularNumbers(),
                    color = scheme.onSurface
                )
                if (changePercent != null) {
                    Text(
                        text = "${if (changePercent > 0.0001) "+" else ""}${String.format("%.1f", changePercent)}%",
                        style = LiquidType.Caption.tabularNumbers(),
                        color = changeColor
                    )
                } else {
                    Text(
                        "修改于 ${dateFormat.format(Date(asset.lastUpdated))}",
                        style = LiquidType.Caption,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }

            IconButton(onClick = { onEdit(asset) }) {
                Icon(
                    Icons.Default.Edit,
                    contentDescription = "编辑",
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                )
            }

            IconButton(onClick = { showDeleteConfirm = true }) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = "删除",
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
                )
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("确认删除") },
            text = { Text("确定要删除「${asset.name}」吗？相关的流转记录不会自动删除。") },
            confirmButton = {
                TextButton(onClick = {
                    onDelete()
                    showDeleteConfirm = false
                }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("取消")
                }
            }
        )
    }
}

/**
 * 持仓行的涨跌幅（百分比，null = 无可用数据，卡片回退显示"修改于"日期）。
 *
 * 仅用于呈现：数值仍由 [AssetManagementScreen] 里既有的 `assetAppreciation` 提供，
 * 用 CompositionLocal 传递是为了不改动 [AssetCard] 既有的函数签名与参数。
 */
internal val LocalAssetChangePercent = staticCompositionLocalOf<Double?> { null }

/**
 * 资产类型 → 数据色（分布条与持仓图标共用）。
 *
 * 颜色全部取自 [LiquidPalette] 与 [MaterialTheme] 的 colorScheme，不写死任何 hex。
 * 类型与色相的对应关系是纯呈现约定：固定映射，不参与任何数据计算。
 */
internal fun assetTypeColor(
    type: UserAssetType,
    palette: LiquidPalette,
    scheme: ColorScheme
): ComposeColor = when (type) {
    UserAssetType.REAL_ESTATE -> palette.brand
    UserAssetType.VEHICLE -> palette.warn
    UserAssetType.STOCK -> palette.brandAlt
    UserAssetType.FUND -> scheme.tertiary
    UserAssetType.INSURANCE -> scheme.secondary
    UserAssetType.DEPOSIT -> scheme.primary
    UserAssetType.DIGITAL -> palette.expense
    UserAssetType.OTHER -> scheme.onSurfaceVariant
}

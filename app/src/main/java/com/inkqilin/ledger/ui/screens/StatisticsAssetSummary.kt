package com.inkqilin.ledger.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.core.graphics.toColorInt
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.BackHandler
import androidx.navigation.NavController
import com.inkqilin.ledger.data.AssetFlow
import com.inkqilin.ledger.data.AssetFlowType
import com.inkqilin.ledger.data.Category
import com.inkqilin.ledger.data.Transaction
import com.inkqilin.ledger.data.TransactionType
import com.inkqilin.ledger.data.UserAsset
import com.inkqilin.ledger.data.UserAssetType
import com.inkqilin.ledger.ui.TransactionViewModel
import com.inkqilin.ledger.ui.component.LiquidCard
import com.inkqilin.ledger.ui.component.LiquidMaterial
import com.inkqilin.ledger.ui.component.LiquidSize
import com.inkqilin.ledger.ui.motion.*
import com.inkqilin.ledger.ui.theme.*
import com.inkqilin.ledger.util.AppMode
import com.inkqilin.ledger.util.FormatMoney
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * 资产统计卡。
 *
 * 只接收与当前统计币种一致的资产/流水，避免把 USD 资产按 ¥ 加进 CNY 合计；
 * 章节标题上的币种 code 是可核对的真实口径。
 */
@Composable
fun StatisticsAssetSummaryCard(
    allUserAssets: List<UserAsset>,
    userAssetTotalValue: Double,
    assetValueChange: Double,
    assetChangePercent: Double,
    assetPeriodEndValue: Double,
    onNavigateAssets: () -> Unit,
    allAssetFlows: List<AssetFlow>,
    periodStartMs: Long,
    periodEndMs: Long,
    currencyCode: String,
    currencySymbol: String,
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    LiquidCard(
        modifier = modifier.fillMaxWidth(),
        material = LiquidMaterial.Glass,
        size = LiquidSize.Md,
        isDark = isDark,
        onClick = onNavigateAssets
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "资产统计",
                    style = LiquidType.CardTitle,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "共 ${allUserAssets.size} 项 · $currencyCode",
                    style = LiquidType.Caption.tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            val changePrefix = if (assetValueChange >= 0) "+" else ""
            val changeColor = when {
                assetValueChange > 0 -> palette.income
                assetValueChange < 0 -> palette.expense
                else -> MaterialTheme.colorScheme.onSurface
            }
            Text(
                text = "$changePrefix$currencySymbol${FormatMoney(assetValueChange)}",
                style = LiquidType.DisplayM.tabularNumbers(),
                color = changeColor
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val percentPrefix = if (assetChangePercent >= 0) "+" else ""
                Text(
                    text = "$percentPrefix${String.format(Locale.getDefault(), "%.1f", assetChangePercent)}%",
                    style = LiquidType.ListTitle.tabularNumbers(),
                    color = changeColor.copy(alpha = 0.8f)
                )
                Text(
                    text = "期末 $currencySymbol${FormatMoney(assetPeriodEndValue)}",
                    style = LiquidType.Caption.tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(12.dp))

            val typeChangeMap = remember(allAssetFlows, allUserAssets, periodStartMs, periodEndMs) {
                val periodFlows = allAssetFlows.filter { it.date in periodStartMs..periodEndMs }
                val assetTypeMap = allUserAssets.associate { it.id to it.type }
                mutableMapOf<UserAssetType, Double>().apply {
                    periodFlows.forEach { flow ->
                        val assetType = assetTypeMap[flow.assetId] ?: return@forEach
                        val change = when (flow.flowType) {
                            AssetFlowType.INCREASE -> flow.amount
                            AssetFlowType.DECREASE -> -flow.amount
                            AssetFlowType.REVALUATION -> {
                                val previousFlow = allAssetFlows
                                    .filter { it.assetId == flow.assetId && it.date < flow.date }
                                    .maxByOrNull { it.date }
                                val previousValue = previousFlow?.newValue
                                    ?: allUserAssets.find { it.id == flow.assetId }?.currentValue
                                    ?: 0.0
                                flow.newValue - previousValue
                            }
                        }
                        this[assetType] = (this[assetType] ?: 0.0) + change
                    }
                }
            }
            allUserAssets.groupBy { it.type }
                .entries
                .sortedByDescending { (type, _) -> abs(typeChangeMap[type] ?: 0.0) }
                .take(3)
                .forEach { (type, assets) ->
                    val typeTotal = assets.sumOf { it.currentValue }
                    val typeChange = typeChangeMap[type] ?: 0.0
                    val percent = if (userAssetTotalValue > 0) typeTotal / userAssetTotalValue * 100 else 0.0
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = type.label,
                            style = LiquidType.ListTitle,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val prefix = if (typeChange >= 0) "+" else ""
                            Text(
                                text = "$prefix$currencySymbol${FormatMoney(typeChange)}",
                                style = LiquidType.Caption.tabularNumbers(),
                                color = if (typeChange > 0) palette.income
                                        else if (typeChange < 0) palette.expense
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "$currencySymbol${FormatMoney(typeTotal)}",
                                style = LiquidType.ListTitle.tabularNumbers(),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${String.format(Locale.getDefault(), "%.1f", percent)}%",
                                style = LiquidType.Caption.tabularNumbers(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
        }
    }
}

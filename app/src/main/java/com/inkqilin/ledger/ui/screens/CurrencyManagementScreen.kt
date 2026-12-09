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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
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

@Composable
fun CurrencyManagementScreen(
    viewModel: TransactionViewModel
) {
    val allAssets by viewModel.allAssets.collectAsState()
    var showAddDialog by remember { mutableStateOf(false) }
    var editingAsset by remember { mutableStateOf<CurrencyAsset?>(null) }

    if (showAddDialog) {
        CurrencyEditDialog(
            asset = null,
            onDismiss = { showAddDialog = false },
            onConfirm = { asset ->
                viewModel.addCurrencyAsset(asset)
                showAddDialog = false
            }
        )
    }

    if (editingAsset != null) {
        CurrencyEditDialog(
            asset = editingAsset,
            onDismiss = { editingAsset = null },
            onConfirm = { asset ->
                viewModel.updateCurrencyAsset(asset)
                editingAsset = null
            }
        )
    }

    // Liquid Ink 视觉：页面底由外层 MainScreen 的全局 LiquidBackdrop 提供，本页只透出、不再铺底。
    // 颜色一律走 palette / colorScheme，字阶一律 LiquidType，卡片一律 LiquidCard。
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme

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
        item {
            // 页头说明卡：标题 / 说明 / 添加入口收进一张 Glass 卡，与下方列表卡同宽同材质。
            LiquidCard(
                modifier = Modifier.fillMaxWidth(),
                material = LiquidMaterial.Glass,
                size = LiquidSize.Sm,
                isDark = isDark
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "币种卡片管理",
                        style = LiquidType.CardTitle,
                        color = scheme.onSurface
                    )
                    // 添加入口：方形品牌底 + 品牌色图标/文字，替代原 FilledTonalButton 的浮起阴影
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(LiquidRadius.Xs))
                            .background(palette.brand.copy(alpha = 0.14f))
                            .clickable { showAddDialog = true }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = palette.brand
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "添加币种",
                            style = LiquidType.Chip,
                            color = palette.brand
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "管理您在首页展示的币种金额卡片，每张卡片代表一种货币的资产。点击心形图标可切换默认币种。",
                    style = LiquidType.Caption,
                    color = scheme.onSurfaceVariant
                )
            }
        }

        items(allAssets, key = { it.id }) { asset ->
            val itemIsDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
            val itemPalette = LiquidColors.of(itemIsDark)
            val itemScheme = MaterialTheme.colorScheme
            val resolvedColor = resolveCardColor(asset, itemIsDark)
            val animatedCardColor by animateColorAsState(
                targetValue = resolvedColor,
                animationSpec = MotionSprings.interactive(), // iOS-like bouncy card color
                label = "cardColor_${asset.id}"
            )
            val assetInteractionSource = remember { MutableInteractionSource() }
            val tileShape = remember { RoundedCornerShape(LiquidRadius.Xs) }
            // 同一个 interactionSource 同时交给 pressScale 与 LiquidCard，按压动画才收得到事件
            LiquidCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .pressScale(assetInteractionSource), // iOS-style interactive feedback
                material = LiquidMaterial.Glass,
                size = LiquidSize.Sm,
                onClick = {},
                interactionSource = assetInteractionSource,
                isDark = itemIsDark
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 币种色块：用户选的卡片色只落在这一块方形色块上，卡片自身回到 Glass。
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(tileShape)
                            .background(animatedCardColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = asset.symbol,
                            style = LiquidType.CardTitle,
                            color = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.width(LiquidSpace.CardGap))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${asset.symbol} ${asset.name}",
                            style = LiquidType.ListTitle,
                            color = itemScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = asset.code + if (asset.isDefault) " · 默认" else "",
                            style = LiquidType.Caption,
                            color = itemScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!asset.isDefault) {
                        // 设为默认：品牌色方形胶囊，回调与原实现完全一致
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(LiquidRadius.Xs))
                                .background(itemPalette.brand.copy(alpha = 0.12f))
                                .clickable {
                                    val currentDefault = allAssets.firstOrNull { it.isDefault }
                                    if (currentDefault != null) {
                                        viewModel.updateCurrencyAsset(currentDefault.copy(isDefault = false))
                                    }
                                    viewModel.updateCurrencyAsset(asset.copy(isDefault = true))
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "设为默认",
                                style = LiquidType.Chip,
                                color = itemPalette.brand
                            )
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    // 编辑：38dp 方形图标容器，品牌 14% 底 + 品牌色图标 18dp
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(tileShape)
                            .background(itemPalette.brand.copy(alpha = 0.14f))
                            .clickable { editingAsset = asset },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = "编辑",
                            modifier = Modifier.size(18.dp),
                            tint = itemPalette.brand
                        )
                    }
                    if (!asset.isDefault) {
                        // 删除：危险操作保持 error 语义色，不改成品牌色
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(tileShape)
                                .background(MaterialTheme.colorScheme.error.copy(alpha = 0.12f))
                                .clickable { viewModel.deleteCurrencyAsset(asset) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "删除",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }

        if (allAssets.isEmpty()) {
            item {
                // 空态：38dp 品牌色图标容器 + 两行文案，与设置页同一套模板
                LiquidCard(
                    modifier = Modifier.fillMaxWidth(),
                    material = LiquidMaterial.Glass,
                    size = LiquidSize.Sm,
                    isDark = isDark
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        SettingsLeadingIcon(Icons.Default.CurrencyExchange)
                        Spacer(modifier = Modifier.height(LiquidSpace.CardGap))
                        Text(
                            text = "暂无币种卡片",
                            style = LiquidType.CardTitle,
                            color = scheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "点击上方按钮添加",
                            style = LiquidType.Caption,
                            color = scheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CurrencyEditDialog(
    asset: CurrencyAsset?,
    onDismiss: () -> Unit,
    onConfirm: (CurrencyAsset) -> Unit
) {
    var code by remember { mutableStateOf(asset?.code ?: "") }
    var symbol by remember { mutableStateOf(asset?.symbol ?: "") }
    var name by remember { mutableStateOf(asset?.name ?: "") }
    var cardColor by remember { mutableStateOf(asset?.cardColor ?: "#1E6FFF") }
    var cardColorLight by remember { mutableStateOf(asset?.cardColorLight ?: asset?.cardColor ?: "#5B87FF") }
    var colorInput by remember { mutableStateOf(asset?.cardColor ?: "#1E6FFF") }
    val isEdit = asset != null
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    // Liquid 视觉：色块与输入框统一 Xs 方角，颜色走 palette
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme
    val xsShape = remember { RoundedCornerShape(LiquidRadius.Xs) }

    AppleAlertDialog(
        onDismissRequest = onDismiss,
        title = if (isEdit) "编辑币种" else "添加币种",
        content = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase() },
                    label = { Text("币种代码（如 CNY）", style = LiquidType.Caption) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isEdit,
                    shape = xsShape,
                    textStyle = LiquidType.Body,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.brand,
                        cursorColor = palette.brand,
                        focusedLabelColor = palette.brand
                    )
                )
                OutlinedTextField(
                    value = symbol,
                    onValueChange = { symbol = it },
                    label = { Text("符号（如 ¥）", style = LiquidType.Caption) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = xsShape,
                    textStyle = LiquidType.Body,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.brand,
                        cursorColor = palette.brand,
                        focusedLabelColor = palette.brand
                    )
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("名称（如 人民币）", style = LiquidType.Caption) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = xsShape,
                    textStyle = LiquidType.Body,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.brand,
                        cursorColor = palette.brand,
                        focusedLabelColor = palette.brand
                    )
                )
                Text(
                    text = "卡片颜色",
                    style = LiquidType.Caption,
                    color = scheme.onSurfaceVariant
                )
                var showCurrencyColorPicker by remember { mutableStateOf(false) }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(CardColorPresets.take(CardColorPresets.size - 1)) { preset ->
                        val displayHex = if (isDark) preset.dark else preset.light
                        val c = try {
                            Color(android.graphics.Color.parseColor(displayHex))
                        } catch (_: Exception) {
                            MaterialTheme.colorScheme.primary
                        }
                        val isSelected = cardColor == preset.dark
                        // 色点按用户要求保持方形（LiquidRadius.Xs），不用圆形
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(xsShape)
                                .background(c)
                                .then(
                                    if (isSelected) {
                                        Modifier.border(
                                            width = 2.dp,
                                            color = scheme.onSurface.copy(alpha = 0.75f),
                                            shape = xsShape
                                        )
                                    } else Modifier
                                )
                                .clickable {
                                    cardColor = preset.dark
                                    cardColorLight = preset.light
                                    colorInput = preset.dark
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                    item {
                        // 自定义颜色：同样是方形色块，保留原有扫色渐变
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(xsShape)
                                .background(
                                    Brush.sweepGradient(
                                        listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)
                                    )
                                )
                                .clickable { showCurrencyColorPicker = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = "自定义颜色",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                if (showCurrencyColorPicker) {
                    ColorPickerDialog(
                        initialColor = cardColor,
                        onColorSelected = {
                            cardColor = it
                            cardColorLight = it
                            colorInput = it
                            showCurrencyColorPicker = false
                        },
                        onDismiss = { showCurrencyColorPicker = false }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val previewColor = try {
                        Color(android.graphics.Color.parseColor(colorInput))
                    } catch (_: Exception) {
                        Color.Transparent
                    }
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(xsShape)
                            .background(previewColor)
                    )
                    OutlinedTextField(
                        value = colorInput,
                        onValueChange = { newVal ->
                            colorInput = newVal
                            if (newVal.matches(Regex("^#[0-9A-Fa-f]{6,8}$"))) {
                                cardColor = newVal
                            }
                        },
                        label = { Text("自定义颜色代码", style = LiquidType.Caption) },
                        placeholder = { Text("#RRGGBB", style = LiquidType.Caption) },
                        singleLine = true,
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
        },
        buttons = listOf(
            AppleDialogButton("取消", AppleDialogButtonStyle.CANCEL, onDismiss),
            AppleDialogButton(if (isEdit) "保存" else "添加", AppleDialogButtonStyle.DEFAULT) {
                if (code.isNotBlank() && symbol.isNotBlank() && name.isNotBlank()) {
                    onConfirm(
                        (asset ?: CurrencyAsset(code = code, symbol = symbol, name = name, cardColor = cardColor, cardColorLight = cardColorLight)).copy(
                            code = code,
                            symbol = symbol,
                            name = name,
                            cardColor = cardColor,
                            cardColorLight = cardColorLight
                        )
                    )
                }
            }
        )
    )
}

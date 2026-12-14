package com.inkqilin.ledger.ui.screens

import com.inkqilin.ledger.service.AiApiMode
import com.inkqilin.ledger.service.AiApiProtocol

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.FlowRow
import com.inkqilin.ledger.data.AlbumPhoto
import com.inkqilin.ledger.data.Transaction
import com.inkqilin.ledger.data.TransactionType
import com.inkqilin.ledger.ui.TransactionViewModel
import com.inkqilin.ledger.ui.component.LiquidCard
import com.inkqilin.ledger.ui.component.LiquidMaterial
import com.inkqilin.ledger.ui.component.LiquidSize
import com.inkqilin.ledger.ui.motion.pressScale
import com.inkqilin.ledger.ui.theme.LiquidColors
import com.inkqilin.ledger.ui.theme.LiquidRadius
import com.inkqilin.ledger.ui.theme.LiquidSpace
import com.inkqilin.ledger.ui.theme.LiquidType
import com.inkqilin.ledger.ui.theme.tabularNumbers
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.*
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OcrBatchRecognitionScreen(
    viewModel: TransactionViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ocrApiKey by viewModel.ocrApiKey.collectAsState()
    val ocrBaseUrl by viewModel.ocrBaseUrl.collectAsState()
    val apiMode by viewModel.ocrApiMode.collectAsState()
    val ocrModel by viewModel.ocrModel.collectAsState()
    val albumEnabled by viewModel.albumEnabled.collectAsState()
    val albumPhotos by viewModel.allAlbumPhotos.collectAsState()

    var selectedImages by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var recognizedTransactions by remember { mutableStateOf<List<RecognizedTransaction>>(emptyList()) }
    var isRecognizing by remember { mutableStateOf(false) }
    var showAlbumPicker by remember { mutableStateOf(false) }
    var albumSelectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        selectedImages = uris
    }

    // Liquid Ink 视觉层：页面底由 MainScreen 的全局 LiquidBackdrop 提供，本页只排内容；
    // 颜色一律走 palette / colorScheme，字阶一律 LiquidType，卡片一律 LiquidCard。
    // 取图、识别、编辑、导入与权限相关逻辑一行未改。
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxSize()
    ) {
        if (recognizedTransactions.isEmpty()) {
            // Image Selection State
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = LiquidSpace.PagePadding)
                    .padding(top = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                if (selectedImages.isEmpty()) {
                    Icon(
                        Icons.Default.AddCircle,
                        contentDescription = null,
                        modifier = Modifier
                            .size(80.dp)
                            .clickable { imagePickerLauncher.launch("image/*") },
                        tint = palette.brand.copy(alpha = 0.5f)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        "点击上传账单图片",
                        style = LiquidType.ListTitle,
                        color = scheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "支持批量上传，建议图片清晰",
                        style = LiquidType.Caption,
                        color = scheme.onSurfaceVariant
                    )
                    if (albumEnabled) {
                        Spacer(modifier = Modifier.height(24.dp))
                        OutlinedButton(
                            onClick = { showAlbumPicker = true },
                            enabled = albumPhotos.isNotEmpty(),
                            shape = RoundedCornerShape(LiquidRadius.Xs)
                        ) {
                            Icon(Icons.Default.Star, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("从记账相册选择", style = LiquidType.CardTitle)
                        }
                        if (albumPhotos.isEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                "暂无相册照片，请先在记账时添加",
                                style = LiquidType.Caption,
                                color = scheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(LiquidSpace.CardGap)
                    ) {
                        items(selectedImages) { uri ->
                            ImageThumbnail(uri)
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(vertical = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(LiquidSpace.CardGap)
                    ) {
                        // 次操作：仍用 OutlinedButton（保留按钮角色与禁用态语义），只把配色换成品牌色
                        OutlinedButton(
                            onClick = { selectedImages = emptyList() },
                            enabled = !isRecognizing,
                            modifier = Modifier.weight(1f).height(50.dp),
                            shape = RoundedCornerShape(LiquidRadius.Xs),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.brand),
                            border = BorderStroke(1.dp, palette.brand.copy(alpha = 0.35f))
                        ) {
                            Text("重置", style = LiquidType.BarTitle)
                        }
                        // 主操作：品牌实色药丸；按压、禁用与"识别中…"状态保持原交互与文案
                        val recognizeInteractionSource = remember { MutableInteractionSource() }
                        val pillShape = remember { RoundedCornerShape(percent = 50) }
                        Button(
                            onClick = {
                                if (ocrApiKey.isBlank()) {
                                    Toast.makeText(context, "请先在设置中配置 OCR API Key", Toast.LENGTH_LONG).show()
                                } else if (!isRecognizing) {
                                    isRecognizing = true
                                    scope.launch {
                                        try {
                                            val result = performOcr(context, selectedImages, ocrApiKey, ocrBaseUrl, ocrModel, apiMode)
                                            recognizedTransactions = result.transactions
                                            val message = when {
                                                result.failedImages > 0 && result.transactions.isNotEmpty() ->
                                                    "部分识别失败（${result.failedImages} 张）：${result.firstError}"
                                                result.failedImages > 0 -> result.firstError
                                                result.transactions.isEmpty() -> "图片中未识别到交易，请确认账单清晰可读"
                                                else -> null
                                            }
                                            if (message != null) Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                                        } catch (e: IllegalArgumentException) {
                                            Toast.makeText(context, e.message ?: "请检查 OCR 配置", Toast.LENGTH_LONG).show()
                                        } finally {
                                            isRecognizing = false
                                        }
                                    }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .pressScale(recognizeInteractionSource),
                            enabled = !isRecognizing,
                            shape = pillShape,
                            // 品牌实色主操作；禁用态（识别中）降到 55% 实色，仍可读
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.brand,
                                contentColor = palette.onBrand,
                                disabledContainerColor = palette.brand.copy(alpha = 0.55f),
                                disabledContentColor = palette.onBrand.copy(alpha = 0.85f)
                            ),
                            interactionSource = recognizeInteractionSource,
                            elevation = null
                        ) {
                            if (isRecognizing) {
                                AppleLoadingIndicator(modifier = Modifier.size(20.dp), color = palette.onBrand, strokeWidth = 2f)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("识别中...", style = LiquidType.BarTitle)
                            } else {
                                Text("开始识别", style = LiquidType.BarTitle)
                            }
                        }
                    }
                }
            }
        } else {
            // Recognition Results State
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    // 主操作在列表最底部，必须避开系统导航栏；否则三键导航会压住「确认并导入」。
                    .navigationBarsPadding()
                    .padding(horizontal = LiquidSpace.PagePadding)
                    .padding(top = 12.dp)
            ) {
                // 页头卡：结果数量 + 说明，与下方账单卡同宽同材质
                LiquidCard(
                    modifier = Modifier.fillMaxWidth(),
                    material = LiquidMaterial.Glass,
                    size = LiquidSize.Sm,
                    isDark = isDark
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SettingsLeadingIcon(Icons.AutoMirrored.Filled.List)
                        Spacer(modifier = Modifier.width(LiquidSpace.CardGap))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "识别结果 (${recognizedTransactions.size})",
                                style = LiquidType.CardTitle,
                                color = scheme.onSurface
                            )
                            Text(
                                "请确认并编辑后点击导入",
                                style = LiquidType.Caption,
                                color = scheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(LiquidSpace.CardGap))

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(LiquidSpace.CardGap)
                ) {
                    items(recognizedTransactions) { item ->
                        RecognizedItemCard(
                            item = item,
                            onRemove = {
                                recognizedTransactions = recognizedTransactions.filter { it != item }
                            },
                            onEdit = { updated ->
                                recognizedTransactions = recognizedTransactions.map {
                                    if (it == item) updated else it
                                }
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(LiquidSpace.CardGap))

                // 主操作：品牌实色药丸；导入逻辑（含 Toast 与 onBack）与原实现完全一致
                val importInteractionSource = remember { MutableInteractionSource() }
                val importShape = remember { RoundedCornerShape(percent = 50) }
                Button(
                    onClick = {
                        scope.launch {
                            recognizedTransactions.forEach { recognized ->
                                viewModel.addTransaction(
                                    Transaction(
                                        amount = recognized.amount,
                                        note = recognized.note,
                                        category = recognized.category,
                                        type = recognized.type,
                                        date = recognized.date.time,
                                        currency = "CNY"
                                    )
                                )
                            }
                            Toast.makeText(context, "已成功导入 ${recognizedTransactions.size} 条账单", Toast.LENGTH_SHORT).show()
                            onBack()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .pressScale(importInteractionSource),
                    shape = importShape,
                    // 品牌实色主操作（与"开始识别"同规格）
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.brand,
                        contentColor = palette.onBrand
                    ),
                    interactionSource = importInteractionSource,
                    elevation = null
                ) {
                    Text("确认并导入", style = LiquidType.BarTitle, maxLines = 1)
                }
            }
        }
    }

    if (showAlbumPicker) {
        AppleAlertDialog(
            onDismissRequest = { showAlbumPicker = false; albumSelectedIds = emptySet() },
            title = "选择记账相册照片",
            content = {
                Column {
                    Text(
                        "已选择 ${albumSelectedIds.size} 张",
                        style = LiquidType.Caption,
                        color = scheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier.heightIn(max = 400.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(albumPhotos, key = { it.id }) { photo ->
                            val isSelected = albumSelectedIds.contains(photo.id)
                            AlbumPickerItem(
                                photo = photo,
                                isSelected = isSelected,
                                onClick = {
                                    albumSelectedIds = if (isSelected) {
                                        albumSelectedIds - photo.id
                                    } else {
                                        albumSelectedIds + photo.id
                                    }
                                }
                            )
                        }
                    }
                }
            },
            buttons = listOf(
                AppleDialogButton("取消", AppleDialogButtonStyle.CANCEL) { showAlbumPicker = false; albumSelectedIds = emptySet() },
                AppleDialogButton("确定", AppleDialogButtonStyle.DEFAULT) {
                    val uris = albumPhotos
                        .filter { albumSelectedIds.contains(it.id) }
                        .map { com.inkqilin.ledger.util.AlbumStorage.resolveUri(context, it.uri) }
                    selectedImages = uris
                    showAlbumPicker = false
                    albumSelectedIds = emptySet()
                }
            )
        )
    }
}

/**
 * 相册选择项：**保留大方形热区** —— 整块 1:1 卡片都可点；选中态用品牌色 2dp 描边 + 右上角品牌色对勾。
 * 图片解码方式与点击回调完全沿用原实现。
 */
@Composable
private fun AlbumPickerItem(
    photo: AlbumPhoto,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme
    val bitmap = remember(photo.id, photo.uri) {
        try {
            val uri = com.inkqilin.ledger.util.AlbumStorage.resolveUri(context, photo.uri)
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        } catch (_: Exception) {
            null
        }
    }
    val tileShape = remember { RoundedCornerShape(LiquidRadius.Xs) }

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(tileShape)
            .clickable(onClick = onClick)
            .then(
                if (isSelected) Modifier.border(2.dp, palette.brand, tileShape)
                else Modifier
            )
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(scheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = scheme.onSurfaceVariant.copy(alpha = 0.4f))
            }
        }
        if (isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(24.dp)
                    .background(palette.brand, tileShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Check, contentDescription = null, tint = palette.onBrand, modifier = Modifier.size(16.dp))
            }
        }
    }
}

/**
 * 已选图片缩略行：LiquidCard(Glass, Sm) 承载，左侧 100dp 缩略图，右侧文件名。
 * 图片解码与展示方式保持原样（BitmapFactory + ContentScale.Crop）。
 */
@Composable
fun ImageThumbnail(uri: Uri) {
    val context = LocalContext.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val scheme = MaterialTheme.colorScheme
    val bitmap by produceState<Bitmap?>(initialValue = null, uri) {
        value = withContext(Dispatchers.IO) {
            runCatching { decodeOcrBitmap(context, uri, 512) }.getOrNull()
        }
    }

    LiquidCard(
        modifier = Modifier.fillMaxWidth().height(100.dp),
        material = LiquidMaterial.Glass,
        size = LiquidSize.Sm,
        contentPadding = 0.dp,
        isDark = isDark
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 缩略图贴到卡片左边缘，圆角由 LiquidCard 的 clip 统一裁切
            Box(modifier = Modifier.size(100.dp)) {
                val thumbnail = bitmap
                if (thumbnail != null) {
                    Image(
                        bitmap = thumbnail.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(scheme.surfaceVariant)
                    )
                }
            }
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = uri.lastPathSegment ?: "图片",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = LiquidType.Body,
                color = scheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecognizedItemCard(
    item: RecognizedTransaction,
    onRemove: () -> Unit,
    onEdit: (RecognizedTransaction) -> Unit
) {
    var showEditDialog by remember { mutableStateOf(false) }

    // Liquid Ink 视觉层：卡片走 LiquidCard(Glass, Sm)，金额等宽数字，分类 chip 方形品牌底；
    // 编辑 / 删除回调与编辑弹窗的数据流全部保持原样。
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme
    val tileShape = remember { RoundedCornerShape(LiquidRadius.Xs) }

    LiquidCard(
        modifier = Modifier.fillMaxWidth(),
        material = LiquidMaterial.Glass,
        size = LiquidSize.Sm,
        isDark = isDark
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (item.type == TransactionType.EXPENSE) "-${item.amount}" else "+${item.amount}",
                        color = if (item.type == TransactionType.EXPENSE) palette.expense else palette.income,
                        style = LiquidType.BarTitle.tabularNumbers()
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    // 分类标签：方形品牌 chip（LiquidRadius.Xs + 品牌 14% 底）
                    Box(
                        modifier = Modifier
                            .clip(tileShape)
                            .background(palette.brand.copy(alpha = 0.14f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = item.category,
                            style = LiquidType.Chip,
                            color = palette.brand
                        )
                    }
                }
                if (item.note.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = item.note,
                        style = LiquidType.Body,
                        color = scheme.onSurface
                    )
                }
                Text(
                    text = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(item.date),
                    style = LiquidType.Caption.tabularNumbers(),
                    color = scheme.onSurfaceVariant
                )
            }
            // 操作：保留原 IconButton 的 48dp 触控区与"按钮"无障碍角色，只换图标配色
            IconButton(onClick = { showEditDialog = true }) {
                Icon(
                    Icons.Default.Create,
                    contentDescription = "编辑",
                    modifier = Modifier.size(20.dp),
                    tint = scheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onRemove) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = "删除",
                    modifier = Modifier.size(20.dp),
                    tint = scheme.error
                )
            }
        }
    }

    if (showEditDialog) {
        var editAmount by remember { mutableStateOf(item.amount.toString()) }
        var editCategory by remember { mutableStateOf(item.category) }
        var editNote by remember { mutableStateOf(item.note) }
        var editType by remember { mutableStateOf(item.type) }
        val categories = listOf("餐饮", "交通", "购物", "娱乐", "居住", "医疗", "教育", "人情", "投资", "收入", "其他")

        // 弹窗内视觉：输入框方角（LiquidRadius.Xs）+ 品牌焦点色；分类 / 类型选择一律方形。
        val dialogIsDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
        val dialogPalette = LiquidColors.of(dialogIsDark)
        val dialogScheme = MaterialTheme.colorScheme
        val xsShape = remember { RoundedCornerShape(LiquidRadius.Xs) }
        val fieldColors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = dialogPalette.brand,
            cursorColor = dialogPalette.brand,
            focusedLabelColor = dialogPalette.brand
        )
        val choiceChipColors = FilterChipDefaults.filterChipColors(
            containerColor = Color.Transparent,
            labelColor = dialogScheme.onSurfaceVariant,
            selectedContainerColor = dialogPalette.brand.copy(alpha = 0.14f),
            selectedLabelColor = dialogPalette.brand
        )

        AppleAlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = "编辑账单",
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editAmount,
                        onValueChange = { editAmount = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("金额", style = LiquidType.Caption) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = xsShape,
                        textStyle = LiquidType.ListTitle.tabularNumbers(),
                        colors = fieldColors
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = editType == TransactionType.EXPENSE,
                            onClick = { editType = TransactionType.EXPENSE },
                            label = { Text("支出", style = LiquidType.Chip) },
                            shape = xsShape,
                            colors = choiceChipColors
                        )
                        FilterChip(
                            selected = editType == TransactionType.INCOME,
                            onClick = { editType = TransactionType.INCOME },
                            label = { Text("收入", style = LiquidType.Chip) },
                            shape = xsShape,
                            colors = choiceChipColors
                        )
                    }
                    Text("分类", style = LiquidType.Caption, color = dialogScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        categories.forEach { cat ->
                            FilterChip(
                                selected = editCategory == cat,
                                onClick = { editCategory = cat },
                                label = { Text(cat, style = LiquidType.Chip) },
                                shape = xsShape,
                                colors = choiceChipColors
                            )
                        }
                    }
                    OutlinedTextField(
                        value = editNote,
                        onValueChange = { editNote = it },
                        label = { Text("备注", style = LiquidType.Caption) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = xsShape,
                        textStyle = LiquidType.Body,
                        colors = fieldColors
                    )
                }
            },
            buttons = listOf(
                AppleDialogButton("取消", AppleDialogButtonStyle.CANCEL) { showEditDialog = false },
                AppleDialogButton("保存", AppleDialogButtonStyle.DEFAULT) {
                    val amount = editAmount.toDoubleOrNull() ?: item.amount
                    onEdit(item.copy(
                        amount = amount,
                        category = editCategory,
                        note = editNote,
                        type = editType
                    ))
                    showEditDialog = false
                }
            )
        )
    }
}

data class RecognizedTransaction(
    val date: Date,
    val amount: Double,
    val category: String,
    val note: String,
    val type: TransactionType
)

private data class OcrBatchResult(
    val transactions: List<RecognizedTransaction>,
    val failedImages: Int,
    val firstError: String?,
)

private val ocrHttpClient = OkHttpClient.Builder()
    .callTimeout(90, TimeUnit.SECONDS)
    .readTimeout(80, TimeUnit.SECONDS)
    .build()

private suspend fun performOcr(
    context: Context,
    uris: List<Uri>,
    apiKey: String,
    baseUrl: String,
    model: String,
    apiMode: AiApiMode
): OcrBatchResult = withContext(Dispatchers.IO) {
    val endpoint = AiApiProtocol.endpoint(baseUrl, apiMode)
    require(model.isNotBlank()) { "请在设置中填写支持图片识别的 OCR 模型" }
    val results = mutableListOf<RecognizedTransaction>()
    var failedImages = 0
    var firstError: String? = null
    for (uri in uris) {
        ensureActive()
        try {
            val base64Image = uriToBase64(context, uri)
                ?: throw IllegalArgumentException("无法读取图片，请重新选择")
            val currentTime = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
            val prompt = "你是一个极其严谨的账单识别专家。当前时间：$currentTime。你的任务是逐行扫描图片，识别并提取图中的【每一笔】交易记录，严禁遗漏任何一条可见的账单。即使图片包含长列表、多栏数据或微小的文字，也必须全部识别。对于每一笔交易，请严格返回如下格式的 JSON 数组（不要包含任何额外说明或 markdown 块）：\n[{\"date\": \"YYYY-MM-DD\", \"amount\": 0.0, \"category\": \"分类名称\", \"note\": \"具体商品或服务名称\", \"type\": \"EXPENSE\"或\"INCOME\"}]。\n\n规则：\n1. 必须识别【所有】可见的交易，不得有选择性地忽略。\n2. 如果图片中没有日期或日期不完整，请使用当前日期 ${currentTime.substring(0, 10)}。\n3. 分类名称请归纳为：餐饮, 交通, 购物, 娱乐, 居住, 医疗, 教育, 人情, 投资, 收入, 其他。如果无法确定分类，必须使用“其他”。\n4. 备注请填入具体的交易内容，如“瑞幸咖啡”或“美团外卖”。\n5. 每条记录必须包含 category 字段，不允许为空。"
            val json = AiApiProtocol.body(apiMode, model, prompt, base64Image)
            val payload = requestOcrCompletion(ocrHttpClient, endpoint, apiKey, json.toString(), apiMode)
            results.addAll(parseOcrResponse(payload, mode = apiMode))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failedImages++
            if (firstError == null) firstError = when (e) {
                is IllegalArgumentException -> e.message ?: "识别结果无效"
                is java.net.SocketTimeoutException -> "识别请求超时，请重试"
                is IOException -> "无法连接识别服务，请检查网络和 OCR 地址"
                else -> "识别服务返回格式异常，请检查模型是否支持图片识别"
            }
        }
    }
    OcrBatchResult(results, failedImages, firstError)
}

private fun uriToBase64(context: Context, uri: Uri): String? {
    val bitmap = decodeOcrBitmap(context, uri, 4096) ?: return null
    return try {
        ByteArrayOutputStream().use { output ->
            if (bitmap.compress(Bitmap.CompressFormat.JPEG, 85, output)) {
                Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
            } else null
        }
    } finally {
        bitmap.recycle()
    }
}

private fun decodeOcrBitmap(context: Context, uri: Uri, maxEdge: Int): Bitmap? {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    val edge = maxOf(bounds.outWidth, bounds.outHeight)
    while (edge / sample > maxEdge) sample *= 2
    val bitmap = resolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return null
    val orientation = runCatching {
        resolver.openInputStream(uri)?.use {
            android.media.ExifInterface(it).getAttributeInt(
                android.media.ExifInterface.TAG_ORIENTATION,
                android.media.ExifInterface.ORIENTATION_NORMAL,
            )
        }
    }.getOrNull() ?: android.media.ExifInterface.ORIENTATION_NORMAL
    val matrix = android.graphics.Matrix()
    when (orientation) {
        android.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
        android.media.ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
        android.media.ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
        android.media.ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.setRotate(90f); matrix.postScale(-1f, 1f) }
        android.media.ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
        android.media.ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.setRotate(270f); matrix.postScale(-1f, 1f) }
        android.media.ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(270f)
    }
    if (matrix.isIdentity) return bitmap
    val oriented = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    if (oriented !== bitmap) bitmap.recycle()
    return oriented
}

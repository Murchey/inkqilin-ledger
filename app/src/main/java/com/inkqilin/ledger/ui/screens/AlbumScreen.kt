@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.inkqilin.ledger.ui.screens

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import com.inkqilin.ledger.ui.theme.floatingContentBottomInset
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.inkqilin.ledger.data.AlbumPhoto
import com.inkqilin.ledger.util.DeviceCompat
import com.inkqilin.ledger.ui.TransactionViewModel
import com.inkqilin.ledger.ui.component.LiquidCard
import com.inkqilin.ledger.ui.component.LiquidMaterial
import com.inkqilin.ledger.ui.component.LiquidSize
import com.inkqilin.ledger.ui.motion.pressScale
import com.inkqilin.ledger.ui.theme.LiquidColors
import com.inkqilin.ledger.ui.theme.LiquidSpace
import com.inkqilin.ledger.ui.theme.LiquidType
import com.inkqilin.ledger.ui.theme.tabularNumbers
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToInt

@Composable
fun AlbumScreen(
    viewModel: TransactionViewModel,
    isActive: Boolean = true,
    fabTrigger: Boolean = false,
    onFabTriggered: () -> Unit = {}
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val photos by viewModel.allAlbumPhotos.collectAsState()

    // Liquid Ink 视觉：页面底由外层 MainScreen 的全局 LiquidBackdrop 提供，本页只透出、不再铺底。
    // 颜色一律走 palette / colorScheme，字阶一律 LiquidType，卡片一律 LiquidCard，图标一律 38dp 圆形容器。
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme

    // Reset capsule when page becomes active
    val expansionProgress = remember { Animatable(0f) }
    LaunchedEffect(isActive) {
        if (!isActive) {
            expansionProgress.snapTo(0f)
        }
    }

    var selectedPhoto by remember { mutableStateOf<AlbumPhoto?>(null) }
    var showDeleteConfirm by remember { mutableStateOf<AlbumPhoto?>(null) }

    // 离开相册（Tab 切走/导航/销毁）时必须复位，否则底栏永久隐藏
    DisposableEffect(Unit) {
        onDispose { viewModel.setAlbumInteracting(false) }
    }

    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }

    var showPolaroid by remember { mutableStateOf(false) }
    var polaroidBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var capturedUri by remember { mutableStateOf<Uri?>(null) }

    var showFlash by remember { mutableStateOf(false) }
    var isPrinting by remember { mutableStateOf(false) }

    LaunchedEffect(showFlash) {
        if (showFlash) {
            kotlinx.coroutines.delay(300)
            showFlash = false
            showPolaroid = true
            isPrinting = true
        }
    }

    var isDragging by remember { mutableStateOf(false) }
    // 系统相机返回后进程可能被回收：URI 必须可恢复，否则 success 也会丢照
    var tempSystemCameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }

    val systemCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) {
            val uri = tempSystemCameraUri
                ?: latestAlbumPhotoFile(context)?.let { Uri.fromFile(it) }
            if (uri != null) {
                try {
                    val photoFile = uri.path?.let { File(it) }
                    val bitmap = photoFile?.let { DeviceCompat.decodeBitmapSampled(it) }
                        ?: DeviceCompat.decodeBitmapSampled(context, uri)
                    if (bitmap != null) {
                        saveToSystemGallery(context, bitmap)
                        polaroidBitmap = bitmap
                        capturedUri = uri
                        viewModel.addAlbumPhoto(uri.toString(), context = context)
                        showFlash = true
                    } else {
                        Toast.makeText(context, "拍照失败", Toast.LENGTH_SHORT).show()
                    }
                } catch (_: Throwable) {
                    Toast.makeText(context, "拍照失败", Toast.LENGTH_SHORT).show()
                }
            } else {
                Toast.makeText(context, "未找到照片", Toast.LENGTH_SHORT).show()
            }
        } else {
            // 取消：清理半截文件并收回胶囊
            runCatching { tempSystemCameraUri?.path?.let { File(it).delete() } }
            tempSystemCameraUri = null
            scope.launch {
                expansionProgress.animateTo(
                    0f,
                    spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessHigh
                    )
                )
            }
        }
    }

    LaunchedEffect(isDragging, expansionProgress.value, selectedPhoto) {
        viewModel.setAlbumInteracting(selectedPhoto != null || isDragging || expansionProgress.value > 0.01f)
    }

    // 系统相机启动（唯一拍照路径：避免卓易通上 CameraX native abort）
    val launchSystemCamera: () -> Unit = {
        val imageDir = File(context.filesDir, "album_photos")
        if (!imageDir.exists()) imageDir.mkdirs()
        val photoFile = File(imageDir, "IMG_${System.currentTimeMillis()}.jpg")
        // FileProvider / 部分相机要求目标文件已存在且非空目录路径
        runCatching { photoFile.createNewFile() }
        tempSystemCameraUri = Uri.fromFile(photoFile)
        val contentUri = try {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                photoFile
            )
        } catch (t: Throwable) {
            Toast.makeText(context, "无法打开相机（存储不可用）：${t.message}", Toast.LENGTH_LONG).show()
            null
        }
        scope.launch {
            expansionProgress.animateTo(
                0f,
                spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessHigh
                )
            )
        }
        if (contentUri != null) {
            try {
                // 模拟器/精简系统可能没有相机应用：先探测，给出明确提示
                val captureIntent = android.content.Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE).apply {
                    putExtra(android.provider.MediaStore.EXTRA_OUTPUT, contentUri)
                    addFlags(
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                            android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    )
                }
                val resolved = captureIntent.resolveActivity(context.packageManager)
                if (resolved == null) {
                    Toast.makeText(context, "本机/模拟器未安装相机应用，可从相册选择图片", Toast.LENGTH_LONG).show()
                } else {
                    systemCameraLauncher.launch(contentUri)
                }
            } catch (t: Throwable) {
                Toast.makeText(context, "无法打开系统相机：${t.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    LaunchedEffect(isDragging) {
        if (!isDragging && expansionProgress.value > 0.01f) {
            kotlinx.coroutines.delay(150)
            if (isDragging) return@LaunchedEffect
            if (expansionProgress.value > 0.5f) {
                launchSystemCamera()
            } else {
                expansionProgress.animateTo(
                    0f,
                    spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                )
            }
        }
    }

    val galleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            val savedUri = copyUriToInternalStorage(context, it)
            if (savedUri != null) {
                viewModel.addAlbumPhoto(savedUri.toString(), context = context)
            }
        }
    }

    // Trigger gallery picker from nav bar FAB
    LaunchedEffect(fabTrigger, isActive) {
        if (fabTrigger && isActive) {
            galleryPicker.launch("image/*")
            onFabTriggered()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(isActive, selectedPhoto) {
                if (!isActive || selectedPhoto != null) return@pointerInput
                awaitPointerEventScope {
                    while (true) {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var lastY = down.position.y
                        isDragging = true

                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Final)
                            val change = event.changes.firstOrNull() ?: break
                            if (!change.pressed) {
                                isDragging = false
                                break
                            }
                            val currentY = change.position.y
                            val deltaY = currentY - lastY
                            lastY = currentY
                            if (deltaY > 0f) {
                                val dragThresholdPx = with(density) { 250.dp.toPx() }
                                val newValue = (expansionProgress.value + deltaY / dragThresholdPx)
                                    .coerceIn(0f, 1f)
                                scope.launch { expansionProgress.snapTo(newValue) }
                            }
                        }
                    }
                }
            }
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (selectedPhoto == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    DynamicIslandCapsule(
                    modifier = Modifier,
                    expansionProgress = expansionProgress,
                    isDragging = isDragging,
                    showFlash = showFlash,
                    isPrinting = isPrinting
                )
            }
            }

            if (isSelectionMode) {
                // 选择态工具条：LiquidCard(Glass, Sm) 作外框，内部「关闭 / 计数 / 全选 / 删除」。
                // 关闭为 38dp 品牌圆形图标容器，全选为品牌渐变药丸，删除固定 error 语义色；回调与文案保持不变。
                LiquidCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = LiquidSpace.PagePadding)
                        .padding(top = 4.dp),
                    material = LiquidMaterial.Glass,
                    size = LiquidSize.Sm,
                    contentPadding = 8.dp,
                    isDark = isDark
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 取消：38dp 圆形容器 + 品牌色 14% 底 + 品牌色图标，与设置页图标容器同一套模板
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(color = palette.brand.copy(alpha = 0.14f), shape = CircleShape)
                                .clickable {
                                    isSelectionMode = false
                                    selectedIds = emptySet()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "取消",
                                modifier = Modifier.size(20.dp),
                                tint = palette.brand
                            )
                        }
                        Spacer(modifier = Modifier.width(LiquidSpace.CardGap))
                        Text(
                            "已选 ${selectedIds.size} 项",
                            style = LiquidType.ListTitle.tabularNumbers(),
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        // 全选：品牌渐变药丸，52dp 高 / 26dp 圆角；Brush 与 Shape 都 remember 缓存
                        val selectAllShape = remember { RoundedCornerShape(26.dp) }
                        val selectAllBrush = remember(palette.brand, palette.brandAlt) {
                            Brush.horizontalGradient(listOf(palette.brand, palette.brandAlt))
                        }
                        val selectAllInteractionSource = remember { MutableInteractionSource() }
                        Button(
                            onClick = {
                                selectedIds = if (selectedIds.size == photos.size) {
                                    emptySet()
                                } else {
                                    photos.map { it.id }.toSet()
                                }
                            },
                            modifier = Modifier
                                .height(52.dp)
                                .clip(selectAllShape)
                                .background(selectAllBrush)
                                .pressScale(selectAllInteractionSource),
                            shape = selectAllShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.Transparent,
                                contentColor = Color.White
                            ),
                            interactionSource = selectAllInteractionSource,
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            elevation = null
                        ) {
                            Text(
                                if (selectedIds.size == photos.size) "取消全选" else "全选",
                                style = LiquidType.BarTitle
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        // 删除：危险操作固定 error 语义色；未选中时降到 30% 透明度，保持原 enabled 语义
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(
                                    color = scheme.error.copy(alpha = if (selectedIds.isNotEmpty()) 0.12f else 0.06f),
                                    shape = CircleShape
                                )
                                .clickable(enabled = selectedIds.isNotEmpty()) { showBatchDeleteConfirm = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "删除",
                                modifier = Modifier.size(20.dp),
                                tint = if (selectedIds.isNotEmpty()) scheme.error
                                else scheme.onSurface.copy(alpha = 0.3f)
                            )
                        }
                    }
                }
            }

            if (photos.isEmpty()) {
                // 空态：Glass 卡 + 38dp 品牌圆形图标容器 + CardTitle / Caption，与回收站、币种页同一套模板
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = LiquidSpace.PagePadding),
                    contentAlignment = Alignment.Center
                ) {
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
                            SettingsLeadingIcon(Icons.Default.Star)
                            Spacer(modifier = Modifier.height(LiquidSpace.CardGap))
                            Text(
                                "还没有照片",
                                style = LiquidType.CardTitle,
                                color = scheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                "下拉页面拍照，或点击右下角从相册选择",
                                style = LiquidType.Caption,
                                color = scheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                val safeAreaBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = LiquidSpace.PagePadding,
                        end = LiquidSpace.PagePadding,
                        top = 12.dp,
                        bottom = safeAreaBottom + floatingContentBottomInset
                    ),
                    horizontalArrangement = Arrangement.spacedBy(LiquidSpace.CardGap),
                    verticalArrangement = Arrangement.spacedBy(LiquidSpace.CardGap)
                ) {
                    items(photos, key = { it.id }) { photo ->
                        AlbumPhotoCard(
                            photo = photo,
                            isSelectionMode = isSelectionMode,
                            isSelected = selectedIds.contains(photo.id),
                            onClick = {
                                if (isSelectionMode) {
                                    selectedIds = if (selectedIds.contains(photo.id)) {
                                        selectedIds - photo.id
                                    } else {
                                        selectedIds + photo.id
                                    }
                                    if (selectedIds.isEmpty()) isSelectionMode = false
                                } else {
                                    selectedPhoto = photo
                                }
                            },
                            onLongClick = {
                                if (!isSelectionMode) {
                                    isSelectionMode = true
                                    selectedIds = setOf(photo.id)
                                }
                            }
                        )
                    }
                }
            }
        }

        if (showPolaroid && polaroidBitmap != null) {
            PolaroidPrintAnimation(
                bitmap = polaroidBitmap!!,
                onComplete = {
                    showPolaroid = false
                    isPrinting = false
                    polaroidBitmap = null
                    capturedUri = null
                    // 已在拍照成功时入库，这里不再重复插入
                }
            )
        }

        selectedPhoto?.let { photo ->
            val startIndex = photos.indexOfFirst { it.id == photo.id }.coerceAtLeast(0)
            PhotoViewerScreen(
                photos = photos,
                initialIndex = startIndex,
                onUpdate = { updated -> viewModel.updateAlbumPhoto(updated) },
                onDelete = { toDelete ->
                    showDeleteConfirm = toDelete
                    selectedPhoto = null
                },
                onBack = { selectedPhoto = null }
            )
        }

        showDeleteConfirm?.let { photo ->
            AppleAlertDialog(
                onDismissRequest = { showDeleteConfirm = null },
                title = "删除照片",
                message = "确定要删除这张照片吗？",
                buttons = listOf(
                    AppleDialogButton("取消", AppleDialogButtonStyle.CANCEL) { showDeleteConfirm = null },
                    AppleDialogButton("删除", AppleDialogButtonStyle.DESTRUCTIVE) {
                        viewModel.deleteAlbumPhoto(photo, context = context)
                        showDeleteConfirm = null
                    }
                )
            )
        }

        if (showBatchDeleteConfirm) {
            AppleAlertDialog(
                onDismissRequest = { showBatchDeleteConfirm = false },
                title = "批量删除",
                message = "确定要删除选中的 ${selectedIds.size} 张照片吗？",
                buttons = listOf(
                    AppleDialogButton("取消", AppleDialogButtonStyle.CANCEL) { showBatchDeleteConfirm = false },
                    AppleDialogButton("删除", AppleDialogButtonStyle.DESTRUCTIVE) {
                        selectedIds.forEach { id ->
                            photos.find { it.id == id }?.let { viewModel.deleteAlbumPhoto(it, context = context) }
                        }
                        selectedIds = emptySet()
                        isSelectionMode = false
                        showBatchDeleteConfirm = false
                    }
                )
            )
        }
    }
}

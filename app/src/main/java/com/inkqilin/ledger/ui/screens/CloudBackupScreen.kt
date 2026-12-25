@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.inkqilin.ledger.ui.screens

import androidx.compose.foundation.layout.navigationBarsPadding

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inkqilin.ledger.ui.TransactionViewModel
import com.inkqilin.ledger.ui.component.LiquidCard
import com.inkqilin.ledger.ui.component.LiquidMaterial
import com.inkqilin.ledger.ui.component.LiquidSize
import com.inkqilin.ledger.ui.theme.LiquidColors
import com.inkqilin.ledger.ui.theme.LiquidRadius
import com.inkqilin.ledger.ui.theme.LiquidSpace
import com.inkqilin.ledger.ui.theme.LiquidType
import com.inkqilin.ledger.ui.theme.tabularNumbers
import com.inkqilin.ledger.util.CloudBackupManager
import com.inkqilin.ledger.util.CloudBackupProvider
import com.inkqilin.ledger.util.AutoBackupStatus
import com.inkqilin.ledger.util.BackupSchedule
import com.inkqilin.ledger.util.CosConfig
import com.inkqilin.ledger.util.CosObjectMeta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CloudBackupScreen(
    viewModel: TransactionViewModel,
    openSettings: Boolean,
    onOpenSettingsConsumed: () -> Unit,
    onNavigateAutoBackup: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cosConfig by viewModel.cosConfig.collectAsState()
    val webDavConfig by viewModel.webDavConfig.collectAsState()
    val provider by viewModel.cloudBackupProvider.collectAsState()
    val providerConfigured = when (provider) {
        CloudBackupProvider.COS -> cosConfig.isConfigured
        CloudBackupProvider.WEBDAV -> webDavConfig.isConfigured
    }
    val localSchedule by viewModel.localBackupSchedule.collectAsState()
    val cloudSchedule by viewModel.cloudBackupSchedule.collectAsState()
    val localBackupStatus by viewModel.localBackupStatus.collectAsState()
    val cloudBackupStatus by viewModel.cloudBackupStatus.collectAsState()

    // 0 = 本地备份， 1 = 云端备份
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    var uiState by remember { mutableStateOf<BackupUiState>(BackupUiState.Idle) }
    var showRestoreDoneDialog by remember { mutableStateOf(false) }
    var restoreConfirm by remember(provider, cosConfig, webDavConfig) {
        mutableStateOf<RestoreConfirm?>(null)
    }
    var pendingBackup by remember(provider, cosConfig, webDavConfig) {
        mutableStateOf<PendingBackup?>(null)
    }
    var showSafetyRestoreConfirm by remember { mutableStateOf(false) }
    var showFileInfo by remember { mutableStateOf(false) }
    var fileInfoText by remember { mutableStateOf("") }

    // 云端
    var cloudBackups by remember(provider, cosConfig) {
        mutableStateOf<List<CosObjectMeta>>(emptyList())
    }
    var isLoadingCloudList by remember(provider, cosConfig, webDavConfig) { mutableStateOf(false) }
    var cloudListRequestId by remember { mutableIntStateOf(0) }
    val currentProvider by rememberUpdatedState(provider)
    val currentCosConfig by rememberUpdatedState(cosConfig)
    val currentWebDavConfig by rememberUpdatedState(webDavConfig)
    var deleteCloudTarget by remember(provider, cosConfig, webDavConfig) {
        mutableStateOf<CosObjectMeta?>(null)
    }
    var lastCloudBackupInfo by remember { mutableStateOf<String?>(null) }
    var webDavBackups by remember(provider, webDavConfig) {
        mutableStateOf<List<com.inkqilin.ledger.util.WebDavObjectMeta>>(emptyList())
    }
    var deleteWebDavTarget by remember(provider, cosConfig, webDavConfig) {
        mutableStateOf<WebDavDeleteTarget?>(null)
    }
    var showWebDavSettings by remember { mutableStateOf(false) }
    var showCosSettings by remember { mutableStateOf(false) }

    // 本地
    var localBackups by remember { mutableStateOf<List<File>>(emptyList()) }
    var deleteLocalTarget by remember { mutableStateOf<File?>(null) }
    var lastLocalBackupInfo by remember { mutableStateOf<String?>(null) }
    var exportTarget by remember { mutableStateOf<File?>(null) }

    fun refreshLocalList() {
        localBackups = CloudBackupManager.listLocalBackups(context)
    }

    fun refreshWebDavList() {
        val source = webDavConfig
        if (currentProvider != CloudBackupProvider.WEBDAV || currentWebDavConfig != source) return
        val requestId = ++cloudListRequestId
        fun isCurrentRequest() = requestId == cloudListRequestId &&
            currentProvider == CloudBackupProvider.WEBDAV && currentWebDavConfig == source
        if (!source.isConfigured || !isCurrentRequest()) {
            if (isCurrentRequest()) {
                webDavBackups = emptyList()
                isLoadingCloudList = false
            }
            return
        }
        isLoadingCloudList = true
        scope.launch {
            try {
                val backups = withContext(Dispatchers.IO) {
                    CloudBackupManager.listWebDavBackups(source)
                }
                if (isCurrentRequest()) webDavBackups = backups
            } catch (error: Exception) {
                if (isCurrentRequest()) {
                    uiState = BackupUiState.Error(error.message ?: "加载 WebDAV 列表失败")
                }
            } finally {
                if (isCurrentRequest()) isLoadingCloudList = false
            }
        }
    }

    fun refreshCloudList() {
        val source = cosConfig
        if (currentProvider != CloudBackupProvider.COS || currentCosConfig != source) return
        val requestId = ++cloudListRequestId
        fun isCurrentRequest() = requestId == cloudListRequestId &&
            currentProvider == CloudBackupProvider.COS && currentCosConfig == source
        if (!source.isConfigured || !isCurrentRequest()) {
            if (isCurrentRequest()) {
                cloudBackups = emptyList()
                isLoadingCloudList = false
            }
            return
        }
        isLoadingCloudList = true
        scope.launch {
            try {
                val backups = withContext(Dispatchers.IO) {
                    CloudBackupManager.listBackups(source)
                }
                if (isCurrentRequest()) cloudBackups = backups
            } catch (error: Exception) {
                if (isCurrentRequest()) {
                    uiState = BackupUiState.Error(error.message ?: "加载云端列表失败")
                }
            } finally {
                if (isCurrentRequest()) isLoadingCloudList = false
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        val file = exportTarget
        exportTarget = null
        if (uri != null && file != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    CloudBackupManager.copyLocalBackupToUri(context, file, uri)
                }
                uiState = if (ok) {
                    BackupUiState.Success("已导出到所选位置")
                } else {
                    BackupUiState.Error("导出失败")
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            uiState = BackupUiState.Working
            scope.launch {
                try {
                    val name = runCatching {
                        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                            val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                            if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
                        }
                    }.getOrNull()
                    val file = withContext(Dispatchers.IO) {
                        CloudBackupManager.importBackupFromUri(context, uri, name)
                    }
                    uiState = BackupUiState.Success("已导入：${file.name}，可在列表中恢复")
                    refreshLocalList()
                } catch (e: Exception) {
                    uiState = BackupUiState.Error(e.message ?: "导入失败")
                }
            }
        }
    }

    LaunchedEffect(Unit) { refreshLocalList() }
    LaunchedEffect(provider, cosConfig, webDavConfig) {
        when (provider) {
            CloudBackupProvider.COS -> refreshCloudList()
            CloudBackupProvider.WEBDAV -> refreshWebDavList()
        }
    }

    // Liquid Ink 视觉：页面底由 MainScreen 的全局 LiquidBackdrop 提供，本页只透出、不再铺底。
    // 颜色一律走 palette / colorScheme，字阶一律 LiquidType，卡片一律 LiquidCard；状态与回调保持原样。
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme

    // 整页只有这一个 LazyColumn：
    // - 分段控件、状态提示、自动备份入口、云目标切换、备份设置卡都是普通 item，随页面一起滚出视口；
    // - 备份记录是真正的 lazy items（稳定 key），长列表只组合视口附近的条目；
    // - 不再使用外层 verticalScroll，也没有任何嵌套纵向滚动容器，最后一条记录可通过滚动到达。
    val working = uiState is BackupUiState.Working
    val hasSafety = remember(localBackups) { CloudBackupManager.hasSafetyCopy(context) }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(
            start = LiquidSpace.PagePadding,
            end = LiquidSpace.PagePadding,
            top = 8.dp,
            bottom = LiquidSpace.PagePadding
        )
    ) {
        // 本地 / 云端分段控件：Glass 外框 + 4dp 内边距，选中块为品牌 16% 方角底（不用圆形）
        item(key = "backup-tabs", contentType = "backup-tabs") {
            BackupSegmentedControl(
                labels = listOf("本地备份", "云端备份"),
                selectedIndex = selectedTab,
                onSelect = { index -> selectedTab = index }
            )
        }

        // 分区之间用 SectionGap（视图切换区 → 内容区）
        item(key = "backup-tabs-gap", contentType = "backup-spacer") {
            Spacer(Modifier.height(LiquidSpace.SectionGap))
        }

        // 公共状态提示：进度条与文案统一走品牌色 / colorScheme 语义色
        if (uiState is BackupUiState.Working) {
            item(key = "backup-progress", contentType = "backup-status") {
                Column {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = palette.brand,
                        trackColor = palette.brand.copy(alpha = 0.12f)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text("处理中…", style = LiquidType.Caption, color = scheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
        when (val s = uiState) {
            is BackupUiState.Error -> item(key = "backup-status-error", contentType = "backup-status") {
                Column {
                    Text(s.message, color = scheme.error, style = LiquidType.Body)
                    Spacer(Modifier.height(8.dp))
                }
            }
            is BackupUiState.Success -> item(key = "backup-status-success", contentType = "backup-status") {
                Column {
                    Text(s.message, color = palette.brand, style = LiquidType.Body)
                    Spacer(Modifier.height(8.dp))
                }
            }
            else -> Unit
        }

        if (selectedTab == 0) {
            // 自动备份入口：与设置页列表卡同一套模板（Glass 卡 + 38dp 品牌圆形图标 + 右箭头）
            item(key = "local-auto-backup", contentType = "backup-settings") {
                LiquidCard(
                    modifier = Modifier.fillMaxWidth(),
                    material = LiquidMaterial.Glass,
                    size = LiquidSize.Sm,
                    isDark = isDark
                ) {
                    ListItem(
                        headlineContent = {
                            Text("自动备份设置", style = LiquidType.ListTitle, color = scheme.onSurface)
                        },
                        supportingContent = {
                            Text(
                                backupStatusSummary(localSchedule, localBackupStatus),
                                style = LiquidType.Caption.tabularNumbers(),
                                color = scheme.onSurfaceVariant
                            )
                        },
                        leadingContent = { SettingsLeadingIcon(Icons.Default.Schedule) },
                        trailingContent = {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = scheme.onSurfaceVariant
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(LiquidRadius.Xs))
                            .clickable { onNavigateAutoBackup("local") },
                        colors = settingsListItemColors()
                    )
                }
            }
            item(key = "local-auto-backup-gap", contentType = "backup-spacer") {
                Spacer(Modifier.height(LiquidSpace.CardGap))
            }
            LocalBackupSection(
                lastInfo = lastLocalBackupInfo,
                backups = localBackups,
                working = working,
                hasSafetyCopy = hasSafety,
                onBackupNow = { pendingBackup = PendingBackup.Local },
                onRefresh = { refreshLocalList() },
                // working 时记录内的按钮已禁用，这里再兜底一层，避免陈旧点击打开冲突对话框。
                onRestore = { if (!working) restoreConfirm = RestoreConfirm.Local(it) },
                onDelete = { if (!working) deleteLocalTarget = it },
                onExport = { file ->
                    if (!working) {
                        exportTarget = file
                        exportLauncher.launch(file.name)
                    }
                },
                onRestoreSafety = { showSafetyRestoreConfirm = true },
                onShowFileInfo = {
                    fileInfoText = CloudBackupManager.describeLocalBackupFiles(context)
                    showFileInfo = true
                },
                onImport = {
                    importLauncher.launch(
                        arrayOf(
                            "application/zip",
                            "application/octet-stream",
                            "application/x-zip-compressed",
                            "*/*"
                        )
                    )
                }
            )
        } else {
            // 自动备份入口：与设置页列表卡同一套模板（Glass 卡 + 38dp 品牌圆形图标 + 右箭头）
            item(key = "cloud-auto-backup", contentType = "backup-settings") {
                LiquidCard(
                    modifier = Modifier.fillMaxWidth(),
                    material = LiquidMaterial.Glass,
                    size = LiquidSize.Sm,
                    isDark = isDark
                ) {
                    ListItem(
                        headlineContent = {
                            Text("自动备份设置", style = LiquidType.ListTitle, color = scheme.onSurface)
                        },
                        supportingContent = {
                            Text(
                                backupStatusSummary(cloudSchedule, cloudBackupStatus, providerConfigured),
                                style = LiquidType.Caption.tabularNumbers(),
                                color = scheme.onSurfaceVariant
                            )
                        },
                        leadingContent = { SettingsLeadingIcon(Icons.Default.Schedule) },
                        trailingContent = {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = scheme.onSurfaceVariant
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(LiquidRadius.Xs))
                            .clickable { onNavigateAutoBackup("cloud") },
                        colors = settingsListItemColors()
                    )
                }
            }
            item(key = "cloud-auto-backup-gap", contentType = "backup-spacer") {
                Spacer(Modifier.height(LiquidSpace.CardGap))
            }
            item(key = "cloud-targets", contentType = "backup-settings") {
                Column {
                    Text("手动与自动云备份目标", style = LiquidType.CardTitle, color = scheme.onSurface)
                    Spacer(Modifier.height(8.dp))
                    // 云服务目标：同样是品牌方角分段（选中 16% 底 + 品牌字色），enabled 语义与回调保持原样
                    BackupSegmentedControl(
                        labels = CloudBackupProvider.entries.map { it.label },
                        selectedIndex = CloudBackupProvider.entries.indexOf(provider),
                        enabled = !working,
                        onSelect = { index -> viewModel.setCloudBackupProvider(CloudBackupProvider.entries[index]) }
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        // 次操作：方形品牌 chip（LiquidRadius.Xs + 品牌 14% 底），替代原来的 TextButton
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(LiquidRadius.Xs))
                                .background(palette.brand.copy(alpha = 0.14f))
                                .clickable { showCosSettings = true }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Settings,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = palette.brand
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("COS 设置", style = LiquidType.Chip, color = palette.brand)
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(LiquidRadius.Xs))
                                .background(palette.brand.copy(alpha = 0.14f))
                                .clickable { showWebDavSettings = true }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Cloud,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = palette.brand
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("WebDAV 设置", style = LiquidType.Chip, color = palette.brand)
                        }
                    }
                }
            }
            item(key = "cloud-targets-gap", contentType = "backup-spacer") {
                Spacer(Modifier.height(LiquidSpace.CardGap))
            }
            if (provider == CloudBackupProvider.WEBDAV) {
                WebDavBackupSection(
                    config = webDavConfig,
                    lastInfo = lastCloudBackupInfo,
                    backups = webDavBackups,
                    loading = isLoadingCloudList,
                    working = working,
                    onBackup = { pendingBackup = PendingBackup.WebDav },
                    onRefresh = { refreshWebDavList() },
                    onRestore = { restoreConfirm = RestoreConfirm.WebDav(it.path, webDavConfig) },
                    onDelete = { deleteWebDavTarget = WebDavDeleteTarget(it.path, webDavConfig) },
                    onConfigure = { showWebDavSettings = true }
                )
            } else {
                CloudBackupSection(
                    cosConfig = cosConfig,
                    lastInfo = lastCloudBackupInfo,
                    backups = cloudBackups,
                    isLoadingList = isLoadingCloudList,
                    working = working,
                    onBackupNow = { pendingBackup = PendingBackup.Cloud },
                    onRefresh = { refreshCloudList() },
                    onRestore = { restoreConfirm = RestoreConfirm.Cloud(it) },
                    onDelete = { deleteCloudTarget = it },
                    onConfigure = { showCosSettings = true }
                )
            }
        }
    }

    if (showCosSettings || (openSettings && provider == CloudBackupProvider.COS)) {
        CosSettingsDialog(
            initial = cosConfig,
            onDismiss = {
                showCosSettings = false
                onOpenSettingsConsumed()
            },
            onSave = { config ->
                viewModel.setCosConfig(config)
                showCosSettings = false
                onOpenSettingsConsumed()
                uiState = BackupUiState.Success("COS 配置已保存")
            }
        )
    }
    if (showWebDavSettings || (openSettings && provider == CloudBackupProvider.WEBDAV)) {
        WebDavSettingsDialog(
            initial = webDavConfig,
            onDismiss = {
                showWebDavSettings = false
                onOpenSettingsConsumed()
            },
            onSave = { config ->
                viewModel.setWebDavConfig(config)
                showWebDavSettings = false
                onOpenSettingsConsumed()
                uiState = BackupUiState.Success("WebDAV 配置已保存")
            }
        )
    }

    // 备份：可选加密
    pendingBackup?.let { target ->
        BackupPasswordDialog(
            title = when (target) {
                PendingBackup.Local -> "本地备份"
                PendingBackup.Cloud -> "COS 云备份"
                PendingBackup.WebDav -> "WebDAV 备份"
            },
            onDismiss = { pendingBackup = null },
            onConfirm = { password ->
                pendingBackup = null
                uiState = BackupUiState.Working
                scope.launch {
                    try {
                        when (target) {
                            PendingBackup.Local -> {
                                val file = withContext(Dispatchers.IO) {
                                    CloudBackupManager.createLocalBackup(context, password)
                                }
                                lastLocalBackupInfo = "上次本地备份：${SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())} · ${CloudBackupManager.formatSize(file.length())}${if (password != null) " · 已加密" else ""}"
                                uiState = BackupUiState.Success("本地备份成功：${file.name}")
                                refreshLocalList()
                            }
                            PendingBackup.WebDav -> {
                                val meta = withContext(Dispatchers.IO) { CloudBackupManager.uploadWebDavBackup(context, webDavConfig, password) }
                                uiState = BackupUiState.Success("WebDAV 备份成功：${meta.path}")
                                lastCloudBackupInfo = "WebDAV · ${CloudBackupManager.formatSize(meta.size)}${if (password != null) " · 已加密" else ""}"
                                refreshWebDavList()
                            }
                            PendingBackup.Cloud -> {
                                val meta = withContext(Dispatchers.IO) {
                                    CloudBackupManager.uploadBackup(context, cosConfig, password)
                                }
                                uiState = BackupUiState.Success("云备份成功：${meta.key.substringAfterLast('/')}")
                                lastCloudBackupInfo = "上次云备份：${SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())} · ${CloudBackupManager.formatSize(meta.size)}${if (password != null) " · 已加密" else ""}"
                                refreshCloudList()
                            }
                        }
                    } catch (e: Exception) {
                        uiState = BackupUiState.Error(e.message ?: "备份失败")
                    } finally {
                        password?.fill('\u0000')
                    }
                }
            }
        )
    }

    restoreConfirm?.let { confirm ->
        val label = when (confirm) {
            is RestoreConfirm.Cloud -> confirm.item.key.substringAfterLast('/')
            is RestoreConfirm.Local -> confirm.file.name
            is RestoreConfirm.WebDav -> confirm.name
        }
        var restorePassword by remember(confirm) { mutableStateOf("") }
        val localLooksEncrypted = when (confirm) {
            is RestoreConfirm.Local -> CloudBackupManager.isLocalBackupEncrypted(confirm.file)
            is RestoreConfirm.Cloud -> confirm.item.key.contains("_enc")
            is RestoreConfirm.WebDav -> confirm.name.contains("_enc")
        }
        AlertDialog(
            onDismissRequest = { restoreConfirm = null },
            title = { Text("恢复将覆盖当前应用数据") },
            text = {
                Column {
                    Text("将使用备份「$label」恢复账本数据库、相册图片、首页背景图与应用设置。\n恢复前会自动保存一份完整安全副本；恢复完成后需要关闭应用再打开。")
                    Spacer(Modifier.height(12.dp))
                    if (localLooksEncrypted) {
                        Text(
                            "此备份可能已加密，请输入备份密码。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(8.dp))
                    } else {
                        Text(
                            "若为加密备份，请填写密码；未加密可留空。\n注意：未加密备份不含凭据，原机已有凭据会保留，换机后需重新填写。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    OutlinedTextField(
                        value = restorePassword,
                        onValueChange = { restorePassword = it },
                        label = { Text("备份密码（未加密可留空）") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                // working 时禁止再次确认恢复，避免与正在进行的备份 / 导入 / 删除并发。
                Button(enabled = !working, onClick = {
                    val confirmRef = confirm
                    restoreConfirm = null
                    // 与备份时输入的密码逐字符一致，不能 trim：首尾空格也是用户口令的一部分。
                    val pwd = restorePassword.toCharArray()
                    val pwdOrNull = if (pwd.isEmpty()) null else pwd
                    uiState = BackupUiState.Working
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) {
                                when (confirmRef) {
                                    is RestoreConfirm.Cloud ->
                                        CloudBackupManager.downloadAndRestore(
                                            context, cosConfig, confirmRef.item.key, pwdOrNull
                                        )
                                    is RestoreConfirm.WebDav -> CloudBackupManager.downloadAndRestoreWebDav(context, confirmRef.config, confirmRef.name, pwdOrNull)
                                    is RestoreConfirm.Local ->
                                        CloudBackupManager.restoreLocalBackup(context, confirmRef.file, pwdOrNull)
                                }
                            }
                            // 恢复成功后 Room 单例已关闭，绝不能再走 Compose 继续跑旧 DAO
                            // 直接结束进程，用户重新打开即冷启动加载新库
                            (context as? android.app.Activity)?.finishAffinity()
                            android.os.Process.killProcess(android.os.Process.myPid())
                        } catch (e: Exception) {
                            // 失败时 Room 可能仍可用（校验阶段未 close）或已回滚
                            uiState = BackupUiState.Error(e.message ?: "恢复失败")
                        } finally {
                            pwdOrNull?.fill('\u0000')
                        }
                    }
                }) { Text("我明白，恢复") }
            },
            dismissButton = {
                TextButton(onClick = { restoreConfirm = null }) { Text("取消") }
            }
        )
    }

    deleteWebDavTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteWebDavTarget = null },
            title = { Text("删除 WebDAV 备份") },
            text = { Text("确定删除 "+target.path+"？此操作不可撤销。") },
            confirmButton = {
                Button(onClick = {
                    deleteWebDavTarget = null
                    uiState = BackupUiState.Working
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) {
                                CloudBackupManager.deleteWebDavBackup(target.config, target.path)
                            }
                            uiState = BackupUiState.Success("已删除")
                            refreshWebDavList()
                        } catch (error: Exception) {
                            uiState = BackupUiState.Error(error.message ?: "删除失败")
                        }
                    }
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { deleteWebDavTarget = null }) { Text("取消") }
            }
        )
    }

    deleteCloudTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteCloudTarget = null },
            title = { Text("删除云端备份") },
            text = { Text("确定删除 ${target.key.substringAfterLast('/')}？此操作不可撤销。") },
            confirmButton = {
                Button(onClick = {
                    val key = target.key
                    deleteCloudTarget = null
                    uiState = BackupUiState.Working
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) { CloudBackupManager.deleteBackup(cosConfig, key) }
                            uiState = BackupUiState.Success("已删除")
                            refreshCloudList()
                        } catch (e: Exception) {
                            uiState = BackupUiState.Error(e.message ?: "删除失败")
                        }
                    }
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { deleteCloudTarget = null }) { Text("取消") }
            }
        )
    }

    deleteLocalTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteLocalTarget = null },
            title = { Text("删除本地备份") },
            text = { Text("确定删除 ${target.name}？此操作不可撤销。") },
            confirmButton = {
                // working 时禁止再次确认删除，避免用户点开对话框后与其它处理并发。
                Button(enabled = !working, onClick = {
                    val ok = CloudBackupManager.deleteLocalBackup(target)
                    deleteLocalTarget = null
                    uiState = if (ok && !target.exists()) {
                        BackupUiState.Success("已彻底删除本地备份")
                    } else {
                        BackupUiState.Error("本地备份删除失败，请重试")
                    }
                    refreshLocalList()
                }) { Text("彻底删除") }
            },
            dismissButton = {
                TextButton(onClick = { deleteLocalTarget = null }) { Text("取消") }
            }
        )
    }

    if (showSafetyRestoreConfirm) {
        AlertDialog(
            onDismissRequest = { showSafetyRestoreConfirm = false },
            title = { Text("从安全副本恢复") },
            text = {
                Text("将用最近一次「恢复操作前」自动保存的完整安全副本（数据库、相册图片、首页背景图、设置与凭据）覆盖当前应用状态。仅当你确认当前数据异常时使用。完成后会关闭应用。")
            },
            confirmButton = {
                Button(enabled = !working, onClick = {
                    showSafetyRestoreConfirm = false
                    uiState = BackupUiState.Working
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) {
                                CloudBackupManager.restoreFromSafetyCopy(context)
                            }
                            (context as? android.app.Activity)?.finishAffinity()
                            android.os.Process.killProcess(android.os.Process.myPid())
                        } catch (e: Exception) {
                            uiState = BackupUiState.Error(e.message ?: "安全副本恢复失败")
                        }
                    }
                }) { Text("覆盖并重启") }
            },
            dismissButton = {
                TextButton(onClick = { showSafetyRestoreConfirm = false }) { Text("取消") }
            }
        )
    }

    if (showFileInfo) {
        AlertDialog(
            onDismissRequest = { showFileInfo = false },
            title = { Text("本机备份相关文件") },
            text = {
                Text(fileInfoText, fontSize = 12.sp)
            },
            confirmButton = {
                TextButton(onClick = { showFileInfo = false }) { Text("关闭") }
            }
        )
    }

    if (showRestoreDoneDialog) {
        AlertDialog(
            onDismissRequest = { },
            title = { Text("恢复完成") },
            text = {
                Text(
                    "账本文件已替换。请点击「关闭应用」完全退出，" +
                        "再重新打开「墨麒麟记账」以加载新数据。\n\n" +
                        "若不退出，可能仍显示旧数据。"
                )
            },
            confirmButton = {
                Button(onClick = {
                    showRestoreDoneDialog = false
                    (context as? android.app.Activity)?.finishAffinity()
                    android.os.Process.killProcess(android.os.Process.myPid())
                }) { Text("关闭应用") }
            }
        )
    }
}

private fun backupStatusSummary(
    schedule: BackupSchedule,
    status: AutoBackupStatus,
    cosConfigured: Boolean = true
): String {
    val frequency = if (schedule.frequency == com.inkqilin.ledger.util.BackupFrequency.OFF) {
        "未开启"
    } else {
        schedule.frequency.label
    }
    if (!cosConfigured && schedule.frequency != com.inkqilin.ledger.util.BackupFrequency.OFF) {
        return "$frequency · 需要配置所选云服务"
    }
    val success = status.lastSuccessAt.takeIf { it > 0L }?.let {
        SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(it))
    }
    val failure = status.lastError?.takeIf { it.isNotBlank() }?.let { "失败：${it.take(24)}" }
    return when {
        failure != null -> "$frequency · $failure"
        success != null -> "$frequency · 最近成功 $success"
        else -> frequency
    }
}

/**
 * 备份页分段控件（纯视觉）：LiquidCard(Glass, Sm) 作外框，contentPadding = 4.dp 贴边，
 * 内部各项等分，选中块为品牌色 16% 底 + LiquidRadius.Xs 方角 + 品牌色文字（不用 CircleShape）。
 * 只负责外观；[onSelect] 由调用点传入原有回调，选项映射与业务逻辑不变。
 */
@Composable
private fun BackupSegmentedControl(
    labels: List<String>,
    selectedIndex: Int,
    enabled: Boolean = true,
    onSelect: (Int) -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme
    LiquidCard(
        modifier = Modifier.fillMaxWidth(),
        material = LiquidMaterial.Glass,
        size = LiquidSize.Sm,
        isDark = isDark,
        contentPadding = 4.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            labels.forEachIndexed { index, label ->
                val isSelected = index == selectedIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(LiquidRadius.Xs))
                        .background(
                            if (isSelected) {
                                palette.brand.copy(alpha = if (enabled) 0.16f else 0.08f)
                            } else {
                                Color.Transparent
                            }
                        )
                        .clickable(
                            enabled = enabled,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelect(index) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = LiquidType.Chip,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = when {
                            !enabled -> scheme.onSurfaceVariant.copy(alpha = 0.5f)
                            isSelected -> palette.brand
                            else -> scheme.onSurfaceVariant
                        },
                        maxLines = 1
                    )
                }
            }
        }
    }
}

package com.inkqilin.ledger.ui.screens

import androidx.compose.foundation.lazy.LazyListScope
import com.inkqilin.ledger.util.WebDavConfig
import com.inkqilin.ledger.util.WebDavObjectMeta

/**
 * WebDAV 备份分区：与 COS 分区共用 [CloudBackupDisplaySection] 版式，
 * 只替换副标题（endpoint / prefix 展示保持不变）与文件描述映射。
 *
 * 与 COS 一样是 [LazyListScope] 扩展：设置卡 / 标题为普通 item，记录为带稳定 key 的 lazy items。
 * 配置、回调与启用条件均未改动：未配置时主操作仍是「配置云备份」→ [onConfigure]。
 */
internal fun LazyListScope.WebDavBackupSection(
    config: WebDavConfig,
    lastInfo: String?,
    backups: List<WebDavObjectMeta>,
    loading: Boolean,
    working: Boolean,
    onBackup: () -> Unit,
    onRefresh: () -> Unit,
    onRestore: (WebDavObjectMeta) -> Unit,
    onDelete: (WebDavObjectMeta) -> Unit,
    onConfigure: () -> Unit
) {
    CloudBackupDisplaySection(
        keyPrefix = "webdav",
        configured = config.isConfigured,
        subtitle = if (config.isConfigured) "WebDAV · ${config.displayEndpoint} / ${config.prefix}" else "未配置 WebDAV，请填写服务器、用户名及密码。",
        unconfiguredText = "尚未配置 WebDAV，请点「配置云备份」设置。",
        lastInfo = lastInfo,
        backups = backups,
        describe = { CloudBackupDisplayItem(it.path, it.size, it.lastModified) },
        isLoadingList = loading,
        working = working,
        onBackupNow = onBackup,
        onRefresh = onRefresh,
        onRestore = onRestore,
        onDelete = onDelete,
        onConfigure = onConfigure
    )
}

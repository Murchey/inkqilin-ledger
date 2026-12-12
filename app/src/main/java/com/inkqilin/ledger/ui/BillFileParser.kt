package com.inkqilin.ledger.ui

import android.content.Context
import android.net.Uri
import com.inkqilin.ledger.util.BillImporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 文件解析的 Android 侧实现（格式分派 + IO 调度）。
 *
 * 解析算法完全复用 [BillImporter]，这里只负责把它从主线程挪到 IO：
 * 解析协程由 ViewModel 的 viewModelScope 驱动，因此旋转 / Activity 重建不会取消解析。
 * 纯状态机在 [BillParseController] 中，本文件不参与 JVM 单测。
 */
internal object BillFileParser {
    suspend fun Parse(
        context: Context,
        format: String,
        uri: String,
    ): BillImporter.FullImportData = withContext(Dispatchers.IO) {
        val parsedUri = Uri.parse(uri)
        when (format) {
            "alipay" -> BillImporter.FullImportData(
                BillImporter.parseAlipayCsv(context, parsedUri),
                emptyList(),
                emptyList(),
            )
            "wechat" -> BillImporter.FullImportData(
                BillImporter.parseWechatXlsx(context, parsedUri),
                emptyList(),
                emptyList(),
            )
            else -> BillImporter.parseAppFull(context, parsedUri)
        }
    }
}

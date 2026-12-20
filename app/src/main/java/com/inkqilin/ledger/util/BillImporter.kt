package com.inkqilin.ledger.util

import android.content.Context
import android.net.Uri
import com.inkqilin.ledger.data.TransactionType
import org.apache.poi.ss.usermodel.Cell
import org.apache.poi.ss.usermodel.DateUtil
import org.apache.poi.ss.usermodel.Sheet
import org.apache.poi.ss.usermodel.WorkbookFactory
import java.nio.charset.Charset
import java.text.SimpleDateFormat
import java.util.*

object BillImporter {

    data class ParsedBill(
        val date: Date,
        val amount: Double,
        val category: String,
        val note: String,
        val type: TransactionType,
        val uuid: String? = null,
        val currency: String = "CNY",
        /** 转出/支付账户（转账时为转出账户；单边转账里可能为 null）。 */
        val bankAccount: com.inkqilin.ledger.data.BankAccount? = null,
        /** 转入账户：只有转账才有；旧文件或转入账户已删除时为 null。 */
        val transferToAccount: com.inkqilin.ledger.data.BankAccount? = null,
    )

    data class ParsedAssetData(
        val assetName: String,
        val assetType: String,
        val currentValue: Double,
        val createdAt: Long,
        val lastUpdated: Long,
        val note: String,
        val currency: String = "CNY",
    )

    data class ParsedFlowData(
        val assetName: String,
        val flowType: String,
        val amount: Double,
        val newValue: Double,
        val date: Long,
        val note: String,
        val uuid: String? = null,
        val currency: String? = null,
    )

    data class FullImportData(
        val bills: List<ParsedBill>,
        val assets: List<ParsedAssetData>,
        val flows: List<ParsedFlowData>,
        val bankAccounts: List<com.inkqilin.ledger.data.BankAccount> = emptyList(),
        val categories: List<com.inkqilin.ledger.data.Category> = emptyList(),
    )

    /** 支付宝 CSV 交易分类 → 本 App 分类映射 */
    private val alipayCategoryMap = mapOf(
        "餐饮美食" to "餐饮", "日用百货" to "购物", "生活服务" to "其他",
        "文化休闲" to "娱乐", "交通出行" to "交通", "教育培训" to "教育",
        "服饰美容" to "购物", "服饰装扮" to "购物", "数码家电" to "购物", "数码电器" to "购物", "运动户外" to "娱乐",
        "医疗健康" to "医疗", "家居家装" to "居住", "通讯物流" to "其他",
        "住房物业" to "居住", "汽车服务" to "交通", "爱车养车" to "交通", "美容美发" to "购物", "政务服务" to "其他",
        "理财保险" to "理财", "投资理财" to "理财", "转账红包" to "人情", "商业服务" to "其他", "公益" to "其他",
        "退款" to "其他", "其他" to "其他"
    )

    /** 微信交易类型 → 本 App 分类映射 */
    private val wechatCategoryMap = mapOf(
        "商户消费" to "其他", "转账" to "人情",
        "红包" to "人情", "退款" to "其他",
        "信用卡还款" to "其他", "充值" to "其他", "提现" to "其他"
    )

    /** 已关闭或已全额退款的账单不应导入，避免把退款记录记成收支（Issue #1）。 */
    private val alipayExcludedStatuses = setOf("交易关闭")
    private val wechatExcludedStatuses = setOf("已全额退款")

    private val alipayDateFmt = SimpleDateFormat("yyyy/M/d HH:mm", Locale.getDefault())
    private val alipayDateFmt2 = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
    private val wechatDateFmts = listOf(
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()),
        SimpleDateFormat("yyyy/MM/dd HH:mm:ss", Locale.getDefault()),
        SimpleDateFormat("yyyy-M-d HH:mm:ss", Locale.getDefault()),
        SimpleDateFormat("yyyy/M/d HH:mm:ss", Locale.getDefault())
    )
    private val appDateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

    fun parseAlipayCsv(context: Context, uri: Uri): List<ParsedBill> {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return emptyList()

        // 支付宝账单通常为 GBK 编码，但也可能是 UTF-8（示例文件等）
        val results = doParseAlipayContent(bytes, Charset.forName("GBK"))
        if (results.isNotEmpty()) return results

        // GBK 无结果时回退 UTF-8
        return doParseAlipayContent(bytes, Charsets.UTF_8)
    }

    private fun doParseAlipayContent(bytes: ByteArray, charset: Charset): List<ParsedBill> =
        parseAlipayCsvText(String(bytes, charset))

    /**
     * 支付宝回单存在多套列布局（含/不含"交易对方""商品说明"），
     * 因此按表头名称定位列，缺失表头时回退到 12 列布局。
     */
    internal fun parseAlipayCsvText(content: String): List<ParsedBill> {
        val results = mutableListOf<ParsedBill>()
        var columns: AlipayColumns? = null
        for (line in content.lines()) {
            // 去掉 UTF-8 BOM 头
            val cleanLine = line.trimStart('\uFEFF')
            if (columns == null) {
                if (cleanLine.startsWith("交易时间,") || cleanLine.contains("交易时间,")) {
                    columns = AlipayColumns.fromHeader(splitCsvLine(cleanLine))
                }
                continue
            }
            val layout = columns
            if (cleanLine.isBlank() ||
                cleanLine.startsWith("-") ||
                cleanLine.startsWith("特别提示") ||
                cleanLine.startsWith("导出信息") ||
                cleanLine.startsWith("共") ||
                cleanLine.startsWith("支付宝")
            ) continue

            val fields = splitCsvLine(cleanLine)
            // 只需保证版式用到的列都存在，不强制 12 列。
            val requiredColumns = maxOf(layout.date, layout.category, layout.type, layout.amount)
            if (fields.size <= requiredColumns) continue

            val dateStr = layout.value(fields, layout.date).trim()
            val alipayCat = layout.value(fields, layout.category).trim()
            val productDesc = layout.value(fields, layout.description).trim()
            val typeStr = layout.value(fields, layout.type).trim()
            val amountStr = layout.value(fields, layout.amount).trim()
                .replace("¥", "").replace("￥", "").replace(",", "").trim()
            val statusStr = layout.value(fields, layout.status).trim()
            if (statusStr in alipayExcludedStatuses) continue

            val type = parseTransactionType(typeStr) ?: continue

            val amount = amountStr.toDoubleOrNull() ?: continue
            if (amount <= 0) continue

            // 日期无法识别时跳过，避免把乱码行记成"今天"。
            val date = parseDateOrNull(dateStr, listOf(alipayDateFmt, alipayDateFmt2)) ?: continue
            val category = alipayCategoryMap[alipayCat] ?: "其他"
            val note = productDesc.ifBlank { alipayCat }

            results.add(ParsedBill(date, amount, category, note, type))
        }
        return results
    }

    /** 支付宝 CSV 列位置；-1 表示该版式没有此列。 */
    internal data class AlipayColumns(
        val date: Int,
        val category: Int,
        val description: Int,
        val type: Int,
        val amount: Int,
        val status: Int,
    ) {
        fun value(fields: List<String>, index: Int): String =
            if (index >= 0) fields.getOrElse(index) { "" } else ""

        companion object {
            /** 旧版（12 列）：交易时间,交易分类,交易对方,对方账号,商品说明,收/支,金额,... */
            private val LEGACY = AlipayColumns(0, 1, 4, 5, 6, 8)

            fun fromHeader(header: List<String>): AlipayColumns {
                val names = header.map { it.trim().replace("\uFEFF", "") }
                val type = names.indexOfFirst { it == "收/支" }
                val amount = names.indexOfFirst { it == "金额" }
                if (type < 0 || amount < 0) return LEGACY
                val description = names.indexOfFirst { it == "商品说明" || it == "商品" }
                return AlipayColumns(
                    date = names.indexOfFirst { it == "交易时间" }.takeIf { it >= 0 } ?: 0,
                    category = names.indexOfFirst { it == "交易分类" }.takeIf { it >= 0 } ?: 1,
                    description = description,
                    type = type,
                    amount = amount,
                    status = names.indexOfFirst { it == "交易状态" },
                )
            }
        }
    }

    /** 兼容本应用旧版工作簿，以及新版 CSV / Excel。 */
    fun parseAppFull(context: Context, uri: Uri): FullImportData =
        context.contentResolver.openInputStream(uri)?.buffered()?.use(::parseAppStream)
            ?: error("无法读取导入文件")

    internal fun parseAppStream(stream: java.io.BufferedInputStream): FullImportData {
        stream.mark(8)
        val first = stream.read()
        val second = stream.read()
        stream.reset()
        if ((first == 0x50 && second == 0x4b) || (first == 0xd0 && second == 0xcf)) {
            return WorkbookFactory.create(stream).use { book ->
                val rows = sequence {
                    listOf(book.getSheetAt(0), book.getSheet("资产与流转"), book.getSheet("银行卡资料"), book.getSheet("自定义分类"))
                        .filterNotNull().distinct().forEach { sheet ->
                            for (row in sheet) yield((0 until row.lastCellNum.toInt()).map { index ->
                                val cell = row.getCell(index)
                                when {
                                    cell == null -> ""
                                    cell.cellType == org.apache.poi.ss.usermodel.CellType.NUMERIC && DateUtil.isCellDateFormatted(cell) ->
                                        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(cell.dateCellValue)
                                    else -> cell.toString()
                                }
                            })
                        }
                }
                parseAppRows(rows)
            }
        }
        return parseAppRows(appCsvRows(stream.reader(Charsets.UTF_8).buffered()))
    }

    private fun parseAppRows(rows: Sequence<List<String>>): FullImportData {
        val bills = mutableListOf<ParsedBill>()
        val assets = mutableListOf<ParsedAssetData>()
        val flows = mutableListOf<ParsedFlowData>()
        val banks = mutableListOf<com.inkqilin.ledger.data.BankAccount>()
        val categories = mutableListOf<com.inkqilin.ledger.data.Category>()
        val dates = listOf("yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd HH:mm", "yyyy-MM-dd").map {
            SimpleDateFormat(it, Locale.US).apply { isLenient = false }
        }
        fun date(raw: String): Date? = dates.firstNotNullOfOrNull { format ->
            val pos = java.text.ParsePosition(0)
            format.parse(raw, pos)?.takeIf { pos.index == raw.length }
        }
        var section = 0
        for (row in rows) {
            fun field(index: Int) = row.getOrNull(index).orEmpty()
            fun number(index: Int) = field(index).trim().replace("¥", "").replace("￥", "").replace(",", "").toDoubleOrNull()?.takeIf { it.isFinite() }
            val name = field(0).trim().removePrefix("\uFEFF")
            if (name.isBlank() || name.startsWith("说明")) continue
            if (name == "日期") { section = 0; continue }
            if (name == "名称" && field(1) == "类型") { section = 4; continue }
            if (name == "银行卡资料") { section = 3; continue }
            if (name == "资产名称") { section = if (field(1) == "变动类型") 2 else 1; continue }
            if (name.startsWith("─────")) { section = 2; continue }
            when (section) {
                0 -> {
                    val type = parseTransactionType(field(1)) ?: continue
                    val amount = number(3)?.takeIf { it > 0 } ?: continue
                    val timestamp = field(8).toLongOrNull()?.let(::Date) ?: date(name) ?: continue
                    // 第 10 列「转入账户」是后加的可选列：旧文件没有该列时 field(9) 为空。
                    // 只有转账才读取转入账户，避免非转账账单被带入无法关联的目标账户。
                    val transferTo = if (type == TransactionType.TRANSFER) decodeBankAccount(field(9)) else null
                    bills.add(ParsedBill(
                        date = timestamp,
                        amount = amount,
                        category = field(2).trim().ifBlank { "其他" },
                        note = field(5),
                        type = type,
                        uuid = field(6).trim().ifBlank { null },
                        currency = field(4).trim().ifBlank { "CNY" },
                        bankAccount = decodeBankAccount(field(7)),
                        transferToAccount = transferTo,
                    ))
                }
                1 -> assets.add(ParsedAssetData(name, field(1), number(2) ?: continue,
                    field(7).toLongOrNull() ?: date(field(3))?.time ?: continue,
                    field(8).toLongOrNull() ?: date(field(4))?.time ?: continue, field(5), field(6).trim().ifBlank { "CNY" }))
                2 -> flows.add(ParsedFlowData(name, field(1), number(2) ?: continue, number(3) ?: continue,
                    field(7).toLongOrNull() ?: date(field(4))?.time ?: continue, field(5), field(6).trim().ifBlank { null }, field(8).trim().ifBlank { null }))
                3 -> decodeBankAccount(name)?.let(banks::add)
                4 -> {
                    val type = parseTransactionType(field(1)) ?: continue
                    categories.add(com.inkqilin.ledger.data.Category(name = name, type = type, icon = field(2).ifBlank { "📋" }, color = field(3).ifBlank { "#715CFF" }, sortOrder = field(4).toDoubleOrNull()?.toInt() ?: 0))
                }
            }
        }
        return FullImportData(bills, assets, flows, banks, categories)
    }

    internal fun appCsvRows(reader: java.io.BufferedReader): Sequence<List<String>> = sequence {
        val row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var c = reader.read()
        while (c != -1) {
            when {
                c == 34 && quoted -> {
                    val next = reader.read()
                    if (next == 34) field.append('"') else { quoted = false; c = next; continue }
                }
                c == 34 && field.isEmpty() -> quoted = true
                !quoted && c == 44 -> { row.add(field.toString()); field.setLength(0) }
                !quoted && (c == 10 || c == 13) -> {
                    row.add(field.toString()); yield(row.toList()); row.clear(); field.setLength(0)
                    if (c == 13) {
                        c = reader.read()
                        if (c != 10) continue
                    }
                }
                else -> field.append(c.toChar())
            }
            c = reader.read()
        }
        require(!quoted) { "CSV 引号未闭合" }
        if (row.isNotEmpty() || field.isNotEmpty()) yield(row + field.toString())
    }

    fun parseWechatXlsx(context: Context, uri: Uri): List<ParsedBill> {
        val results = mutableListOf<ParsedBill>()
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val workbook = try {
                WorkbookFactory.create(stream)
            } catch (_: Exception) {
                return results
            }
            val sheet = workbook.getSheetAt(0) ?: return results
            results.addAll(parseWechatSheet(sheet))
            workbook.close()
        }
        return results
    }

    /** 解析微信账单工作表；用 POI Sheet 作为输入，便于 JVM 单测覆盖过滤规则。 */
    internal fun parseWechatSheet(sheet: Sheet): List<ParsedBill> {
        val results = mutableListOf<ParsedBill>()
        for (rowIndex in 0 until sheet.physicalNumberOfRows) {
            val row = sheet.getRow(rowIndex) ?: continue
            val firstCell = row.getCell(0)?.toString()?.trim() ?: ""

            // Skip header and metadata rows
            if (firstCell.isBlank() || firstCell == "交易时间" ||
                firstCell.startsWith("微信支付") || firstCell.startsWith("账单") ||
                firstCell.startsWith("导出") || firstCell.startsWith("共") ||
                firstCell.startsWith("---")
            ) continue

            // 微信账单格式: 交易时间 | 交易类型 | 交易对方 | 商品 | 收/支 | 金额(元) | 支付方式 | 当前状态 | 交易单号 | 商户单号 | 备注
            val currentStatus = row.getCell(7)?.toString()?.trim() ?: ""
            if (currentStatus in wechatExcludedStatuses) continue

            val date = parseWechatDateCell(row.getCell(0))
            if (date == null) continue
            val productDesc = row.getCell(3)?.toString()?.trim() ?: ""
            val typeStr = row.getCell(4)?.toString()?.trim() ?: ""
            val amountStr = row.getCell(5)?.toString()?.trim()?.replace("¥", "")?.replace("￥", "")?.replace(",", "") ?: ""

            val type = parseTransactionType(typeStr) ?: continue

            val amount = amountStr.toDoubleOrNull() ?: continue
            if (amount <= 0) continue

            val wechatType = row.getCell(1)?.toString()?.trim() ?: ""
            val category = wechatCategoryMap[wechatType] ?: "其他"
            val note = productDesc.ifBlank { "$wechatType - ${row.getCell(2)?.toString()?.trim() ?: ""}" }

            results.add(ParsedBill(date, amount, category, note, type))
        }
        return results
    }

    fun parseAppXlsx(context: Context, uri: Uri): List<ParsedBill> {
        val results = mutableListOf<ParsedBill>()
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val workbook = try {
                WorkbookFactory.create(stream)
            } catch (_: Exception) {
                return results
            }
            val sheet = workbook.getSheetAt(0) ?: return results

            for (rowIndex in 1 until sheet.physicalNumberOfRows) { // skip header
                val row = sheet.getRow(rowIndex) ?: continue
                val firstCell = row.getCell(0)?.toString()?.trim() ?: ""

                // Skip metadata rows
                if (firstCell.isBlank() || firstCell == "说明" || firstCell == "日期" ||
                    firstCell.startsWith("导出") || firstCell.startsWith("共")
                ) continue

                // 导出格式: 日期 | 类型 | 分类 | 金额 | 币种 | 备注 | UUID(可选)
                val dateStr = firstCell
                val typeStr = row.getCell(1)?.toString()?.trim() ?: ""
                val category = row.getCell(2)?.toString()?.trim() ?: "其他"
                val amountStr = row.getCell(3)?.toString()?.trim()
                    ?.replace("¥", "")?.replace("￥", "")?.replace(",", "") ?: ""
                // col 4 = 币种 (暂不使用)
                val note = row.getCell(5)?.toString()?.trim() ?: ""
                val uuid = row.getCell(6)?.toString()?.trim()?.takeIf { it.isNotBlank() }

                val type = parseTransactionType(typeStr) ?: continue

                val amount = amountStr.toDoubleOrNull() ?: continue
                if (amount <= 0) continue

                val date = parseDate(dateStr, listOf(appDateFmt))

                results.add(ParsedBill(date, amount, category.ifBlank { "其他" }, note, type, uuid))
            }
            workbook.close()
        }
        return results
    }

    internal fun parseDateOrNull(dateStr: String, formats: List<SimpleDateFormat>): Date? {
        for (fmt in formats) {
            try {
                fmt.parse(dateStr.trim())?.let { return it }
            } catch (_: Exception) {}
        }
        return null
    }

    private fun parseDate(dateStr: String, formats: List<SimpleDateFormat>): Date {
        for (fmt in formats) {
            try { return fmt.parse(dateStr.trim()) ?: Date() } catch (_: Exception) {}
        }
        return Date()
    }

    /** 解析微信账单的日期单元格：优先用 Excel 日期值，回退到字符串解析 */
    private fun parseWechatDateCell(cell: Cell?): Date? {
        if (cell == null) return null
        return try {
            // Excel 日期序列号
            if (DateUtil.isCellDateFormatted(cell)) {
                cell.dateCellValue
            } else {
                // 回退：字符串格式
                val str = cell.toString().trim()
                if (str.isBlank()) null
                else parseDate(str, wechatDateFmts)
            }
        } catch (_: Exception) {
            null
        }
    }

    /** 简单的 CSV 行解析，处理引号包裹的字段 */
    private fun splitCsvLine(line: String): List<String> {
        val fields = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    fields.add(current.toString().trim().removeSurrounding("\""))
                    current.clear()
                }
                else -> current.append(ch)
            }
        }
        fields.add(current.toString().trim().removeSurrounding("\""))
        return fields
    }
}

package com.inkqilin.ledger.util

import com.inkqilin.ledger.data.TransactionType
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.junit.Assert.assertEquals
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale

class WechatXlsxImportTest {

    private val header = listOf(
        "交易时间", "交易类型", "交易对方", "商品", "收/支", "金额(元)",
        "支付方式", "当前状态", "交易单号", "商户单号", "备注",
    )

    private fun parse(vararg rows: List<String>): List<BillImporter.ParsedBill> {
        XSSFWorkbook().use { workbook ->
            val sheet = workbook.createSheet("微信支付账单明细")
            val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            val dateStyle = workbook.createCellStyle().apply {
                dataFormat = workbook.creationHelper.createDataFormat().getFormat("yyyy-mm-dd hh:mm:ss")
            }
            (listOf(header) + rows).forEachIndexed { rowIndex, cells ->
                val row = sheet.createRow(rowIndex)
                cells.forEachIndexed { cellIndex, value ->
                    val cell = row.createCell(cellIndex)
                    if (cellIndex == 0 && rowIndex > 0) {
                        // 按微信导出常见的 Excel 日期单元格构造交易时间。
                        cell.setCellValue(dateFormat.parse(value))
                        cell.cellStyle = dateStyle
                    } else {
                        cell.setCellValue(value)
                    }
                }
            }
            return BillImporter.parseWechatSheet(sheet)
        }
    }

    private fun row(
        time: String,
        type: String,
        counterparty: String,
        product: String,
        direction: String,
        amount: String,
        status: String,
    ) = listOf(time, type, counterparty, product, direction, amount, "零钱", status, "TX", "MCH", "")

    @Test
    fun skipsFullyRefundedWeChatTransactions() {
        val bills = parse(
            row("2026-11-27 09:58:00", "商户消费", "便利店", "早餐", "支出", "12.00", "支付成功"),
            row("2026-11-27 10:16:00", "商户消费", "网上商城", "耳机", "支出", "199.00", " 已全额退款 "),
            row("2026-11-27 11:00:00", "转账", "张三", "转账", "支出", "50.00", "已转账"),
        )
        assertEquals(2, bills.size)
        assertEquals(listOf(12.00, 50.00), bills.map { it.amount })
        assertEquals(TransactionType.EXPENSE, bills.first().type)
        assertEquals("早餐", bills.first().note)
        assertEquals("转账", bills.last().note)
    }
}

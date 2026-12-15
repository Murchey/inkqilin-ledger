package com.inkqilin.ledger.util

import com.inkqilin.ledger.data.BankAccount
import com.inkqilin.ledger.data.BankAccountBalance
import com.inkqilin.ledger.data.BankAccountType
import com.inkqilin.ledger.data.Transaction
import com.inkqilin.ledger.data.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedWriter
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.StringWriter

/**
 * CSV / XLSX 转账备份格式回归（纯 JVM，不需要 Android/Room）：
 * 主表末尾第 10 列「转入账户」保留转账双账户链接与期初余额，旧 9 列文件仍可读。
 */
class TransferFormatRoundTripTest {

    private val source = BankAccount(
        id = 11, name = "储蓄卡", bankName = "示例银行", lastFour = "1234",
        currency = "CNY", openingBalance = 500.0, exportKey = "transfer-source-key"
    )
    private val target = BankAccount(
        id = 22, name = "信用卡", bankName = "示例银行", lastFour = "5678",
        currency = "CNY", openingBalance = -200.0, exportKey = "transfer-target-key",
        type = BankAccountType.CREDIT
    )
    private val transfer = Transaction(
        id = 1, amount = 120.0, category = "转账", note = "还信用卡,\n带\"引号\"",
        date = 1_735_689_600_123L, type = TransactionType.TRANSFER, currency = "CNY",
        uuid = "transfer-roundtrip-1", bankAccountId = 11, transferToAccountId = 22
    )
    // 余额来自 DAO 快照：转出 500-120=380；转入 -200+120=-80。
    private val balances = listOf(
        BankAccountBalance(source, 380.0),
        BankAccountBalance(target, -80.0)
    )

    private fun exportCsv(transactions: List<Transaction>, accounts: List<BankAccountBalance>): String {
        val text = StringWriter()
        BufferedWriter(text).use { w ->
            w.write(0xFEFF)
            CsvExporter.writeTransactionsCsv(w, transactions, bankAccounts = accounts)
        }
        return text.toString()
    }

    private fun exportXlsx(transactions: List<Transaction>, accounts: List<BankAccountBalance>): ByteArray {
        val bytes = ByteArrayOutputStream()
        ExcelExporter.writeWorkbook(bytes, transactions, emptyList(), emptyList(), emptyList(), accounts)
        return bytes.toByteArray()
    }

    private fun parseCsv(text: String) =
        BillImporter.parseAppStream(text.toByteArray(Charsets.UTF_8).inputStream().buffered())

    private fun parseXlsx(bytes: ByteArray) =
        BillImporter.parseAppStream(ByteArrayInputStream(bytes).buffered())

    @Test
    fun csvAndXlsxRoundTripPreserveBothTransferAccountLinks() {
        val csv = exportCsv(listOf(transfer), balances)
        assertTrue(csv, csv.contains("时间戳,转入账户"))
        assertTrue(csv, csv.contains(",转账,"))
        assertTrue(csv, csv.contains("transfer-source-key"))
        assertTrue(csv, csv.contains("transfer-target-key"))

        val parsedFormats = listOf(
            "csv" to parseCsv(csv),
            "xlsx" to parseXlsx(exportXlsx(listOf(transfer), balances))
        )
        for ((format, parsed) in parsedFormats) {
            val bill = parsed.bills.single()
            assertEquals(format, TransactionType.TRANSFER, bill.type)
            assertEquals(format, transfer.amount, bill.amount, 0.0)
            assertEquals(format, transfer.date, bill.date.time)
            assertEquals(format, transfer.category, bill.category)
            assertEquals(format, transfer.note, bill.note)
            assertEquals(format, transfer.currency, bill.currency)
            assertEquals(format, transfer.uuid, bill.uuid)
            assertEquals(format, source.exportKey, bill.bankAccount?.exportKey)
            assertEquals(format, target.exportKey, bill.transferToAccount?.exportKey)

            // 转入账户的期初也要按「当前余额 - 转入金额」还原，而不是把当前余额误当期初。
            val parsedAccounts = parsed.bankAccounts.associateBy { it.exportKey }
            assertEquals(format, 500.0, parsedAccounts.getValue(source.exportKey).openingBalance, 1e-9)
            assertEquals(format, -200.0, parsedAccounts.getValue(target.exportKey).openingBalance, 1e-9)
            assertEquals(format, BankAccountType.CREDIT, parsedAccounts.getValue(target.exportKey).type)
        }
    }

    @Test
    fun roundTripPreservesOnlyRemainingTransferLinkWhenOneAccountIsGone() {
        // 源账户已删除：只剩转入链接，转入账户 payload 仍须出现在第 10 列，期初仍应为 -200。
        // 转入账户已删除：只剩转出链接，第 10 列为空，期初仍应为 500。
        val cases = listOf(
            LinkCase(
                name = "destination-only",
                transaction = transfer.copy(bankAccountId = null),
                accounts = listOf(BankAccountBalance(target, -80.0)),
                sourcePresent = false,
                targetPresent = true,
                remainingOpening = -200.0
            ),
            LinkCase(
                name = "source-only",
                transaction = transfer.copy(transferToAccountId = null),
                accounts = listOf(BankAccountBalance(source, 380.0)),
                sourcePresent = true,
                targetPresent = false,
                remainingOpening = 500.0
            )
        )
        for (case in cases) {
            val parsedFormats = listOf(
                "csv" to parseCsv(exportCsv(listOf(case.transaction), case.accounts)),
                "xlsx" to parseXlsx(exportXlsx(listOf(case.transaction), case.accounts))
            )
            for ((format, parsed) in parsedFormats) {
                val label = case.name + "/" + format
                val bill = parsed.bills.single()
                assertEquals(label, TransactionType.TRANSFER, bill.type)
                if (case.sourcePresent) {
                    assertEquals(label, source.exportKey, bill.bankAccount?.exportKey)
                } else {
                    assertNull(label, bill.bankAccount)
                }
                if (case.targetPresent) {
                    assertEquals(label, target.exportKey, bill.transferToAccount?.exportKey)
                } else {
                    assertNull(label, bill.transferToAccount)
                }
                assertEquals(
                    label,
                    case.remainingOpening,
                    parsed.bankAccounts.single().openingBalance,
                    1e-9
                )
            }
        }
    }

    @Test
    fun legacyFilesWithoutDestinationColumnStillParseWithoutTargetLink() {
        // 旧版 9 列 CSV：没有「转入账户」列，普通账单与旧转账（单边）都不能读坏。
        val legacyCsv = listOf(
            "日期,类型,分类,金额,币种,备注,UUID,支付账户,时间戳",
            "2020-01-02 03:04,支出,其他,5.25,USD,legacy,old-expense,,1580000000000",
            "2020-01-02 03:05,转账,转账,10.0,CNY,旧转账,old-transfer,,1580000000001"
        ).joinToString("\n") + "\n"
        val parsed = parseCsv(legacyCsv)
        assertEquals(2, parsed.bills.size)
        val expense = parsed.bills.single { it.uuid == "old-expense" }
        assertEquals(TransactionType.EXPENSE, expense.type)
        assertEquals("USD", expense.currency)
        assertNull(expense.transferToAccount)
        val legacyTransfer = parsed.bills.single { it.uuid == "old-transfer" }
        assertEquals(TransactionType.TRANSFER, legacyTransfer.type)
        assertEquals("CNY", legacyTransfer.currency)
        assertNull(legacyTransfer.bankAccount)
        assertNull(legacyTransfer.transferToAccount)
    }

    private data class LinkCase(
        val name: String,
        val transaction: Transaction,
        val accounts: List<BankAccountBalance>,
        val sourcePresent: Boolean,
        val targetPresent: Boolean,
        val remainingOpening: Double,
    )
}

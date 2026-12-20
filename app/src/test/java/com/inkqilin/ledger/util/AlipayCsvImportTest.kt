package com.inkqilin.ledger.util

import com.inkqilin.ledger.data.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale

class AlipayCsvImportTest {

    private val tenColumnHeader =
        "交易时间,交易分类,对方账号,收/支,金额,收/付款方式,交易状态,交易订单号,商家订单号,备注"
    private val twelveColumnHeader =
        "交易时间,交易分类,交易对方,对方账号,商品说明,收/支,金额,收/付款方式,交易状态,交易订单号,商家订单号,备注"

    private fun csv(header: String, vararg rows: String) =
        (listOf("导出时间：[2026-11-27 10:42:49]", "共2笔记录", "", header) + rows)
            .joinToString("\n")

    @Test
    fun importsTenColumnLayoutWithoutDescriptionColumns() {
        val bills = BillImporter.parseAlipayCsvText(
            csv(
                tenColumnHeader,
                "2026/11/27 9:58,数码电器,,支出,43.35,,支付成功,,,",
                "2026/11/26 8:01,转账红包,,收入,13.00,,交易成功,,,",
            )
        )
        assertEquals(2, bills.size)
        assertEquals(43.35, bills[0].amount, 0.001)
        assertEquals(TransactionType.EXPENSE, bills[0].type)
        // 该版式无"商品说明"列，备注回退为交易分类。
        assertEquals("数码电器", bills[0].note)
        assertEquals("购物", bills[0].category)
        assertEquals(13.00, bills[1].amount, 0.001)
        assertEquals(TransactionType.INCOME, bills[1].type)
    }

    @Test
    fun importsTwelveColumnLayoutWithDescription() {
        val bills = BillImporter.parseAlipayCsvText(
            csv(
                twelveColumnHeader,
                "2026/7/29 15:56,餐饮美食,肯德基,hui***@aliyun.com,KFC套餐,支出,139.2,银行卡,交易成功,202607292300,AF100126,",
            )
        )
        assertEquals(1, bills.size)
        assertEquals(139.2, bills[0].amount, 0.001)
        assertEquals("餐饮", bills[0].category)
        assertEquals("KFC套餐", bills[0].note)
    }

    @Test
    fun skipsNonIncomeExpenseAndZeroAmountRows() {
        val bills = BillImporter.parseAlipayCsvText(
            csv(
                tenColumnHeader,
                "2026/11/27 10:16,转账红包,,不计收支,6000,,交易成功,,,",
                "2026/11/27 9:58,数码电器,,支出,0,,交易成功,,,",
                "2026/11/27 9:58,数码电器,,支出,1.91,,交易成功,,,",
            )
        )
        assertEquals(1, bills.size)
        assertEquals(1.91, bills[0].amount, 0.001)
    }

    @Test
    fun mapsRealWorldAlipayCategories() {
        val bills = BillImporter.parseAlipayCsvText(
            csv(
                tenColumnHeader,
                "2026/11/27 9:58,数码电器,,支出,43.35,,支付成功,,,",
                "2026/11/27 9:58,爱车养车,,支出,100.00,,交易成功,,,",
                "2026/11/27 9:58,美容美发,,支出,11.99,,交易成功,,,",
                "2026/11/27 9:58,服饰装扮,,支出,59.00,,交易成功,,,",
                "2026/11/27 10:16,转账红包,,支出,20.00,,交易成功,,,",
            )
        )
        assertEquals(
            listOf("购物", "交通", "购物", "购物", "人情"),
            bills.map { it.category },
        )
    }

    @Test
    fun rejectsUnparsableDateInsteadOfUsingToday() {
        val bills = BillImporter.parseAlipayCsvText(
            csv(
                tenColumnHeader,
                "无法识别的时间,数码电器,,支出,10.00,,交易成功,,,",
                "2026/11/27 9:58,数码电器,,支出,20.00,,交易成功,,,",
            )
        )
        assertEquals(1, bills.size)
        assertEquals(20.0, bills[0].amount, 0.001)
    }

    @Test
    fun parsesBothSupportedDateFormats() {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        val compact = BillImporter.parseDateOrNull(
            "2026/11/27 10:16",
            listOf(SimpleDateFormat("yyyy/M/d HH:mm", Locale.getDefault()), fmt),
        )
        val dashed = BillImporter.parseDateOrNull(
            "2026-11-27 10:16:00",
            listOf(SimpleDateFormat("yyyy/M/d HH:mm", Locale.getDefault()), fmt),
        )
        assertTrue(compact != null && dashed != null)
        assertEquals(compact!!.time, dashed!!.time)
    }

    @Test
    fun skipsClosedTransactionsInTenColumnLayout() {
        val bills = BillImporter.parseAlipayCsvText(
            csv(
                tenColumnHeader,
                "2026/11/27 9:58,数码电器,,支出,43.35,,交易关闭,,,",
                "2026/11/27 10:02,餐饮美食,,支出,25.00,,交易成功,,,",
                "2026/11/27 10:05,日用百货,,支出,10.00,, 交易关闭 ,,,",
            )
        )
        assertEquals(1, bills.size)
        assertEquals(25.00, bills[0].amount, 0.001)
        assertEquals("餐饮", bills[0].category)
    }

    @Test
    fun skipsClosedTransactionsInTwelveColumnLayout() {
        val bills = BillImporter.parseAlipayCsvText(
            csv(
                twelveColumnHeader,
                "2026/7/29 15:56,餐饮美食,肯德基,hui***@aliyun.com,KFC套餐,支出,139.2,银行卡,交易关闭,202607292300,AF100126,",
                "2026/7/30 12:00,生活服务,维修店,shop***@example.com,维修,支出,20.0,余额宝,交易成功,202607302300,AF100127,",
            )
        )
        assertEquals(1, bills.size)
        assertEquals(20.0, bills[0].amount, 0.001)
        assertEquals("维修", bills[0].note)
    }
}

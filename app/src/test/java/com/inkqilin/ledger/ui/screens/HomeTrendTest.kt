package com.inkqilin.ledger.ui.screens

import com.inkqilin.ledger.data.Transaction
import com.inkqilin.ledger.data.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * 首页「近 7 日」支出趋势的回归测试。
 *
 * 覆盖三点：跨币种不能相加（口径取默认资产币种）、切换默认币种要重算、
 * 以及趋势按本地自然日切分（含夏令时 23/25 小时的那一天）。
 * 全部使用固定时钟与时区，不依赖运行机器的当前时间 / 时区。
 */
class HomeTrendTest {

    private val shanghai: ZoneId = ZoneId.of("Asia/Shanghai")
    private val newYork: ZoneId = ZoneId.of("America/New_York")

    private fun expense(
        amount: Double,
        at: ZonedDateTime,
        currency: String = "CNY",
        type: TransactionType = TransactionType.EXPENSE
    ) = Transaction(
        amount = amount,
        category = "餐饮",
        note = "",
        date = at.toInstant().toEpochMilli(),
        type = type,
        currency = currency
    )

    private fun labels(trend: List<Pair<String, Double>>) = trend.map { it.first }

    private fun values(trend: List<Pair<String, Double>>) = trend.map { it.second }

    @Test
    fun recentExpenseTrend_doesNotMixCurrencies() {
        val now = ZonedDateTime.of(2026, 3, 10, 12, 0, 0, 0, shanghai)
        val today = ZonedDateTime.of(2026, 3, 10, 9, 0, 0, 0, shanghai)
        val threeDaysAgo = ZonedDateTime.of(2026, 3, 7, 21, 0, 0, 0, shanghai)

        val transactions = listOf(
            // 默认币种 CNY：今日 120 + 三天前 30
            expense(120.0, today, currency = "CNY"),
            expense(30.0, threeDaysAgo, currency = "CNY"),
            // 其它币种：历史上会被直接加进同一个柱子，这里必须被排除
            expense(999.0, today, currency = "USD"),
            expense(500.0, today, currency = "JPY"),
            expense(50.0, threeDaysAgo, currency = "USD"),
            // 收入不参与支出趋势
            expense(888.0, today, currency = "CNY", type = TransactionType.INCOME)
        )

        val cnyTrend = BuildRecentExpenseTrend(
            allTransactions = transactions,
            currencyCode = "CNY",
            now = now.toInstant().toEpochMilli(),
            zoneId = shanghai
        )

        assertEquals(7, cnyTrend.size)
        assertEquals(listOf("4", "5", "6", "7", "8", "9", "10"), labels(cnyTrend))
        assertEquals(120.0, cnyTrend.last().second, 0.0001)
        assertEquals(30.0, cnyTrend[3].second, 0.0001)
        // 中间没有账单的日子仍要有刻度，且值为 0
        assertEquals(0.0, cnyTrend[4].second, 0.0001)
        assertEquals(150.0, cnyTrend.sumOf { it.second }, 0.0001)
    }

    @Test
    fun recentExpenseTrend_recomputesWhenDefaultCurrencySwitches() {
        val now = ZonedDateTime.of(2026, 3, 10, 12, 0, 0, 0, shanghai)
        val day = ZonedDateTime.of(2026, 3, 9, 10, 0, 0, 0, shanghai)
        val transactions = listOf(
            expense(100.0, day, currency = "CNY"),
            expense(40.0, day, currency = "USD"),
            expense(7.0, day, currency = "EUR")
        )
        val nowMs = now.toInstant().toEpochMilli()

        val cny = BuildRecentExpenseTrend(transactions, "CNY", nowMs, shanghai)
        val usd = BuildRecentExpenseTrend(transactions, "USD", nowMs, shanghai)
        val eur = BuildRecentExpenseTrend(transactions, "EUR", nowMs, shanghai)

        // 切换默认资产币种后，同一份账单必须按新币种重算，而不是沿用旧口径
        assertEquals(100.0, cny.sumOf { it.second }, 0.0001)
        assertEquals(40.0, usd.sumOf { it.second }, 0.0001)
        assertEquals(7.0, eur.sumOf { it.second }, 0.0001)
        assertTrue(kotlin.math.abs(cny.sumOf { it.second } - usd.sumOf { it.second }) > 0.0001)
    }

    @Test
    fun recentExpenseTrend_treatsBlankCurrencyAsCnyAndIgnoresCase() {
        val now = ZonedDateTime.of(2026, 3, 10, 12, 0, 0, 0, shanghai)
        val day = ZonedDateTime.of(2026, 3, 10, 8, 0, 0, 0, shanghai)
        val transactions = listOf(
            expense(1.0, day, currency = ""),
            expense(2.0, day, currency = "cny"),
            expense(4.0, day, currency = " CNY ")
        )

        val trend = BuildRecentExpenseTrend(
            allTransactions = transactions,
            currencyCode = "",
            now = now.toInstant().toEpochMilli(),
            zoneId = shanghai
        )

        assertEquals(7.0, trend.sumOf { it.second }, 0.0001)
    }

    @Test
    fun recentExpenseTrend_emptyLedgerStillHasSevenDayLabels() {
        val now = ZonedDateTime.of(2026, 3, 3, 12, 0, 0, 0, shanghai)
        val trend = BuildRecentExpenseTrend(
            allTransactions = emptyList(),
            currencyCode = "CNY",
            now = now.toInstant().toEpochMilli(),
            zoneId = shanghai
        )

        assertEquals(7, trend.size)
        // 2 月只有 28 天：跨月时标签应连续回退，而不是变成 0 或负数
        assertEquals(listOf("25", "26", "27", "28", "1", "2", "3"), labels(trend))
        assertTrue(values(trend).all { it == 0.0 })
    }

    @Test
    fun recentExpenseTrend_windowIsSevenNaturalDaysAroundToday() {
        val now = ZonedDateTime.of(2027, 1, 2, 12, 0, 0, 0, shanghai)
        val nowMs = now.toInstant().toEpochMilli()
        val transactions = listOf(
            // 窗口第一天（6 天前，跨年）
            expense(1.0, ZonedDateTime.of(2026, 12, 27, 0, 1, 0, 0, shanghai)),
            // 刚好早于窗口
            expense(10.0, ZonedDateTime.of(2026, 12, 26, 23, 59, 0, 0, shanghai)),
            // 今天
            expense(2.0, ZonedDateTime.of(2027, 1, 2, 0, 1, 0, 0, shanghai)),
            // 未来时间（时钟漂移 / 预录入）不计入
            expense(20.0, ZonedDateTime.of(2027, 1, 3, 0, 1, 0, 0, shanghai))
        )

        val trend = BuildRecentExpenseTrend(transactions, "CNY", nowMs, shanghai)

        assertEquals(listOf("27", "28", "29", "30", "31", "1", "2"), labels(trend))
        assertEquals(1.0, trend.first().second, 0.0001)
        assertEquals(2.0, trend.last().second, 0.0001)
        // 柱高与卡头合计共用这一份数据：合计必须正好等于各柱子之和
        assertEquals(3.0, trend.sumOf { it.second }, 0.0001)
    }

    @Test
    fun recentExpenseTrend_splitsDaysByLocalNaturalDayAcrossSpringDst() {
        // 2026-03-08 美东进入夏令时：当天只有 23 小时
        val now = ZonedDateTime.of(2026, 3, 8, 23, 30, 0, 0, newYork)
        val nowMs = now.toInstant().toEpochMilli()
        val transactions = listOf(
            expense(1.0, ZonedDateTime.of(2026, 3, 2, 0, 5, 0, 0, newYork)),
            expense(2.0, ZonedDateTime.of(2026, 3, 7, 23, 30, 0, 0, newYork)),
            expense(4.0, ZonedDateTime.of(2026, 3, 8, 0, 30, 0, 0, newYork)),
            // 窗口外的两笔：窗口前一天深夜、以及“今天”之后的凌晨
            expense(8.0, ZonedDateTime.of(2026, 3, 1, 23, 59, 0, 0, newYork)),
            expense(16.0, ZonedDateTime.of(2026, 3, 9, 0, 30, 0, 0, newYork))
        )

        val trend = BuildRecentExpenseTrend(transactions, "CNY", nowMs, newYork)

        assertEquals(listOf("2", "3", "4", "5", "6", "7", "8"), labels(trend))
        // 23 小时的那天不能把日界推移：凌晨 0:30 与深夜的账单都归到当天，前一天不受影响
        assertEquals(4.0, trend.last().second, 0.0001)
        assertEquals(2.0, trend[5].second, 0.0001)
        assertEquals(1.0, trend.first().second, 0.0001)
        // 窗口外的两笔（3/1 深夜、3/9 凌晨）都不得混进来
        assertEquals(7.0, trend.sumOf { it.second }, 0.0001)
    }

    @Test
    fun recentExpenseTrend_includesLateEveningOnFallBackDay() {
        // 2026-11-01 美东退出夏令时：当天有 25 小时。
        // 旧实现上界是“今天零点 + 24h”，会把今天 23:30 的账单漏掉，这里必须完整计入。
        val now = ZonedDateTime.of(2026, 11, 1, 12, 0, 0, 0, newYork)
        val nowMs = now.toInstant().toEpochMilli()
        val transactions = listOf(
            expense(5.0, ZonedDateTime.of(2026, 11, 1, 23, 30, 0, 0, newYork)),
            expense(3.0, ZonedDateTime.of(2026, 11, 1, 0, 15, 0, 0, newYork)),
            expense(9.0, ZonedDateTime.of(2026, 10, 31, 23, 45, 0, 0, newYork))
        )

        val trend = BuildRecentExpenseTrend(transactions, "CNY", nowMs, newYork)

        assertEquals(listOf("26", "27", "28", "29", "30", "31", "1"), labels(trend))
        assertEquals(8.0, trend.last().second, 0.0001)
        assertEquals(9.0, trend[5].second, 0.0001)
        assertEquals(17.0, trend.sumOf { it.second }, 0.0001)
    }
}
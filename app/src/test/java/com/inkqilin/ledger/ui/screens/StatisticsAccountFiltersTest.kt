package com.inkqilin.ledger.ui.screens

import com.inkqilin.ledger.data.BankAccount
import com.inkqilin.ledger.data.BankAccountBalance
import com.inkqilin.ledger.data.CurrencyAsset
import com.inkqilin.ledger.data.Transaction
import com.inkqilin.ledger.data.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/**
 * 统计筛选口径回归：账户范围、币种、账期、图表分桶和分类明细路由必须共用同一套语义。
 */
class StatisticsAccountFiltersTest {
    @Test fun customRangeCoversWholeLocalDayAndPickerRoundTrips() {
        val previousZone = java.util.TimeZone.getDefault()
        try {
            listOf("Asia/Shanghai", "America/Los_Angeles").forEach { zone ->
                java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone(zone))
                val noon = local(2026, Calendar.DECEMBER, 14, 12)
                val midnight = local(2026, Calendar.DECEMBER, 14)
                val range = statisticsPeriodRange(TimePeriod.CUSTOM, noon, noon, 1)
                assertEquals(midnight, range.first)
                assertEquals(local(2026, Calendar.DECEMBER, 15) - 1, range.last)
                assertEquals(midnight, statisticsPickerDateToLocalStart(statisticsLocalDateToPickerDate(noon)))
            }
        } finally {
            java.util.TimeZone.setDefault(previousZone)
        }
    }


    private fun local(
        year: Int,
        month: Int,
        day: Int,
        hour: Int = 0,
        minute: Int = 0,
        second: Int = 0,
        millis: Int = 0,
    ): Long = Calendar.getInstance().apply {
        clear()
        set(year, month, day, hour, minute, second)
        set(Calendar.MILLISECOND, millis)
    }.timeInMillis

    private fun tx(
        id: Long,
        amount: Double,
        type: TransactionType = TransactionType.EXPENSE,
        currency: String = "CNY",
        bankAccountId: Long? = null,
        date: Long = local(2026, Calendar.DECEMBER, 1, 12),
        transferToAccountId: Long? = null,
    ): Transaction = Transaction(
        id = id,
        amount = amount,
        category = if (type == TransactionType.TRANSFER) "账户转账" else "餐饮",
        note = "",
        date = date,
        type = type,
        currency = currency,
        bankAccountId = bankAccountId,
        transferToAccountId = transferToAccountId,
    )

    private fun account(
        id: Long,
        name: String = "工资卡",
        bankName: String = "招商银行",
        currency: String = "CNY",
        lastFour: String = "1234",
    ): BankAccountBalance = BankAccountBalance(
        account = BankAccount(
            id = id,
            name = name,
            bankName = bankName,
            lastFour = lastFour,
            currency = currency,
            openingBalance = 0.0,
        ),
        balance = 0.0,
    )

    private val range = local(2026, Calendar.DECEMBER, 1)..local(2026, Calendar.DECEMBER, 31, 23, 59, 59, 999)

    @Test
    fun filterByAccountScope_supportsAllSpecificAndUnlinked() {
        val all = listOf(
            tx(1, 10.0, bankAccountId = 1),
            tx(2, 20.0, bankAccountId = 2),
            tx(3, 30.0, bankAccountId = null),
        )

        assertEquals(listOf(1L, 2L, 3L), filterByStatisticsAccountScope(all, StatisticsAccountScope.All).map { it.id })
        assertEquals(listOf(1L), filterByStatisticsAccountScope(all, StatisticsAccountScope.Account(1)).map { it.id })
        assertEquals(listOf(3L), filterByStatisticsAccountScope(all, StatisticsAccountScope.Unlinked).map { it.id })
    }

    @Test
    fun filterByAccountScope_includesTransferOnBothSourceAndDestinationSides() {
        val rows = listOf(
            tx(10, 100.0, type = TransactionType.TRANSFER, bankAccountId = 1, transferToAccountId = 2),
            // 转出账户已删除但仍有转入账户：不算未关联，仍属于转入账户
            tx(11, 50.0, type = TransactionType.TRANSFER, bankAccountId = null, transferToAccountId = 2),
            tx(12, 30.0, bankAccountId = null),
            tx(13, 20.0, type = TransactionType.EXPENSE, bankAccountId = 1),
        )

        assertEquals(
            listOf(10L, 13L),
            filterByStatisticsAccountScope(rows, StatisticsAccountScope.Account(1)).map { it.id }
        )
        assertEquals(
            listOf(10L, 11L),
            filterByStatisticsAccountScope(rows, StatisticsAccountScope.Account(2)).map { it.id }
        )
        assertEquals(
            listOf(12L),
            filterByStatisticsAccountScope(rows, StatisticsAccountScope.Unlinked).map { it.id }
        )
        assertEquals(listOf(10L, 11L, 12L, 13L), filterByStatisticsAccountScope(rows, StatisticsAccountScope.All).map { it.id })
    }

    @Test
    fun filterStatisticsTransactions_matchesBothSidesOfTransferWithoutBreakingType() {
        val transfers = listOf(
            tx(1, 100.0, type = TransactionType.TRANSFER, bankAccountId = 1, transferToAccountId = 2),
            tx(2, 50.0, type = TransactionType.TRANSFER, bankAccountId = 3, transferToAccountId = 1),
            tx(3, 10.0, type = TransactionType.TRANSFER, currency = "USD", bankAccountId = 1, transferToAccountId = 2),
            tx(4, 10.0, type = TransactionType.EXPENSE, bankAccountId = 1),
        )

        assertEquals(
            listOf(1L, 2L),
            filterStatisticsTransactions(
                transfers, range, StatisticsAccountScope.Account(1), "CNY", TransactionType.TRANSFER
            ).map { it.id }
        )
        assertEquals(
            listOf(1L),
            filterStatisticsTransactions(
                transfers, range, StatisticsAccountScope.Account(2), "CNY", TransactionType.TRANSFER
            ).map { it.id }
        )
        assertEquals(
            emptyList<Long>(),
            filterStatisticsTransactions(
                transfers, range, StatisticsAccountScope.Account(2), "CNY", TransactionType.EXPENSE
            ).map { it.id }
        )
    }

    @Test
    fun filterStatisticsTransactions_keepsScopeCurrencyTypeAndRangeConsistent() {
        val transactions = listOf(
            tx(1, 10.0, currency = "CNY", bankAccountId = 1),
            // 同一张卡上若存在脏数据的异币种账单，也不能混进 CNY 合计。
            tx(2, 20.0, currency = "USD", bankAccountId = 1),
            tx(3, 30.0, currency = "CNY", bankAccountId = 2),
            tx(4, 40.0, currency = "CNY", bankAccountId = null),
            tx(5, 50.0, currency = "USD", bankAccountId = null),
            tx(6, 60.0, type = TransactionType.INCOME, currency = "CNY", bankAccountId = 1),
            tx(7, 70.0, currency = "CNY", bankAccountId = 1, date = local(2025, Calendar.DECEMBER, 1, 12)),
        )

        val allCnyExpense = filterStatisticsTransactions(
            transactions, range, StatisticsAccountScope.All, "CNY", TransactionType.EXPENSE
        )
        assertEquals(listOf(1L, 3L, 4L), allCnyExpense.map { it.id })
        assertEquals(80.0, allCnyExpense.sumOf { it.amount }, 0.0001)

        val cardCnyExpense = filterStatisticsTransactions(
            transactions, range, StatisticsAccountScope.Account(1), "CNY", TransactionType.EXPENSE
        )
        assertEquals(listOf(1L), cardCnyExpense.map { it.id })

        val cardUsdExpense = filterStatisticsTransactions(
            transactions, range, StatisticsAccountScope.Account(1), "USD", TransactionType.EXPENSE
        )
        assertEquals(listOf(2L), cardUsdExpense.map { it.id })

        val unlinkedCnyExpense = filterStatisticsTransactions(
            transactions, range, StatisticsAccountScope.Unlinked, "CNY", TransactionType.EXPENSE
        )
        assertEquals(listOf(4L), unlinkedCnyExpense.map { it.id })

        val allCnyIncome = filterStatisticsTransactions(
            transactions, range, StatisticsAccountScope.All, "CNY", TransactionType.INCOME
        )
        assertEquals(listOf(6L), allCnyIncome.map { it.id })
    }

    @Test
    fun resolveStatisticsCurrencyCode_specificCardWinsEvenWhenMultiCurrencyOff() {
        val accounts = listOf(account(1, currency = "CNY"), account(2, bankName = "汇丰", currency = "USD"))

        assertEquals(
            "USD",
            resolveStatisticsCurrencyCode(
                StatisticsAccountScope.Account(2), accounts, multiCurrencyEnabled = false,
                selectedCurrencyCode = "CNY", defaultCurrencyCode = "CNY"
            )
        )
        assertEquals(
            "CNY",
            resolveStatisticsCurrencyCode(
                StatisticsAccountScope.Account(1), accounts, multiCurrencyEnabled = true,
                selectedCurrencyCode = "USD", defaultCurrencyCode = "CNY"
            )
        )
        assertEquals(
            "USD",
            resolveStatisticsCurrencyCode(
                StatisticsAccountScope.Unlinked, accounts, multiCurrencyEnabled = true,
                selectedCurrencyCode = "USD", defaultCurrencyCode = "CNY"
            )
        )
        assertEquals(
            "CNY",
            resolveStatisticsCurrencyCode(
                StatisticsAccountScope.All, accounts, multiCurrencyEnabled = false,
                selectedCurrencyCode = "USD", defaultCurrencyCode = "CNY"
            )
        )
    }

    @Test
    fun accountScopeKey_roundTripsAndFallsBackToAll() {
        assertEquals(
            StatisticsAccountScope.Account(42),
            statisticsAccountScopeFromKey(statisticsAccountScopeKey(StatisticsAccountScope.Account(42)))
        )
        assertEquals(StatisticsAccountScope.Unlinked, statisticsAccountScopeFromKey(StatisticsScopeUnlinkedKey))
        assertEquals(StatisticsAccountScope.All, statisticsAccountScopeFromKey("garbage"))
        assertFalse(
            resolveStatisticsAccountScope("account:99", listOf(account(1))) is StatisticsAccountScope.Account
        )
    }

    @Test
    fun currencySymbol_prefersConfiguredSymbolAndNeverFallsBackToYenForUsd() {
        val assets = listOf(
            CurrencyAsset(id = 1, code = "CNY", symbol = "¥", name = "人民币", cardColor = "#000000", isDefault = true),
            CurrencyAsset(id = 2, code = "USD", symbol = "US$", name = "美元", cardColor = "#000000"),
        )
        assertEquals("US$", statisticsCurrencySymbol("USD", assets))
        assertEquals("¥", statisticsCurrencySymbol("CNY", assets))
        assertEquals("€", statisticsCurrencySymbol("EUR", assets))
        assertEquals("XYZ ", statisticsCurrencySymbol("XYZ", assets))
    }

    @Test
    fun accountingMonthRange_respectsMonthStartDay() {
        val now = local(2026, Calendar.DECEMBER, 14, 12)
        val period = statisticsPeriodRange(TimePeriod.MONTH, 0L, 0L, monthStartDay = 25, nowMs = now)

        assertEquals(local(2026, Calendar.NOVEMBER, 25), period.first)
        assertEquals(local(2026, Calendar.DECEMBER, 24, 23, 59, 59, 999), period.last)
    }

    @Test
    fun effectiveRange_supportsYearMonthAndAccountingWeeks() {
        val yearBase = local(2026, Calendar.JANUARY, 1)..local(2026, Calendar.DECEMBER, 31, 23, 59, 59, 999)
        val february = statisticsEffectiveRange(
            period = TimePeriod.YEAR,
            baseRange = yearBase,
            selectedSubFilter = 2,
            selectedWeekOffset = null,
            nowMs = local(2026, Calendar.DECEMBER, 14, 12),
        )
        assertEquals(local(2026, Calendar.FEBRUARY, 1), february.first)
        assertEquals(local(2026, Calendar.FEBRUARY, 28, 23, 59, 59, 999), february.last)

        val accountingMonth = local(2026, Calendar.NOVEMBER, 25)..local(2026, Calendar.DECEMBER, 24, 23, 59, 59, 999)
        val secondWeek = statisticsEffectiveRange(
            period = TimePeriod.MONTH,
            baseRange = accountingMonth,
            selectedSubFilter = 2,
            selectedWeekOffset = null,
            nowMs = local(2026, Calendar.DECEMBER, 14, 12),
        )
        assertEquals(local(2026, Calendar.DECEMBER, 2), secondWeek.first)
        assertEquals(local(2026, Calendar.DECEMBER, 8, 23, 59, 59, 999), secondWeek.last)
    }

    @Test
    fun previousRange_followsCurrentSubPeriodInsteadOfWholePeriod() {
        val yearBase = local(2026, Calendar.JANUARY, 1)..local(2026, Calendar.DECEMBER, 31, 23, 59, 59, 999)
        val march = statisticsEffectiveRange(
            TimePeriod.YEAR, yearBase, selectedSubFilter = 3, selectedWeekOffset = null,
            nowMs = local(2026, Calendar.DECEMBER, 14, 12)
        )
        val previousMonth = previousStatisticsRange(
            period = TimePeriod.YEAR,
            effectiveRange = march,
            subFilterActive = true,
            monthStartDay = 1,
        )
        assertEquals(local(2026, Calendar.FEBRUARY, 1), previousMonth.first)
        assertEquals(local(2026, Calendar.FEBRUARY, 28, 23, 59, 59, 999), previousMonth.last)

        val thisWeek = local(2026, Calendar.DECEMBER, 7)..local(2026, Calendar.DECEMBER, 13, 23, 59, 59, 999)
        val lastWeek = previousStatisticsRange(
            period = TimePeriod.WEEK,
            effectiveRange = thisWeek,
            subFilterActive = false,
            monthStartDay = 1,
        )
        assertEquals(local(2026, Calendar.NOVEMBER, 30), lastWeek.first)
        assertEquals(local(2026, Calendar.DECEMBER, 6, 23, 59, 59, 999), lastWeek.last)
    }

    @Test
    fun chartData_usesOnlyPassedTransactionsAndCoversWholeRange() {
        val dayOne = local(2026, Calendar.DECEMBER, 1, 9)
        val dayThree = local(2026, Calendar.DECEMBER, 3, 20)
        val transactions = listOf(
            tx(1, 10.0, date = dayOne),
            tx(2, 5.0, date = dayOne),
            tx(3, 7.0, date = dayThree),
        )
        val weekRange = local(2026, Calendar.DECEMBER, 1)..local(2026, Calendar.DECEMBER, 7, 23, 59, 59, 999)
        val chart = buildStatisticsChartData(transactions, TimePeriod.MONTH, weekRange)

        assertEquals(7, chart.size)
        assertEquals(15.0, chart[0].second, 0.0001)
        assertEquals(7.0, chart[2].second, 0.0001)
        assertEquals(0.0, chart[6].second, 0.0001)
    }

    @Test
    fun chartData_yearViewUsesTwelveMonthBuckets() {
        val range = local(2026, Calendar.JANUARY, 1)..local(2026, Calendar.DECEMBER, 31, 23, 59, 59, 999)
        val transactions = listOf(
            tx(1, 10.0, date = local(2026, Calendar.JANUARY, 5)),
            tx(2, 20.0, date = local(2026, Calendar.MARCH, 9)),
            tx(3, 30.0, date = local(2027, Calendar.JANUARY, 2)),
        )
        val chart = buildStatisticsChartData(transactions, TimePeriod.YEAR, range, monthly = true)

        assertEquals(12, chart.size)
        assertEquals("1月", chart[0].first)
        assertEquals(10.0, chart[0].second, 0.0001)
        assertEquals(20.0, chart[2].second, 0.0001)
        assertEquals(30.0, chart.sumOf { it.second }, 0.0001)
    }

    @Test
    fun chartData_longCustomRangeFallsBackToMonthlyBuckets() {
        val range = local(2026, Calendar.JANUARY, 1)..local(2026, Calendar.APRIL, 30, 23, 59, 59, 999)
        val transactions = listOf(
            tx(1, 10.0, date = local(2026, Calendar.JANUARY, 15)),
            tx(2, 20.0, date = local(2026, Calendar.MARCH, 15)),
        )
        val chart = buildStatisticsChartData(transactions, TimePeriod.CUSTOM, range)

        assertEquals(4, chart.size)
        assertEquals("1月", chart[0].first)
        assertEquals(10.0, chart[0].second, 0.0001)
        assertEquals(20.0, chart[2].second, 0.0001)
    }

    @Test
    fun categoryDetailRoute_carriesAccountCurrencyAndRange() {
        val range = local(2026, Calendar.DECEMBER, 1)..local(2026, Calendar.DECEMBER, 31, 23, 59, 59, 999)
        val route = statisticsCategoryDetailRoute(
            categoryName = "餐饮",
            type = TransactionType.EXPENSE,
            range = range,
            filter = StatisticsDetailFilter(currencyCode = "USD", bankAccountId = 7L),
        )
        assertTrue(route.startsWith("category_transactions/餐饮/EXPENSE?"))
        assertTrue(route.contains("startDate=${range.first}"))
        assertTrue(route.contains("endDate=${range.last}"))
        assertTrue(route.contains("currency=USD"))
        assertTrue(route.contains("bankAccountId=7"))
        assertFalse(route.contains("unlinked=true"))

        val unlinked = statisticsCategoryDetailRoute(
            categoryName = "餐饮",
            type = TransactionType.EXPENSE,
            range = range,
            filter = StatisticsDetailFilter(currencyCode = "CNY", unlinkedOnly = true),
        )
        assertTrue(unlinked.contains("currency=CNY"))
        assertTrue(unlinked.contains("unlinked=true"))
        assertFalse(unlinked.contains("bankAccountId="))
    }

    @Test
    fun categoryDetailRoute_recognizesTransferType() {
        val route = statisticsCategoryDetailRoute(
            categoryName = "账户转账",
            type = TransactionType.TRANSFER,
            range = range,
            filter = StatisticsDetailFilter(currencyCode = "CNY", bankAccountId = 2L),
        )
        assertTrue(route.startsWith("category_transactions/账户转账/TRANSFER?"))
        assertTrue(route.contains("bankAccountId=2"))

        assertEquals(TransactionType.TRANSFER, parseStatisticsCategoryTransactionType("TRANSFER"))
        assertEquals(TransactionType.TRANSFER, parseStatisticsCategoryTransactionType(" transfer "))
        assertEquals(TransactionType.EXPENSE, parseStatisticsCategoryTransactionType("unknown"))
    }
}

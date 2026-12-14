package com.inkqilin.ledger.ui.screens

import com.inkqilin.ledger.data.Transaction
import com.inkqilin.ledger.util.accountingMonthAt
import com.inkqilin.ledger.util.accountingMonthRange
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.Calendar
import java.util.Locale

/**
 * 统计页时间区间的唯一来源。
 *
 * 与旧实现不同：周/年也返回完整区间（周一到周日、1 月 1 日到 12 月 31 日），
 * 这样汇总、柱状图、环比和分类明细导航对「本期」的理解完全一致；
 * 未来日期没有账单时金额自然为 0，不会出现图表与合计各算一半的情况。
 */
internal fun statisticsPeriodRange(
    period: TimePeriod,
    startDate: Long,
    endDate: Long,
    monthStartDay: Int,
    nowMs: Long = System.currentTimeMillis(),
): LongRange = when (period) {
    TimePeriod.WEEK -> {
        val start = startOfWeek(nowMs)
        start..(addDays(start, 7) - 1)
    }
    TimePeriod.MONTH -> {
        val range = accountingMonthRange(accountingMonthAt(nowMs, monthStartDay), monthStartDay)
        range.first..range.last
    }
    TimePeriod.YEAR -> {
        val calendar = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.MONTH, Calendar.JANUARY)
            set(Calendar.DAY_OF_MONTH, 1)
            setToStartOfDay()
        }
        val start = calendar.timeInMillis
        calendar.add(Calendar.YEAR, 1)
        start..(calendar.timeInMillis - 1)
    }
    TimePeriod.CUSTOM -> Calendar.getInstance().apply {
        timeInMillis = startDate
        setToStartOfDay()
    }.timeInMillis..endOfDay(endDate)
}

/**
 * 在「本期」里再按年的月份 / 账期内的周 / 上周本周做细分。
 * 没有细分时原样返回完整区间。
 */
internal fun statisticsEffectiveRange(
    period: TimePeriod,
    baseRange: LongRange,
    selectedSubFilter: Int?,
    selectedWeekOffset: Int?,
    nowMs: Long = System.currentTimeMillis(),
): LongRange = when {
    period == TimePeriod.YEAR && selectedSubFilter != null -> {
        val calendar = Calendar.getInstance().apply {
            timeInMillis = baseRange.first
            set(Calendar.DAY_OF_MONTH, 1)
            setToStartOfDay()
            set(Calendar.MONTH, (selectedSubFilter - 1).coerceIn(0, 11))
        }
        val start = calendar.timeInMillis
        calendar.add(Calendar.MONTH, 1)
        start..(calendar.timeInMillis - 1)
    }
    period == TimePeriod.MONTH && selectedSubFilter != null -> {
        // 账期可能从每月 25 日开始，周分组以账期起点为基准。
        val rawStart = addDays(baseRange.first, (selectedSubFilter - 1).coerceAtLeast(0) * 7)
        val start = rawStart.coerceAtMost(baseRange.last)
        val end = (addDays(start, 7) - 1).coerceAtMost(baseRange.last)
        start..end
    }
    period == TimePeriod.WEEK && selectedWeekOffset != null -> {
        val start = addDays(startOfWeek(nowMs), selectedWeekOffset * 7)
        start..(addDays(start, 7) - 1)
    }
    else -> baseRange
}

/**
 * 环比的上期区间。
 *
 * 细分到某月/某周时，上期取紧邻的上一月/上一周，而不是整个上年/上月，
 * 否则「3 月的本周」会被拿去和「去年全年」比较。
 */
internal fun previousStatisticsRange(
    period: TimePeriod,
    effectiveRange: LongRange,
    subFilterActive: Boolean,
    monthStartDay: Int,
): LongRange {
    if (effectiveRange.first > effectiveRange.last) return effectiveRange
    if (subFilterActive) {
        return when (period) {
            TimePeriod.YEAR -> previousCalendarMonth(effectiveRange.first)
            else -> previousFixedDays(
                effectiveRange.first,
                statisticsRangeDayCount(effectiveRange).coerceAtLeast(1)
            )
        }
    }
    return when (period) {
        TimePeriod.WEEK -> previousFixedDays(effectiveRange.first, 7)
        TimePeriod.MONTH -> {
            val month = accountingMonthAt(effectiveRange.first, monthStartDay).minusMonths(1)
            val range = accountingMonthRange(month, monthStartDay)
            range.first..range.last
        }
        TimePeriod.YEAR -> {
            val calendar = Calendar.getInstance().apply {
                timeInMillis = effectiveRange.first
                add(Calendar.YEAR, -1)
                set(Calendar.MONTH, Calendar.JANUARY)
                set(Calendar.DAY_OF_MONTH, 1)
                setToStartOfDay()
            }
            val start = calendar.timeInMillis
            calendar.add(Calendar.YEAR, 1)
            start..(calendar.timeInMillis - 1)
        }
        TimePeriod.CUSTOM -> {
            val length = effectiveRange.last - effectiveRange.first + 1
            val end = effectiveRange.first - 1
            (end - length + 1)..end
        }
    }
}

/**
 * Material DatePicker 返回的是 UTC 当日 0 点；统计按本地账期过滤，
 * 必须换算成系统时区的当日 0 点，否则东八区会漏掉当天 0–8 点的账单。
 */
internal fun statisticsPickerDateToLocalStart(millis: Long): Long =
    Instant.ofEpochMilli(millis)
        .atZone(ZoneOffset.UTC)
        .toLocalDate()
        .atStartOfDay(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli()

internal fun statisticsLocalDateToPickerDate(millis: Long): Long =
    Instant.ofEpochMilli(millis)
        .atZone(ZoneId.systemDefault())
        .toLocalDate()
        .atStartOfDay(ZoneOffset.UTC)
        .toInstant()
        .toEpochMilli()

/** 区间覆盖的自然日天数（用于日均），跨时区夏令时也按日期计算。 */
internal fun statisticsRangeDayCount(range: LongRange): Int {
    if (range.first > range.last) return 0
    val zone = ZoneId.systemDefault()
    val first = Instant.ofEpochMilli(range.first).atZone(zone).toLocalDate()
    val last = Instant.ofEpochMilli(range.last).atZone(zone).toLocalDate()
    return (ChronoUnit.DAYS.between(first, last) + 1).toInt().coerceAtLeast(0)
}

/**
 * 柱状图数据。
 *
 * 只对传入的 [transactions] 求和——调用方已经完成区间、账户、币种、收支筛选，
 * 因此图表与总额、分类排行、明细天然是同一批账单。
 * 年视图按月；自定义区间超过 45 天也按月，避免几百根柱子把页面拖垮。
 */
internal fun buildStatisticsChartData(
    transactions: List<Transaction>,
    period: TimePeriod,
    range: LongRange,
    monthly: Boolean = false,
): List<Pair<String, Double>> {
    if (range.first > range.last) return emptyList()

    val amountByDay = HashMap<Int, Double>()
    val amountByMonth = HashMap<Int, Double>()
    val calendar = Calendar.getInstance()
    transactions.forEach { transaction ->
        if (transaction.date !in range) return@forEach
        calendar.timeInMillis = transaction.date
        val dayKey = calendar.get(Calendar.YEAR) * 1000 + calendar.get(Calendar.DAY_OF_YEAR)
        val monthKey = calendar.get(Calendar.YEAR) * 100 + calendar.get(Calendar.MONTH)
        amountByDay[dayKey] = (amountByDay[dayKey] ?: 0.0) + transaction.amount
        amountByMonth[monthKey] = (amountByMonth[monthKey] ?: 0.0) + transaction.amount
    }

    val dayCount = statisticsRangeDayCount(range)
    val aggregateByMonth = monthly || (period == TimePeriod.CUSTOM && dayCount > 45)
    val result = ArrayList<Pair<String, Double>>()

    if (aggregateByMonth) {
        val spansYears = Calendar.getInstance().apply { timeInMillis = range.first }.get(Calendar.YEAR) !=
            Calendar.getInstance().apply { timeInMillis = range.last }.get(Calendar.YEAR)
        val cursor = Calendar.getInstance().apply {
            timeInMillis = range.first
            set(Calendar.DAY_OF_MONTH, 1)
            setToStartOfDay()
        }
        while (cursor.timeInMillis <= range.last) {
            val year = cursor.get(Calendar.YEAR)
            val month = cursor.get(Calendar.MONTH)
            val label = if (spansYears) {
                String.format(Locale.ROOT, "%02d/%d", year % 100, month + 1)
            } else {
                "${month + 1}月"
            }
            result.add(label to (amountByMonth[year * 100 + month] ?: 0.0))
            cursor.add(Calendar.MONTH, 1)
        }
        return result
    }

    val cursor = Calendar.getInstance().apply {
        timeInMillis = range.first
        setToStartOfDay()
    }
    while (cursor.timeInMillis <= range.last) {
        val year = cursor.get(Calendar.YEAR)
        val dayOfYear = cursor.get(Calendar.DAY_OF_YEAR)
        val label = when (period) {
            TimePeriod.WEEK -> weekDayLabel(cursor.get(Calendar.DAY_OF_WEEK))
            TimePeriod.CUSTOM -> String.format(
                Locale.ROOT,
                "%02d/%02d",
                cursor.get(Calendar.MONTH) + 1,
                cursor.get(Calendar.DAY_OF_MONTH),
            )
            else -> cursor.get(Calendar.DAY_OF_MONTH).toString()
        }
        result.add(label to (amountByDay[year * 1000 + dayOfYear] ?: 0.0))
        cursor.add(Calendar.DAY_OF_YEAR, 1)
    }
    return result
}

private fun Calendar.setToStartOfDay() {
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}

private fun startOfWeek(timestamp: Long): Long = Calendar.getInstance().apply {
    timeInMillis = timestamp
    set(Calendar.DAY_OF_WEEK, firstDayOfWeek)
    setToStartOfDay()
}.timeInMillis

private fun addDays(timestamp: Long, days: Int): Long = Calendar.getInstance().apply {
    timeInMillis = timestamp
    add(Calendar.DAY_OF_MONTH, days)
}.timeInMillis

private fun endOfDay(timestamp: Long): Long = Calendar.getInstance().apply {
    timeInMillis = timestamp
    setToStartOfDay()
    add(Calendar.DAY_OF_MONTH, 1)
}.timeInMillis - 1

private fun previousFixedDays(start: Long, days: Int): LongRange {
    val previousStart = addDays(start, -days)
    return previousStart..(start - 1)
}

private fun previousCalendarMonth(timestamp: Long): LongRange {
    val calendar = Calendar.getInstance().apply {
        timeInMillis = timestamp
        set(Calendar.DAY_OF_MONTH, 1)
        setToStartOfDay()
        add(Calendar.MONTH, -1)
    }
    val start = calendar.timeInMillis
    calendar.add(Calendar.MONTH, 1)
    return start..(calendar.timeInMillis - 1)
}

private fun weekDayLabel(dayOfWeek: Int): String = when (dayOfWeek) {
    Calendar.SUNDAY -> "周日"
    Calendar.MONDAY -> "周一"
    Calendar.TUESDAY -> "周二"
    Calendar.WEDNESDAY -> "周三"
    Calendar.THURSDAY -> "周四"
    Calendar.FRIDAY -> "周五"
    else -> "周六"
}

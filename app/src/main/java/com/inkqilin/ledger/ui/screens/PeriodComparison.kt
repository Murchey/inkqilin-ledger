package com.inkqilin.ledger.ui.screens

/**
 * 环比结果。上期没有任何记录时百分比没有数学意义，
 * 不能再像以前那样硬编码成 +100% / -100%，否则会误导用户判断账目走势。
 */
sealed interface PeriodComparison {
    /** 上期金额为 0：无法计算环比。 */
    data object NoPreviousData : PeriodComparison

    /** 可比较：percent 为本期相对上期的变化百分比（例如 12.5 表示 +12.5%）。 */
    data class Change(val percent: Double) : PeriodComparison
}

/** 计算环比。上期 <= 0 视为无可比数据。 */
fun ComparePeriods(current: Double, previous: Double): PeriodComparison =
    if (previous > 0.0) {
        PeriodComparison.Change((current - previous) / previous * 100.0)
    } else {
        PeriodComparison.NoPreviousData
    }

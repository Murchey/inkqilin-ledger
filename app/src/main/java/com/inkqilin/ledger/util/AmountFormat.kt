package com.inkqilin.ledger.util

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

// DecimalFormat 不是线程安全的：统一走同一把锁，避免并发格式化出串位结果。
private val moneySymbols = DecimalFormatSymbols(Locale.CHINA)
private val moneyTwoDecimals = DecimalFormat("#,##0.00", moneySymbols)
private val moneyTrimmed = DecimalFormat("#,##0.##", moneySymbols)

/**
 * 金额展示的唯一入口：千分位 + 两位小数。

 * 统计、资产、人情等所有面向用户的金额都必须走这里，
 * 否则同屏会出现「10910.43」与「1,001.08」两种写法。
 */
fun FormatMoney(value: Double): String = synchronized(moneyTwoDecimals) {
    moneyTwoDecimals.format(value)
}

/** 金额展示：千分位，小数部分按需省略（用于轴标签等紧凑场景）。 */
fun FormatMoneyCompact(value: Double): String = synchronized(moneyTrimmed) {
    moneyTrimmed.format(value)
}

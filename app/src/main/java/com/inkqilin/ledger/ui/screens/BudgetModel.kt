package com.inkqilin.ledger.ui.screens

import com.inkqilin.ledger.data.Transaction
import com.inkqilin.ledger.data.TransactionType
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 月度预算纯逻辑层。
 *
 * 口径（与首页现有数据保持一致，不做任何汇率换算）：
 * - 预算金额始终按页面**当前自然月**生效，不随首页月份选择器切换；旧版只存一个数值，
 *   因此跨月后同一金额继续作为新月份的预算，不做月份 / 币种历史；
 * - 预算币种取**默认资产**的币种，只汇总该币种、该月的支出；
 * - 旧版 DataStore 只存了一个 Double（monthly_budget），本文件不改变持久化格式，
 *   写入仍走 ThemeManager.setMonthlyBudget，0.0 继续表示“未设置”。
 */

/** 单笔预算上限，避免异常大数导致排版/计算溢出。 */
internal const val BUDGET_MAX_AMOUNT: Double = 999_999_999.99

/** 输入框最多保留的整数位数；10 位是为了让“超出上限”能显示错误，而不是被静默截断。 */
internal const val BUDGET_MAX_INTEGER_DIGITS: Int = 10

private val BUDGET_INPUT_PATTERN = Regex("^\\d{1,10}(\\.\\d{0,2})?$")

internal data class BudgetInputResult(
    val amount: Double? = null,
    val error: String? = null
) {
    val isValid: Boolean get() = amount != null
}

/**
 * 金额输入过滤：只保留数字和一个小数点，限制整数位与小数位。
 * 负号保留下来交给 [ValidateBudgetInput] 明确报错，避免把“-12”静默改成“12”。
 */
internal fun SanitizeBudgetInput(raw: String): String {
    if (raw.isEmpty()) return ""
    val normalized = raw.trim()
        .replace('。', '.')
        .replace("，", "")
        .replace('－', '-')
    val negative = normalized.startsWith('-')
    val body = normalized.filter { it.isDigit() || it == '.' }
    if (body.isEmpty()) return if (negative) "-" else ""

    val firstDot = body.indexOf('.')
    val hasDot = firstDot >= 0
    val integerRaw = if (hasDot) body.substring(0, firstDot) else body
    val fractionRaw = if (hasDot) body.substring(firstDot + 1).filter { it.isDigit() } else ""

    val trimmedInteger = integerRaw.trimStart('0')
    val integerPart = when {
        trimmedInteger.isNotEmpty() -> trimmedInteger.take(BUDGET_MAX_INTEGER_DIGITS)
        integerRaw.isNotEmpty() -> "0"
        hasDot -> "0"
        else -> ""
    }
    val fractionPart = if (hasDot) fractionRaw.take(2) else ""

    val number = buildString {
        append(integerPart)
        if (hasDot) {
            append('.')
            append(fractionPart)
        }
    }
    return if (negative) "-$number" else number
}

/**
 * 校验预算输入。0 是合法值，语义为“清除预算”，与持久化层的 0.0 约定一致。
 */
internal fun ValidateBudgetInput(raw: String): BudgetInputResult {
    val text = raw.trim()
    if (text.isEmpty()) {
        return BudgetInputResult(error = "请输入预算金额")
    }
    if (text.startsWith('-')) {
        return BudgetInputResult(error = "预算不能为负数")
    }
    if (!BUDGET_INPUT_PATTERN.matches(text)) {
        return BudgetInputResult(error = "请输入 0 到 999,999,999.99 的金额，最多两位小数")
    }
    val amount = text.toDoubleOrNull()
    if (amount == null || !amount.isFinite()) {
        return BudgetInputResult(error = "请输入有效金额")
    }
    if (amount < 0.0) {
        return BudgetInputResult(error = "预算不能为负数")
    }
    if (amount > BUDGET_MAX_AMOUNT) {
        return BudgetInputResult(error = "金额不能超过 999,999,999.99")
    }
    return BudgetInputResult(amount = amount)
}

/**
 * 展示用金额：最多两位小数，整数不补 .00，避免半宽卡里出现无意义的长尾。
 * 与首页其它金额一样不使用本地化的千分位，保持等宽数字排版稳定。
 */
internal fun FormatBudgetAmount(amount: Double): String {
    if (!amount.isFinite()) return "0"
    if (amount == 0.0) return "0"
    val formatted = String.format(Locale.US, "%.2f", amount)
    return if (formatted.endsWith(".00")) formatted.dropLast(3) else formatted
}

/** 编辑框回填：保留两位小数，整数不带 .00。 */
internal fun FormatBudgetInput(amount: Double): String {
    if (!amount.isFinite() || amount <= 0.0) return ""
    val formatted = String.format(Locale.US, "%.2f", amount)
    return if (formatted.endsWith(".00")) formatted.dropLast(3) else formatted
}

/** 当前自然月（monthIndex 采用 Calendar 的 0..11 约定）。 */
internal data class BudgetMonth(val year: Int, val monthIndex: Int) {
    val label: String get() = BudgetMonthLabel(year, monthIndex)
}

internal fun CurrentBudgetMonth(calendar: Calendar = Calendar.getInstance(), monthStartDay: Int = 1): BudgetMonth {
    val month = com.inkqilin.ledger.util.accountingMonthAt(calendar.timeInMillis, monthStartDay, calendar.timeZone.toZoneId())
    return BudgetMonth(month.year, month.monthValue - 1)
}

internal fun BudgetMonthLabel(year: Int, monthIndex: Int): String =
    String.format(Locale.US, "%d.%02d", year, monthIndex + 1)

/** 预算进度快照；[progress] 用于圆环，[percent] 可超过 100，便于超支反馈。 */
internal data class BudgetSnapshot(
    val expense: Double,
    val budget: Double,
    val remaining: Double,
    val overBy: Double,
    val progress: Float,
    val percent: Int,
    val isOver: Boolean,
    val isNearLimit: Boolean
) {
    val hasBudget: Boolean get() = budget > 0.0
}

internal fun CalculateBudgetSnapshot(budget: Double, expense: Double): BudgetSnapshot {
    val safeExpense = if (expense.isFinite()) expense else 0.0
    val safeBudget = if (budget.isFinite() && budget > 0.0) budget else 0.0
    if (safeBudget <= 0.0) {
        return BudgetSnapshot(
            expense = safeExpense,
            budget = 0.0,
            remaining = 0.0,
            overBy = 0.0,
            progress = 0f,
            percent = 0,
            isOver = false,
            isNearLimit = false
        )
    }
    val ratio = safeExpense / safeBudget
    return BudgetSnapshot(
        expense = safeExpense,
        budget = safeBudget,
        remaining = (safeBudget - safeExpense).coerceAtLeast(0.0),
        overBy = (safeExpense - safeBudget).coerceAtLeast(0.0),
        progress = ratio.coerceIn(0.0, 1.0).toFloat(),
        percent = (ratio * 100.0).roundToInt().coerceIn(0, 9999),
        isOver = safeExpense > safeBudget,
        isNearLimit = ratio >= 0.9
    )
}

/**
 * 汇总指定自然月、指定币种的支出。
 *
 * 只统计 EXPENSE，不把收入、其它币种、其它月份的金额混进来；这里不做任何汇率换算。
 * 空币种按历史默认值 CNY 处理。
 */
internal fun BuildBudgetMonthExpense(
    transactions: List<Transaction>,
    year: Int,
    monthIndex: Int,
    currencyCode: String,
    monthStartDay: Int = 1,
): Double {
    val targetCurrency = currencyCode.trim().ifBlank { "CNY" }
    val range = com.inkqilin.ledger.util.accountingMonthRange(java.time.YearMonth.of(year, monthIndex + 1), monthStartDay)
    var total = 0.0
    for (transaction in transactions) {
        if (transaction.type != TransactionType.EXPENSE) continue
        val transactionCurrency = transaction.currency.trim().ifBlank { "CNY" }
        if (!transactionCurrency.equals(targetCurrency, ignoreCase = true)) continue
        if (!transaction.amount.isFinite()) continue
        if (transaction.date in range) {
            total += transaction.amount
        }
    }
    return total
}

package com.inkqilin.ledger.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.res.ColorStateList
import android.view.View
import android.widget.RemoteViews
import com.inkqilin.ledger.R
import com.inkqilin.ledger.data.TransactionType
import com.inkqilin.ledger.data.repository.LedgerRepositories
import com.inkqilin.ledger.ui.screens.BuildBudgetMonthExpense
import com.inkqilin.ledger.ui.screens.CalculateBudgetSnapshot
import com.inkqilin.ledger.ui.screens.CurrentBudgetMonth
import com.inkqilin.ledger.util.DEFAULT_PRIMARY_COLOR_HEX
import com.inkqilin.ledger.util.ThemeManager
import kotlinx.coroutines.flow.first
import java.util.Calendar
import kotlin.math.roundToInt

/** 记账概览小部件：本月收支结余 / 预算进度 / 近7日Top分类 / 周期账单待办 */
class OverviewWidgetProvider : BaseLedgerWidgetProvider() {

    override suspend fun render(
        context: Context,
        theme: ThemeManager,
        manager: AppWidgetManager,
        appWidgetId: Int
    ) {
        val repos = LedgerRepositories.get(context)
        val now = System.currentTimeMillis()

        val startDay = theme.monthStartDay.first()
        val month = com.inkqilin.ledger.util.accountingMonthAt(now, startDay)
        val range = com.inkqilin.ledger.util.accountingMonthRange(month, startDay)
        val (monthStart, monthEnd) = range.first to range.last
        val income = repos.transactions.getIncomeSumByRangeSync(monthStart, monthEnd)
        val expense = repos.transactions.getExpenseSumByRangeSync(monthStart, monthEnd)
        val budget = theme.monthlyBudget.first()
        val showAmount = theme.widgetShowAmount.first()
        val top = repos.transactions.getTopExpenseCategoriesSync(now - 7L * 86_400_000L, now, 3)
        val catIcons = repos.categories.getCategoriesByTypeSync(TransactionType.EXPENSE)
            .associate { it.name to it.icon }
        val bills = repos.cycleBills.getWidgetBillsSync(50)
        val overdueCount = bills.count { it.nextTriggerDate < now }
        val dueSoonCount = bills.count { it.nextTriggerDate >= now && it.nextTriggerDate <= now + 7L * 86_400_000L }

        val dark = WidgetUtils.isDark(context, theme.themeMode.first())
        val textColor = WidgetUtils.textColor(dark)
        val subColor = WidgetUtils.subColor(dark)
        val incomeColor = if (dark) WidgetUtils.INCOME_DARK else WidgetUtils.INCOME_LIGHT
        val expenseColor = if (dark) WidgetUtils.EXPENSE_DARK else WidgetUtils.EXPENSE_LIGHT

        val (w, h) = widgetSize(manager, appWidgetId)
        val big = w >= 200 && h >= 200
        val rv = RemoteViews(
            context.packageName,
            if (big) R.layout.widget_overview_big else R.layout.widget_overview_small
        )

        // 公共部分：按深浅选卡片资源，不再运行时 tint（保留描边层次）
        rv.setInt(
            R.id.overview_root, "setBackgroundResource",
            if (dark) R.drawable.widget_card_night else R.drawable.widget_card
        )
        val chipBackground = if (dark) R.drawable.widget_chip_bg_night else R.drawable.widget_chip_bg
        rv.setInt(R.id.ov_month, "setBackgroundResource", chipBackground)
        rv.setInt(R.id.ov_add_btn, "setBackgroundResource", if (dark) R.drawable.widget_primary_btn_night else R.drawable.widget_primary_btn)
        if (big) {
            rv.setInt(R.id.ov_income_panel, "setBackgroundResource", chipBackground)
            rv.setInt(R.id.ov_expense_panel, "setBackgroundResource", chipBackground)
            rv.setInt(R.id.ov_cycle_btn, "setBackgroundResource", chipBackground)
            rv.setTextColor(R.id.ov_income_label, subColor)
            rv.setTextColor(R.id.ov_expense_label, subColor)
            rv.setTextColor(R.id.ov_budget_label, subColor)
            rv.setColorStateList(R.id.ov_budget_progress, "setProgressBackgroundTintList",
                ColorStateList.valueOf(if (dark) 0xFF34353C.toInt() else 0xFFE8E8ED.toInt()))
        }
        rv.setTextViewText(R.id.ov_title, "墨麒麟记账")
        rv.setTextColor(R.id.ov_title, subColor)
        rv.setTextViewText(
            R.id.ov_month,
            if (big) "$nowYearMonth" else "${month.monthValue}月"
        )
        rv.setTextColor(R.id.ov_month, textColor)
        rv.setTextViewText(R.id.ov_income, "收 " + WidgetUtils.amount(showAmount, income))
        rv.setTextColor(R.id.ov_income, incomeColor)
        rv.setTextViewText(R.id.ov_expense, "支 " + WidgetUtils.amount(showAmount, expense))
        rv.setTextColor(R.id.ov_expense, expenseColor)
        rv.setTextViewText(R.id.ov_balance, "余 " + WidgetUtils.amount(showAmount, income - expense))
        rv.setTextColor(R.id.ov_balance, textColor)

        rv.setTextViewText(R.id.ov_add_btn, "记一笔")
        rv.setTextColor(
            R.id.ov_add_btn,
            if (dark) WidgetUtils.INK_TEXT_ON_DARK_BTN else WidgetUtils.INK_DARK_ON_LIGHT
        )
        // 主按钮保持墨色，不再跟随用户主题绿
        rv.setOnClickPendingIntent(R.id.ov_add_btn, navPendingIntent(context, WidgetIntents.TARGET_ADD))

        val pending = overdueCount + dueSoonCount
        rv.setTextViewText(R.id.ov_cycle_btn, "周期账单" + if (pending > 0) " · $pending" else "")
        rv.setTextColor(R.id.ov_cycle_btn, textColor)
        rv.setOnClickPendingIntent(R.id.ov_cycle_btn, navPendingIntent(context, WidgetIntents.TARGET_CYCLE_LIST))

        // 卡片整体点击 → 首页
        rv.setOnClickPendingIntent(R.id.overview_root, navPendingIntent(context, WidgetIntents.TARGET_HOME))

        if (big) {
            // 预算：与首页 BudgetHalfCard 同一口径（当前自然月 + 默认资产币种），
            // 复用同一套纯逻辑，避免桌面与首页出现两个不同的百分比。
            val budgetMonth = CurrentBudgetMonth(monthStartDay = startDay)
            val budgetCurrencyCode = repos.currencyAssets.getAllAssets().first()
                .firstOrNull { it.isDefault }?.code?.trim()?.takeIf { it.isNotBlank() } ?: "CNY"
            val monthTransactions = repos.transactions.getTransactionsByDateRange(monthStart, monthEnd).first()
            val budgetExpense = BuildBudgetMonthExpense(
                monthTransactions, budgetMonth.year, budgetMonth.monthIndex, budgetCurrencyCode, startDay
            )
            val budgetDisplay = BuildOverviewBudgetDisplay(budget, budgetExpense, budgetCurrencyCode)
            rv.setTextViewText(R.id.ov_budget_pct, budgetDisplay.percentText)
            rv.setTextColor(R.id.ov_budget_pct, textColor)
            rv.setProgressBar(R.id.ov_budget_progress, 100, budgetDisplay.progressValue, false)
            rv.setColorStateList(
                R.id.ov_budget_progress, "setProgressTintList",
                ColorStateList.valueOf(
                    if (budgetDisplay.isOver) WidgetUtils.OVERDUE_RED else textColor
                )
            )
            rv.setInt(
                R.id.ov_divider, "setBackgroundColor",
                if (dark) 0xFF2C2D33.toInt() else 0xFFE8E8ED.toInt()
            )

            // 近 7 日 Top3
            rv.setTextViewText(R.id.ov_top_label, "近 7 日支出")
            rv.setTextColor(R.id.ov_top_label, subColor)
            val iconIds = intArrayOf(R.id.ov_top1_icon, R.id.ov_top2_icon, R.id.ov_top3_icon)
            val nameIds = intArrayOf(R.id.ov_top1_name, R.id.ov_top2_name, R.id.ov_top3_name)
            val amountIds = intArrayOf(R.id.ov_top1_amount, R.id.ov_top2_amount, R.id.ov_top3_amount)
            for (i in 0 until 3) {
                if (i < top.size) {
                    val row = top[i]
                    rv.setTextViewText(iconIds[i], catIcons[row.category] ?: "•")
                    rv.setTextViewText(nameIds[i], row.category)
                    rv.setTextColor(nameIds[i], textColor)
                    rv.setTextViewText(amountIds[i], WidgetUtils.amount(showAmount, row.total))
                    rv.setTextColor(amountIds[i], subColor)
                } else {
                    rv.setViewVisibility(iconIds[i], View.GONE)
                    rv.setViewVisibility(nameIds[i], View.GONE)
                    rv.setViewVisibility(amountIds[i], View.GONE)
                }
            }
        }

        manager.updateAppWidget(appWidgetId, rv)
    }

    private val nowYearMonth: String
        get() {
            val c = Calendar.getInstance()
            return "${c.get(Calendar.YEAR)}年${c.get(Calendar.MONTH) + 1}月"
        }

    private fun currentMonthRange(): Pair<Long, Long> {
        val cal = Calendar.getInstance().apply { set(Calendar.MILLISECOND, 0) }
        val start = Calendar.getInstance().apply {
            set(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val end = Calendar.getInstance().apply {
            set(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.MONTH, 1)
        }.timeInMillis - 1
        return start to end
    }

    /**
     * 概览小部件的预算展示值。
     *
     * - 百分比沿用首页 [CalculateBudgetSnapshot] 的口径，超支时保留真实值（可 > 100），
     *   不再截断到 100，否则桌面永远看不出超支了多少；
     * - 进度条仍只有 0..100 的有效区间，故单独给 [progressValue] 做封顶；
     * - 币种写进同一行的百分比文案，让「预算」这一行的币种与首页预算卡一致。
     */
    internal data class BudgetDisplay(
        val percentText: String,
        val progressValue: Int,
        val isOver: Boolean
    )
}

/**
 * 纯函数：由预算金额与按默认币种统计的本月支出推导小部件预算展示值。
 * 抽成顶层函数是为了让 JVM 单测能直接覆盖「超支保留真实百分比」这条回归。
 */
internal fun BuildOverviewBudgetDisplay(
    budget: Double,
    expense: Double,
    currencyCode: String
): OverviewWidgetProvider.BudgetDisplay {
    val snapshot = CalculateBudgetSnapshot(budget, expense)
    if (!snapshot.hasBudget) {
        return OverviewWidgetProvider.BudgetDisplay("未设预算", 0, isOver = false)
    }
    val progress = (snapshot.progress * 100f).roundToInt().coerceIn(0, 100)
    val percentLabel = if (snapshot.percent > 999) "999+" else "${snapshot.percent}"
    val prefix = currencyCode.trim().ifBlank { "CNY" }
    // 变红只看是否真的超出预算，不看被四舍五入到 100 的进度条：
    // 99.95% 会被显示成 100%，但此时并没有超支。
    return OverviewWidgetProvider.BudgetDisplay("$prefix $percentLabel%", progress, snapshot.isOver)
}

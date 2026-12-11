package com.inkqilin.ledger.ui.screens

import com.inkqilin.ledger.data.Transaction
import com.inkqilin.ledger.data.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/**
 * 「分类排行」笔数聚合的回归测试。
 *
 * 旧实现里每个分类条目都会执行 filteredTransactions.count { it.category == name }，
 * 分类数为 C、事务数为 N 时是 O(C*N)。现在由调用方一次性聚合后下传，
 * 这里锁定聚合结果与逐条 count 的原始语义逐字等价（含排序、金额之外只影响笔数的部分）。
 */
class StatisticsCategoryCountsTest {

    private fun tx(
        amount: Double,
        category: String,
        type: TransactionType,
        index: Int = 0
    ): Transaction = Transaction(
        amount = amount,
        category = category,
        note = "",
        date = System.currentTimeMillis() + index,
        type = type,
        currency = "CNY"
    )

    @Test
    fun buildCategoryTransactionCounts_matchesPerCategoryCount() {
        val transactions = listOf(
            tx(10.0, "餐饮", TransactionType.EXPENSE, 0),
            tx(20.0, "餐饮", TransactionType.EXPENSE, 1),
            tx(30.0, "餐饮", TransactionType.EXPENSE, 2),
            tx(40.0, "购物", TransactionType.EXPENSE, 3),
            tx(50.0, "工资", TransactionType.INCOME, 4),
            tx(60.0, "工资", TransactionType.INCOME, 5),
        )

        val counts = BuildCategoryTransactionCounts(transactions)

        // 与逐条 count 的旧语义完全一致
        assertEquals(3, counts["餐饮"] ?: -1)
        assertEquals(1, counts["购物"] ?: -1)
        assertEquals(2, counts["工资"] ?: -1)
        transactions.map { it.category }.distinct().forEach { category ->
            assertEquals(
                transactions.count { it.category == category },
                counts[category] ?: 0
            )
        }
    }

    @Test
    fun buildCategoryTransactionCounts_keepsZeroForUnknownCategory() {
        val transactions = listOf(tx(10.0, "餐饮", TransactionType.EXPENSE, 0))
        val counts = BuildCategoryTransactionCounts(transactions)

        // 分类排行里可能出现没有匹配事务的分类名，展示时按 0 笔兜底
        assertNull(counts["交通"])
        assertEquals(0, counts["交通"] ?: 0)
    }

    @Test
    fun buildCategoryTransactionCounts_emptyListYieldsEmptyMap() {
        val counts = BuildCategoryTransactionCounts(emptyList())
        assertTrue(counts.isEmpty())
    }

    @Test
    fun buildCategoryTransactionCounts_handlesLargeInputLinearly() {
        // 大数据量下聚合只需一次遍历：结果与逐条 count 一致，分类名按原字符串精确匹配
        val categories = listOf("餐饮", "购物", "交通", "娱乐", "居住")
        val transactions = ArrayList<Transaction>(20_000)
        repeat(20_000) { i ->
            transactions.add(
                tx(
                    amount = (i % 100).toDouble(),
                    category = categories[i % categories.size],
                    type = if (i % 2 == 0) TransactionType.EXPENSE else TransactionType.INCOME,
                    index = i
                )
            )
        }

        val counts = BuildCategoryTransactionCounts(transactions)

        assertEquals(categories.size, counts.size)
        categories.forEach { category ->
            assertEquals(
                transactions.count { it.category == category },
                counts[category] ?: 0
            )
        }
        assertEquals(20_000, counts.values.sum())
    }

    @Test
    fun categoryRankingOrderIsUnchangedByCountAggregation() {
        // 排序与金额完全沿用 categoryTotals 的既有逻辑，笔数聚合不参与排序
        val march = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.MARCH, 10, 12, 0, 0)
        }.timeInMillis
        val base = listOf(
            Transaction(amount = 100.0, category = "餐饮", note = "", date = march, type = TransactionType.EXPENSE, currency = "CNY"),
            Transaction(amount = 60.0, category = "购物", note = "", date = march, type = TransactionType.EXPENSE, currency = "CNY"),
            Transaction(amount = 40.0, category = "餐饮", note = "", date = march, type = TransactionType.EXPENSE, currency = "CNY"),
            Transaction(amount = 20.0, category = "交通", note = "", date = march, type = TransactionType.EXPENSE, currency = "CNY"),
        )

        val categoryTotals = base.groupBy { it.category }
            .mapValues { entry -> entry.value.sumOf { it.amount } }
            .toList()
            .sortedByDescending { it.second }

        assertEquals(listOf("餐饮", "购物", "交通"), categoryTotals.map { it.first })
        assertEquals(140.0, categoryTotals[0].second, 0.0001)

        val counts = BuildCategoryTransactionCounts(base)
        assertEquals(2, counts["餐饮"] ?: -1)
    }
}

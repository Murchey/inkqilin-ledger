package com.inkqilin.ledger.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inkqilin.ledger.data.Transaction
import java.util.Locale
import com.inkqilin.ledger.data.TransactionType
import com.inkqilin.ledger.ui.TransactionViewModel
import com.inkqilin.ledger.ui.component.LiquidCard
import com.inkqilin.ledger.ui.component.LiquidMaterial
import com.inkqilin.ledger.ui.component.LiquidSize
import com.inkqilin.ledger.ui.theme.InkQilinLedgerTheme
import com.inkqilin.ledger.ui.theme.LiquidSpace
import com.inkqilin.ledger.ui.theme.LiquidType
import com.inkqilin.ledger.ui.theme.tabularNumbers

@Composable
fun CategoryTransactionsScreen(
    viewModel: TransactionViewModel,
    categoryName: String,
    type: String,
    startDate: Long = 0L,
    endDate: Long = 0L,
    currency: String = "",
    bankAccountId: Long = -1L,
    unlinkedOnly: Boolean = false,
    onEditTransaction: (Transaction) -> Unit = {}
) {
    val transactionType = parseStatisticsCategoryTransactionType(type)
    val transactions by viewModel.getTransactionsByCategory(categoryName).collectAsState(initial = emptyList())
    val bankAccounts by viewModel.bankAccounts.collectAsState()
    val dataLoaded by viewModel.dataLoaded.collectAsState()
    val accountLabel = bankAccounts.firstOrNull { it.account.id == bankAccountId }
        ?.let { statisticsBankAccountLabel(it, includeCurrency = true) }
    val transferAccountLabels = remember(bankAccounts) { bankAccountLabels(bankAccounts) }
    val filteredTransactions = transactions.filter {
        it.type == transactionType &&
            (startDate == 0L || it.date in startDate..endDate) &&
            (currency.isBlank() || it.currency == currency) &&
            when {
                unlinkedOnly -> it.isUnlinkedToAccount()
                // 转账同时属于转出与转入两个账户，按任一侧筛选都要能命中
                bankAccountId > 0L -> it.involvesAccount(bankAccountId)
                else -> true
            }
    }
    val scopeSummary = buildList {
        if (currency.isNotBlank()) add(currency)
        if (unlinkedOnly) add("未关联账单")
        else if (accountLabel != null) add(accountLabel)
        else if (bankAccountId > 0L) add("指定银行卡")
    }.joinToString(" · ")

    // Liquid Ink 视觉层：页面底由 MainScreen 的全局 LiquidBackdrop 提供，本页只做内容层玻璃化。
    // 账单行本身由 TransactionItem（LiquidCard）渲染，这里只统一页面边距 / 页头 / 列表间距 / 空态。
    val scheme = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = LiquidSpace.PagePadding, vertical = LiquidSpace.PagePadding)
    ) {
        Text(
            text = "$categoryName 的所有账单",
            style = LiquidType.BarTitle,
            color = scheme.onSurface
        )
        if (scopeSummary.isNotBlank()) {
            Text(
                text = scopeSummary,
                style = LiquidType.Caption,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = LiquidSpace.CardGap)
            )
        } else {
            Spacer(modifier = Modifier.height(LiquidSpace.CardGap))
        }

        if (!dataLoaded) {
            TransactionListSkeleton(itemCount = 6)
        } else if (filteredTransactions.isEmpty()) {
            // 空态：38dp 品牌色圆形图标容器 + Body 文案，与回收站 / 设置页同一套模板
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    SettingsLeadingIcon(Icons.AutoMirrored.Filled.ReceiptLong)
                    Spacer(modifier = Modifier.height(LiquidSpace.CardGap))
                    Text("暂无账单记录", style = LiquidType.Body, color = scheme.onSurfaceVariant)
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(LiquidSpace.CardGap)) {
                items(filteredTransactions, key = { it.id }, contentType = { "transaction" }) { transaction ->
                    TransactionItem(
                        transaction = transaction,
                        viewModel = viewModel,
                        onClick = { onEditTransaction(transaction) },
                        transferAccountLabels = transferAccountLabels
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun CategoryTransactionsScreenPreview() {
    InkQilinLedgerTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            val now = System.currentTimeMillis()
            val transactions = listOf(
                Transaction(1, 35.50, "餐饮", "午餐", now, TransactionType.EXPENSE, "CNY"),
                Transaction(2, 128.00, "餐饮", "聚餐", now - 86400000, TransactionType.EXPENSE, "CNY")
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = LiquidSpace.PagePadding, vertical = LiquidSpace.PagePadding)
            ) {
                Text(
                    text = "餐饮 的所有账单",
                    style = LiquidType.BarTitle,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(bottom = LiquidSpace.CardGap)
                )
                LazyColumn(verticalArrangement = Arrangement.spacedBy(LiquidSpace.CardGap)) {
                    items(transactions) { tx ->
                        // 预览用的支出色，走 colorScheme，不写死 hex
                        val accent = MaterialTheme.colorScheme.error
                        val emoji = "🍜"
                        LiquidCard(
                            modifier = Modifier.fillMaxWidth(),
                            material = LiquidMaterial.Glass,
                            size = LiquidSize.Sm
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(accent.copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center
                                ) { Text(emoji, fontSize = 20.sp) }
                                Spacer(modifier = Modifier.width(LiquidSpace.CardGap))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tx.category, style = LiquidType.ListTitle, color = MaterialTheme.colorScheme.onSurface)
                                    if (tx.note.isNotBlank()) Text(tx.note, style = LiquidType.Caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(
                                    text = "-¥${String.format(Locale.getDefault(), "%.2f", tx.amount)}",
                                    style = LiquidType.CardTitle.tabularNumbers(),
                                    color = accent
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
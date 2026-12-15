package com.inkqilin.ledger.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.inkqilin.ledger.data.BankAccount
import com.inkqilin.ledger.data.BankAccountBalance
import com.inkqilin.ledger.data.BankAccountType
import com.inkqilin.ledger.data.CurrencyAsset
import com.inkqilin.ledger.ui.TransactionViewModel
import com.inkqilin.ledger.ui.component.LiquidCard
import com.inkqilin.ledger.ui.component.LiquidMaterial
import com.inkqilin.ledger.ui.component.LiquidSize
import com.inkqilin.ledger.ui.theme.LiquidColors
import com.inkqilin.ledger.ui.theme.LiquidSpace
import com.inkqilin.ledger.ui.theme.LiquidType
import com.inkqilin.ledger.ui.theme.tabularNumbers
import com.inkqilin.ledger.util.FormatMoney

/** 单个币种的银行卡净余额；信用卡欠款按带符号的负数计入。 */
internal data class BankBalanceCurrencyTotal(
    val currency: String,
    val balance: Double,
    val accountCount: Int,
    val creditCount: Int,
)

/**
 * 按币种分别汇总银行卡余额，不跨币种相加。
 * 余额沿用账户带符号的净额（openingBalance + 收入 - 支出），信用卡欠款为负，直接参与同币种相减。
 */
internal fun bankBalanceTotals(rows: List<BankAccountBalance>): List<BankBalanceCurrencyTotal> =
    rows.groupBy { it.account.currency }
        .map { (currency, currencyRows) ->
            BankBalanceCurrencyTotal(
                currency = currency,
                balance = currencyRows.sumOf { it.balance },
                accountCount = currencyRows.size,
                creditCount = currencyRows.count { it.account.type == BankAccountType.CREDIT },
            )
        }
        .sortedWith(compareByDescending<BankBalanceCurrencyTotal> { it.balance }.thenBy { it.currency })

/** 汇总卡副标题：账户数量固定展示，有信用卡时补充张数提示。 */
internal fun bankBalanceCaption(accountCount: Int, creditCount: Int): String =
    if (creditCount > 0) "共 $accountCount 张卡 · 含 $creditCount 张信用卡" else "共 $accountCount 张卡"

@Composable
internal fun BankAccountsSection(
    viewModel: TransactionViewModel,
    onEdit: (Long?) -> Unit,
    currencies: List<CurrencyAsset> = emptyList(),
) {
    val accounts by viewModel.bankAccounts.collectAsState()
    val totals = remember(accounts) { bankBalanceTotals(accounts) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("银行卡", style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = { onEdit(null) }) { Text("添加银行卡") }
        }
        BankBalanceSummaryCard(
            accounts = accounts,
            totals = totals,
            currencies = currencies,
            modifier = Modifier.fillMaxWidth().padding(horizontal = LiquidSpace.PagePadding),
        )
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (accounts.isEmpty()) Text("设置当前余额后，记账时就能选择这张卡。仅在本机记录，不会发起银行扣款。")
            accounts.forEach { row ->
                OutlinedCard(onClick = { onEdit(row.account.id) }, modifier = Modifier.fillMaxWidth()) {
                    ListItem(
                        headlineContent = { Text(row.account.name) },
                        leadingContent = { BankBrandIcon(bankBrandFor(row.account), Modifier.size(32.dp)) },
                        supportingContent = { Text(bankAccountSubtitle(row.account)) },
                        trailingContent = { Text(row.account.currency + " " + FormatMoney(row.balance)) },
                    )
                }
            }
        }
    }
}

/**
 * 银行卡余额 Hero 卡：与「非余额资产」卡同款 Liquid Hero 视觉，只汇总银行卡 / 钱包账户，
 * 主金额取金额最高的币种档位；多币种时在卡内逐币种列出，绝不跨币种相加。
 */
@Composable
private fun BankBalanceSummaryCard(
    accounts: List<BankAccountBalance>,
    totals: List<BankBalanceCurrencyTotal>,
    currencies: List<CurrencyAsset>,
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme
    val symbolOf: (String) -> String = { code -> currencySymbolOf(code, currencies) }
    val main = totals.firstOrNull()
    val mainBalance = main?.balance ?: 0.0
    val creditCount = totals.sumOf { it.creditCount }

    LiquidCard(
        modifier = modifier,
        material = LiquidMaterial.Hero,
        size = LiquidSize.Lg,
        isDark = isDark,
    ) {
        Text(
            text = if (totals.size > 1) "银行卡余额 · 分币种" else "银行卡余额",
            style = LiquidType.Caption,
            color = scheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        // 欠款为负时用支出语义色，避免把负余额误读成可支配余额
        Text(
            text = "${symbolOf(main?.currency ?: "CNY")} ${amountFormat.format(mainBalance)}",
            style = LiquidType.DisplayL.tabularNumbers(),
            color = if (mainBalance < 0.0) palette.expense else scheme.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = bankBalanceCaption(accounts.size, creditCount),
            style = LiquidType.Caption,
            color = scheme.onSurfaceVariant,
        )
        if (totals.size > 1) {
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(scheme.onSurface.copy(alpha = 0.08f))
            )
            Spacer(Modifier.height(12.dp))
            totals.chunked(2).forEachIndexed { rowIndex, rowCurrencies ->
                if (rowIndex > 0) Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    rowCurrencies.forEach { total ->
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = total.currency,
                                style = LiquidType.Caption,
                                color = scheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "${symbolOf(total.currency)} ${amountFormat.format(total.balance)}",
                                style = LiquidType.ListTitle.tabularNumbers(),
                                color = if (total.balance < 0.0) palette.expense else scheme.onSurface,
                            )
                        }
                    }
                    if (rowCurrencies.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

internal fun bankAccountSubtitle(account: BankAccount): String =
    listOfNotNull(
        "信用卡".takeIf { account.type == BankAccountType.CREDIT },
        account.bankName.ifBlank { null },
        account.lastFour.takeIf { it.isNotBlank() }?.let { "尾号 " + it }
    ).joinToString(" · ").ifBlank { "银行卡" }

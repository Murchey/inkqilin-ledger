package com.inkqilin.ledger.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.inkqilin.ledger.data.BankAccount
import com.inkqilin.ledger.ui.TransactionViewModel
import com.inkqilin.ledger.util.FormatMoney

@Composable
internal fun BankAccountsSection(viewModel: TransactionViewModel, onEdit: (Long?) -> Unit) {
    val accounts by viewModel.bankAccounts.collectAsState()
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("银行卡", style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = { onEdit(null) }) { Text("添加银行卡") }
        }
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

internal fun bankAccountSubtitle(account: BankAccount): String =
    listOfNotNull(account.bankName.ifBlank { null }, account.lastFour.takeIf { it.isNotBlank() }?.let { "尾号 " + it })
        .joinToString(" · ").ifBlank { "银行卡" }

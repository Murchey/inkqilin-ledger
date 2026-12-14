package com.inkqilin.ledger.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.inkqilin.ledger.data.BankAccountBalance

@Composable
internal fun BankAccountPicker(
    accounts: List<BankAccountBalance>, currency: String, selectedId: Long?, isIncome: Boolean, onSelect: (Long?) -> Unit,
) {
    val available = accounts.filter { it.account.currency == currency }
    var expanded by remember { mutableStateOf(false) }
    val selected = available.firstOrNull { it.account.id == selectedId }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Text(if (isIncome) "收款账户" else "支付账户", style = MaterialTheme.typography.labelLarge)
        Box {
            Text(
                selected?.let { bankPickerLabel(it) }
                    ?: if (selectedId != null) "账户不匹配，请重新选择" else "不关联银行卡",
                modifier = Modifier.fillMaxWidth().clickable { expanded = true }.padding(vertical = 12.dp),
                style = MaterialTheme.typography.bodyLarge,
            )
            DropdownMenu(expanded, { expanded = false }) {
                DropdownMenuItem(text = { Text("不关联银行卡") }, onClick = { onSelect(null); expanded = false })
                available.forEach { account ->
                    DropdownMenuItem(
                        text = { Text(bankPickerLabel(account)) },
                        onClick = { onSelect(account.account.id); expanded = false },
                    )
                }
                if (available.isEmpty()) DropdownMenuItem(text = { Text("没有匹配的 " + currency + " 账户") }, onClick = { expanded = false })
            }
        }
        if (selected != null) Text(
            if (isIncome) "保存后会增加此账户余额" else "保存后会从此账户记账余额中扣除",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun bankPickerLabel(row: BankAccountBalance): String =
    listOf(row.account.bankName, row.account.name, row.account.lastFour.takeIf { it.isNotBlank() }?.let { "尾号 " + it }.orEmpty(), row.account.currency + " " + com.inkqilin.ledger.util.FormatMoney(row.balance))
        .filter { it.isNotBlank() }.joinToString(" · ")

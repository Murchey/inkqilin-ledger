package com.inkqilin.ledger.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.inkqilin.ledger.data.BankAccountBalance
import com.inkqilin.ledger.ui.component.LiquidCard
import com.inkqilin.ledger.ui.component.LiquidSize
import com.inkqilin.ledger.ui.theme.*
import com.inkqilin.ledger.util.FormatMoney

@Composable
internal fun BankAccountPicker(
    accounts: List<BankAccountBalance>, currency: String, selectedId: Long?, isIncome: Boolean,
    modifier: Modifier = Modifier, onSelect: (Long?) -> Unit,
) {
    val available = remember(accounts, currency) { accounts.filter { it.account.currency == currency } }
    var expanded by remember { mutableStateOf(false) }
    val selected = available.firstOrNull { it.account.id == selectedId }
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.background.luminance() < 0.5f
    val brand = LiquidColors.of(isDark).brand
    val title = if (isIncome) "收款账户" else "支付账户"
    val shape = RoundedCornerShape(LiquidRadius.Sm)
    Box(modifier.fillMaxWidth()) {
        LiquidCard(
            modifier = Modifier.fillMaxWidth().border(1.dp, brand.copy(alpha = 0.55f), shape),
            size = LiquidSize.Sm,
            isDark = isDark,
            onClick = { expanded = true },
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(40.dp).background(brand.copy(alpha = 0.14f), RoundedCornerShape(LiquidRadius.Xs)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected == null) Icon(Icons.Default.CreditCard, contentDescription = null, tint = brand)
                    else BankBrandIcon(bankBrandFor(selected.account), Modifier.size(30.dp), fallbackTint = brand)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(title, style = LiquidType.CardTitle, color = scheme.onSurface)
                    Text(
                        when {
                            selected != null -> bankAccountName(selected)
                            selectedId != null -> "账户不匹配，请重新选择"
                            else -> "点击选择银行卡"
                        },
                        style = LiquidType.Body,
                        color = if (selectedId != null && selected == null) scheme.error else brand,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        when {
                            selected != null -> "余额 " + bankAccountAmount(selected)
                            available.isEmpty() -> "暂无同币种银行卡 · 不影响记账"
                            else -> "当前不关联银行卡"
                        },
                        style = LiquidType.Caption,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = brand)
            }
        }
        DropdownMenu(expanded, { expanded = false }) {
            DropdownMenuItem(text = { Text("不关联银行卡") }, onClick = { onSelect(null); expanded = false })
            available.forEach { account ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(bankAccountName(account))
                            Text("余额 " + bankAccountAmount(account), style = LiquidType.Caption, color = scheme.onSurfaceVariant)
                        }
                    },
                    leadingIcon = { BankBrandIcon(bankBrandFor(account.account), Modifier.size(26.dp)) },
                    onClick = { onSelect(account.account.id); expanded = false },
                )
            }
            if (available.isEmpty()) DropdownMenuItem(text = { Text("没有匹配的 " + currency + " 账户") }, onClick = {}, enabled = false)
        }
    }
}

private fun bankAccountName(row: BankAccountBalance): String = listOf(
    row.account.bankName,
    row.account.name,
    row.account.lastFour.takeIf { it.isNotBlank() }?.let { "尾号 " + it }.orEmpty(),
).filter { it.isNotBlank() }.joinToString(" · ")

private fun bankAccountAmount(row: BankAccountBalance): String = row.account.currency + " " + FormatMoney(row.balance)

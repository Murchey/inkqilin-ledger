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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.inkqilin.ledger.data.BankAccountBalance
import com.inkqilin.ledger.data.BankAccountType
import com.inkqilin.ledger.ui.component.LiquidCard
import com.inkqilin.ledger.ui.component.LiquidSize
import com.inkqilin.ledger.ui.theme.*
import com.inkqilin.ledger.util.FormatMoney

/** 转账表单里的两个账户位：转出账户（bankAccountId）与转入账户（transferToAccountId）。 */
internal enum class TransferAccountSlot { SOURCE, DESTINATION }

@Composable
internal fun BankAccountPicker(
    accounts: List<BankAccountBalance>, currency: String, selectedId: Long?, isIncome: Boolean,
    modifier: Modifier = Modifier, repayment: Boolean = false,
    transferSlot: TransferAccountSlot? = null,
    transferSourceId: Long? = null,
    enabled: Boolean = true,
    onSelect: (Long?) -> Unit,
) {
    val available = remember(accounts, currency, repayment, transferSlot, transferSourceId) {
        when {
            repayment -> accounts.filter { it.account.type == BankAccountType.CREDIT }
            // 转出账户不按预设币种过滤：选定转出账户后，币种会同步为该账户的币种。
            transferSlot == TransferAccountSlot.SOURCE -> accounts
            transferSlot == TransferAccountSlot.DESTINATION ->
                transferDestinationAccounts(accounts, currency, transferSourceId)
            else -> accounts.filter { it.account.currency == currency }
        }
    }
    var expanded by remember { mutableStateOf(false) }
    // 转入账户在未选转出账户前不可用，避免打开后无法选择任何同币种账户。
    LaunchedEffect(enabled) { if (!enabled) expanded = false }
    val selected = available.firstOrNull { it.account.id == selectedId }
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.background.luminance() < 0.5f
    val brand = LiquidColors.of(isDark).brand
    val isTransferDestination = transferSlot == TransferAccountSlot.DESTINATION
    val waitingForSource = isTransferDestination && transferSourceId == null && selectedId == null
    val title = when {
        repayment -> "还款信用卡"
        transferSlot == TransferAccountSlot.SOURCE -> "转出账户"
        isTransferDestination -> "转入账户"
        isIncome -> "收款账户"
        else -> "支付账户"
    }
    val shape = RoundedCornerShape(LiquidRadius.Sm)
    val openPicker: (() -> Unit)? = if (enabled) ({ expanded = true }) else null
    Box(modifier.fillMaxWidth()) {
        LiquidCard(
            modifier = Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.55f)
                .border(1.dp, brand.copy(alpha = if (enabled) 0.55f else 0.25f), shape),
            size = LiquidSize.Sm,
            isDark = isDark,
            onClick = openPicker,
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
                            waitingForSource -> "请先选择转出账户"
                            repayment -> "点击选择信用卡"
                            transferSlot == TransferAccountSlot.SOURCE -> "点击选择转出账户"
                            isTransferDestination -> "点击选择转入账户"
                            else -> "点击选择银行卡"
                        },
                        style = LiquidType.Body,
                        color = if (selectedId != null && selected == null) scheme.error
                            else if (enabled) brand else scheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        when {
                            selected != null -> "余额 " + bankAccountAmount(selected)
                            waitingForSource -> "先选转出账户，再选同币种转入账户"
                            available.isEmpty() -> when {
                                repayment -> "请先在资产管理中添加信用卡"
                                transferSlot == TransferAccountSlot.SOURCE -> "请先在资产管理中添加账户"
                                isTransferDestination -> "暂无同币种的转入账户"
                                else -> "暂无同币种银行卡 · 不影响记账"
                            }
                            else -> when {
                                repayment -> "还款后增加信用卡余额"
                                transferSlot == TransferAccountSlot.SOURCE -> "转出后减少该账户余额"
                                isTransferDestination -> "转入后增加该账户余额"
                                else -> "当前不关联银行卡"
                            }
                        },
                        style = LiquidType.Caption,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = brand)
            }
        }
        if (expanded && enabled) {
            DropdownMenu(expanded, { expanded = false }) {
                if (!repayment && transferSlot == null) {
                    DropdownMenuItem(text = { Text("不关联银行卡") }, onClick = { onSelect(null); expanded = false })
                }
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
                if (available.isEmpty()) DropdownMenuItem(
                    text = {
                        Text(
                            when {
                                repayment -> "暂无信用卡"
                                transferSlot == TransferAccountSlot.SOURCE -> "暂无可用账户"
                                isTransferDestination && transferSourceId == null -> "请先选择转出账户"
                                else -> "没有匹配的 $currency 账户"
                            }
                        )
                    },
                    onClick = {},
                    enabled = false,
                )
            }
        }
    }
}

private fun bankAccountName(row: BankAccountBalance): String = listOf(
    row.account.bankName,
    row.account.name,
    row.account.lastFour.takeIf { it.isNotBlank() }?.let { "尾号 " + it }.orEmpty(),
).filter { it.isNotBlank() }.joinToString(" · ")

private fun bankAccountAmount(row: BankAccountBalance): String = row.account.currency + " " + FormatMoney(row.balance)

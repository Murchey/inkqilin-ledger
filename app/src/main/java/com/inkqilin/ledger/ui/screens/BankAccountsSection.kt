package com.inkqilin.ledger.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.inkqilin.ledger.data.BankAccount
import com.inkqilin.ledger.data.BankAccountBalance
import com.inkqilin.ledger.data.CurrencyAsset
import com.inkqilin.ledger.ui.TransactionViewModel
import com.inkqilin.ledger.util.FormatMoney
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun BankAccountsSection(viewModel: TransactionViewModel, currencies: List<CurrencyAsset>) {
    val accounts by viewModel.bankAccounts.collectAsState()
    val scope = rememberCoroutineScope()
    var editor by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<BankAccountBalance?>(null) }
    var deleting by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    fun open(item: BankAccountBalance?) { selected = item; error = null; editor = true }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("银行卡", style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = { open(null) }) { Text("添加银行卡") }
        }
        if (accounts.isEmpty()) Text("设置当前余额后，记账时就能选择这张卡。仅在本机记录，不会发起银行扣款。")
        accounts.forEach { row ->
            OutlinedCard(onClick = { open(row) }, modifier = Modifier.fillMaxWidth()) {
                ListItem(
                    headlineContent = { Text(row.account.name) },
                    leadingContent = { BankBrandIcon(bankBrandFor(row.account), Modifier.size(32.dp)) },
                    supportingContent = { Text(bankAccountSubtitle(row.account)) },
                    trailingContent = { Text(row.account.currency + " " + FormatMoney(row.balance)) },
                )
            }
        }
    }
    if (editor) {
        val original = selected
        var name by remember { mutableStateOf(original?.account?.name.orEmpty()) }
        var bank by remember { mutableStateOf(original?.account?.bankName.orEmpty()) }
        var lastFour by remember { mutableStateOf(original?.account?.lastFour.orEmpty()) }
        var currency by remember { mutableStateOf(original?.account?.currency ?: currencies.firstOrNull { it.isDefault }?.code ?: "CNY") }
        var balance by remember { mutableStateOf(original?.balance?.let { java.math.BigDecimal.valueOf(it).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString() }.orEmpty()) }
        var currencyMenu by remember { mutableStateOf(false) }
        val parsed = balance.trim().toDoubleOrNull()?.takeIf { it.isFinite() }
        AlertDialog(
            onDismissRequest = { if (!busy) editor = false },
            title = { Text(if (original == null) "添加银行卡" else "编辑银行卡") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it.take(32) }, label = { Text("账户名称") }, singleLine = true)
                    BankNameField(bank, { bank = it })
                    OutlinedTextField(lastFour, { lastFour = it.filter { c -> c in '0'..'9' }.take(4) }, label = { Text("卡片尾号（选填）") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                    Box {
                        TextButton(enabled = original == null, onClick = { currencyMenu = true }) { Text("币种：" + currency) }
                        DropdownMenu(currencyMenu, { currencyMenu = false }) {
                            (currencies.map { it.code } + currency).distinct().forEach { code ->
                                DropdownMenuItem(text = { Text(code) }, onClick = { currency = code; currencyMenu = false })
                            }
                        }
                    }
                    OutlinedTextField(balance, { balance = it.take(24) }, label = { Text("当前余额") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    Text("只需填写账户名称和余额，无需提供完整卡号或密码。", style = MaterialTheme.typography.bodySmall)
                    if (original != null) TextButton(enabled = !busy, onClick = { error = null; deleting = true }) { Text("移除银行卡") }
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { editor = false }) { Text("取消") } },
            confirmButton = { TextButton(enabled = !busy && name.isNotBlank() && parsed != null && (lastFour.isEmpty() || lastFour.length == 4), onClick = {
                val account = BankAccount(original?.account?.id ?: 0, name.trim(), bank.trim(), lastFour, currency, 0.0)
                busy = true
                error = null
                scope.launch {
                    try { viewModel.saveBankAccount(account, checkNotNull(parsed)); editor = false }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { error = "无法保存银行卡，请重试" }
                    finally { busy = false }
                }
            }) { Text("保存") } },
        )
        if (deleting && original != null) AlertDialog(
            onDismissRequest = { if (!busy) deleting = false },
            title = { Text("移除银行卡？") },
            text = { Text("已关联的账单会保留，但不再关联这张卡。") },
            dismissButton = { TextButton(enabled = !busy, onClick = { deleting = false }) { Text("取消") } },
            confirmButton = { TextButton(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    try { viewModel.deleteBankAccount(original.account.id); editor = false }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { error = "无法移除银行卡，请重试" }
                    finally { busy = false; deleting = false }
                }
            }) { Text("移除") } },
        )
    }
}

internal fun bankAccountSubtitle(account: BankAccount): String =
    listOfNotNull(account.bankName.ifBlank { null }, account.lastFour.takeIf { it.isNotBlank() }?.let { "尾号 " + it })
        .joinToString(" · ").ifBlank { "银行卡" }

package com.inkqilin.ledger.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.inkqilin.ledger.data.BankAccount
import com.inkqilin.ledger.data.BankAccountBalance
import com.inkqilin.ledger.data.CurrencyAsset
import com.inkqilin.ledger.ui.TransactionViewModel
import com.inkqilin.ledger.ui.component.LiquidCard
import com.inkqilin.ledger.ui.component.LiquidMaterial
import com.inkqilin.ledger.ui.component.LiquidSize
import com.inkqilin.ledger.ui.theme.LiquidSpace
import com.inkqilin.ledger.ui.theme.LiquidType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode

@Composable
fun BankAccountEditScreen(
    viewModel: TransactionViewModel,
    accountId: Long?,
    onDone: () -> Unit,
) {
    val accounts by viewModel.bankAccounts.collectAsState()
    val currencies by viewModel.allAssets.collectAsState()
    val dataLoaded by viewModel.dataLoaded.collectAsState()
    val original = accounts.firstOrNull { it.account.id == accountId }
    when {
        accountId == null -> BankAccountEditor(viewModel, null, currencies, onDone)
        original != null -> key(original.account.id) { BankAccountEditor(viewModel, original, currencies, onDone) }
        !dataLoaded -> Box(Modifier.fillMaxSize()) { CircularProgressIndicator(Modifier.padding(32.dp)) }
        else -> Text("这张银行卡已不存在", Modifier.padding(LiquidSpace.PagePadding))
    }
}

@Composable
internal fun BankAccountEditor(
    viewModel: TransactionViewModel,
    original: BankAccountBalance?,
    currencies: List<CurrencyAsset>,
    onDone: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf(original?.account?.name.orEmpty()) }
    var bank by rememberSaveable { mutableStateOf(original?.account?.bankName.orEmpty()) }
    var lastFour by rememberSaveable { mutableStateOf(original?.account?.lastFour.orEmpty()) }
    var currency by rememberSaveable {
        mutableStateOf(original?.account?.currency ?: currencies.firstOrNull { it.isDefault }?.code ?: "CNY")
    }
    var balance by rememberSaveable {
        mutableStateOf(original?.balance?.let { BigDecimal.valueOf(it).setScale(2, RoundingMode.HALF_UP).toPlainString() }.orEmpty())
    }
    var currencyMenu by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val parsed = balance.trim().toDoubleOrNull()?.takeIf { it.isFinite() }
    val canSave = !busy && name.isNotBlank() && parsed != null && (lastFour.isEmpty() || lastFour.length == 4)
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    BackHandler(enabled = busy) {}

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding()
            .padding(horizontal = LiquidSpace.PagePadding, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        LiquidCard(Modifier.fillMaxWidth(), material = LiquidMaterial.Glass, size = LiquidSize.Md, isDark = isDark) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it.take(32) }, Modifier.fillMaxWidth().testTag("bank-account-name"),
                    label = { Text("账户名称") }, singleLine = true)
                BankNameField(bank, { bank = it })
                OutlinedTextField(lastFour, { lastFour = it.filter { c -> c in '0'..'9' }.take(4) }, Modifier.fillMaxWidth(),
                    label = { Text("卡片尾号（选填）") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                Box {
                    OutlinedButton(enabled = original == null && !busy, onClick = { currencyMenu = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("币种：" + currency)
                    }
                    DropdownMenu(currencyMenu, { currencyMenu = false }) {
                        (currencies.map { it.code } + currency).distinct().forEach { code ->
                            DropdownMenuItem(text = { Text(code) }, onClick = { currency = code; currencyMenu = false })
                        }
                    }
                }
                OutlinedTextField(balance, { balance = it.take(24) }, Modifier.fillMaxWidth().testTag("bank-account-balance"),
                    label = { Text("当前余额") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                Text("只需填写账户名称和余额，无需提供完整卡号或密码。", style = LiquidType.Caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            enabled = canSave,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            onClick = {
                val account = BankAccount(original?.account?.id ?: 0, name.trim(), bank.trim(), lastFour, currency, 0.0)
                busy = true
                error = null
                scope.launch {
                    try { viewModel.saveBankAccount(account, checkNotNull(parsed)); onDone() }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { error = "无法保存银行卡，请重试" }
                    finally { busy = false }
                }
            },
        ) { Text("保存") }
        if (original != null) OutlinedButton(
            enabled = !busy,
            onClick = { error = null; deleting = true },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        ) { Text("移除银行卡") }
    }

    if (deleting && original != null) AlertDialog(
        onDismissRequest = { if (!busy) deleting = false },
        title = { Text("移除银行卡？") },
        text = { Text("已关联的账单会保留，但不再关联这张卡。") },
        dismissButton = { TextButton(enabled = !busy, onClick = { deleting = false }) { Text("取消") } },
        confirmButton = { TextButton(enabled = !busy, onClick = {
            busy = true
            scope.launch {
                try { viewModel.deleteBankAccount(original.account.id); deleting = false; onDone() }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { error = "无法移除银行卡，请重试"; deleting = false }
                finally { busy = false }
            }
        }) { Text("移除") } },
    )
}

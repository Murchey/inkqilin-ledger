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

internal enum class BankAccountEditPhase { LOADING, NEW, EDIT, MISSING }

/**
 * 编辑页初始状态必须等银行卡表（而不是账单表）首帧，否则新建/编辑页会先闪“已不存在”。
 * 新账户等币种表完成首帧查询后再初始化；合法空表仍走旧的 CNY 兜底。
 */
internal fun bankAccountEditPhase(
    accountId: Long?,
    original: BankAccountBalance?,
    bankAccountsLoaded: Boolean,
    currenciesLoaded: Boolean,
): BankAccountEditPhase = when {
    accountId == null -> if (currenciesLoaded) BankAccountEditPhase.NEW else BankAccountEditPhase.LOADING
    original != null -> BankAccountEditPhase.EDIT
    bankAccountsLoaded -> BankAccountEditPhase.MISSING
    else -> BankAccountEditPhase.LOADING
}

@Composable
fun BankAccountEditScreen(
    viewModel: TransactionViewModel,
    accountId: Long?,
    onDone: () -> Unit,
    onBackBlockedChange: (Boolean) -> Unit = {},
) {
    val accounts by viewModel.bankAccounts.collectAsState()
    val currencies by viewModel.allAssets.collectAsState()
    val bankAccountsLoaded by viewModel.bankAccountsLoaded.collectAsState()
    val currencyAssetsLoaded by viewModel.currencyAssetsLoaded.collectAsState()
    val original = accounts.firstOrNull { it.account.id == accountId }
    val phase = bankAccountEditPhase(
        accountId = accountId,
        original = original,
        bankAccountsLoaded = bankAccountsLoaded,
        currenciesLoaded = currencyAssetsLoaded,
    )
    // 用 MutableState 对象而不是捕获的 Boolean，保证同一帧连续点击时也能同步拦住第二个保存/移除请求。
    val busyState = remember { mutableStateOf(false) }
    val busy by busyState
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    // 删除成功时 Room 会先把账户从 bankAccounts 移除，编辑页 body 可能先被替换。
    // 协程放在外层 screen 的 scope 里，避免 onDone() 随编辑页一起被取消。
    val finishing = phase == BankAccountEditPhase.MISSING && busy

    BackHandler(enabled = busy) { }
    DisposableEffect(Unit) {
        onDispose { onBackBlockedChange(false) }
    }

    fun save(account: BankAccount, balance: Double, balanceChanged: Boolean) {
        if (busyState.value) return
        busyState.value = true
        // 同步通知顶栏，避免 LaunchedEffect 晚一帧导致保存/移除期间仍能点返回。
        onBackBlockedChange(true)
        error = null
        scope.launch {
            try {
                viewModel.saveBankAccount(account, balance, balanceChanged)
                onDone()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = "无法保存银行卡，请重试"
            } finally {
                busyState.value = false
                onBackBlockedChange(false)
            }
        }
    }

    fun remove(id: Long) {
        if (busyState.value) return
        busyState.value = true
        onBackBlockedChange(true)
        error = null
        scope.launch {
            try {
                viewModel.deleteBankAccount(id)
                onDone()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = "无法移除银行卡，请重试"
            } finally {
                busyState.value = false
                onBackBlockedChange(false)
            }
        }
    }

    when {
        phase == BankAccountEditPhase.LOADING || finishing ->
            Box(Modifier.fillMaxSize()) { CircularProgressIndicator(Modifier.padding(32.dp)) }
        phase == BankAccountEditPhase.MISSING ->
            Text("这张银行卡已不存在", Modifier.padding(LiquidSpace.PagePadding))
        else -> {
            val existing = if (phase == BankAccountEditPhase.EDIT) original else null
            key(existing?.account?.id ?: 0L) {
                BankAccountEditor(
                    original = existing,
                    currencies = currencies,
                    busy = busy,
                    error = error,
                    onClearError = { error = null },
                    onSave = ::save,
                    onDelete = ::remove,
                )
            }
        }
    }
}

@Composable
internal fun BankAccountEditor(
    original: BankAccountBalance?,
    currencies: List<CurrencyAsset>,
    busy: Boolean,
    error: String?,
    onClearError: () -> Unit,
    onSave: (BankAccount, Double, Boolean) -> Unit,
    onDelete: (Long) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(original?.account?.name.orEmpty()) }
    var bank by rememberSaveable { mutableStateOf(original?.account?.bankName.orEmpty()) }
    var lastFour by rememberSaveable { mutableStateOf(original?.account?.lastFour.orEmpty()) }
    var currency by rememberSaveable {
        mutableStateOf(original?.account?.currency ?: currencies.firstOrNull { it.isDefault }?.code ?: "CNY")
    }
    var balance by rememberSaveable {
        mutableStateOf(original?.balance?.let { BigDecimal.valueOf(it).setScale(2, RoundingMode.HALF_UP).toPlainString() }.orEmpty())
    }
    // 只有用户真正改过余额才按输入值重算期初；只改名/银行/尾号时保留原 exact 余额和 openingBalance。
    var balanceEdited by rememberSaveable { mutableStateOf(false) }
    var currencyMenu by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val parsed = balance.trim().toDoubleOrNull()?.takeIf { it.isFinite() }
    val canSave = !busy && name.isNotBlank() && parsed != null && (lastFour.isEmpty() || lastFour.length == 4)
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    // 移除失败时 outer busy 会从 true 落回 false，此时收起确认框并展示错误。
    LaunchedEffect(busy) { if (!busy) deleting = false }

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
                OutlinedTextField(
                    balance,
                    { balance = it.take(24); balanceEdited = true },
                    Modifier.fillMaxWidth().testTag("bank-account-balance"),
                    label = { Text("当前余额") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                )
                Text("只需填写账户名称和余额，无需提供完整卡号或密码。", style = LiquidType.Caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            enabled = canSave,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            onClick = {
                val account = BankAccount(
                    original?.account?.id ?: 0,
                    name.trim(),
                    bank.trim(),
                    lastFour,
                    currency,
                    0.0,
                    exportKey = original?.account?.exportKey ?: java.util.UUID.randomUUID().toString(),
                )
                val balanceChanged = original == null || balanceEdited
                val balanceToSave = if (balanceChanged) checkNotNull(parsed) else original!!.balance
                onClearError()
                onSave(account, balanceToSave, balanceChanged)
            },
        ) { Text("保存") }
        if (original != null) OutlinedButton(
            enabled = !busy,
            onClick = { onClearError(); deleting = true },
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
            onDelete(original.account.id)
        }) { Text("移除") } },
    )
}

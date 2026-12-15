package com.inkqilin.ledger.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.inkqilin.ledger.data.BankAccount
import com.inkqilin.ledger.data.BankAccountBalance
import com.inkqilin.ledger.data.BankAccountType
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
    var accountType by rememberSaveable { mutableStateOf(original?.account?.type ?: BankAccountType.DEBIT) }
    var lastFour by rememberSaveable { mutableStateOf(original?.account?.lastFour.orEmpty()) }
    var currency by rememberSaveable {
        mutableStateOf(original?.account?.currency ?: currencies.firstOrNull { it.isDefault }?.code ?: "CNY")
    }
    var balance by rememberSaveable {
        mutableStateOf(original?.balance?.let { BigDecimal.valueOf(it).setScale(2, RoundingMode.HALF_UP).toPlainString() }.orEmpty())
    }
    // 只有用户真正改过余额才按输入值重算期初；只改名/银行/尾号/类型时保留原 exact 余额和 openingBalance。
    var balanceEdited by rememberSaveable { mutableStateOf(false) }
    // 余额键盘使用草稿值：只有按“完成”或点遮罩提交出有效金额时才写回余额，取消/非法输入不影响原值。
    var showBalanceKeypad by remember { mutableStateOf(false) }
    var balanceDraft by remember { mutableStateOf("") }
    var balanceDraftDirty by remember { mutableStateOf(false) }
    var currencyMenu by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val parsed = balance.trim().toDoubleOrNull()?.takeIf { it.isFinite() }
    val canSave = !busy && name.isNotBlank() && parsed != null && (lastFour.isEmpty() || lastFour.length == 4)
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val currencySymbol = currencies.firstOrNull { it.code == currency }?.symbol
        ?: if (currency == "CNY") "¥" else currency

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
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("卡片类型", style = LiquidType.Caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    BankAccountType.entries.forEach { option ->
                        FilterChip(
                            selected = accountType == option,
                            onClick = { accountType = option },
                            label = { Text(bankAccountTypeLabel(option)) },
                            modifier = Modifier.testTag("bank-account-type-" + option.name.lowercase()),
                        )
                    }
                }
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
                // 余额只用应用内金额键盘：只读输入框 + 覆盖点击层，避免拉起系统输入法，也允许负数。
                Box(Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = balance,
                        onValueChange = {},
                        readOnly = true,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("当前余额") },
                        placeholder = { Text("点击用金额键盘输入") },
                        prefix = { Text(currencySymbol + " ") },
                        singleLine = true,
                    )
                    Box(
                        Modifier.matchParentSize().zIndex(1f)
                            .testTag("bank-account-balance")
                            .semantics { contentDescription = "当前余额 $balance，点击输入" }
                            .clickable(enabled = !busy) {
                                balanceDraft = balance
                                balanceDraftDirty = false
                                showBalanceKeypad = true
                            }
                    )
                }
                if (showBalanceKeypad) {
                    AmountKeypad(
                        value = balanceDraft,
                        onValueChange = {
                            balanceDraft = it
                            balanceDraftDirty = true
                        },
                        onEvaluate = {
                            // 未改动就不回写，避免“打开键盘直接完成”把展示用的两位小数写回、破坏 metadata-only 精度。
                            if (balanceDraftDirty) {
                                amountKeypadResult(balanceDraft, allowNegative = true)?.let { result ->
                                    val formatted = AmountExpressionEvaluator.formatForField(result)
                                    if (formatted != balance) {
                                        balance = formatted
                                        balanceEdited = true
                                    }
                                }
                            }
                        },
                        onDismiss = { showBalanceKeypad = false },
                        allowNegative = true,
                        currencySymbol = currencySymbol,
                    )
                }
                Text("余额支持负数（信用卡欠款可填负值）。只需填写账户名称和余额，无需提供完整卡号或密码。",
                    style = LiquidType.Caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            enabled = canSave,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            onClick = {
                val account = BankAccount(
                    id = original?.account?.id ?: 0,
                    name = name.trim(),
                    bankName = bank.trim(),
                    lastFour = lastFour,
                    currency = currency,
                    openingBalance = 0.0,
                    exportKey = original?.account?.exportKey ?: java.util.UUID.randomUUID().toString(),
                    type = accountType,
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

internal fun bankAccountTypeLabel(type: BankAccountType): String = when (type) {
    BankAccountType.DEBIT -> "储蓄卡"
    BankAccountType.CREDIT -> "信用卡"
}

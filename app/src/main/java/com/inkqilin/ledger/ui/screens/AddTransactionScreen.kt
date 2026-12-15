package com.inkqilin.ledger.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.inkqilin.ledger.data.*
import com.inkqilin.ledger.ui.RenQingViewModel
import com.inkqilin.ledger.ui.component.LiquidBackdrop
import com.inkqilin.ledger.ui.component.LiquidCard
import com.inkqilin.ledger.ui.component.LiquidMaterial
import com.inkqilin.ledger.ui.component.LiquidSize
import kotlinx.coroutines.launch
import com.inkqilin.ledger.ui.TransactionViewModel
import com.inkqilin.ledger.ui.motion.*
import com.inkqilin.ledger.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

internal val transactionEntryTypes = listOf(
    TransactionType.EXPENSE to "支出",
    TransactionType.INCOME to "收入",
    TransactionType.REPAYMENT to "还款",
)

internal val creditRepaymentCategory = Category(name = "信用卡还款", icon = "💳", type = TransactionType.REPAYMENT)

@Suppress("AssignedValueIsNeverRead")
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AddTransactionScreen(
    viewModel: TransactionViewModel,
    renQingViewModel: RenQingViewModel,
    initialCategory: String = "",
    initialType: TransactionType = TransactionType.EXPENSE,
    existingTransaction: Transaction? = null,
    onSaved: () -> Unit
) {
    var amount by remember(existingTransaction?.id) { mutableStateOf(existingTransaction?.amount?.toString() ?: "") }
    var note by remember(existingTransaction?.id) { mutableStateOf(existingTransaction?.note ?: "") }
    val startsAsTransfer = existingTransaction?.type == TransactionType.TRANSFER ||
        (existingTransaction == null && initialType == TransactionType.TRANSFER)
    var category by remember(existingTransaction?.id) {
        mutableStateOf(
            when {
                // 转账只使用内置分类，编辑已有转账时也归一化为「账户转账」。
                startsAsTransfer -> transferCategory.name
                existingTransaction != null -> existingTransaction.category
                else -> initialCategory.ifBlank { defaultCategoryFor(initialType) }
            }
        )
    }
    var type by remember(existingTransaction?.id) { mutableStateOf(existingTransaction?.type ?: initialType) }
    var date by remember(existingTransaction?.id) { mutableLongStateOf(existingTransaction?.date ?: System.currentTimeMillis()) }
    var syncToRenQing by remember { mutableStateOf(false) }
    var selectedContact by remember { mutableStateOf<RenQingContact?>(null) }
    var selectedCurrency by remember(existingTransaction?.id) { mutableStateOf(existingTransaction?.currency ?: "CNY") }
    val scope = rememberCoroutineScope()
    val bankAccounts by viewModel.bankAccounts.collectAsState()
    var accountId by remember(existingTransaction?.id) { mutableStateOf(existingTransaction?.bankAccountId) }
    var transferToAccountId by remember(existingTransaction?.id) {
        mutableStateOf(existingTransaction?.takeIf { it.type == TransactionType.TRANSFER }?.transferToAccountId)
    }
    var saving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }

    val allCategories by viewModel.allCategories.collectAsState(initial = emptyList())
    val isRepayment = type == TransactionType.REPAYMENT
    val isTransfer = type == TransactionType.TRANSFER
    val categories = entryCategoriesFor(type, allCategories)
    val canRepay = bankAccounts.any { it.account.id == accountId && it.account.type == BankAccountType.CREDIT && it.account.currency == selectedCurrency }
    val canTransfer = isTransfer && isValidTransfer(bankAccounts, selectedCurrency, accountId, transferToAccountId)
    val transferError = if (isTransfer) {
        transferValidationError(bankAccounts, selectedCurrency, accountId, transferToAccountId)
    } else {
        null
    }
    val renQingEnabled by renQingViewModel.renQingEnabled.collectAsState()
    val allContacts by renQingViewModel.allContacts.collectAsState()
    val multiCurrencyEnabled by viewModel.multiCurrencyEnabled.collectAsState()
    val allAssets by viewModel.allAssets.collectAsState()
    val currentAsset = allAssets.firstOrNull { it.code == selectedCurrency } ?: allAssets.firstOrNull()
    val recentNotes by viewModel.recentNotes.collectAsState()

    val incomeColorHex by viewModel.incomeColor.collectAsState()
    val expenseColorHex by viewModel.expenseColor.collectAsState()
    val incomeColor = Color(android.graphics.Color.parseColor(incomeColorHex))
    val expenseColor = Color(android.graphics.Color.parseColor(expenseColorHex))

    // Liquid Ink 2.0：明暗判定与 token（spec §1）。只影响视觉，不参与任何业务判断。
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    // 金额区展示文案：仅把当前输入换算成可读数字，保存/校验仍然完全走原有 onClick 内的解析逻辑。
    val amountPreview = AmountExpressionEvaluator.evaluate(amount)
    val amountDisplayText = if (amountPreview != null && amountPreview >= 0) {
        AmountExpressionEvaluator.formatInputDisplay(amount)
    } else {
        amount.ifBlank { "0" }
    }
    // 算式预览只在输入确实带运算符时出现，避免与上面的金额重复。
    val amountExpressionPreview = if (
        amount.isNotBlank() &&
        amount.any { it in "+-*/×÷−" } &&
        amountPreview != null
    ) {
        amount
    } else {
        ""
    }

    var showAddCategoryDialog by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showAmountKeypad by remember { mutableStateOf(false) }
    fun evaluateAmount() {
        AmountExpressionEvaluator.evaluate(amount)?.let { result ->
            if (result >= 0) amount = AmountExpressionEvaluator.formatForField(result)
        }
    }

    // 「还款/转账」主类型默认落在还款：沿用原有还款账户/分类/币种联动。
    fun selectRepayment() {
        type = TransactionType.REPAYMENT
        category = creditRepaymentCategory.name
        transferToAccountId = null
        val selectedCredit = bankAccounts.firstOrNull {
            it.account.id == accountId && it.account.type == BankAccountType.CREDIT
        }
        accountId = selectedCredit?.account?.id
        selectedCredit?.let { selectedCurrency = it.account.currency }
    }

    fun selectTransfer() {
        type = TransactionType.TRANSFER
        category = transferCategory.name
        transferToAccountId = null
        // 币种跟随转出账户（即使是已有账户或凭证）；转账不显示币种选择器。
        val source = bankAccounts.firstOrNull { it.account.id == accountId }
        if (source != null) selectedCurrency = source.account.currency
    }

    fun selectTransferSource(id: Long?) {
        val source = bankAccounts.firstOrNull { it.account.id == id }
        val newCurrency = currencyAfterSourceSelection(selectedCurrency, source)
        accountId = id
        selectedCurrency = newCurrency
        transferToAccountId = destinationAfterSourceChange(id, transferToAccountId, bankAccounts, newCurrency)
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = date)
        AppleDatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            state = datePickerState,
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { date = it }
                    showDatePicker = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("取消") }
            }
        )
    }

    if (showAddCategoryDialog) {
        CategoryEditDialog(
            category = Category(name = "", icon = "", type = type),
            onDismiss = { showAddCategoryDialog = false },
            onConfirm = { newCategory ->
                viewModel.addCategory(newCategory.name, newCategory.icon, newCategory.type, newCategory.color)
                category = newCategory.name
                showAddCategoryDialog = false
            }
        )
    }

    val navBarBottom = WindowInsets.navigationBars.asPaddingValues()
        .calculateBottomPadding()
        .coerceAtLeast(16.dp)
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            // 避免保存按钮被三键导航栏遮挡
            contentPadding = PaddingValues(bottom = navBarBottom + 32.dp)
        ) {
            item {
                // 支出 / 收入 / 还款/转账 分段控件：LiquidCard(Sm) 作外框，内部等分可点区域
                LiquidCard(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = LiquidSpace.PagePadding),
                    material = LiquidMaterial.Glass,
                    size = LiquidSize.Sm,
                    contentPadding = 4.dp,
                    isDark = isDark
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            transactionPrimaryTypes.forEach { (t, label) ->
                                val selected = if (t == TransactionType.REPAYMENT) isRepaymentOrTransfer(type) else type == t
                                // 收支色沿用用户在设置里自定义的颜色（viewModel.incomeColor / expenseColor），不用 palette 固定色
                                val accentColor = when (t) {
                                    TransactionType.EXPENSE -> expenseColor
                                    TransactionType.INCOME -> incomeColor
                                    TransactionType.REPAYMENT, TransactionType.TRANSFER -> palette.brand
                                }
                                Box(
                                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                                        .background(if (selected) accentColor.copy(alpha = 0.14f) else Color.Transparent)
                                        .clickable {
                                            if (!selected) {
                                                when (t) {
                                                    // 「还款/转账」入口默认选中还款。
                                                    TransactionType.REPAYMENT -> selectRepayment()
                                                    TransactionType.TRANSFER -> selectTransfer()
                                                    else -> {
                                                        type = t
                                                        category = ""
                                                        transferToAccountId = null
                                                    }
                                                }
                                            }
                                        }.padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        color = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        style = LiquidType.ListTitle
                                    )
                                }
                            }
                        }
                        if (isRepaymentOrTransfer(type)) {
                            // 次级选择：还款 / 转账。仅在「还款/转账」主类型下出现。
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                repaymentTransferTypes.forEach { (t, label) ->
                                    val selected = type == t
                                    Box(
                                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                            .background(
                                                if (selected) palette.brand.copy(alpha = 0.18f)
                                                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)
                                            )
                                            .clickable {
                                                if (!selected) {
                                                    if (t == TransactionType.REPAYMENT) selectRepayment() else selectTransfer()
                                                }
                                            }.padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            color = if (selected) palette.brand else MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            style = LiquidType.Chip
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(24.dp))
                LiquidCard(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = LiquidSpace.PagePadding),
                    material = LiquidMaterial.Glass,
                    size = LiquidSize.Md,
                    isDark = isDark
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                            Text(
                                text = "金额",
                                style = LiquidType.Caption,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "${currentAsset?.symbol ?: "¥"} $amountDisplayText",
                                style = LiquidType.DisplayL.tabularNumbers(),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = amountExpressionPreview,
                                style = LiquidType.Caption.tabularNumbers(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        // 透明点击层：保持原来「点金额区唤起键盘」的行为
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .zIndex(1f)
                                .clickable { showAmountKeypad = true }
                        )
                    }
                    if (showAmountKeypad) {
                        AmountKeypad(
                            value = amount,
                            onValueChange = { amount = it },
                            onEvaluate = ::evaluateAmount,
                            onDismiss = { showAmountKeypad = false }
                        )
                    }
                }
            }

            if (isTransfer) {
                item(key = "transfer_accounts") {
                    Column(
                        modifier = Modifier.fillMaxWidth()
                            .padding(horizontal = LiquidSpace.PagePadding, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        BankAccountPicker(
                            bankAccounts, selectedCurrency, accountId, false,
                            transferSlot = TransferAccountSlot.SOURCE,
                            onSelect = { id -> selectTransferSource(id) },
                        )
                        BankAccountPicker(
                            bankAccounts, selectedCurrency, transferToAccountId, false,
                            transferSlot = TransferAccountSlot.DESTINATION,
                            transferSourceId = accountId,
                            enabled = accountId != null,
                            onSelect = { id -> transferToAccountId = id },
                        )
                        transferError?.let { hint ->
                            Text(
                                text = hint,
                                style = LiquidType.Caption,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                    }
                }
            } else if (bankAccounts.isNotEmpty() || accountId != null || isRepayment) item(key = "payment_account") {
                BankAccountPicker(
                    bankAccounts, selectedCurrency, accountId, type == TransactionType.INCOME,
                    Modifier.padding(horizontal = LiquidSpace.PagePadding, vertical = 8.dp),
                    repayment = isRepayment,
                ) { id ->
                    accountId = id
                    if (isRepayment) bankAccounts.firstOrNull { it.account.id == id }?.let {
                        selectedCurrency = it.account.currency
                    }
                }
            }

            // 日期字段行：LiquidCard(Sm) 内的 Row，右侧仍是原来的 AssistChip
            item {
                Spacer(modifier = Modifier.height(12.dp))
                LiquidCard(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = LiquidSpace.PagePadding),
                    material = LiquidMaterial.Glass,
                    size = LiquidSize.Sm,
                    isDark = isDark
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "日期",
                            style = LiquidType.ListTitle,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                        AssistChip(
                            onClick = { showDatePicker = true },
                            label = { Text(sdf.format(Date(date)), style = LiquidType.ListTitle) },
                            leadingIcon = { Icon(Icons.Default.DateRange, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            shape = RoundedCornerShape(10.dp),
                            border = null
                        )
                    }
                }
            }

            // 还款/转账的币种由所选账户决定，不显示币种选择器（多币种关闭时同样允许）。
            if (!isRepayment && !isTransfer && (multiCurrencyEnabled || selectedCurrency != "CNY") && allAssets.size > 1) {
                item {
                    Spacer(modifier = Modifier.height(12.dp))
                    // 币种字段行：LiquidCard(Sm) 内的 Row + 原 FilterChip 列表
                    LiquidCard(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = LiquidSpace.PagePadding),
                        material = LiquidMaterial.Glass,
                        size = LiquidSize.Sm,
                        isDark = isDark
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "选择币种",
                                style = LiquidType.ListTitle,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${currentAsset?.symbol ?: "¥"} ${currentAsset?.code ?: selectedCurrency}",
                                style = LiquidType.Caption,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(allAssets) { asset ->
                                val selected = selectedCurrency == asset.code
                                val assetColor = try {
                                    Color(android.graphics.Color.parseColor(asset.cardColor))
                                } catch (_: Exception) {
                                    MaterialTheme.colorScheme.primary
                                }
                                FilterChip(
                                    selected = selected,
                                    onClick = { selectedCurrency = asset.code },
                                    label = { Text("${asset.symbol} ${asset.code}") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = assetColor.copy(alpha = 0.15f),
                                        selectedLabelColor = assetColor
                                    )
                                )
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(16.dp))
                LiquidCard(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = LiquidSpace.PagePadding),
                    material = LiquidMaterial.Glass,
                    size = LiquidSize.Sm,
                    isDark = isDark
                ) {
                    if (recentNotes.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "常用备注",
                                style = LiquidType.Caption,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            IconButton(
                                onClick = { viewModel.clearRecentNotes() },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "清空",
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        FlowRow(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            recentNotes.forEach { recentNote ->
                                SuggestionChip(
                                    onClick = {
                                        note = recentNote
                                        if (category.isEmpty()) {
                                            scope.launch {
                                                val matched = viewModel.matchCategoryByKeyword(recentNote)
                                                if (matched != null && categories.any { it.name == matched }) {
                                                    category = matched
                                                }
                                            }
                                        }
                                    },
                                    label = { Text(recentNote, style = MaterialTheme.typography.bodySmall) },
                                    shape = RoundedCornerShape(10.dp),
                                    border = null
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    // 备注输入框：保留 OutlinedTextField，只把容器与指示线改成透明（无边框风格）
                    OutlinedTextField(
                        value = note, onValueChange = { newNote ->
                            note = newNote
                            if (newNote.isNotBlank() && category.isEmpty()) {
                                scope.launch {
                                    val matched = viewModel.matchCategoryByKeyword(newNote)
                                    if (matched != null && categories.any { it.name == matched }) {
                                        category = matched
                                    }
                                }
                            }
                        },
                        label = { Text("备注（可选）") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(LiquidRadius.Xs),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            disabledBorderColor = Color.Transparent,
                            errorBorderColor = Color.Transparent
                        )
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = LiquidSpace.PagePadding),
                    horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "选择分类",
                        style = LiquidType.ListTitle,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!isRepayment && !isTransfer) TextButton(onClick = { showAddCategoryDialog = true }) {
                        Text("+ 新增", style = LiquidType.Chip, color = palette.brand)
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            val chunkedCategories = categories.chunked(3)
            chunkedCategories.forEach { rowCategories ->
                item {
                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = LiquidSpace.PagePadding, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowCategories.forEach { cat ->
                            CategoryChip(cat.name, cat.icon, category == cat.name) { category = cat.name }
                        }
                        repeat(3 - rowCategories.size) { Spacer(modifier = Modifier.weight(1f)) }
                    }
                }
            }

            if (renQingEnabled && !isRepayment && !isTransfer) {
                item {
                    Spacer(modifier = Modifier.height(12.dp))
                    // 人情字段行：LiquidCard(Sm) 内的 Row，右侧仍是原来的 Checkbox
                    LiquidCard(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = LiquidSpace.PagePadding),
                        material = LiquidMaterial.Glass,
                        size = LiquidSize.Sm,
                        isDark = isDark
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "同步添加到人情账本",
                                style = LiquidType.ListTitle,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Checkbox(checked = syncToRenQing, onCheckedChange = {
                                syncToRenQing = it
                                if (!it) selectedContact = null
                            })
                        }
                        if (syncToRenQing) {
                            Spacer(modifier = Modifier.height(8.dp))
                            var contactMenuExpanded by remember { mutableStateOf(false) }
                            Box(modifier = Modifier.fillMaxWidth()) {
                                OutlinedTextField(
                                    value = selectedContact?.name ?: "",
                                    onValueChange = {},
                                    modifier = Modifier.fillMaxWidth().clickable { contactMenuExpanded = true },
                                    label = { Text("选择联系人") },
                                    readOnly = true,
                                    shape = RoundedCornerShape(LiquidRadius.Xs),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = Color.Transparent,
                                        unfocusedBorderColor = Color.Transparent,
                                        disabledBorderColor = Color.Transparent,
                                        errorBorderColor = Color.Transparent
                                    ),
                                    trailingIcon = {
                                        IconButton(onClick = { contactMenuExpanded = true }) {
                                            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                                        }
                                    }
                                )
                                DropdownMenu(
                                    expanded = contactMenuExpanded,
                                    onDismissRequest = { contactMenuExpanded = false },
                                    modifier = Modifier.fillMaxWidth(0.85f)
                                ) {
                                    allContacts.forEach { contact ->
                                        DropdownMenuItem(
                                            text = {
                                                Column {
                                                    Text(contact.name, fontWeight = FontWeight.Medium)
                                                    Text(contact.relationship.label, style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            },
                                            onClick = {
                                                selectedContact = contact
                                                contactMenuExpanded = false
                                            }
                                        )
                                    }
                                    if (allContacts.isEmpty()) {
                                        DropdownMenuItem(
                                            text = { Text("暂无联系人，请先添加", color = MaterialTheme.colorScheme.onSurfaceVariant) },
                                            onClick = { contactMenuExpanded = false }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(24.dp))
                val saveInteractionSource = remember { MutableInteractionSource() }
                // 品牌实色药丸：52dp 高 / 26dp 圆角；Shape remember 缓存，文字用 palette.onBrand
                val saveShape = remember { RoundedCornerShape(26.dp) }
                saveError?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = LiquidSpace.PagePadding)) }
                Button(
                    enabled = !saving && when {
                        isRepayment -> canRepay
                        isTransfer -> canTransfer
                        else -> true
                    },
                    onClick = {
                        val amountDouble = AmountExpressionEvaluator.evaluate(amount) ?: 0.0
                        // 保存前再做一次转账校验：转入账户必填、与转出不同且同币种。
                        val currentTransferError = if (isTransfer) {
                            transferValidationError(bankAccounts, selectedCurrency, accountId, transferToAccountId)
                        } else {
                            null
                        }
                        if (currentTransferError != null) {
                            saveError = currentTransferError
                        } else if (amountDouble > 0 && category.isNotEmpty()) {
                            val savedCategory = if (isTransfer) transferCategory.name else category
                            val savedDestination = if (isTransfer) transferToAccountId else null
                            val savedTransaction = existingTransaction?.copy(
                                amount = amountDouble, category = savedCategory, note = note,
                                date = date, type = type, currency = selectedCurrency, bankAccountId = accountId,
                                transferToAccountId = savedDestination
                            ) ?: Transaction(
                                amount = amountDouble, category = savedCategory, note = note,
                                date = date, type = type, currency = selectedCurrency, bankAccountId = accountId,
                                transferToAccountId = savedDestination
                            )
                            saving = true
                            saveError = null
                            scope.launch {
                                try {
                                    viewModel.saveManualTransaction(savedTransaction, editing = existingTransaction != null)
                                    if (note.isNotBlank()) {
                                        viewModel.addRecentNote(note)
                                    }
                                    if (!isRepayment && !isTransfer && syncToRenQing && existingTransaction == null) {
                                        renQingViewModel.addRenQingEventFromTransaction(
                                            amountDouble, type, category, note, date,
                                            contactId = selectedContact?.id ?: 0,
                                            contactName = selectedContact?.name ?: ""
                                        )
                                    }
                                    onSaved()
                                } catch (e: kotlinx.coroutines.CancellationException) {
                                    throw e
                                } catch (e: IllegalArgumentException) {
                                    saveError = e.message ?: "支付账户无效"
                                } catch (_: Exception) {
                                        saveError = "无法保存账单，请重试"
                                } finally {
                                    saving = false
                                }
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = LiquidSpace.PagePadding)
                        .height(52.dp)
                        .clip(saveShape)
                        .background(palette.brand)
                        .pressScale(saveInteractionSource), // iOS-style interactive feedback
                    shape = saveShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Transparent,
                        contentColor = palette.onBrand,
                        disabledContainerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    interactionSource = saveInteractionSource,
                    elevation = null
                ) {
                    // 文字颜色沿用 Button 的 contentColor（白色 / 禁用态 onSurfaceVariant）
                    Text(
                        text = if (existingTransaction == null) "保存" else "保存修改",
                        style = LiquidType.BarTitle
                    )
                }
            }
        }
    }
}

@Composable
private fun RowScope.CategoryChip(cat: String, icon: String, selected: Boolean, onClick: () -> Unit) {
    val chipInteractionSource = remember { MutableInteractionSource() }
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.05f else 1f,
        animationSpec = MotionSprings.interactive(), // iOS-like bouncy selection
        label = "catScale"
    )
    val iconAlpha by animateFloatAsState(
        targetValue = if (selected) 1f else 0.7f,
        animationSpec = MotionSprings.interactive(),
        label = "catAlpha"
    )
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val accentColor = palette.brand
    val unselectedContainer = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
    val unselectedLabel = MaterialTheme.colorScheme.onSurfaceVariant

    // 恢复原版的方形整块样式：占满三等分宽度、上下 12dp 内边距，点击区域明显大于圆形方案。
    // 只替换配色为 Liquid token：选中 = 品牌色 16% 底 + 1.5dp 品牌色描边，未选中 = onSurface 6% 底。
    val chipShape = remember { RoundedCornerShape(LiquidRadius.Sm) }
    Column(
        modifier = Modifier
            .weight(1f)
            .scale(scale)
            .pressScale(chipInteractionSource)
            .clip(chipShape)
            .background(if (selected) accentColor.copy(alpha = 0.16f) else unselectedContainer)
            .then(if (selected) Modifier.border(1.5.dp, accentColor, chipShape) else Modifier)
            .clickable(
                interactionSource = chipInteractionSource,
                indication = null
            ) { onClick() }
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = icon,
            fontSize = 24.sp,
            modifier = Modifier.alpha(iconAlpha)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = cat,
            style = LiquidType.Chip,
            color = if (selected) accentColor else unselectedLabel,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun AddTransactionScreenPreview() {
    InkQilinLedgerTheme {
        val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
        val palette = LiquidColors.of(isDark)
        Box(modifier = Modifier.fillMaxSize()) {
            LiquidBackdrop(isDark = isDark)
            Column(modifier = Modifier.fillMaxSize().padding(vertical = 12.dp)) {
                Text(
                    text = "记一笔",
                    style = LiquidType.ScreenTitle,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = LiquidSpace.PagePadding, vertical = 8.dp)
                )
                LiquidCard(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = LiquidSpace.PagePadding),
                    material = LiquidMaterial.Glass,
                    size = LiquidSize.Sm,
                    isDark = isDark
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                                .background(palette.expense.copy(alpha = 0.14f)).padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("支出", color = palette.expense, fontWeight = FontWeight.SemiBold, style = LiquidType.ListTitle)
                        }
                        Box(
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("收入", color = MaterialTheme.colorScheme.onSurfaceVariant, style = LiquidType.ListTitle)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                LiquidCard(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = LiquidSpace.PagePadding),
                    material = LiquidMaterial.Glass,
                    size = LiquidSize.Md,
                    isDark = isDark
                ) {
                    Text("金额", style = LiquidType.Caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "¥ 126.00",
                        style = LiquidType.DisplayL.tabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "86 + 40",
                        style = LiquidType.Caption.tabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                LiquidCard(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = LiquidSpace.PagePadding),
                    material = LiquidMaterial.Glass,
                    size = LiquidSize.Sm,
                    isDark = isDark
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("日期", style = LiquidType.ListTitle, color = MaterialTheme.colorScheme.onSurface)
                        AssistChip(
                            onClick = {},
                            label = { Text("2024-05-11", style = LiquidType.ListTitle) },
                            leadingIcon = { Icon(Icons.Default.DateRange, null, modifier = Modifier.size(18.dp)) },
                            shape = RoundedCornerShape(10.dp),
                            border = null
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = LiquidSpace.PagePadding),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("选择分类", style = LiquidType.ListTitle, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                    TextButton(onClick = {}) { Text("+ 新增", style = LiquidType.Chip, color = palette.brand) }
                }
                Spacer(modifier = Modifier.height(12.dp))
                val cats = listOf("餐饮" to "🍜", "交通" to "🚌", "购物" to "🛒")
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = LiquidSpace.PagePadding),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    cats.forEachIndexed { i, (name, icon) ->
                        val selected = i == 0
                        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .clip(RoundedCornerShape(LiquidRadius.Sm))
                                    .background(
                                        if (selected) palette.brand.copy(alpha = 0.16f)
                                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                                    )
                                    .then(if (selected) Modifier.border(1.5.dp, palette.brand, RoundedCornerShape(LiquidRadius.Sm)) else Modifier),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(icon, fontSize = 22.sp)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = name,
                                style = LiquidType.Chip,
                                color = if (selected) palette.brand else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                LiquidCard(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = LiquidSpace.PagePadding),
                    material = LiquidMaterial.Glass,
                    size = LiquidSize.Sm,
                    isDark = isDark
                ) {
                    OutlinedTextField(
                        value = "午餐",
                        onValueChange = {},
                        label = { Text("备注（可选）") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(LiquidRadius.Xs),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent
                        )
                    )
                }
                Spacer(modifier = Modifier.height(24.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = LiquidSpace.PagePadding)
                        .height(52.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .background(palette.brand),
                    contentAlignment = Alignment.Center
                ) {
                    Text("保存", style = LiquidType.BarTitle, color = palette.onBrand)
                }
            }
        }
    }
}

package com.inkqilin.ledger.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.ripple.rememberRipple
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import com.inkqilin.ledger.data.BankAccountType
import com.inkqilin.ledger.data.CurrencyAsset
import com.inkqilin.ledger.data.Transaction
import com.inkqilin.ledger.data.TransactionType
import com.inkqilin.ledger.ui.TransactionViewModel
import com.inkqilin.ledger.ui.motion.*
import com.inkqilin.ledger.ui.theme.*
import com.inkqilin.ledger.util.AppMode
import androidx.core.graphics.toColorInt
import java.text.SimpleDateFormat
import java.util.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditTransactionDialog(
    transaction: Transaction,
    viewModel: TransactionViewModel,
    onDismiss: () -> Unit,
    onConfirm: (Transaction) -> Unit
) {
    val bankAccounts by viewModel.bankAccounts.collectAsState()
    var bankAccountId by remember(transaction.id) { mutableStateOf(transaction.bankAccountId) }
    var amount by remember { mutableStateOf(transaction.amount.toString()) }
    var note by remember { mutableStateOf(transaction.note) }
    var type by remember { mutableStateOf(transaction.type) }
    var category by remember { mutableStateOf(transaction.category) }
    var date by remember { mutableLongStateOf(transaction.date) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showAmountKeypad by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var categoryMatchJob by remember { mutableStateOf<Job?>(null) }
    fun evaluateAmount() {
        AmountExpressionEvaluator.evaluate(amount)?.let { result ->
            if (result >= 0) amount = AmountExpressionEvaluator.formatForField(result)
        }
    }
    
    val allCategories by viewModel.allCategories.collectAsState(initial = emptyList())
    val allAssets by viewModel.allAssets.collectAsState()
    val currencySymbol = allAssets.firstOrNull { it.code == transaction.currency }?.symbol ?: "¥"
    val isRepayment = type == TransactionType.REPAYMENT
    val categories = if (isRepayment) listOf(creditRepaymentCategory) else allCategories.filter { it.type == type }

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

    AppleAlertDialog(
        onDismissRequest = onDismiss,
        title = "编辑账单",
        content = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    transactionEntryTypes.forEach { (entryType, label) ->
                        FilterChip(
                            selected = type == entryType,
                            onClick = {
                                if (type != entryType) {
                                    type = entryType
                                    category = if (entryType == TransactionType.REPAYMENT) creditRepaymentCategory.name
                                        else allCategories.firstOrNull { it.type == entryType }?.name.orEmpty()
                                }
                            },
                            label = { Text(label) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Text("账单分类", style = MaterialTheme.typography.labelMedium)
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(categories) { cat ->
                        val selected = category == cat.name
                        InputChip(
                            selected = selected,
                            onClick = { category = cat.name },
                            label = { Text(cat.name) },
                            leadingIcon = { Text(cat.icon) }
                        )
                    }
                }

                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        label = { Text("账单金额") },
                        prefix = { Text("$currencySymbol ") },
                        readOnly = true,
                        modifier = Modifier.fillMaxWidth()
                    )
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

                OutlinedTextField(
                    value = note,
                    onValueChange = { newNote ->
                        note = newNote
                        categoryMatchJob?.cancel()
                        if (newNote.isNotBlank()) {
                            categoryMatchJob = scope.launch {
                                val matched = viewModel.matchCategoryByKeyword(newNote)
                                if (matched != null && categories.any { it.name == matched }) {
                                    category = matched
                                }
                            }
                        }
                    },
                    label = { Text("账单备注") },
                    modifier = Modifier.fillMaxWidth()
                )

                if (bankAccounts.isNotEmpty() || bankAccountId != null || isRepayment) {
                    BankAccountPicker(
                        bankAccounts.filter { it.account.currency == transaction.currency },
                        transaction.currency, bankAccountId, type == TransactionType.INCOME,
                        repayment = isRepayment,
                    ) { bankAccountId = it }
                }
                val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                OutlinedCard(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("账单时间", style = MaterialTheme.typography.bodyMedium)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(sdf.format(Date(date)), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(Icons.Default.DateRange, contentDescription = null, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        },
        buttons = listOf(
            AppleDialogButton("取消", AppleDialogButtonStyle.CANCEL, onDismiss),
            AppleDialogButton("确认修改", AppleDialogButtonStyle.DEFAULT) {
                val amountDouble = AmountExpressionEvaluator.evaluate(amount) ?: 0.0
                val validAccount = !isRepayment || bankAccounts.any {
                    it.account.id == bankAccountId && it.account.type == BankAccountType.CREDIT &&
                        it.account.currency == transaction.currency
                }
                if (amountDouble > 0 && category.isNotEmpty() && validAccount) {
                    onConfirm(transaction.copy(
                        amount = amountDouble,
                        note = note,
                        type = type,
                        category = category,
                        date = date,
                        bankAccountId = bankAccountId
                    ))
                }
            }
        )
    )
}


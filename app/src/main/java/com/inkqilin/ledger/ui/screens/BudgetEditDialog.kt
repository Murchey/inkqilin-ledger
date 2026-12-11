package com.inkqilin.ledger.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 本月预算编辑对话框。
 *
 * - 保存：校验通过后回调 [onSave]，由调用方写入现有的 monthly_budget DataStore 键；
 * - 取消 / 点遮罩 / 返回：只回调 [onDismiss]，不写任何数据；
 * - 清除：仅在已有预算时出现，回调 [onClear] 写 0.0（沿用旧版“0 = 未设置”约定）。
 *
 * 金额口径由调用方传入 [monthLabel] / [currencyCode] 明确展示，不在对话框内做换算。
 */
@Composable
internal fun BudgetEditDialog(
    monthLabel: String,
    currencySymbol: String,
    currencyCode: String,
    currentBudget: Double,
    onDismiss: () -> Unit,
    onSave: (Double) -> Unit,
    onClear: () -> Unit
) {
    // 不在输入中实时回填 currentBudget：对话框打开期间 DataStore 若晚到，不能吞掉用户已输入的内容。
    var amountText by remember { mutableStateOf(FormatBudgetInput(currentBudget)) }
    var error by remember { mutableStateOf<String?>(null) }
    val hasBudget = currentBudget.isFinite() && currentBudget > 0.0

    AppleAlertDialog(
        onDismissRequest = onDismiss,
        title = if (hasBudget) "编辑本月预算" else "设置本月预算",
        message = "$monthLabel · $currencyCode（默认资产币种）。预算只统计本月该币种支出，不与其他月份或币种混算。",
        content = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = SanitizeBudgetInput(it)
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("预算金额（$currencySymbol）") },
                    placeholder = { Text("0.00") },
                    singleLine = true,
                    isError = error != null,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done
                    ),
                    supportingText = {
                        Text(
                            text = error ?: "最多两位小数；0 表示不设预算",
                            fontSize = 11.sp
                        )
                    }
                )
                if (hasBudget) {
                    Spacer(modifier = Modifier.height(2.dp))
                    TextButton(onClick = onClear) {
                        Text(
                            text = "清除本月预算",
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        },
        buttons = listOf(
            AppleDialogButton("取消", AppleDialogButtonStyle.CANCEL, onDismiss),
            AppleDialogButton("保存", AppleDialogButtonStyle.DEFAULT) {
                val result = ValidateBudgetInput(amountText)
                val amount = result.amount
                if (amount == null) {
                    error = result.error ?: "请输入有效金额"
                } else {
                    onSave(amount)
                }
            }
        )
    )
}

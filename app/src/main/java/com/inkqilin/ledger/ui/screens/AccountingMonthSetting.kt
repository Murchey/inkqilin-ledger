package com.inkqilin.ledger.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.inkqilin.ledger.ui.TransactionViewModel

@Composable
internal fun AccountingMonthSetting(viewModel: TransactionViewModel) {
    val day by viewModel.monthStartDay.collectAsState()
    var draft by remember { mutableStateOf<String?>(null) }
    ListItem(
        headlineContent = { Text("记账月起始日", style = MaterialTheme.typography.titleMedium) },
        supportingContent = { Text("每月 "+day+" 日") },
        colors = settingsListItemColors(),
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).settingsRowClickable { draft = day.toString() },
    )
    draft?.let { text ->
        val selected = text.toIntOrNull()?.takeIf { it in 1..31 }
        AlertDialog(
            onDismissRequest = { draft = null },
            title = { Text("记账月起始日") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("输入 1 至 31。月份没有该日期时，以当月最后一天为起始日。")
                    OutlinedTextField(text, { draft = it }, label = { Text("每月第几日") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                }
            },
            confirmButton = { TextButton(enabled = selected != null, onClick = {
                selected?.let(viewModel::setMonthStartDay)
                draft = null
            }) { Text("确定") } },
            dismissButton = { TextButton(onClick = { draft = null }) { Text("取消") } },
        )
    }
}

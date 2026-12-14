package com.inkqilin.ledger.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.inkqilin.ledger.ui.TransactionViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun NotificationAccountSettings(viewModel: TransactionViewModel) {
    val accounts by viewModel.bankAccounts.collectAsState()
    val routes by viewModel.notificationAccountRoutes.collectAsState()
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf(false) }
    fun choose(source: String, id: Long?) {
        expanded = null
        error = false
        scope.launch {
            try { viewModel.setNotificationAccount(source, id) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { error = true }
        }
    }
    Text("通知关联账户", modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.titleSmall)
    Text("仅影响之后识别的通知，不修改已有账单。", modifier = Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall)
    listOf("wechat" to "微信通知", "alipay" to "支付宝通知", "unionpay" to "云闪付通知", "other" to "其他通知").forEach { (source, title) ->
        val selected = accounts.firstOrNull { row -> row.account.id == routes.firstOrNull { it.source == source }?.accountId }
        Box {
            ListItem(headlineContent = { Text(title) },
                supportingContent = { Text(selected?.account?.name ?: "不关联账户") },
                trailingContent = { Text("选择") }, colors = settingsListItemColors(),
                modifier = Modifier.settingsRowClickable { expanded = source })
            DropdownMenu(expanded == source, { expanded = null }) {
                DropdownMenuItem(text = { Text("不关联账户") }, onClick = { choose(source, null) })
                accounts.filter { it.account.currency == "CNY" }.forEach { row ->
                    DropdownMenuItem(text = { Text(row.account.name + " · " + bankAccountSubtitle(row.account)) }, onClick = { choose(source, row.account.id) })
                }
            }
        }
    }
    if (error) Text("保存失败，请重新选择账户", color = MaterialTheme.colorScheme.error)
}

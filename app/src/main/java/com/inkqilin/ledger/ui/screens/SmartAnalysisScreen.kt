package com.inkqilin.ledger.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.inkqilin.ledger.service.AiAlert
import com.inkqilin.ledger.service.AiAnalysisResult
import com.inkqilin.ledger.ui.TransactionViewModel
import com.inkqilin.ledger.util.AiDataRange

@Composable
internal fun SmartAnalysisEntry(onClick: () -> Unit) {
    OutlinedCard(onClick = onClick, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        ListItem(headlineContent = { Text("智能分析", style = MaterialTheme.typography.titleMedium) }, supportingContent = { Text("查看收支汇总与消费提示") }, trailingContent = { Text("打开") })
    }
}

@Composable
internal fun SmartAnalysisScreen(viewModel: TransactionViewModel, onConfigure: () -> Unit) {
    val transactions by viewModel.allTransactions.collectAsState()
    val result by viewModel.aiAnalysisResult.collectAsState()
    val isLoading by viewModel.aiAnalysisLoading.collectAsState()
    val failed by viewModel.aiAnalysisFailed.collectAsState()
    val apiKey by viewModel.aiApiKey.collectAsState()
    val apiMode by viewModel.aiApiMode.collectAsState()
    val baseUrl by viewModel.aiBaseUrl.collectAsState()
    val model by viewModel.aiModel.collectAsState()
    var range by rememberSaveable { mutableStateOf(AiDataRange.THIS_MONTH_AND_LAST) }
    val day by viewModel.monthStartDay.collectAsState()
    val window = com.inkqilin.ledger.service.analysisWindow(range, day)
    val currentCount = remember(transactions, window) { transactions.count { it.date in window.currentStart until window.end && it.amount.isFinite() } }
    var confirmRequest by remember(range, window, apiKey, apiMode, baseUrl, model) { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("智能分析", style = MaterialTheme.typography.headlineSmall)
            Text("仅发送按币种归类的收入、支出、笔数和支出分类合计。不发送原始账单、备注、账户名称、联系人或图片。", style = MaterialTheme.typography.bodyMedium)
        }
        item {
            Card {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("分析范围", style = MaterialTheme.typography.titleMedium)
                    AiDataRange.entries.forEach { option ->
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            RadioButton(selected = range == option, onClick = { range = option }, enabled = !isLoading)
                            Text(option.label, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        item { Button(onClick = onConfigure, enabled = !isLoading, modifier = Modifier.fillMaxWidth()) { Text(if (apiKey.isBlank()) "配置分析 API" else "检查分析 API 配置") } }
        item {
            Button(onClick = { confirmRequest = true }, enabled = apiKey.isNotBlank() && model.isNotBlank() && !isLoading && currentCount > 0, modifier = Modifier.fillMaxWidth()) {
                Text(if (isLoading) "正在分析…" else "确认并分析")
            }
        }
        if (currentCount == 0) item { Text("所选当前周期没有账单，不会发起分析请求。") }
        if (apiKey.isBlank()) item { Text("请先配置 API Key。", color = MaterialTheme.colorScheme.error) }
        if (isLoading) item { TextButton(onClick = viewModel::cancelAiAnalysis) { Text("取消分析") } }
        if (failed) item { Text("本次分析失败。请检查 API 地址、模型和网络后重新分析。", color = MaterialTheme.colorScheme.error) }
        if (result != null) item { SmartAnalysisReport(result!!) }
    }

    if (confirmRequest) AlertDialog(
        onDismissRequest = { confirmRequest = false },
        title = { Text("发送收支汇总？") },
        text = { Text("将发送${range.label}范围内按币种汇总的收支金额、笔数和支出分类金额到 ${apiMode.label} 服务（$baseUrl，模型 $model）。当前周期有 $currentCount 笔账单。不会发送原始交易记录或备注。是否继续？") },
        confirmButton = { TextButton(onClick = { confirmRequest = false; viewModel.runAiAnalysis(range) }, enabled = !isLoading && currentCount > 0) { Text("发送并分析") } },
        dismissButton = { TextButton(onClick = { confirmRequest = false }) { Text("取消") } },
    )
}

@Composable
private fun SmartAnalysisReport(result: AiAnalysisResult) {
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("最近一次分析", style = MaterialTheme.typography.titleLarge)
            result.rangeLabel?.let { Text(it, style = MaterialTheme.typography.labelLarge) }
            result.generatedAt?.let { Text(java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date(it)), style = MaterialTheme.typography.bodySmall) }
            Text("${result.score} / 100 · ${result.scoreLabel}", style = MaterialTheme.typography.headlineSmall)
            Text(result.scoreExplanation, style = MaterialTheme.typography.bodyLarge)
            result.alerts.forEach { alert -> SmartAnalysisAlert(alert) }
            Text("由 AI 生成，仅供记账参考，请以实际记录为准。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SmartAnalysisAlert(alert: AiAlert) {
    HorizontalDivider()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(alert.title, style = MaterialTheme.typography.titleMedium)
        Text(alert.detail, style = MaterialTheme.typography.bodyMedium)
        if (alert.percent.isNotBlank()) Text(alert.percent, style = MaterialTheme.typography.labelLarge)
    }
}

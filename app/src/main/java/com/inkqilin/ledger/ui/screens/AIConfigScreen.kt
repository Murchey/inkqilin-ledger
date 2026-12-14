package com.inkqilin.ledger.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.inkqilin.ledger.service.AiApiMode
import com.inkqilin.ledger.service.AiApiProtocol
import com.inkqilin.ledger.ui.TransactionViewModel
import kotlinx.coroutines.launch
import java.io.IOException

private data class ApiProfile(val key: String, val url: String, val model: String, val mode: AiApiMode)

@Composable
internal fun AIConfigScreen(viewModel: TransactionViewModel, startWithOcr: Boolean = false) {
    var ocr by rememberSaveable { mutableStateOf(startWithOcr) }
    val analysisKey by viewModel.aiApiKey.collectAsState()
    val analysisUrl by viewModel.aiBaseUrl.collectAsState()
    val analysisModel by viewModel.aiModel.collectAsState()
    val analysisMode by viewModel.aiApiMode.collectAsState()
    val ocrKey by viewModel.ocrApiKey.collectAsState()
    val ocrUrl by viewModel.ocrBaseUrl.collectAsState()
    val ocrModel by viewModel.ocrModel.collectAsState()
    val ocrMode by viewModel.ocrApiMode.collectAsState()
    val analysis = ApiProfile(analysisKey, analysisUrl, analysisModel, analysisMode)
    val recognition = ApiProfile(ocrKey, ocrUrl, ocrModel, ocrMode)
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        TabRow(selectedTabIndex = if (ocr) 1 else 0) {
            Tab(selected = !ocr, enabled = !saving, onClick = { ocr = false }, text = { Text("收支分析") })
            Tab(selected = ocr, enabled = !saving, onClick = { ocr = true }, text = { Text("OCR 识别") })
        }
        key(ocr) {
            val saved = if (ocr) recognition else analysis
            var draft by remember(saved) { mutableStateOf(saved) }
            var message by remember { mutableStateOf<String?>(null) }
            var isError by remember { mutableStateOf(false) }
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(if (ocr) "选择支持图片输入的模型。识别时会发送所选图片。" else "运行分析时会发送选定范围的收支汇总。")
                ApiModeSelector(draft.mode) { draft = draft.copy(mode = it); message = null }
                OutlinedTextField(draft.url, { draft = draft.copy(url = it); message = null }, Modifier.fillMaxWidth(), enabled = !saving, singleLine = true, label = { Text("API 地址") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                OutlinedTextField(draft.model, { draft = draft.copy(model = it); message = null }, Modifier.fillMaxWidth(), enabled = !saving, singleLine = true, label = { Text("模型名称") })
                OutlinedTextField(draft.key, { draft = draft.copy(key = it); message = null }, Modifier.fillMaxWidth(), enabled = !saving, singleLine = true, label = { Text("API Key") }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                val other = if (ocr) analysis else recognition
                TextButton(enabled = !saving && other.key.isNotBlank(), onClick = { draft = other; message = null }) {
                    Text(if (ocr) "复制收支分析配置" else "复制 OCR 配置")
                }
                Button(enabled = !saving, onClick = {
                    saving = true
                    scope.launch {
                        try {
                            AiApiProtocol.endpoint(draft.url, draft.mode)
                            require(draft.model.isNotBlank()) { "请填写模型名称" }
                            viewModel.saveApiConfig(ocr, draft.key, draft.url, draft.model, draft.mode)
                            isError = false
                            message = "配置已保存"
                        } catch (e: IllegalArgumentException) {
                            isError = true
                            message = e.message ?: "配置无效"
                        } catch (_: IOException) {
                            isError = true
                            message = "无法保存配置，请重试"
                        } finally {
                            saving = false
                        }
                    }
                }) { Text("保存配置") }
                message?.let { Text(it, color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary) }
            }
        }
    }
}

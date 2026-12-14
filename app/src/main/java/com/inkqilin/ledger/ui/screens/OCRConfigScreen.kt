package com.inkqilin.ledger.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.inkqilin.ledger.ui.TransactionViewModel
import com.inkqilin.ledger.ui.component.LiquidCard
import com.inkqilin.ledger.ui.component.LiquidMaterial
import com.inkqilin.ledger.ui.component.LiquidSize
import com.inkqilin.ledger.ui.motion.pressScale
import com.inkqilin.ledger.ui.theme.LiquidColors
import com.inkqilin.ledger.ui.theme.LiquidPalette
import com.inkqilin.ledger.ui.theme.LiquidRadius
import com.inkqilin.ledger.ui.theme.LiquidSpace
import com.inkqilin.ledger.ui.theme.LiquidType
import com.inkqilin.ledger.ui.theme.tabularNumbers

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OCRConfigScreen(
    viewModel: TransactionViewModel,
    onBack: () -> Unit
) {
    val apiMode by viewModel.ocrApiMode.collectAsState()
    val otherApiMode by viewModel.aiApiMode.collectAsState()
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var configError by remember { mutableStateOf<String?>(null) }
    val ocrApiKey by viewModel.ocrApiKey.collectAsState()
    val ocrBaseUrl by viewModel.ocrBaseUrl.collectAsState()
    val ocrModel by viewModel.ocrModel.collectAsState()

    val aiApiKey by viewModel.aiApiKey.collectAsState()
    val aiBaseUrl by viewModel.aiBaseUrl.collectAsState()
    val aiModel by viewModel.aiModel.collectAsState()

    var tempMode by remember { mutableStateOf(apiMode) }
    LaunchedEffect(apiMode) { tempMode = apiMode }
    var tempApiKey by remember { mutableStateOf(ocrApiKey) }
    var tempBaseUrl by remember { mutableStateOf(ocrBaseUrl) }
    var tempModel by remember { mutableStateOf(ocrModel) }

    LaunchedEffect(ocrApiKey, ocrBaseUrl, ocrModel) {
        tempApiKey = ocrApiKey
        tempBaseUrl = ocrBaseUrl
        tempModel = ocrModel
    }

    // Liquid Ink 视觉：页面底由外层 MainScreen 的全局 LiquidBackdrop 提供，本页只透出、不再铺底。
    // 颜色一律走 palette / colorScheme，字阶一律 LiquidType，卡片一律 LiquidCard。
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme
    val xsShape = remember { RoundedCornerShape(LiquidRadius.Xs) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = LiquidSpace.PagePadding)
            .padding(top = LiquidSpace.CardGap, bottom = LiquidSpace.SectionGap),
        verticalArrangement = Arrangement.spacedBy(LiquidSpace.CardGap)
    ) {
        // ── OCR API 配置：一张 Glass 卡收纳标题、三个输入框与同步入口 ──
        LiquidCard(
            modifier = Modifier.fillMaxWidth(),
            material = LiquidMaterial.Glass,
            size = LiquidSize.Md,
            isDark = isDark
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SettingsLeadingIcon(Icons.Default.DocumentScanner)
                Spacer(modifier = Modifier.width(LiquidSpace.CardGap))
                Text(
                    text = "OCR 识别 API 配置",
                    style = LiquidType.CardTitle,
                    color = scheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(LiquidSpace.CardGap))

            ApiModeSelector(tempMode) { tempMode = it }
            configError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = tempApiKey,
                onValueChange = { tempApiKey = it },
                label = { Text("API Key", style = LiquidType.Caption) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("输入您的 AI API Key", style = LiquidType.Caption) },
                shape = xsShape,
                textStyle = LiquidType.Body,
                colors = ocrConfigFieldColors(palette)
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = tempBaseUrl,
                onValueChange = { tempBaseUrl = it },
                label = { Text("Base URL", style = LiquidType.Caption) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("例如: https://api.openai.com/v1", style = LiquidType.Caption) },
                shape = xsShape,
                textStyle = LiquidType.Body,
                colors = ocrConfigFieldColors(palette)
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = tempModel,
                onValueChange = { tempModel = it },
                label = { Text("Model Name", style = LiquidType.Caption) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("例如: gpt-4o 或 qwen-vl-plus", style = LiquidType.Caption) },
                shape = xsShape,
                textStyle = LiquidType.Body,
                colors = ocrConfigFieldColors(palette)
            )

            Spacer(modifier = Modifier.height(4.dp))

            // 次操作：只换配色与字阶，onClick 内部赋值与原实现逐字一致
            TextButton(
                onClick = {
                    tempApiKey = aiApiKey
                    tempBaseUrl = aiBaseUrl
                    tempModel = aiModel
                    tempMode = otherApiMode
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.textButtonColors(contentColor = palette.brand)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("从收支分析 API 一键同步配置", style = LiquidType.CardTitle)
            }
        }

        // ── 设置指南：分区标题 + Glass 卡 ──
        Text(
            text = "OCR API 设置指南",
            style = LiquidType.BarTitle,
            color = scheme.onSurface,
            modifier = Modifier.padding(top = LiquidSpace.CardGap)
        )

        LiquidCard(
            modifier = Modifier.fillMaxWidth(),
            material = LiquidMaterial.Glass,
            size = LiquidSize.Md,
            isDark = isDark
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OCRGuideItem(number = "1", text = "建议使用国内 API 平台的模型（例如硅基流动、智谱清言、阿里云百炼等）")
                OCRGuideItem(number = "2", text = "OCR 功能需要支持图片输入的视觉模型")
                OCRGuideItem(number = "3", text = "支持 OpenAI Chat、Responses 和 Anthropic Messages 协议")
                OCRGuideItem(number = "4", text = "识别时会将所选账单图片发送到配置的 API 服务")
            }
        }

        // ── 保存：品牌实色药丸（52dp 高 / 26dp 圆角），Shape remember 缓存；文字用 palette.onBrand ──
        // 保存逻辑与 onBack 调用保持原样；pressScale 与 Button 共用同一个 interactionSource。
        val saveInteractionSource = remember { MutableInteractionSource() }
        val saveShape = remember { RoundedCornerShape(26.dp) }
        Button(
            enabled = !saving,
            onClick = {
                scope.launch {
                    saving = true
                    try {
                        com.inkqilin.ledger.service.AiApiProtocol.endpoint(tempBaseUrl, tempMode)
                        require(tempModel.isNotBlank()) { "请填写模型名称" }
                        viewModel.saveApiConfig(true, tempApiKey, tempBaseUrl, tempModel, tempMode)
                        onBack()
                    } catch (e: IllegalArgumentException) {
                        configError = e.message
                    } finally { saving = false }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = LiquidSpace.CardGap)
                .height(52.dp)
                .clip(saveShape)
                .background(palette.brand)
                .pressScale(saveInteractionSource),
            shape = saveShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Transparent,
                contentColor = palette.onBrand,
                disabledContainerColor = scheme.onSurface.copy(alpha = 0.12f),
                disabledContentColor = scheme.onSurfaceVariant
            ),
            interactionSource = saveInteractionSource,
            elevation = null
        ) {
            Text("保存配置", style = LiquidType.BarTitle)
        }
    }
}

/** 卡片内输入框统一去掉描边、走品牌焦点色，让 LiquidCard 的玻璃底透出来。 */
@Composable
private fun ocrConfigFieldColors(palette: LiquidPalette): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = palette.brand.copy(alpha = 0.5f),
    unfocusedBorderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
    disabledBorderColor = Color.Transparent,
    errorBorderColor = MaterialTheme.colorScheme.error,
    focusedLabelColor = palette.brand,
    cursorColor = palette.brand
)

@Composable
private fun OCRGuideItem(number: String, text: String) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 步骤序号：品牌 14% 底 + 品牌色数字，方形（LiquidRadius.Xs），不用 CircleShape
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(LiquidRadius.Xs))
                .background(palette.brand.copy(alpha = 0.14f))
                .padding(horizontal = 6.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = number,
                style = LiquidType.Micro.tabularNumbers(),
                color = palette.brand
            )
        }
        Text(
            text = text,
            style = LiquidType.Body,
            color = scheme.onSurfaceVariant
        )
    }
}

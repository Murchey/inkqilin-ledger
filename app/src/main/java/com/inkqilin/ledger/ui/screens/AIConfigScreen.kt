package com.inkqilin.ledger.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
import com.inkqilin.ledger.util.AiDataRange

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AIConfigScreen(
    viewModel: TransactionViewModel,
    onBack: () -> Unit
) {
    val aiApiKey by viewModel.aiApiKey.collectAsState()
    val aiBaseUrl by viewModel.aiBaseUrl.collectAsState()
    val aiModel by viewModel.aiModel.collectAsState()
    val aiDataRange by viewModel.aiDataRange.collectAsState()

    val ocrApiKey by viewModel.ocrApiKey.collectAsState()
    val ocrBaseUrl by viewModel.ocrBaseUrl.collectAsState()
    val ocrModel by viewModel.ocrModel.collectAsState()

    var tempApiKey by remember { mutableStateOf(aiApiKey) }
    var tempBaseUrl by remember { mutableStateOf(aiBaseUrl) }
    var tempModel by remember { mutableStateOf(aiModel) }
    var dataRangeExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(aiApiKey, aiBaseUrl, aiModel) {
        tempApiKey = aiApiKey
        tempBaseUrl = aiBaseUrl
        tempModel = aiModel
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
        // ── 分析数据范围：Glass 卡，38dp 图标容器 + 标题/说明 + 品牌底色值胶囊 ──
        // 点击回调仍是 dataRangeExpanded 的翻转；pressScale 与 LiquidCard 共用同一个 interactionSource。
        val rangeInteractionSource = remember { MutableInteractionSource() }
        LiquidCard(
            modifier = Modifier
                .fillMaxWidth()
                .pressScale(rangeInteractionSource),
            material = LiquidMaterial.Glass,
            size = LiquidSize.Sm,
            onClick = { dataRangeExpanded = !dataRangeExpanded },
            interactionSource = rangeInteractionSource,
            isDark = isDark
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SettingsLeadingIcon(Icons.Default.DateRange)
                Spacer(modifier = Modifier.width(LiquidSpace.CardGap))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "分析数据范围",
                        style = LiquidType.CardTitle,
                        color = scheme.onSurface
                    )
                    Text(
                        text = "每次分析时上传的账单数据时间范围",
                        style = LiquidType.Caption,
                        color = scheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                // 右侧：原 ListItem 的 headline「数据范围」+ 当前值胶囊；胶囊为品牌 12% 底，方形（LiquidRadius.Xs）
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "数据范围",
                        style = LiquidType.Micro,
                        color = scheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier
                            .clip(xsShape)
                            .background(palette.brand.copy(alpha = 0.12f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = aiDataRange.label,
                            style = LiquidType.Chip.tabularNumbers(),
                            color = palette.brand
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Icon(
                            if (dataRangeExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = palette.brand
                        )
                    }
                }
            }
            // 下拉菜单锚在卡片内容末尾，展开方向与原来的 ListItem + DropdownMenu 一致
            DropdownMenu(
                expanded = dataRangeExpanded,
                onDismissRequest = { dataRangeExpanded = false }
            ) {
                AiDataRange.entries.forEach { range ->
                    DropdownMenuItem(
                        text = { Text(range.label, style = LiquidType.Body, color = scheme.onSurface) },
                        onClick = {
                            viewModel.setAiDataRange(range)
                            dataRangeExpanded = false
                        }
                    )
                }
            }
        }

        // ── AI API 配置：一张 Glass 卡收纳三个输入框与同步入口 ──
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
                SettingsLeadingIcon(Icons.Default.AutoAwesome)
                Spacer(modifier = Modifier.width(LiquidSpace.CardGap))
                Text(
                    text = "AI API 配置",
                    style = LiquidType.CardTitle,
                    color = scheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(LiquidSpace.CardGap))

            OutlinedTextField(
                value = tempApiKey,
                onValueChange = { tempApiKey = it },
                label = { Text("API Key", style = LiquidType.Caption) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("输入您的 AI API Key", style = LiquidType.Caption) },
                shape = xsShape,
                textStyle = LiquidType.Body,
                colors = aiConfigFieldColors(palette)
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
                colors = aiConfigFieldColors(palette)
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
                colors = aiConfigFieldColors(palette)
            )

            Spacer(modifier = Modifier.height(4.dp))

            // 次操作：只换配色与字阶，onClick 内部赋值与原实现逐字一致
            TextButton(
                onClick = {
                    tempApiKey = ocrApiKey
                    tempBaseUrl = ocrBaseUrl
                    tempModel = ocrModel
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.textButtonColors(contentColor = palette.brand)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("从 OCR 识别 API 一键同步配置", style = LiquidType.CardTitle)
            }
        }

        // ── 设置指南：分区标题 + Glass 卡 ──
        Text(
            text = "收支分析 API 设置指南",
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
                GuideItem(number = "1", text = "建议使用国内 API 平台的模型（例如硅基流动、智谱清言、阿里云百炼等）")
                GuideItem(number = "2", text = "支持 OpenAI 格式的 API 接口，使用文本模型即可")
                GuideItem(number = "3", text = "软件打开后每日自动分析一次，分析失败会在相关卡片显示红色感叹号")
                GuideItem(number = "4", text = "本软件只负责上传账单统计数据到 API 平台，不上传个人信息")
            }
        }

        // ── 保存：品牌 → 青玉渐变药丸（52dp 高 / 26dp 圆角），Brush 与 Shape 都 remember 缓存 ──
        // 保存逻辑与 onBack 调用保持原样；pressScale 与 Button 共用同一个 interactionSource。
        val saveInteractionSource = remember { MutableInteractionSource() }
        val saveShape = remember { RoundedCornerShape(26.dp) }
        val saveBrush = remember(palette.brand, palette.brandAlt) {
            Brush.horizontalGradient(listOf(palette.brand, palette.brandAlt))
        }
        Button(
            onClick = {
                viewModel.setAiApiKey(tempApiKey)
                viewModel.setAiBaseUrl(tempBaseUrl)
                viewModel.setAiModel(tempModel)
                onBack()
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = LiquidSpace.CardGap)
                .height(52.dp)
                .clip(saveShape)
                .background(saveBrush)
                .pressScale(saveInteractionSource),
            shape = saveShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Transparent,
                contentColor = Color.White,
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
private fun aiConfigFieldColors(palette: LiquidPalette): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = palette.brand.copy(alpha = 0.5f),
    unfocusedBorderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
    disabledBorderColor = Color.Transparent,
    errorBorderColor = MaterialTheme.colorScheme.error,
    focusedLabelColor = palette.brand,
    cursorColor = palette.brand
)

@Composable
private fun GuideItem(number: String, text: String) {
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

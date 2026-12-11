package com.inkqilin.ledger.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.inkqilin.ledger.ui.component.LiquidCard
import com.inkqilin.ledger.ui.component.LiquidMaterial
import com.inkqilin.ledger.ui.component.LiquidSize
import com.inkqilin.ledger.ui.theme.LiquidColors
import com.inkqilin.ledger.ui.theme.LiquidSpace
import com.inkqilin.ledger.ui.theme.LiquidType

@Composable
fun MathDocsScreen() {
    val context = LocalContext.current
    val markdownText = remember {
        try {
            context.assets.open("math_docs.md").bufferedReader().use { it.readText() }
        } catch (e: Exception) {
            "文档加载失败："
        }
    }

    // Liquid Ink 视觉（spec 2026-12-10 覆盖）：页面底由 MainScreen 的全局 LiquidBackdrop 提供，本页只透出、不铺底。
    // 纯色实心卡 + 1dp 细边、16dp 页边距；说明全文与 Markdown 渲染样式保持不变，只换成中性正文色与易读行高。
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = LiquidColors.of(isDark)
    val scheme = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(LiquidSpace.PagePadding),
        verticalArrangement = Arrangement.spacedBy(LiquidSpace.CardGap)
    ) {
        LiquidCard(
            modifier = Modifier.fillMaxWidth(),
            material = LiquidMaterial.Glass,
            size = LiquidSize.Md,
            isDark = isDark
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // 38dp 圆形容器 + 品牌 14% 底 + 品牌 tint（与计算器列表卡片同一规格）
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .background(color = palette.brand.copy(alpha = 0.14f), shape = CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = palette.brand,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(LiquidSpace.CardGap))
                Column(modifier = Modifier.weight(1f)) {
                    Text("数学原理", style = LiquidType.CardTitle, color = scheme.onSurface)
                    Text(
                        "各计算器的公式、算法与验证说明",
                        style = LiquidType.Caption,
                        color = scheme.onSurfaceVariant
                    )
                }
            }
        }

        LiquidCard(
            modifier = Modifier.fillMaxWidth(),
            material = LiquidMaterial.Glass,
            size = LiquidSize.Md,
            isDark = isDark
        ) {
            SelectionContainer {
                val styledContent = com.inkqilin.ledger.util.MarkdownRenderer.renderMarkdown(markdownText)
                Text(
                    text = styledContent,
                    style = LiquidType.Body.copy(color = scheme.onSurface),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(modifier = Modifier.height(76.dp))
    }
}

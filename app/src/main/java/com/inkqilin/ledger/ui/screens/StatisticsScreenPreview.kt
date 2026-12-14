@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.inkqilin.ledger.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.inkqilin.ledger.ui.component.LiquidCard
import com.inkqilin.ledger.ui.component.LiquidMaterial
import com.inkqilin.ledger.ui.component.LiquidSize
import com.inkqilin.ledger.ui.theme.InkQilinLedgerTheme
import com.inkqilin.ledger.ui.theme.LiquidColors
import com.inkqilin.ledger.ui.theme.LiquidRadius
import com.inkqilin.ledger.ui.theme.LiquidSpace
import com.inkqilin.ledger.ui.theme.LiquidType
import com.inkqilin.ledger.ui.theme.tabularNumbers
import com.inkqilin.ledger.util.FormatMoney

/** 统计页静态预览：只演示新的信息层级（筛选卡 → 主卡 → 图表入口）。 */
@Preview(showBackground = true, heightDp = 760)
@Composable
private fun StatisticsScreenPreview() {
    InkQilinLedgerTheme {
        val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
        val palette = LiquidColors.of(isDark)
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LiquidCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = LiquidSpace.PagePadding),
                    material = LiquidMaterial.Glass,
                    size = LiquidSize.Md,
                    isDark = isDark,
                    contentPadding = 12.dp
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("本周", "本月", "本年", "自定义").forEachIndexed { index, label ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(LiquidRadius.Xs))
                                    .background(if (index == 1) palette.brand.copy(alpha = 0.14f) else Color.Transparent)
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = LiquidType.CardTitle,
                                    color = if (index == 1) palette.brand else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(LiquidRadius.Xs))
                                .background(palette.brand.copy(alpha = 0.13f))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.AccountBalanceWallet,
                                contentDescription = null,
                                tint = palette.brand,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("全部账户", style = LiquidType.Chip, color = palette.brand)
                        }
                        Text(
                            text = "招商银行 · 1234",
                            style = LiquidType.Chip,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(LiquidRadius.Xs))
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                }

                LiquidCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = LiquidSpace.PagePadding),
                    material = LiquidMaterial.Hero,
                    size = LiquidSize.Lg,
                    isDark = isDark
                ) {
                    Text("总支出", style = LiquidType.Caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = "¥${FormatMoney(1234.56)}",
                        style = LiquidType.DisplayM.tabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "本月 · 全部账户 · CNY · 共 18 笔",
                        style = LiquidType.Caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        Column {
                            Text("环比上期", style = LiquidType.Caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("+12.4%", style = LiquidType.ListTitle.tabularNumbers(), color = palette.expense)
                        }
                        Column {
                            Text("日均支出", style = LiquidType.Caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("¥41.15", style = LiquidType.ListTitle.tabularNumbers(), color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }

                LiquidCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = LiquidSpace.PagePadding),
                    material = LiquidMaterial.Glass,
                    size = LiquidSize.Md,
                    isDark = isDark
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("趋势", style = LiquidType.BarTitle, color = MaterialTheme.colorScheme.onSurface)
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(LiquidRadius.Xs))
                                .background(palette.brand.copy(alpha = 0.14f))
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("趋势", style = LiquidType.Chip, color = palette.brand)
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = palette.brand, modifier = Modifier.size(16.dp))
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "柱状趋势与分类占比",
                        style = LiquidType.Body,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

package com.inkqilin.ledger.debug

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.inkqilin.ledger.ui.component.LiquidBackdrop
import com.inkqilin.ledger.ui.component.LiquidCard
import com.inkqilin.ledger.ui.component.LiquidMaterial
import com.inkqilin.ledger.ui.component.LiquidSize
import com.inkqilin.ledger.ui.theme.InkQilinLedgerTheme
import com.inkqilin.ledger.ui.theme.LiquidColors
import com.inkqilin.ledger.ui.theme.LiquidSpace
import com.inkqilin.ledger.ui.theme.LiquidType
import com.inkqilin.ledger.ui.theme.tabularNumbers

// 样板页文字色（仅 debug 验收用，不进 main 的 token 层）
private val SandboxTextLight = Color(0xFF12141A)
private val SandboxTextSecondaryLight = Color(0x8F12141A)
private val SandboxTextDark = Color(0xFFF4F5F9)
private val SandboxTextSecondaryDark = Color(0x9EF4F5F9)

/** intent extra：强制亮/暗；不传则跟随系统。 */
private const val EXTRA_DARK = "dark"

/** 十档字阶示例（名称 + 对应样式），逐行渲染用。 */
private val TypeScaleSamples: List<Pair<String, TextStyle>> = listOf(
    "DisplayL" to LiquidType.DisplayL,
    "DisplayM" to LiquidType.DisplayM,
    "ScreenTitle" to LiquidType.ScreenTitle,
    "BarTitle" to LiquidType.BarTitle,
    "CardTitle" to LiquidType.CardTitle,
    "ListTitle" to LiquidType.ListTitle,
    "Body" to LiquidType.Body,
    "Caption" to LiquidType.Caption,
    "Chip" to LiquidType.Chip,
    "Micro" to LiquidType.Micro
)

/**
 * Liquid Ink 组件真机样板页（**仅 debug 源集**）。
 *
 * 拉起方式：
 * ```
 * adb shell am start -n com.inkqilin.ledger/.debug.LiquidSandboxActivity
 * adb shell am start -n com.inkqilin.ledger/.debug.LiquidSandboxActivity --ez dark true
 * adb shell am start -n com.inkqilin.ledger/.debug.LiquidSandboxActivity --ez dark false
 * ```
 * 不带 dark extra 时跟随系统深色模式。
 */
class LiquidSandboxActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // edge-to-edge：内容延伸到系统栏下方，再由页面自己加内边距
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val forcedDark = intent.forcedDarkOrNull()

        setContent {
            val isDark = forcedDark ?: isSystemInDarkTheme()
            InkQilinLedgerTheme(darkTheme = isDark) {
                LiquidSandboxScreen(isDark = isDark)
            }
        }
    }

    /** 传了 dark extra 就强制该值（true 暗 / false 亮），没传返回 null。 */
    private fun Intent.forcedDarkOrNull(): Boolean? =
        if (hasExtra(EXTRA_DARK)) getBooleanExtra(EXTRA_DARK, false) else null
}

/**
 * 样板页内容：底色 + 可滚动卡片列表，模拟首页效果图（design/redesign-2026/svg/01-home-dark.svg）。
 *
 * @param isDark 由 Activity 决定并显式下发给 [LiquidBackdrop] 与每个 [LiquidCard]。
 */
@Composable
private fun LiquidSandboxScreen(isDark: Boolean) {
    val palette = LiquidColors.of(isDark)
    val textPrimary = if (isDark) SandboxTextDark else SandboxTextLight
    val textSecondary = if (isDark) SandboxTextSecondaryDark else SandboxTextSecondaryLight
    val context = LocalContext.current

    Box(modifier = Modifier.fillMaxSize()) {
        LiquidBackdrop(isDark = isDark)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = LiquidSpace.PagePadding)
                .padding(vertical = LiquidSpace.SectionGap),
            verticalArrangement = Arrangement.spacedBy(LiquidSpace.CardGap)
        ) {
            // a) 页面标题
            Text(
                text = "12月",
                style = LiquidType.ScreenTitle,
                color = textPrimary
            )

            // b) Hero / Lg：本月结余
            LiquidCard(
                material = LiquidMaterial.Hero,
                size = LiquidSize.Lg,
                isDark = isDark
            ) {
                Text(
                    text = "本月结余",
                    style = LiquidType.Caption,
                    color = textSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "¥8,642.50",
                    style = LiquidType.DisplayL.tabularNumbers(),
                    color = textPrimary
                )
                Spacer(modifier = Modifier.height(LiquidSpace.CardGap))
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "收入 ¥24,800.00",
                        style = LiquidType.ListTitle.tabularNumbers(),
                        color = palette.income,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "支出 ¥16,157.50",
                        style = LiquidType.ListTitle.tabularNumbers(),
                        color = palette.expense,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // c) 一行两个 Glass / Sm
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(LiquidSpace.CardGap)
            ) {
                LiquidCard(
                    modifier = Modifier.weight(1f),
                    material = LiquidMaterial.Glass,
                    size = LiquidSize.Sm,
                    isDark = isDark
                ) {
                    Text(
                        text = "本月预算",
                        style = LiquidType.Caption,
                        color = textSecondary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "剩余 ¥1,860",
                        style = LiquidType.ListTitle.tabularNumbers(),
                        color = textPrimary
                    )
                }
                LiquidCard(
                    modifier = Modifier.weight(1f),
                    material = LiquidMaterial.Glass,
                    size = LiquidSize.Sm,
                    isDark = isDark
                ) {
                    Text(
                        text = "近 7 日",
                        style = LiquidType.Caption,
                        color = textSecondary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "¥538.58/天",
                        style = LiquidType.ListTitle.tabularNumbers(),
                        color = textPrimary
                    )
                }
            }

            // d) Glass / Md，可点击（Toast "clicked"）
            LiquidCard(
                material = LiquidMaterial.Glass,
                size = LiquidSize.Md,
                onClick = {
                    Toast.makeText(context, "clicked", Toast.LENGTH_SHORT).show()
                },
                isDark = isDark
            ) {
                Text(
                    text = "餐饮支出较上月高 38%",
                    style = LiquidType.Body,
                    color = textPrimary
                )
            }

            // e) Warm / Lg
            LiquidCard(
                material = LiquidMaterial.Warm,
                size = LiquidSize.Lg,
                isDark = isDark
            ) {
                Text(
                    text = "全年净额 ¥4,200.00",
                    style = LiquidType.BarTitle.tabularNumbers(),
                    color = textPrimary
                )
            }

            // f) Strong / Md
            LiquidCard(
                material = LiquidMaterial.Strong,
                size = LiquidSize.Md,
                isDark = isDark
            ) {
                Text(
                    text = "底部 dock 材质（Strong）",
                    style = LiquidType.Body,
                    color = textPrimary
                )
            }

            // g) 十档字阶逐行展示
            LiquidCard(
                material = LiquidMaterial.Glass,
                size = LiquidSize.Md,
                isDark = isDark
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TypeScaleSamples.forEach { (name, style) ->
                        Text(
                            text = name,
                            style = style,
                            color = textPrimary
                        )
                    }
                }
            }
        }
    }
}

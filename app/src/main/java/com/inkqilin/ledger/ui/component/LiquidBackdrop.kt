package com.inkqilin.ledger.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.inkqilin.ledger.ui.theme.LiquidColors

/**
 * 页面底色（v2 反馈覆盖 spec §4）：**纯色 / 中性色底**，没有线性渐变、没有色雾、
 * 没有模糊、没有任何彩色眩光。
 *
 * 颜色只从 [LiquidColors] 的 [com.inkqilin.ledger.ui.theme.LiquidPalette.pageBg] 取，
 * 组件内不写死颜色；因为只剩一层纯色，也就不再需要缓存 Brush。
 *
 * 用法：放在页面 Box 的底层并铺满父级。
 *
 * @param modifier 外部修饰符；内部会再 [fillMaxSize] 铺满约束。
 * @param isDark 是否暗色；默认跟随系统。
 */
@Composable
fun LiquidBackdrop(
    modifier: Modifier = Modifier,
    isDark: Boolean = isSystemInDarkTheme()
) {
    val palette = LiquidColors.of(isDark)
    Box(modifier = modifier.fillMaxSize().background(palette.pageBg))
}

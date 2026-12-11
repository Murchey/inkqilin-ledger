package com.inkqilin.ledger.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.inkqilin.ledger.ui.theme.LiquidColors
import com.inkqilin.ledger.ui.theme.LiquidPalette
import com.inkqilin.ledger.ui.theme.LiquidRadius
import com.inkqilin.ledger.ui.theme.LiquidSpace

/** 卡片材质（spec §4）。v2 起四种材质都只是"实色底 + 细边"，差别仅在色阶。 */
enum class LiquidMaterial {
    /** 标准卡：中性实色底 + 细边 */
    Glass,

    /** 加强层：比 [Glass] 略高一阶的实色 */
    Strong,

    /** 主卡层：与 [Strong] 同阶实色，边线略清楚 */
    Hero,

    /** 暖色卡：中性偏暖实色底（不再有暖橙 / 珊瑚环境光） */
    Warm
}

/** 卡片尺寸档位（spec §4）：决定圆角与内边距。 */
enum class LiquidSize { Sm, Md, Lg }

// spec 未给出描边宽度，沿用界面上其它 1px 描边的惯例。
private val LiquidCardBorderWidth = 1.dp

/**
 * Liquid Ink 卡片（spec §2 / §4，v2 反馈覆盖）。
 *
 * 亮暗统一：**实色底 + 1dp 中性细边**。
 * - 无顶部高光、无角落环境光、无方向描边渐变、无模糊、无噪点。
 * - 底与边都取自 [LiquidPalette]（[com.inkqilin.ledger.ui.theme.LiquidPalette.cardGlass] /
 *   [com.inkqilin.ledger.ui.theme.LiquidPalette.borderThin] 等），组件内不写死颜色。
 * - 不再需要任何 [androidx.compose.ui.graphics.Brush]，重组时零画刷重建。
 *
 * @param modifier 外部修饰符。
 * @param material 材质，默认 [LiquidMaterial.Glass]。
 * @param size 尺寸档位，默认 [LiquidSize.Md]；圆角 Sm 20 / Md 24 / Lg 28，内边距 Sm 16 / Md 20 / Lg 24。
 * @param onClick 非空时附加 clickable（保留默认 indication 波纹）。
 * @param interactionSource 可选交互源；需要外部按压动画时传入。
 * @param isDark 是否暗色；默认跟随系统。
 * @param contentPadding 覆写内边距；null 时按 [size] 取值。
 * @param fillAlpha 卡片实色底的不透明度（1f = 完全实心）；仅为用户可调的卡片透明度保留。
 * @param content 卡片内容，纵向排列。
 */
@Composable
fun LiquidCard(
    modifier: Modifier = Modifier,
    material: LiquidMaterial = LiquidMaterial.Glass,
    size: LiquidSize = LiquidSize.Md,
    onClick: (() -> Unit)? = null,
    /** 可选交互源：外部需要按压动画（pressScale 等）时传入，默认由组件内部创建。 */
    interactionSource: MutableInteractionSource? = null,
    isDark: Boolean = isSystemInDarkTheme(),
    /** 覆写内边距；null 时按 [size] 取值。仅供分段控件等需要贴边外框的场景使用。 */
    contentPadding: Dp? = null,
    /**
     * 卡片底色的不透明度（1f = 完全实色）。
     * 只给"用户自己可调的卡片透明度"这类既有偏好留口子（首页交易卡），
     * 默认 1f，仍是纯色实心，不引入任何渐变。
     */
    fillAlpha: Float = 1f,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LiquidColors.of(isDark)
    val cornerRadius = size.cornerRadius
    val innerPadding = contentPadding ?: size.contentPadding
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val fillColor = remember(material, palette, fillAlpha) {
        material.fillColor(palette).let { base -> if (fillAlpha >= 1f) base else base.copy(alpha = base.alpha * fillAlpha) }
    }

    Column(
        modifier = modifier
            .clip(shape)
            .background(fillColor)
            .border(LiquidCardBorderWidth, material.borderColor(palette), shape)
            .then(
                if (onClick != null) {
                    if (interactionSource != null) {
                        Modifier.clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
                    } else {
                        Modifier.clickable(onClick = onClick)
                    }
                } else Modifier
            )
            .padding(innerPadding),
        content = content
    )
}

/** 材质 → 卡片实色底（v2：全部是纯色，没有任何渐变或叠加层）。 */
private fun LiquidMaterial.fillColor(palette: LiquidPalette): Color = when (this) {
    LiquidMaterial.Glass -> palette.cardGlass
    LiquidMaterial.Strong -> palette.cardStrength
    LiquidMaterial.Hero -> palette.cardHero
    LiquidMaterial.Warm -> palette.cardWarm
}

/** 材质 → 细边颜色（v2：Hero / Strong 用略清楚的一档，其余用标准细边）。 */
private fun LiquidMaterial.borderColor(palette: LiquidPalette): Color = when (this) {
    LiquidMaterial.Hero, LiquidMaterial.Strong -> palette.borderThinStrong
    LiquidMaterial.Glass, LiquidMaterial.Warm -> palette.borderThin
}

/** 尺寸 → 圆角（spec §4：Sm 20 / Md 24 / Lg 28）。 */
private val LiquidSize.cornerRadius: Dp
    get() = when (this) {
        LiquidSize.Sm -> LiquidRadius.Sm
        LiquidSize.Md -> LiquidRadius.Md
        LiquidSize.Lg -> LiquidRadius.Lg
    }

/** 尺寸 → 内边距（spec §4：Sm 16 / Md 20 / Lg 24）。 */
private val LiquidSize.contentPadding: Dp
    get() = when (this) {
        LiquidSize.Sm -> LiquidSpace.CardPaddingCompact
        LiquidSize.Md -> LiquidSpace.CardPadding
        LiquidSize.Lg -> LiquidSpace.CardPaddingLarge
    }

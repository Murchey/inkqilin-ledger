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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.inkqilin.ledger.ui.theme.LiquidColors
import com.inkqilin.ledger.ui.theme.LiquidPalette
import com.inkqilin.ledger.ui.theme.LiquidRadius
import com.inkqilin.ledger.ui.theme.LiquidSpace

/** 卡片材质（spec §4）。 */
enum class LiquidMaterial {
    /** 标准奶白毛玻璃（暗色：平坦烟灰卡） */
    Glass,

    /** 加强层 */
    Strong,

    /** 主卡层 */
    Hero,

    /** 暖色卡：底色之上在左上角叠一团暖橙 → 珊瑚的径向环境光（不铺整卡） */
    Warm
}

/** 卡片尺寸档位（spec §4）：决定圆角与内边距。 */
enum class LiquidSize { Sm, Md, Lg }

// spec 未给出描边宽度，沿用界面上其它 1px 描边的惯例。
private val LiquidCardBorderWidth = 1.dp

// spec §2 亮色顶部高光覆盖卡片顶部 52% 高度。
private const val CARD_SHEEN_HEIGHT_FRACTION = 0.52f

// 角落环境光几何（归一化，取自设计源 kit.mjs 的 accentBrand / accentWarm）
private const val ACCENT_CX = 0.04f
private const val ACCENT_CY = -0.12f
private const val ACCENT_HERO_RADIUS = 0.62f
private const val ACCENT_WARM_RADIUS = 0.66f

/**
 * Liquid Ink 卡片（spec §2 / §4）。
 *
 * 亮色 = 奶白毛玻璃：底色 + 顶部 52% 高度白色纵向渐变 + 方向描边渐变。
 * 暗色 = 平坦烟灰卡：scrim 打底 + 白色提亮，**无顶部高光、无模糊、无噪点、描边均匀**。
 *
 * 颜色全部取自 [LiquidColors] / [LiquidPalette]，组件内不写死；
 * 所有 [Brush] 都用 [remember] 缓存，重组时不新建。
 *
 * @param modifier 外部修饰符。
 * @param material 材质，默认 [LiquidMaterial.Glass]。
 * @param size 尺寸档位，默认 [LiquidSize.Md]；圆角 Sm 20 / Md 24 / Lg 28，内边距 Sm 16 / Md 20 / Lg 24。
 * @param onClick 非空时附加 clickable（保留默认 indication 波纹）。
 * @param isDark 是否暗色；默认跟随系统。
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
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LiquidColors.of(isDark)
    val cornerRadius = size.cornerRadius
    val innerPadding = contentPadding ?: size.contentPadding
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }

    val fillColor = material.fillColor(palette)
    val liftColor = material.liftColor(palette)

    // 环境光与高光依赖卡片尺寸，放在 drawWithCache 里：尺寸不变时不重建 Brush。
    // 角落环境光：Warm 亮暗都有；Hero 仅亮色（暗色 cardHeroAccent 为 Transparent，直接跳过）
    val accentStops: Array<Pair<Float, Color>>? = remember(palette, material) {
        when {
            material == LiquidMaterial.Warm -> arrayOf(
                0f to palette.cardWarmTop,
                0.55f to palette.cardWarmBottom,
                1f to Color.Transparent
            )
            material == LiquidMaterial.Hero && palette.cardHeroAccent.alpha > 0f -> arrayOf(
                0f to palette.cardHeroAccent,
                0.6f to palette.cardHeroAccent.copy(alpha = palette.cardHeroAccent.alpha * 0.22f),
                1f to Color.Transparent
            )
            else -> null
        }
    }
    val accentRadius = if (material == LiquidMaterial.Warm) ACCENT_WARM_RADIUS else ACCENT_HERO_RADIUS
    // 亮色方向描边：#FFFFFF → #12141A @ 4%
    val lightBorderBrush = remember(palette) {
        Brush.verticalGradient(listOf(palette.cardBorderLightTop, palette.cardBorderLightBottom))
    }

    Column(
        modifier = modifier
            .clip(shape)
            .background(fillColor)
            // 暗色提亮：纯色平铺，不是渐变（spec §2）
            .then(if (isDark) Modifier.background(liftColor) else Modifier)
            .drawWithCache {
                // 注意：这里必须写 this.size —— 裸写 size 会被解析成组件参数 size: LiquidSize
                val w = this.size.width
                val h = this.size.height
                val sheenH = h * CARD_SHEEN_HEIGHT_FRACTION
                // 亮色高光：0 处 92% → 42% 处 22% → 100% 处 0，全部在顶部 52% 高度内，无硬边
                val sheen = Brush.verticalGradient(
                    0f to palette.cardSheenTop,
                    0.42f to palette.cardSheenFade,
                    1f to Color.Transparent,
                    startY = 0f,
                    endY = sheenH
                )
                // 环境光在 1x1 归一化空间定义，绘制时按卡片宽高拉伸（与效果图 objectBoundingBox 一致）
                val accent = accentStops?.let {
                    Brush.radialGradient(*it, center = Offset(ACCENT_CX, ACCENT_CY), radius = accentRadius)
                }
                onDrawBehind {
                    if (accent != null && w > 0f && h > 0f) {
                        withTransform({ scale(scaleX = w, scaleY = h, pivot = Offset.Zero) }) {
                            drawRect(brush = accent, topLeft = Offset.Zero, size = Size(1f, 1f))
                        }
                    }
                    // 暗色**不画**任何高光层（spec §2 硬性要求）
                    if (!isDark) {
                        drawRect(brush = sheen, topLeft = Offset.Zero, size = Size(w, sheenH))
                    }
                }
            }
            .then(
                if (isDark) {
                    // 暗色：均匀描边（**不是**方向渐变）
                    Modifier.border(LiquidCardBorderWidth, palette.cardBorderDark, shape)
                } else {
                    Modifier.border(LiquidCardBorderWidth, lightBorderBrush, shape)
                }
            )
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

/** 材质 → 卡底颜色（spec §1 / §2）。Warm 在标准卡底上叠暖色渐变。 */
private fun LiquidMaterial.fillColor(palette: LiquidPalette): Color = when (this) {
    LiquidMaterial.Glass -> palette.cardGlass
    LiquidMaterial.Strong -> palette.cardStrength
    LiquidMaterial.Hero -> palette.cardHero
    LiquidMaterial.Warm -> palette.cardGlass
}

/** 材质 → 暗色提亮层（spec §2：标准 7%，hero / strong 8.5%）。 */
private fun LiquidMaterial.liftColor(palette: LiquidPalette): Color = when (this) {
    LiquidMaterial.Glass, LiquidMaterial.Warm -> palette.cardWhiteLift
    LiquidMaterial.Strong, LiquidMaterial.Hero -> palette.cardWhiteLiftStrong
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

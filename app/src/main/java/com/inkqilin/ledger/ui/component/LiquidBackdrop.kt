package com.inkqilin.ledger.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import com.inkqilin.ledger.ui.theme.LiquidColors

// 色雾几何（归一化到 0..1，与设计稿 svg 的 objectBoundingBox 一致）。
// 位置/半径取自设计源 design/redesign-2026/tools/kit.mjs 的 blobA~blobD，
// 峰值透明度取自 spec §1；绘制时按画布宽高做非等比缩放，得到椭圆色雾。
private const val BLOB_BRAND_CX = -0.04f
private const val BLOB_BRAND_CY = -0.06f
private const val BLOB_BRAND_R = 0.52f
private const val BLOB_TEAL_CX = 1.06f
private const val BLOB_TEAL_CY = 0.30f
private const val BLOB_TEAL_R = 0.44f
private const val BLOB_VIOLET_CX = 0f
private const val BLOB_VIOLET_CY = 0.98f
private const val BLOB_VIOLET_R = 0.46f
private const val BLOB_WARM_CX = 0.94f
private const val BLOB_WARM_CY = 1.06f
private const val BLOB_WARM_R = 0.34f

// 色雾衰减曲线（设计源 blobA~blobD 的 5 个色标，最后一个恒为 Transparent）。
private const val BLOB_STOP_1 = 0.28f
private const val BLOB_STOP_2 = 0.55f
private const val BLOB_STOP_3 = 0.78f
private const val BLOB_FADE_1 = 0.62f
private const val BLOB_FADE_2 = 0.28f
private const val BLOB_FADE_3 = 0.08f

/**
 * 页面底色（spec §4）：线性渐变底 + 四团径向色雾（品牌 / 青玉 / 紫 / 暖橙）。
 *
 * 只有渐变，**不用** `Modifier.blur`；所有 [Brush] 都在 [remember] 里缓存，
 * 颜色全部来自 [LiquidColors]，组件内不写死颜色。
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

    // 底色：垂直渐变（spec §4）。归一化坐标，绘制时再被画布缩放，故与尺寸无关。
    val baseBrush = remember(palette) {
        Brush.verticalGradient(listOf(palette.bgTop, palette.bgBottom))
    }
    val blobs = remember(palette) {
        listOf(
            blobBrush(palette.blobBrand, Offset(BLOB_BRAND_CX, BLOB_BRAND_CY), BLOB_BRAND_R),
            blobBrush(palette.blobTeal, Offset(BLOB_TEAL_CX, BLOB_TEAL_CY), BLOB_TEAL_R),
            blobBrush(palette.blobViolet, Offset(BLOB_VIOLET_CX, BLOB_VIOLET_CY), BLOB_VIOLET_R),
            blobBrush(palette.blobWarm, Offset(BLOB_WARM_CX, BLOB_WARM_CY), BLOB_WARM_R)
        )
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(brush = baseBrush)

        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // 在 1x1 的归一化空间里画，再按宽高拉伸 —— 径向渐变因此变成椭圆色雾，
        // 与设计稿 svg 的 objectBoundingBox 行为一致。
        withTransform({
            scale(scaleX = w, scaleY = h, pivot = Offset.Zero)
        }) {
            blobs.forEach { brush ->
                drawRect(brush = brush, topLeft = Offset.Zero, size = Size(1f, 1f))
            }
        }
    }
}

/** 单团色雾：归一化坐标下的径向渐变，末位色标为 [Color.Transparent]。 */
private fun blobBrush(color: Color, center: Offset, radius: Float): Brush = Brush.radialGradient(
    colorStops = arrayOf(
        0f to color,
        BLOB_STOP_1 to color.copy(alpha = color.alpha * BLOB_FADE_1),
        BLOB_STOP_2 to color.copy(alpha = color.alpha * BLOB_FADE_2),
        BLOB_STOP_3 to color.copy(alpha = color.alpha * BLOB_FADE_3),
        1f to Color.Transparent
    ),
    center = center,
    radius = radius
)

package com.inkqilin.ledger.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ═══════════════════════════════════════════════════════════════════════
// Liquid Ink 2.0 token 层
// 数值唯一来源：design/redesign-2026/IMPLEMENTATION-SPEC.md §1 / §2 / §3。
// 本文件只做"追加"，不覆盖既有 Typography / Corners / Space / floatingNav*。
// ═══════════════════════════════════════════════════════════════════════

/**
 * 一套（亮或暗）Liquid Ink 颜色。
 *
 * 字段按 spec 表格逐项对应，未参与该明暗模式的项统一为 [Color.Transparent]，
 * 这样两套值的结构一致，组件读取时不需要空判断。
 */
@Immutable
data class LiquidPalette(
    val isDark: Boolean,

    // ── §1 页面底 ──
    /** 页面底线性渐变起点 */
    val bgTop: Color,
    /** 页面底线性渐变终点 */
    val bgBottom: Color,
    /** 品牌色雾，色标 0 处的峰值透明度 */
    val blobBrand: Color,
    /** 青玉色雾 */
    val blobTeal: Color,
    /** 紫色雾 */
    val blobViolet: Color,
    /** 暖橙色雾 */
    val blobWarm: Color,

    // ── §1 / §2 卡片材质 ──
    /** 标准卡底（亮：白 84%；暗：scrim 72%） */
    val cardGlass: Color,
    /** 加强卡底（亮：白 92%；暗：scrim 70%） */
    val cardStrength: Color,
    /** 主卡底（亮：白 90.5%；暗：scrim 70%） */
    val cardHero: Color,
    /** 暖色卡纵向渐变起点 */
    val cardWarmTop: Color,
    /** 暖色卡纵向渐变终点 */
    val cardWarmBottom: Color,
    /** 主卡左上角品牌环境光（仅亮色；暗色为 Transparent，按暗色定稿不加） */
    val cardHeroAccent: Color,
    /** 暗色压暗层（亮色不使用） */
    val scrimDark: Color,
    /** 暗色提亮层：standard（亮色不使用） */
    val cardWhiteLift: Color,
    /** 暗色提亮层：hero / strong（亮色不使用） */
    val cardWhiteLiftStrong: Color,
    /** 暗色均匀描边（亮色不使用） */
    val cardBorderDark: Color,
    /** 亮色顶部高光渐变起点 @ 卡片顶端（暗色不使用） */
    val cardSheenTop: Color,
    /** 亮色顶部高光渐变终点 @ 卡片 52% 高度处（暗色不使用） */
    val cardSheenFade: Color,
    /** 亮色方向描边渐变起点（暗色不使用） */
    val cardBorderLightTop: Color,
    /** 亮色方向描边渐变终点（暗色不使用） */
    val cardBorderLightBottom: Color,

    // ── §1 语义色 ──
    /** 品牌主色 */
    val brand: Color,
    /** 品牌辅助色（青玉） */
    val brandAlt: Color,
    /** 收入 / 正向 */
    val income: Color,
    /** 支出 / 负向 */
    val expense: Color,
    /** 警示 */
    val warn: Color
)

/**
 * Liquid Ink 颜色 token（spec §1 / §2）。
 *
 * 亮暗两套值都以此对象为唯一出口，组件内**不允许**再写死颜色：
 * 通过 [of] 按是否暗色取到 [LiquidPalette]，再读具体字段。
 */
object LiquidColors {

    /** 亮色（spec §1 左列 + §2 亮色配方） */
    val Light = LiquidPalette(
        isDark = false,

        bgTop = Color(0xFFF7F8FD),
        bgBottom = Color(0xFFE6EAF2),
        blobBrand = Color(0xFF6E7BFF).copy(alpha = 0.20f),
        blobTeal = Color(0xFF3ED6C4).copy(alpha = 0.10f),
        blobViolet = Color(0xFF8B5CF6).copy(alpha = 0.11f),
        blobWarm = Color(0xFFFF9A62).copy(alpha = 0.07f),

        cardGlass = Color(0xFFFFFFFF).copy(alpha = 0.84f),
        cardStrength = Color(0xFFFFFFFF).copy(alpha = 0.92f),
        cardHero = Color(0xFFFFFFFF).copy(alpha = 0.905f),
        cardWarmTop = Color(0xFFFF9A62).copy(alpha = 0.16f),
        cardWarmBottom = Color(0xFFF25C7A).copy(alpha = 0.05f),
        cardHeroAccent = Color(0xFF6E7BFF).copy(alpha = 0.09f),
        scrimDark = Color.Transparent,
        cardWhiteLift = Color.Transparent,
        cardWhiteLiftStrong = Color.Transparent,
        cardBorderDark = Color.Transparent,
        // §2 亮色：顶部 52% 高度叠一层白色纵向渐变，顶端 92% → 22%
        cardSheenTop = Color(0xFFFFFFFF).copy(alpha = 0.92f),
        cardSheenFade = Color(0xFFFFFFFF).copy(alpha = 0.22f),
        // §2 亮色：描边为 #FFFFFF → #12141A @ 4% 的纵向渐变
        cardBorderLightTop = Color(0xFFFFFFFF),
        cardBorderLightBottom = Color(0xFF12141A).copy(alpha = 0.04f),

        brand = Color(0xFF4C5BF5),
        brandAlt = Color(0xFF17BFA8),
        income = Color(0xFF12A55F),
        expense = Color(0xFFE5484D),
        warn = Color(0xFFE08A00)
    )

    /** 暗色（spec §1 右列 + §2 暗色配方） */
    val Dark = LiquidPalette(
        isDark = true,

        bgTop = Color(0xFF0A0C14),
        bgBottom = Color(0xFF040509),
        blobBrand = Color(0xFF6E7BFF).copy(alpha = 0.32f),
        blobTeal = Color(0xFF3ED6C4).copy(alpha = 0.15f),
        blobViolet = Color(0xFF8B5CF6).copy(alpha = 0.20f),
        blobWarm = Color(0xFFFF9A62).copy(alpha = 0.10f),

        // §2 暗色：平坦烟灰卡 — #090B10 @ 72% 打底（hero/strong @ 70%）+ #FFFFFF @ 7% 提亮
        cardGlass = Color(0xFF090B10).copy(alpha = 0.72f),
        cardStrength = Color(0xFF090B10).copy(alpha = 0.70f),
        cardHero = Color(0xFF090B10).copy(alpha = 0.70f),
        cardWarmTop = Color(0xFFFF9A62).copy(alpha = 0.22f),
        cardWarmBottom = Color(0xFFF25C7A).copy(alpha = 0.08f),
        cardHeroAccent = Color.Transparent,
        scrimDark = Color(0xFF090B10).copy(alpha = 0.72f),
        cardWhiteLift = Color(0xFFFFFFFF).copy(alpha = 0.07f),
        cardWhiteLiftStrong = Color(0xFFFFFFFF).copy(alpha = 0.085f),
        // §2 暗色描边：均匀 #FFFFFF @ 7%（不是方向渐变）
        cardBorderDark = Color(0xFFFFFFFF).copy(alpha = 0.07f),
        // 暗色**没有**顶部高光（spec §2 硬性要求）
        cardSheenTop = Color.Transparent,
        cardSheenFade = Color.Transparent,
        cardBorderLightTop = Color.Transparent,
        cardBorderLightBottom = Color.Transparent,

        brand = Color(0xFF6E7BFF),
        brandAlt = Color(0xFF3ED6C4),
        income = Color(0xFF2FD07F),
        expense = Color(0xFFFF6B6B),
        warn = Color(0xFFFFB020)
    )

    /** 按是否暗色取一套值。 */
    fun of(isDark: Boolean): LiquidPalette = if (isDark) Dark else Light
}

/**
 * 圆角 token（spec §3）。仅新增，不改动既有 [Corners]。
 */
object LiquidRadius {
    /** 输入框 */
    val Xs = 14.dp
    /** 小卡 / Chip */
    val Sm = 20.dp
    /** 标准卡片 */
    val Md = 24.dp
    /** 主卡 / 键盘 sheet 顶角 */
    val Lg = 28.dp
    /** 底部 dock */
    val Xl = 32.dp
}

/**
 * 间距 token（spec §3）。仅新增，不改动既有 [Space]。
 */
object LiquidSpace {
    /** 页面水平边距 */
    val PagePadding = 16.dp
    /** 卡片内边距 */
    val CardPadding = 20.dp
    /** 紧凑卡内边距 */
    val CardPaddingCompact = 16.dp
    /** 大卡内边距（spec §4 LiquidSize.Lg） */
    val CardPaddingLarge = 24.dp
    /** 卡片之间 */
    val CardGap = 12.dp
    /** 分区之间 */
    val SectionGap = 24.dp
}

/** 字距按 em 表达（spec §3），随字号自动缩放。 */
private fun tracking(em: Float): TextUnit = TextUnit(em, TextUnitType.Em)

/**
 * Liquid Ink 字阶（spec §3）。
 *
 * 新增对象，**不覆盖**既有 [Typography]（本轮不切换全局字阶）。
 * 数值按"字号/行高/字重"逐项照抄，letterSpacing 用 -0.02em / +0.06em。
 */
object LiquidType {
    /** 36/44 Bold，-0.02em */
    val DisplayL = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = 44.sp,
        letterSpacing = tracking(-0.02f)
    )

    /** 30/38 Bold，-0.02em */
    val DisplayM = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 38.sp,
        letterSpacing = tracking(-0.02f)
    )

    /** 26/32 Bold，-0.02em */
    val ScreenTitle = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = tracking(-0.02f)
    )

    /** 15/20 SemiBold */
    val BarTitle = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    )

    /** 13.5/18 SemiBold */
    val CardTitle = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        lineHeight = 18.sp
    )

    /** 14/20 Medium */
    val ListTitle = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    )

    /** 13/18 Normal */
    val Body = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    )

    /** 12/16 Normal */
    val Caption = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )

    /** 11.5/15 Medium */
    val Chip = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
        lineHeight = 15.sp
    )

    /** 10/13 Medium，+0.06em */
    val Micro = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 13.sp,
        letterSpacing = tracking(0.06f)
    )
}

/**
 * 金额等宽数字（spec §3）：金额文本一律使用 tabular numbers，
 * 在任意字阶上叠加即可，例如 `LiquidType.DisplayL.tabularNumbers()`。
 */
fun TextStyle.tabularNumbers(): TextStyle = copy(fontFeatureSettings = "tnum")

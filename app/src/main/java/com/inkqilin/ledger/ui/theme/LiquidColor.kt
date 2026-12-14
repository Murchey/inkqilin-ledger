package com.inkqilin.ledger.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.material3.MaterialTheme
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
//
// v2 反馈覆盖（本文件当前生效）：亮暗都用"纯色 / 中性色"表面 + 细边，
// 不再有彩色眩光 —— 页面底色、卡片底色、描边一律是实色；
// 旧的"色雾 / 顶部高光 / 角落环境光 / 方向描边渐变"全部退役（相关字段保留
// 但恒为 Color.Transparent，保证旧调用点还能编译、且画出来是不可见的）。
// ═══════════════════════════════════════════════════════════════════════

/**
 * 一套（亮或暗）Liquid Ink 颜色。
 *
 * 字段按 spec 表格逐项对应，未参与该明暗模式的项统一为 [Color.Transparent]，
 * 这样两套值的结构一致，组件读取时不需要空判断。
 *
 * v2：新增 [pageBg] / [cardWarm] / [borderThin] / [borderThinStrong] / [onBrand]
 * 作为"纯色表面 + 细边"的唯一出口；旧渐变字段（[bgTop] / [bgBottom] / [blobXxx] /
 * [cardSheenXxx] / [cardBorderLightXxx] / [cardHeroAccent] / [cardWhiteLiftXxx]）
 * 仅为兼容既有调用点保留。
 */
@Immutable
data class LiquidPalette(
    val isDark: Boolean,

    // ── 页面底（v2：纯色）──
    /** 页面纯色底（亮暗各一个中性色）。页面背景一律取这个值。 */
    val pageBg: Color,
    /** 兼容字段：页面底渐变起点；v2 与 [pageBg] 同值，任何残留渐变都退化为纯色 */
    val bgTop: Color,
    /** 兼容字段：页面底渐变终点；v2 与 [pageBg] 同值 */
    val bgBottom: Color,
    /** 兼容字段：彩色色雾已取消，恒为 [Color.Transparent] */
    val blobBrand: Color,
    /** 兼容字段：彩色色雾已取消，恒为 [Color.Transparent] */
    val blobTeal: Color,
    /** 兼容字段：彩色色雾已取消，恒为 [Color.Transparent] */
    val blobViolet: Color,
    /** 兼容字段：彩色色雾已取消，恒为 [Color.Transparent] */
    val blobWarm: Color,

    // ── §1 / §2 卡片材质（v2：实色）──
    /** 标准卡底：纯色实色（亮：白；暗：中性烟灰） */
    val cardGlass: Color,
    /** 加强卡底：纯色实色 */
    val cardStrength: Color,
    /** 主卡底：纯色实色 */
    val cardHero: Color,
    /** 暖色卡底：v2 改为中性偏暖的实色，不再铺任何彩色 */
    val cardWarm: Color,
    /** 兼容字段：暖色环境光起点已退役，恒为 [Color.Transparent] */
    val cardWarmTop: Color,
    /** 兼容字段：暖色环境光终点已退役，恒为 [Color.Transparent] */
    val cardWarmBottom: Color,
    /** 兼容字段：主卡左上角环境光已退役（亮暗都取消），恒为 [Color.Transparent] */
    val cardHeroAccent: Color,
    /** 兼容字段：暗色压暗层，v2 卡片底已是不透明实色，不再使用 */
    val scrimDark: Color,
    /** 兼容字段：暗色提亮层已退役（实色卡无需提亮），恒为 [Color.Transparent] */
    val cardWhiteLift: Color,
    /** 兼容字段：暗色提亮层已退役，恒为 [Color.Transparent] */
    val cardWhiteLiftStrong: Color,
    /** 兼容字段：暗色均匀描边；v2 统一走 [borderThin] */
    val cardBorderDark: Color,
    /** 兼容字段：顶部高光已退役，恒为 [Color.Transparent] */
    val cardSheenTop: Color,
    /** 兼容字段：顶部高光已退役，恒为 [Color.Transparent] */
    val cardSheenFade: Color,
    /** 兼容字段：方向描边渐变起点；v2 等于 [borderThin]，残留渐变退化为均匀细边 */
    val cardBorderLightTop: Color,
    /** 兼容字段：方向描边渐变终点；v2 等于 [borderThin] */
    val cardBorderLightBottom: Color,

    // ── v2 新增：细边 ──
    /** 统一细边（1dp）：亮色深色低透明度、暗色白光低透明度，两种模式都够看不刺眼 */
    val borderThin: Color,
    /** 强调细边：Hero / Strong 档，比 [borderThin] 略清楚一点，仍然是中性细线 */
    val borderThinStrong: Color,
    /** 品牌实色之上的前景色（按钮文字 / 图标） */
    val onBrand: Color,

    // ── §1 语义色（配色逻辑保持不变）──
    /** 品牌主色 */
    val brand: Color,
    /** 品牌辅助色（青玉）；v2 只做点缀，不再作为文字底 */
    val brandAlt: Color,
    /** 收入 / 正向 */
    val income: Color,
    /** 支出 / 负向 */
    val expense: Color,
    /** 警示 */
    val warn: Color
)

/**
 * Liquid Ink 颜色 token（spec §1 / §2，v2 反馈覆盖）。
 *
 * 亮暗两套值都以此对象为唯一出口，组件内**不允许**再写死颜色：
 * 通过 [of] 按是否暗色取到 [LiquidPalette]，再读具体字段。
 */
object LiquidColors {

    /** 亮色：中性浅灰底 + 纯白卡 + 深色细边 */
    val Light = LiquidPalette(
        isDark = false,

        // 与 Theme.kt 的 BackgroundLight(#F5F5F7) 完全同值，避免与 Scaffold 默认底出现接缝
        pageBg = Color(0xFFF5F5F7),
        bgTop = Color(0xFFF5F5F7),
        bgBottom = Color(0xFFF5F5F7),
        blobBrand = Color.Transparent,
        blobTeal = Color.Transparent,
        blobViolet = Color.Transparent,
        blobWarm = Color.Transparent,

        cardGlass = Color(0xFFFFFFFF),
        cardStrength = Color(0xFFFFFFFF),
        cardHero = Color(0xFFFFFFFF),
        cardWarm = Color(0xFFFAF7F3),
        cardWarmTop = Color.Transparent,
        cardWarmBottom = Color.Transparent,
        cardHeroAccent = Color.Transparent,
        scrimDark = Color.Transparent,
        cardWhiteLift = Color.Transparent,
        cardWhiteLiftStrong = Color.Transparent,
        cardBorderDark = Color.Transparent,
        cardSheenTop = Color.Transparent,
        cardSheenFade = Color.Transparent,
        cardBorderLightTop = Color(0xFF101319).copy(alpha = 0.08f),
        cardBorderLightBottom = Color(0xFF101319).copy(alpha = 0.08f),

        borderThin = Color(0xFF101319).copy(alpha = 0.08f),
        borderThinStrong = Color(0xFF101319).copy(alpha = 0.14f),
        onBrand = Color(0xFFFFFFFF),

        brand = Color(0xFF4C5BF5),
        brandAlt = Color(0xFF17BFA8),
        income = Color(0xFF12A55F),
        expense = Color(0xFFE5484D),
        warn = Color(0xFFE08A00)
    )

    /** 暗色：中性近黑底 + 实色烟灰卡 + 白光细边 */
    val Dark = LiquidPalette(
        isDark = true,

        // 与 Theme.kt 的 BackgroundDark(#0B0B0F) 完全同值，避免与 Scaffold 默认底出现接缝
        pageBg = Color(0xFF0B0B0F),
        bgTop = Color(0xFF0B0B0F),
        bgBottom = Color(0xFF0B0B0F),
        blobBrand = Color.Transparent,
        blobTeal = Color.Transparent,
        blobViolet = Color.Transparent,
        blobWarm = Color.Transparent,

        cardGlass = Color(0xFF15171C),
        cardStrength = Color(0xFF1A1D23),
        cardHero = Color(0xFF1A1D23),
        cardWarm = Color(0xFF201B17),
        cardWarmTop = Color.Transparent,
        cardWarmBottom = Color.Transparent,
        cardHeroAccent = Color.Transparent,
        scrimDark = Color(0xFF090B10).copy(alpha = 0.72f),
        cardWhiteLift = Color.Transparent,
        cardWhiteLiftStrong = Color.Transparent,
        cardBorderDark = Color(0xFFFFFFFF).copy(alpha = 0.10f),
        cardSheenTop = Color.Transparent,
        cardSheenFade = Color.Transparent,
        cardBorderLightTop = Color(0xFFFFFFFF).copy(alpha = 0.10f),
        cardBorderLightBottom = Color(0xFFFFFFFF).copy(alpha = 0.10f),

        borderThin = Color(0xFFFFFFFF).copy(alpha = 0.10f),
        borderThinStrong = Color(0xFFFFFFFF).copy(alpha = 0.16f),
        onBrand = Color(0xFFFFFFFF),

        brand = Color(0xFF6E7BFF),
        brandAlt = Color(0xFF3ED6C4),
        income = Color(0xFF2FD07F),
        expense = Color(0xFFFF6B6B),
        warn = Color(0xFFFFB020)
    )

    internal fun paletteForTheme(isDark: Boolean, primary: Color, onPrimary: Color): LiquidPalette =
        (if (isDark) Dark else Light).copy(brand = primary, onBrand = onPrimary)

    /** 表面使用既有配色，交互颜色与应用主题同步。 */
    @Composable
    fun of(isDark: Boolean): LiquidPalette {
        val scheme = MaterialTheme.colorScheme
        return remember(isDark, scheme.primary, scheme.onPrimary) {
            paletteForTheme(isDark, scheme.primary, scheme.onPrimary)
        }
    }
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

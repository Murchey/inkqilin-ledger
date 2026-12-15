package com.inkqilin.ledger.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.inkqilin.ledger.ui.theme.LiquidColors
import com.inkqilin.ledger.ui.theme.LiquidRadius
import com.inkqilin.ledger.ui.theme.LiquidType
import com.inkqilin.ledger.ui.theme.tabularNumbers
import android.view.HapticFeedbackConstants
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs

/** 记账金额表达式计算器，仅支持安全的四则运算和括号。 */
object AmountExpressionEvaluator {
    fun evaluate(expression: String): Double? {
        val normalized = normalizeExpression(expression)
        if (normalized.isBlank()) return null
        return runCatching {
            Parser(normalized).parse().also {
                if (!it.isFinite()) error("non-finite")
            }
        }.getOrNull()
    }

    /** 键盘/展示用符号 → 解析器可识别的 ASCII */
    fun normalizeExpression(expression: String): String {
        return expression
            .replace('×', '*')
            .replace('✕', '*')
            .replace('x', '*')
            .replace('X', '*')
            .replace('＊', '*')
            .replace('÷', '/')
            .replace('／', '/')
            .replace('−', '-') // U+2212
            .replace('–', '-') // en dash
            .replace('—', '-') // em dash
            .replace('，', '.')
            .replace('。', '.')
    }

    /** 千分位格式化，保留两位小数；非法输入返回原文。 */
    fun formatDisplay(amount: Double): String {
        if (!amount.isFinite()) return amount.toString()
        val rounded = kotlin.math.round(amount * 100.0) / 100.0
        val negative = rounded < 0
        val absStr = String.format(Locale.US, "%.2f", abs(rounded))
        val dot = absStr.indexOf('.')
        val intPart = absStr.substring(0, dot)
        val fracPart = absStr.substring(dot)
        val grouped = intPart.reversed().chunked(3).joinToString(",").reversed()
        return (if (negative) "-" else "") + grouped + fracPart
    }

    /** 金额输入展示保留用户输入的小数位，整数不自动补小数；支持带负号的字面金额。 */
    fun formatInputDisplay(expression: String): String {
        if (expression.isBlank()) return "0"
        if (expression.matches(Regex("-?[0-9]+(?:\\.[0-9]*)?"))) {
            val negative = expression.startsWith("-")
            val parts = expression.removePrefix("-").split('.', limit = 2)
            val integer = parts[0].trimStart('0').ifEmpty { "0" }
            val grouped = integer.reversed().chunked(3).joinToString(",").reversed()
            val sign = if (negative) "-" else ""
            return sign + grouped + if (parts.size == 2) "." + parts[1] else ""
        }
        // 表达式结果（包括负数）照常格式化；是否允许负数由金额键盘的 allowNegative 决定。
        val result = evaluate(expression) ?: return expression
        return formatDisplay(result).removeSuffix(".00")
    }

    /** 入库/回填用：尽量短的数字串（去掉多余 .0） */
    fun formatForField(amount: Double): String {
        if (!amount.isFinite()) return "0"
        val rounded = kotlin.math.round(amount * 100.0) / 100.0
        return if (rounded == kotlin.math.floor(rounded) && abs(rounded) < 1e15) {
            rounded.toLong().toString()
        } else {
            rounded.toString()
        }
    }

    /**
     * 智能追加：连续运算符则替换、小数点防重复、空表达式拒绝裸乘除。
     */
    fun appendToken(current: String, token: String): String {
        if (token.isEmpty()) return current
        val normalizedToken = when (token) {
            "×", "✕", "x", "X", "＊" -> "*"
            "÷", "／" -> "/"
            "−", "–", "—" -> "-"
            "。", "，" -> "."
            else -> token
        }

        // 括号与数字直接拼
        if (normalizedToken == "(" || normalizedToken == ")") {
            return current + normalizedToken
        }

        if (normalizedToken == ".") {
            val lastNumber = current.takeLastWhile { it.isDigit() || it == '.' }
            if ('.' in lastNumber) return current
            if (lastNumber.isEmpty()) return current + "0."
            return current + "."
        }

        if (normalizedToken.length == 1 && normalizedToken[0] in charArrayOf('+', '-', '*', '/')) {
            if (current.isBlank()) {
                // 允许开头一元正负；不允许以 * / 开头
                return if (normalizedToken == "+" || normalizedToken == "-") normalizedToken else current
            }
            val last = current.last()
            // 连续运算符：替换最后一个（保留一元负号场景：`(-` 后可跟数字）
            if (last in charArrayOf('+', '-', '*', '/', '×', '÷', '−')) {
                // `(` 后允许一元 +/-
                if (last == '(' && (normalizedToken == "+" || normalizedToken == "-")) {
                    return current + normalizedToken
                }
                return current.dropLast(1) + normalizedToken
            }
            if (last == '.') {
                // `1.` 后接运算符 → 补成 `1.0+`
                return current + "0" + normalizedToken
            }
            return current + normalizedToken
        }

        // 数字
        return current + normalizedToken
    }

    private class Parser(private val source: String) {
        private var position = 0

        fun parse(): Double {
            val result = parseExpression()
            skipSpaces()
            if (position != source.length) error("unexpected token")
            return result
        }

        private fun parseExpression(): Double {
            var result = parseTerm()
            while (true) {
                skipSpaces()
                result = when {
                    consume('+') -> result + parseTerm()
                    consume('-') -> result - parseTerm()
                    else -> return result
                }
            }
        }

        private fun parseTerm(): Double {
            var result = parseFactor()
            while (true) {
                skipSpaces()
                result = when {
                    consume('*') -> result * parseFactor()
                    consume('/') -> result / parseFactor()
                    else -> return result
                }
            }
        }

        private fun parseFactor(): Double {
            skipSpaces()
            if (consume('+')) return parseFactor()
            if (consume('-')) return -parseFactor()
            if (consume('(')) {
                val result = parseExpression()
                if (!consume(')')) error("missing parenthesis")
                return result
            }
            val start = position
            while (position < source.length && (source[position].isDigit() || source[position] == '.')) position++
            if (start == position) error("number expected")
            return source.substring(start, position).toDouble()
        }

        private fun consume(character: Char): Boolean {
            if (position < source.length && source[position] == character) {
                position++
                return true
            }
            return false
        }

        private fun skipSpaces() {
            while (position < source.length && source[position].isWhitespace()) position++
        }
    }
}

/**
 * 金额键盘的取值规则：默认沿用“金额不能为负”；银行卡余额等场景传 allowNegative = true 后接受负数。
 * 空白、非法表达式以及（未允许负数时的）负结果都视为无效。
 */
internal fun amountKeypadResult(expression: String, allowNegative: Boolean = false): Double? {
    val result = AmountExpressionEvaluator.evaluate(expression) ?: return null
    return if (allowNegative || result >= 0) result else null
}

private enum class KeyKind { DIGIT, OPERATOR, ACTION, CONFIRM }

private data class KeypadKey(
    val label: String,
    val kind: KeyKind,
    val description: String,
    val span: Int = 1
)

/**
 * 明暗判定沿用主题背景亮度（与 MainScreen 的 dock 判定一致），
 * 这样手动切换亮/暗模式时键盘配色跟随，而不是只看系统设置。
 */
@Composable
private fun keypadIsDarkScheme(): Boolean =
    MaterialTheme.colorScheme.background.luminance() < 0.5f

/**
 * 键盘板面底色（spec §1 / §2）：纯色平铺，暗色 = cardStrength 叠 cardWhiteLiftStrong，
 * 亮色 = cardStrength；**不做**渐变、高光、模糊。
 */
@Composable
private fun keypadSheetColor(): Color {
    val palette = LiquidColors.of(keypadIsDarkScheme())
    return if (palette.isDark) {
        palette.cardWhiteLiftStrong.compositeOver(palette.cardStrength)
    } else {
        palette.cardStrength
    }
}

/** 键盘顶部 1.dp 分隔线：暗色 cardBorderDark，亮色 cardBorderLightBottom。 */
@Composable
private fun keypadTopDividerColor(): Color {
    val palette = LiquidColors.of(keypadIsDarkScheme())
    return if (palette.isDark) palette.cardBorderDark else palette.cardBorderLightBottom
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AmountKeypad(
    value: String,
    onValueChange: (String) -> Unit,
    onEvaluate: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    allowNegative: Boolean = false,
    currencySymbol: String = "¥",
) {
    var visible by remember { mutableStateOf(false) }
    var showError by remember { mutableStateOf(false) }
    val view = LocalView.current

    LaunchedEffect(Unit) { visible = true }
    LaunchedEffect(visible) {
        if (!visible) {
            delay(180)
            onDismiss()
        }
    }
    LaunchedEffect(value) {
        if (showError) showError = false
    }

    fun tap() {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    fun tryEvaluate(): Double? = amountKeypadResult(value, allowNegative)

    fun commitAndClose() {
        tap()
        if (value.isBlank()) {
            visible = false
            return
        }
        if (tryEvaluate() != null) {
            onEvaluate()
            visible = false
        } else {
            showError = true
        }
    }

    fun softDismiss() {
        tap()
        // 点遮罩/收起：能算就算，算不出也直接关，避免卡在脏输入上
        if (value.isNotBlank() && tryEvaluate() != null) {
            onEvaluate()
        }
        visible = false
    }

    Dialog(
        onDismissRequest = { softDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { softDismiss() }
                    )
            )
            AnimatedVisibility(
                visible = visible,
                enter = slideInVertically(animationSpec = tween(220)) { it } + fadeIn(tween(220)),
                exit = slideOutVertically(animationSpec = tween(180)) { it } + fadeOut(tween(180)),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                // 板面：只圆上方两角 28.dp（LiquidRadius.Lg），纯色平铺
                val sheetShape = RoundedCornerShape(
                    topStart = LiquidRadius.Lg,
                    topEnd = LiquidRadius.Lg
                )
                val sheetColor = keypadSheetColor()
                val topDividerColor = keypadTopDividerColor()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(sheetShape)
                        .background(sheetColor)
                        .drawBehind {
                            // 顶部 1.dp 分隔线，贴着板面上沿绘制
                            drawLine(
                                color = topDividerColor,
                                start = Offset(0f, 0.5.dp.toPx()),
                                end = Offset(size.width, 0.5.dp.toPx()),
                                strokeWidth = 1.dp.toPx()
                            )
                        }
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    AmountKeypadHeader(
                        expression = value,
                        allowNegative = allowNegative,
                        currencySymbol = currencySymbol,
                        onDismiss = { softDismiss() }
                    )
                    if (showError) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "金额无效，请检查表达式",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
                        )
                    }
                    AmountKeypadContent(
                        value = value,
                        onValueChange = {
                            tap()
                            onValueChange(it)
                        },
                        onConfirm = { commitAndClose() },
                        modifier = modifier
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }
        }
    }
}

@Composable
private fun AmountKeypadHeader(
    expression: String,
    allowNegative: Boolean,
    currencySymbol: String,
    onDismiss: () -> Unit
) {
    val preview = amountKeypadResult(expression.ifBlank { "0" }, allowNegative)
    val amountText = if (preview != null) {
        val valueText = AmountExpressionEvaluator.formatInputDisplay(expression)
        if (valueText.startsWith("-")) "-$currencySymbol${valueText.drop(1)}" else "$currencySymbol$valueText"
    } else {
        "—"
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            // 算式预览：Caption 12/16
            Text(
                text = expression.ifBlank { "输入金额" },
                style = LiquidType.Caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            // 金额：DisplayL 等宽数字（负号放在币种符号前）
            Text(
                text = amountText,
                style = LiquidType.DisplayL.tabularNumbers(),
                color = if (preview != null) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = "收起",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onDismiss)
                .padding(horizontal = 10.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun AmountKeypadContent(
    value: String,
    onValueChange: (String) -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier
) {
    val keys = listOf(
        listOf(KeypadKey("1", KeyKind.DIGIT, "1"), KeypadKey("2", KeyKind.DIGIT, "2"), KeypadKey("3", KeyKind.DIGIT, "3"), KeypadKey("÷", KeyKind.OPERATOR, "除")),
        listOf(KeypadKey("4", KeyKind.DIGIT, "4"), KeypadKey("5", KeyKind.DIGIT, "5"), KeypadKey("6", KeyKind.DIGIT, "6"), KeypadKey("×", KeyKind.OPERATOR, "乘")),
        listOf(KeypadKey("7", KeyKind.DIGIT, "7"), KeypadKey("8", KeyKind.DIGIT, "8"), KeypadKey("9", KeyKind.DIGIT, "9"), KeypadKey("−", KeyKind.OPERATOR, "减")),
        listOf(KeypadKey(".", KeyKind.DIGIT, "小数点"), KeypadKey("0", KeyKind.DIGIT, "0"), KeypadKey("(", KeyKind.OPERATOR, "左括号"), KeypadKey(")", KeyKind.OPERATOR, "右括号")),
        listOf(
            KeypadKey("AC", KeyKind.ACTION, "清除", span = 1),
            KeypadKey("⌫", KeyKind.ACTION, "退格", span = 1),
            KeypadKey("+", KeyKind.OPERATOR, "加", span = 1),
            KeypadKey("完成", KeyKind.CONFIRM, "完成", span = 1)
        )
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        keys.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEach { key ->
                    KeyButton(
                        key = key,
                        value = value,
                        onValueChange = onValueChange,
                        onConfirm = onConfirm,
                        modifier = Modifier.weight(key.span.toFloat())
                    )
                }
            }
        }
    }
}

@Composable
private fun KeyButton(
    key: KeypadKey,
    value: String,
    onValueChange: (String) -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier
) {
    // 键帽按功能分色，按下时叠加反馈色。
    val palette = LiquidColors.of(keypadIsDarkScheme())
    val textColor = when (key.kind) {
        KeyKind.DIGIT -> MaterialTheme.colorScheme.onSurface
        KeyKind.OPERATOR -> palette.brand
        KeyKind.ACTION -> MaterialTheme.colorScheme.onSurfaceVariant
        KeyKind.CONFIRM -> palette.onBrand
    }
    // 数字 22sp Normal；运算键 22sp SemiBold；图标键（AC / ⌫）按符号大小区分
    val textStyle = when (key.kind) {
        KeyKind.DIGIT -> TextStyle(fontWeight = FontWeight.Normal, fontSize = 22.sp)
        KeyKind.OPERATOR -> TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 22.sp)
        KeyKind.ACTION -> if (key.label == "⌫") {
            TextStyle(fontWeight = FontWeight.Normal, fontSize = 20.sp)
        } else {
            TextStyle(fontWeight = FontWeight.Medium, fontSize = 14.sp)
        }
        KeyKind.CONFIRM -> TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
    }

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val keyBackground = when (key.kind) {
        KeyKind.DIGIT -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f).compositeOver(keypadSheetColor())
        KeyKind.OPERATOR -> palette.brand.copy(alpha = 0.12f).compositeOver(keypadSheetColor())
        KeyKind.ACTION -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f).compositeOver(keypadSheetColor())
        KeyKind.CONFIRM -> palette.brand
    }
    val pressColor = if (pressed) {
        textColor.copy(alpha = 0.12f).compositeOver(keyBackground)
    } else keyBackground

    Box(
        modifier = modifier
            .height(52.dp)
            .clip(RoundedCornerShape(LiquidRadius.Xs))
            .background(pressColor)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = {
                    when (key.kind) {
                        KeyKind.CONFIRM -> onConfirm()
                        KeyKind.ACTION -> when (key.label) {
                            "AC" -> onValueChange("")
                            "⌫" -> onValueChange(value.dropLast(1))
                        }
                        KeyKind.OPERATOR, KeyKind.DIGIT ->
                            onValueChange(AmountExpressionEvaluator.appendToken(value, key.label))
                    }
                }
            )
            .semantics { contentDescription = key.description },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = key.label,
            style = textStyle,
            color = textColor,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

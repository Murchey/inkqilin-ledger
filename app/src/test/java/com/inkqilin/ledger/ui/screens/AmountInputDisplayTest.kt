package com.inkqilin.ledger.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AmountInputDisplayTest {
    @Test fun integerInputHasNoAutomaticDecimals() {
        assertEquals("0", AmountExpressionEvaluator.formatInputDisplay(""))
        assertEquals("123", AmountExpressionEvaluator.formatInputDisplay("123"))
        assertEquals("1,234", AmountExpressionEvaluator.formatInputDisplay("1234"))
    }

    @Test fun preservesExplicitDecimalPointAndDigits() {
        assertEquals("123.", AmountExpressionEvaluator.formatInputDisplay("123."))
        assertEquals("123.0", AmountExpressionEvaluator.formatInputDisplay("123.0"))
        assertEquals("0.05", AmountExpressionEvaluator.formatInputDisplay("0.05"))
        assertEquals("123", AmountExpressionEvaluator.formatInputDisplay("123.".dropLast(1)))
    }

    @Test fun expressionResultsKeepFractionalValues() {
        assertEquals("3", AmountExpressionEvaluator.formatInputDisplay("1+2"))
        assertEquals("0.50", AmountExpressionEvaluator.formatInputDisplay("1/2"))
    }

    @Test fun signedLiteralKeepsSignAndGrouping() {
        assertEquals("-123", AmountExpressionEvaluator.formatInputDisplay("-123"))
        assertEquals("-1,234.5", AmountExpressionEvaluator.formatInputDisplay("-1234.5"))
        assertEquals("-0.05", AmountExpressionEvaluator.formatInputDisplay("-0.05"))
        assertEquals("-0.", AmountExpressionEvaluator.formatInputDisplay("-0."))
        assertEquals("-5", AmountExpressionEvaluator.formatInputDisplay("3-8"))
    }

    @Test fun keypadRejectsNegativeByDefaultButAcceptsSignedBalanceEntry() {
        assertNull("默认键盘仍拒绝负数", amountKeypadResult("-12.5"))
        assertNull("默认键盘仍拒绝算出负数的算式", amountKeypadResult("12-30"))
        assertEquals(-12.5, amountKeypadResult("-12.5", allowNegative = true)!!, 0.0)
        assertEquals(-17.5, amountKeypadResult("10-22.5-5", allowNegative = true)!!, 0.0)
        assertEquals(12.5, amountKeypadResult("12.5", allowNegative = true)!!, 0.0)
        assertNull("非法表达式仍无效", amountKeypadResult("1+", allowNegative = true))
        assertNull("空白仍无效", amountKeypadResult("  ", allowNegative = true))
    }

    @Test fun unaryMinusCanBeTypedFromEmptyAndFlowsIntoTheBalanceField() {
        var expression = ""
        expression = AmountExpressionEvaluator.appendToken(expression, "−")
        assertEquals("-", expression)
        expression = AmountExpressionEvaluator.appendToken(expression, "1")
        expression = AmountExpressionEvaluator.appendToken(expression, "2")
        expression = AmountExpressionEvaluator.appendToken(expression, ".")
        expression = AmountExpressionEvaluator.appendToken(expression, "5")
        assertEquals("-12.5", expression)
        assertEquals(-12.5, amountKeypadResult(expression, allowNegative = true)!!, 0.0)
        assertEquals("-12.5", AmountExpressionEvaluator.formatForField(-12.5))
        assertEquals("-12", AmountExpressionEvaluator.formatForField(-12.0))
    }
}

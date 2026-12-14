package com.inkqilin.ledger.ui.screens

import org.junit.Assert.assertEquals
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
}

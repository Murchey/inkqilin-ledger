package com.inkqilin.ledger.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Rule
import org.junit.Test

class BankNameFieldTest {
    @get:Rule val rule = createComposeRule()

    @Test fun completesIssuerAndAcceptsCustomNames() {
        rule.setContent {
            MaterialTheme {
                var bank by remember { mutableStateOf("") }
                Column {
                    BankNameField(bank) { bank = it }
                    Text("已填写：" + bank)
                }
            }
        }
        rule.onNode(hasSetTextAction()).performClick().performTextInput("建行")
        rule.onNodeWithText("中国建设银行").performClick()
        rule.onNodeWithText("已填写：中国建设银行").assertExists()
        rule.onNode(hasSetTextAction()).performTextReplacement("自定义银行")
        rule.onNodeWithText("已填写：自定义银行").assertExists()
    }
}

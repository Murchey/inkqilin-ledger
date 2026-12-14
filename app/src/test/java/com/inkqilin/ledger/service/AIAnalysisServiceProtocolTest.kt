package com.inkqilin.ledger.service

import com.inkqilin.ledger.util.AiDataRange
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test
import org.json.JSONObject
import org.json.JSONArray
import java.time.ZoneId
import java.util.concurrent.TimeUnit

class AIAnalysisServiceProtocolTest {
    @Test fun analyzesUsingEachProtocolEnvelope() {
        MockWebServer().use { server ->
            server.start()
            for (mode in AiApiMode.entries) {
                val endpoint = AiApiProtocol.endpoint(server.url("/v1").toString(), mode)
                val report = JSONObject().put("score", 82).put("scoreLabel", "优秀").put("scoreExplanation", "测试").put("alerts", JSONArray()).toString()
                val response = when (mode) {
                    AiApiMode.OPENAI -> JSONObject().put("choices", JSONArray().put(
                        JSONObject().put("message", JSONObject().put("content", report))))
                    AiApiMode.RESPONSES -> JSONObject().put("output", JSONArray().put(
                        JSONObject().put("type", "message").put("content", JSONArray().put(
                            JSONObject().put("type", "output_text").put("text", report)))))
                    AiApiMode.ANTHROPIC -> JSONObject().put("content", JSONArray().put(
                        JSONObject().put("type", "text").put("text", report)))
                }
                server.enqueue(MockResponse().setBody(response.toString()))
                val result = kotlinx.coroutines.runBlocking {
                    AIAnalysisService.analyze(listOf(com.inkqilin.ledger.data.Transaction(amount = 12.0, category = "测试", note = "不应发送", date = System.currentTimeMillis(), type = com.inkqilin.ledger.data.TransactionType.EXPENSE)), AiDataRange.THIS_MONTH_AND_LAST, "test-key", endpoint, "model", mode, 1, OkHttpClient.Builder().callTimeout(5, TimeUnit.SECONDS).build())
                }
                assertEquals(82, result.score)
                val request = checkNotNull(server.takeRequest(5, TimeUnit.SECONDS))
                assertEquals("/v1/" + mode.endpoint, request.path)
                assertNotNull(request.getHeader(if (mode == AiApiMode.ANTHROPIC) "x-api-key" else "Authorization"))
            }
        }
    }

    @Test fun analysisSummaryDoesNotContainNotesOrMixCurrency() {
        val now = java.time.LocalDate.of(2026, 12, 14).atStartOfDay(ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli()
        val prompt = buildAnalysisPrompt(listOf(
            com.inkqilin.ledger.data.Transaction(amount = 3.0, category = "餐饮", note = "私人备注", date = now, type = com.inkqilin.ledger.data.TransactionType.EXPENSE, currency = "CNY"),
            com.inkqilin.ledger.data.Transaction(amount = 7.0, category = "出行", note = "另一个备注", date = now, type = com.inkqilin.ledger.data.TransactionType.EXPENSE, currency = "USD"),
        ), AiDataRange.THIS_MONTH_AND_LAST, 1, now, ZoneId.of("Asia/Shanghai"))
        assertFalse(prompt.contains("私人备注"))
        assertFalse(prompt.contains("另一个备注"))
        assertTrue(prompt.contains("CNY"))
        assertTrue(prompt.contains("USD"))
    }
}

package com.inkqilin.ledger.ui.screens

import com.inkqilin.ledger.data.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.Assert.fail
import org.junit.Assert.assertTrue
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import java.util.concurrent.TimeUnit

class OcrRecognitionTest {
    private fun response(content: String, finishReason: String = "stop") = """
        {"choices":[{"finish_reason":"$finishReason","message":{"content":${org.json.JSONObject.quote(content)}}}]}
    """.trimIndent()

    @Test fun appendsEndpointOnceToBaseUrl() {
        assertEquals("https://api.example.com/v1/chat/completions", ocrCompletionUrl("https://api.example.com/v1/"))
        assertEquals("https://api.example.com/v1/chat/completions", ocrCompletionUrl("https://api.example.com"))
        assertEquals("https://api.example.com/v1/chat/completions", ocrCompletionUrl("https://api.example.com/v1/chat/completions"))
    }

    @Test fun rejectsBaseUrlWithCredentialsOrQuery() {
        listOf("https://user:pass@example.com/v1", "https://example.com/v1?key=abc", "not-a-url").forEach { url ->
            try { ocrCompletionUrl(url); fail("expected invalid URL") }
            catch (_: IllegalArgumentException) { }
        }
    }

    @Test fun parsesTransactionsFromJsonCodeFenceAndCurrencyAmount() {
        val content = "```json\n[{\"date\":\"2026-12-01\",\"amount\":\"¥1,234.50\",\"category\":\"餐饮\",\"note\":\"午饭\",\"type\":\"EXPENSE\"}]\n```"
        val result = parseOcrResponse(response(content))
        assertEquals(1, result.size)
        assertEquals(1234.50, result.single().amount, 0.001)
        assertEquals(TransactionType.EXPENSE, result.single().type)
    }

    @Test fun acceptsMultimodalTextBlocksAndIncomeChineseType() {
        val body = """{"choices":[{"finish_reason":"stop","message":{"content":[{"type":"text","text":"[{\"date\":\"2026-12-02\",\"amount\":88,\"type\":\"收入\"}]"}]}}]}"""
        val result = parseOcrResponse(body)
        assertEquals(TransactionType.INCOME, result.single().type)
        assertEquals("其他", result.single().category)
    }

    @Test fun postsToConfiguredEndpointAndSurfacesHttpErrors() {
        MockWebServer().use { server ->
            server.start()
            val client = OkHttpClient.Builder().callTimeout(5, TimeUnit.SECONDS).build()
            val endpoint = ocrCompletionUrl(server.url("/v1").toString())
            server.enqueue(MockResponse().setBody(response("[]")))
            val payload = runBlocking { requestOcrCompletion(client, endpoint, " test-key ", "{}") }
            assertTrue(parseOcrResponse(payload).isEmpty())
            val request = checkNotNull(server.takeRequest(5, TimeUnit.SECONDS))
            assertEquals("/v1/chat/completions", request.path)
            assertEquals("Bearer test-key", request.getHeader("Authorization"))
            for (code in listOf(401, 404, 429)) {
                server.enqueue(MockResponse().setResponseCode(code))
                val error = runCatching { runBlocking { requestOcrCompletion(client, endpoint, "test-key", "{}") } }.exceptionOrNull()
                assertTrue(error is IllegalArgumentException)
                assertTrue(error?.message.orEmpty().contains("HTTP $code"))
            }
        }
    }

    @Test fun rejectsTruncatedAndInvalidAmountsAndDates() {
        listOf(
            response("[]", "length"),
            response("[{\"date\":\"2026-12-01\",\"amount\":-1}]"),
            response("[{\"date\":\"2026-02-30\",\"amount\":1}]"),
        ).forEach { body ->
            try { parseOcrResponse(body); fail("expected invalid OCR response") }
            catch (_: IllegalArgumentException) { }
        }
    }
}

package com.inkqilin.ledger.service

import com.inkqilin.ledger.data.Transaction
import com.inkqilin.ledger.data.TransactionType
import com.inkqilin.ledger.util.AiDataRange
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resumeWithException
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

data class AiAlert(
    val title: String,
    val detail: String,
    val percent: String,
    val severity: String
)

data class AiAnalysisResult(
    val score: Int,
    val scoreLabel: String,
    val scoreExplanation: String,
    val alerts: List<AiAlert>,
    val rangeLabel: String? = null,
    val generatedAt: Long? = null,
)

object AIAnalysisService {

    private val client = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .callTimeout(90, TimeUnit.SECONDS)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun analyze(
        allTransactions: List<Transaction>,
        dataRange: AiDataRange,
        apiKey: String,
        baseUrl: String,
        model: String,
        mode: AiApiMode = AiApiMode.OPENAI,
        monthStartDay: Int = 1,
        httpClient: OkHttpClient = client,
    ): AiAnalysisResult = withContext(Dispatchers.IO) {
        val prompt = buildAnalysisPrompt(allTransactions, dataRange, monthStartDay)

        val request = AiApiProtocol.request(baseUrl, mode, apiKey, AiApiProtocol.body(mode, model, prompt))
        val call = httpClient.newCall(request)
        val body = suspendCancellableCoroutine<String> { continuation ->
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) { continuation.resumeWithException(e) }
                override fun onResponse(call: Call, response: Response) {
                    continuation.resumeWith(runCatching {
                        response.use {
                            check(it.isSuccessful) { "API 请求失败（HTTP " + it.code + "）" }
                            checkNotNull(it.body).string()
                        }
                    })
                }
            })
        }
        val content = AiApiProtocol.text(body, mode)

        parseAiResponse(content)
    }

    internal fun parseAiResponse(content: String): AiAnalysisResult {
        val jsonRegex = Regex("```(?:json)?\\s*([\\s\\S]*?)\\s*```", RegexOption.MULTILINE)
        val match = jsonRegex.find(content)
        val jsonString = (match?.groupValues?.get(1) ?: content).trim()

        val cleanedJson = jsonString
            .replace(Regex("^[^{]*"), "")
            .replace(Regex("[^}]*$"), "")

        val obj = JSONObject(cleanedJson)

        val score = obj.getInt("score").also { require(it in 0..100) }
        val scoreLabel = obj.optString("scoreLabel", when {
            score >= 80 -> "优秀"
            score >= 70 -> "良好"
            score >= 60 -> "一般"
            else -> "需关注"
        })
        val scoreExplanation = obj.getString("scoreExplanation").trim().also { require(it.isNotEmpty()) }

        val alertsArray = obj.optJSONArray("alerts") ?: JSONArray()
        val alerts = (0 until minOf(alertsArray.length(), 3)).mapNotNull { i ->
            try {
                val alertObj = alertsArray.getJSONObject(i)
                AiAlert(
                    title = alertObj.optString("title", ""),
                    detail = alertObj.optString("detail", ""),
                    percent = alertObj.optString("percent", ""),
                    severity = alertObj.optString("severity", "info")
                )
            } catch (_: Exception) {
                null
            }
        }

        return AiAnalysisResult(
            score = score,
            scoreLabel = scoreLabel,
            scoreExplanation = scoreExplanation,
            alerts = alerts
        )
    }

    fun serializeAlerts(alerts: List<AiAlert>): String {
        val array = JSONArray()
        alerts.forEach { alert ->
            array.put(JSONObject().apply {
                put("title", alert.title)
                put("detail", alert.detail)
                put("percent", alert.percent)
                put("severity", alert.severity)
            })
        }
        return array.toString()
    }

    fun deserializeAlerts(json: String): List<AiAlert> {
        if (json.isBlank()) return emptyList()
        return try {
            val array = JSONArray(json)
            (0 until array.length()).mapNotNull { i ->
                try {
                    val obj = array.getJSONObject(i)
                    AiAlert(
                        title = obj.optString("title", ""),
                        detail = obj.optString("detail", ""),
                        percent = obj.optString("percent", ""),
                        severity = obj.optString("severity", "info")
                    )
                } catch (_: Exception) {
                    null
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}

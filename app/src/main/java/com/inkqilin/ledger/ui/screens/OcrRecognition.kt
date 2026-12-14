package com.inkqilin.ledger.ui.screens

import com.inkqilin.ledger.service.AiApiMode
import com.inkqilin.ledger.service.AiApiProtocol

import java.io.IOException
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.OkHttpClient
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.inkqilin.ledger.data.TransactionType

internal fun ocrCompletionUrl(baseUrl: String): String = AiApiProtocol.endpoint(baseUrl, AiApiMode.OPENAI)

internal fun parseOcrResponse(body: String, today: Date = Date(), mode: AiApiMode = AiApiMode.OPENAI): List<RecognizedTransaction> {
    val raw = AiApiProtocol.text(body, mode).trim()
    val fence = "`".repeat(3)
    val fenced = Regex("$fence(?:json)?\\s*([\\s\\S]*?)$fence", RegexOption.IGNORE_CASE)
        .find(raw)?.groupValues?.get(1)?.trim() ?: raw
    val payload = when {
        fenced.startsWith("[") -> JSONArray(fenced)
        fenced.startsWith("{") -> JSONObject(fenced).getJSONArray("transactions")
        else -> throw IllegalArgumentException("识别服务返回了非 JSON 结果，请确认模型支持图片识别")
    }
    val format = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
    return (0 until payload.length()).map { index ->
        val row = payload.getJSONObject(index)
        val amountText = row.optString("amount").trim().replace(",", "").removePrefix("¥").removePrefix("￥").trim()
        val decimal = amountText.toBigDecimalOrNull()
            ?: throw IllegalArgumentException("第 ${index + 1} 笔金额无效")
        require(decimal >= BigDecimal.ZERO && decimal.toDouble().isFinite()) { "识别结果包含无效金额" }
        val dateText = row.optString("date").trim()
        val date = if (dateText.isBlank() || row.isNull("date")) today else {
            val position = ParsePosition(0)
            format.parse(dateText, position)?.takeIf { position.index == dateText.length }
                ?: throw IllegalArgumentException("识别结果日期无效，请使用 YYYY-MM-DD 格式")
        }
        val type = when (row.optString("type", "EXPENSE").trim().uppercase(Locale.ROOT)) {
            "INCOME", "收入" -> TransactionType.INCOME
            "EXPENSE", "支出" -> TransactionType.EXPENSE
            else -> throw IllegalArgumentException("识别结果包含未知收支类型")
        }
        RecognizedTransaction(date, decimal.toDouble(), row.optString("category", "其他").takeUnless { row.isNull("category") || it.isBlank() } ?: "其他", row.optString("note").takeUnless { row.isNull("note") }.orEmpty(), type)
    }
}

internal suspend fun requestOcrCompletion(client: OkHttpClient, endpoint: String, apiKey: String, json: String, mode: AiApiMode = AiApiMode.OPENAI): String {
    val request = AiApiProtocol.request(endpoint, mode, apiKey, JSONObject(json))

    val call = client.newCall(request)
    return suspendCancellableCoroutine<String> { continuation ->
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                continuation.resumeWithException(e)
            }
            override fun onResponse(call: Call, response: Response) {
                val result = runCatching {
                    response.use {
                        if (!it.isSuccessful) throw IllegalArgumentException(ocrHttpError(it.code))
                        it.body?.string() ?: throw IllegalArgumentException("识别服务返回空响应")
                    }
                }
                continuation.resumeWith(result)
            }
        })
    }
}

private fun ocrHttpError(code: Int): String = when (code) {
    401, 403 -> "OCR API Key 无效或无模型访问权限（HTTP $code）"
    404 -> "找不到 OCR 接口或模型，请检查地址和模型名（HTTP 404）"
    429 -> "识别服务请求过多或额度不足（HTTP 429）"
    400, 415, 422 -> "识别服务拒绝请求，请检查所选模型是否支持图片（HTTP $code）"
    else -> "识别服务请求失败（HTTP $code）"
}

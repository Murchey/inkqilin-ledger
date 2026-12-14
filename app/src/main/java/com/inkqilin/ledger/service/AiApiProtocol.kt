package com.inkqilin.ledger.service

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/** Existing installations default to Chat Completions. */
enum class AiApiMode(val label: String, val endpoint: String) {
    OPENAI("OpenAI Chat Completions", "chat/completions"),
    RESPONSES("OpenAI Responses", "responses"),
    ANTHROPIC("Anthropic Messages", "messages");

    companion object {
        fun fromStored(value: String?): AiApiMode = entries.firstOrNull { it.name == value } ?: OPENAI
    }
}

object AiApiProtocol {
    fun endpoint(baseUrl: String, mode: AiApiMode): String {
        val url = baseUrl.trim().toHttpUrlOrNull() ?: throw IllegalArgumentException("API 地址无效")
        require(url.query == null && url.fragment == null && url.username.isEmpty() && url.password.isEmpty()) { "请使用不含认证信息或查询参数的 API 地址" }
        var path = url.encodedPath.trimEnd('/')
        for (suffix in listOf("/chat/completions", "/responses", "/messages")) {
            if (path.endsWith(suffix)) { path = path.removeSuffix(suffix); break }
        }
        if (path.isEmpty()) path = "/v1"
        return url.newBuilder().encodedPath("$path/" + mode.endpoint).build().toString()
    }

    fun body(mode: AiApiMode, model: String, prompt: String, imageBase64: String? = null): JSONObject {
        require(model.isNotBlank()) { "请填写模型名称" }
        val content = JSONArray()
        when (mode) {
            AiApiMode.OPENAI -> {
                content.put(JSONObject().put("type", "text").put("text", prompt))
                imageBase64?.let { content.put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$it"))) }
            }
            AiApiMode.RESPONSES -> {
                content.put(JSONObject().put("type", "input_text").put("text", prompt))
                imageBase64?.let { content.put(JSONObject().put("type", "input_image").put("image_url", "data:image/jpeg;base64,$it")) }
            }
            AiApiMode.ANTHROPIC -> {
                content.put(JSONObject().put("type", "text").put("text", prompt))
                imageBase64?.let { content.put(JSONObject().put("type", "image").put("source", JSONObject().put("type", "base64").put("media_type", "image/jpeg").put("data", it))) }
            }
        }
        val message = JSONObject().put("role", "user").put("content", content)
        return JSONObject().put("model", model.trim()).apply {
            if (mode == AiApiMode.RESPONSES) put("input", JSONArray().put(message))
            else put("messages", JSONArray().put(message))
            if (mode == AiApiMode.ANTHROPIC) put("max_tokens", 8192)
        }
    }

    fun request(baseUrl: String, mode: AiApiMode, apiKey: String, body: JSONObject): Request =
        Request.Builder().url(endpoint(baseUrl, mode)).apply {
            if (mode == AiApiMode.ANTHROPIC) {
                header("x-api-key", apiKey.trim())
                header("anthropic-version", "2023-06-01")
            } else header("Authorization", "Bearer "+apiKey.trim())
        }.post(body.toString().toRequestBody("application/json".toMediaType())).build()

    fun text(body: String, mode: AiApiMode): String {
        val root = JSONObject(body)
        require(!root.has("error") || root.isNull("error")) { "API 返回错误，请检查模型和配置" }
        when (mode) {
            AiApiMode.OPENAI -> {
                val choice = root.getJSONArray("choices").getJSONObject(0)
                require(choice.optString("finish_reason") != "length") { "模型输出被截断，请减少单次识别内容" }
                return contentText(choice.getJSONObject("message").get("content"))
            }
            AiApiMode.RESPONSES -> {
                require(root.optString("status") !in listOf("incomplete", "failed", "cancelled")) { "Responses 输出未完成，请检查模型或减少识别内容" }
                val output = root.optJSONArray("output") ?: JSONArray()
                val texts = (0 until output.length()).mapNotNull { i ->
                    val item = output.getJSONObject(i)
                    if (item.optString("type") == "message") contentText(item.opt("content")) else null
                }
                return texts.joinToString("\n").ifBlank { root.optString("output_text") }.also { require(it.isNotBlank()) { "模型未返回文本结果" } }
            }
            AiApiMode.ANTHROPIC -> {
                require(root.optString("stop_reason") != "max_tokens") { "模型输出被截断，请减少单次识别内容" }
                return contentText(root.getJSONArray("content"))
            }
        }
    }

    private fun contentText(value: Any?): String = when (value) {
        is String -> value
        is JSONArray -> (0 until value.length()).mapNotNull { i ->
            val block = value.optJSONObject(i)
            block?.optString("text")?.takeIf { block.optString("type") in listOf("text", "output_text") }
        }.joinToString("\n")
        else -> ""
    }.also { require(it.isNotBlank()) { "模型未返回文本结果" } }
}

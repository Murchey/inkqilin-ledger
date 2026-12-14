package com.inkqilin.ledger.service

import org.junit.Assert.*
import org.junit.Test
import org.json.JSONArray
import org.json.JSONObject

class AiApiProtocolTest {
    @Test fun modesUseCorrectEndpointAndHeaders() {
        for (mode in AiApiMode.entries) {
            val request = AiApiProtocol.request("https://example.org/v1/", mode, "key", AiApiProtocol.body(mode, "model", "prompt", "YWJj"))
            assertEquals("/v1/" + mode.endpoint, request.url.encodedPath)
            if (mode == AiApiMode.ANTHROPIC) {
                assertEquals("key", request.header("x-api-key"))
                assertEquals("2023-06-01", request.header("anthropic-version"))
                assertNull(request.header("Authorization"))
            } else assertEquals("Bearer key", request.header("Authorization"))
        }
        assertEquals(AiApiMode.OPENAI, AiApiMode.fromStored(null))
    }

    @Test fun imagePayloadMatchesProtocol() {
        val chat = AiApiProtocol.body(AiApiMode.OPENAI, "model", "prompt", "YWJj")
        val responses = AiApiProtocol.body(AiApiMode.RESPONSES, "model", "prompt", "YWJj")
        val anthropic = AiApiProtocol.body(AiApiMode.ANTHROPIC, "model", "prompt", "YWJj")
        assertEquals("image_url", chat.getJSONArray("messages").getJSONObject(0).getJSONArray("content").getJSONObject(1).getString("type"))
        assertEquals("input_image", responses.getJSONArray("input").getJSONObject(0).getJSONArray("content").getJSONObject(1).getString("type"))
        assertEquals("YWJj", anthropic.getJSONArray("messages").getJSONObject(0).getJSONArray("content").getJSONObject(1).getJSONObject("source").getString("data"))
    }

    @Test fun parsesThreeResponseEnvelopes() {
        val message = JSONObject().put("type", "message").put("role", "assistant").put("content", JSONArray().put(JSONObject().put("type", "output_text").put("text", "[]")))
        assertEquals("[]", AiApiProtocol.text(JSONObject().put("output", JSONArray().put(message)).toString(), AiApiMode.RESPONSES))
        assertEquals("[]", AiApiProtocol.text(JSONObject().put("content", JSONArray().put(JSONObject().put("type", "text").put("text", "[]"))).toString(), AiApiMode.ANTHROPIC))
        assertEquals("[]", AiApiProtocol.text("""{"choices":[{"message":{"content":"[]"}}]}""", AiApiMode.OPENAI))
    }
}

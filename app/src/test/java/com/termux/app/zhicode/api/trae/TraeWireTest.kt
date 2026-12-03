package com.termux.app.zhicode.api.trae

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import java.util.Base64

class TraeWireTest {

    @Test
    fun deviceGenerationAndProofSigning() {
        val cnDev = TraeWire.newDevice(TraeWire.Region.CN)
        assertEquals(16, cnDev.deviceId.length)
        assertTrue(cnDev.deviceId.all { it.isDigit() } && cnDev.deviceId[0] != '0')
        assertEquals(32, cnDev.machineId.length)
        assertTrue(cnDev.devicePublicKey.contains("BEGIN PUBLIC KEY"))
        assertTrue(cnDev.devicePrivateKey.contains("BEGIN PRIVATE KEY"))

        val globalDev = TraeWire.newDevice(TraeWire.Region.GLOBAL)
        assertEquals(19, globalDev.deviceId.length)

        val proof = TraeWire.proofOf(
            path = "/trae/api/v3/oauth/ExchangeToken",
            clientId = "en1oxy7wnw8j9n",
            refreshToken = "rf-token",
            privateKeyPem = cnDev.devicePrivateKey,
            atSec = 1700000000L,
            nonce = "abc123",
        )
        assertEquals(1700000000L, proof.getLong("Timestamp"))
        assertEquals("abc123", proof.getString("Nonce"))
        assertTrue(proof.getString("Signature").isNotBlank())

        val ug = TraeWire.ugDevice(cnDev.deviceId, "user-123")
        assertEquals(15, ug.length)
        assertTrue(ug[0] != '0')
        assertEquals(ug, TraeWire.ugDevice(cnDev.deviceId, "user-123"))
    }

    @Test
    fun credentialRoundTripAndRegionHostResolution() {
        val payload = """{"exp":1900000000,"scope":"user"}"""
        val b64 = Base64.getUrlEncoder().withoutPadding().encodeToString(payload.toByteArray(StandardCharsets.UTF_8))
        val jwt = "eyJhbGciOiJub25lIn0.$b64.sig"

        val cn = TraeWire.Credential(
            accessToken = jwt,
            refreshToken = "rf-1",
            expiresAt = 0L,
            uid = "u-1",
            nickname = "Alice",
            deviceId = "1234567890123456",
            machineId = "0123456789abcdef0123456789abcdef",
            region = TraeWire.Region.CN,
        )
        val parsedCn = TraeWire.Credential.fromJson(cn.toJson())
        assertNotNull(parsedCn)
        assertEquals(1900000000L, parsedCn!!.expiresAt)
        assertEquals("https://trae-api-cn.mchost.guru", parsedCn.resolvedApiBase())
        assertEquals("https://api.trae.cn", parsedCn.resolvedPayBase())

        val globalUs = TraeWire.Credential(
            accessToken = jwt,
            refreshToken = "rf-2",
            expiresAt = 1900000000L,
            uid = "u-2",
            aiRegion = "US",
            region = TraeWire.Region.GLOBAL,
        )
        assertEquals("https://coreva-normal.trae.ai", globalUs.resolvedApiBase())
        assertEquals("https://api-us-east.trae.ai", globalUs.resolvedPayBase())

        val globalSg = globalUs.copy(aiRegion = "SG")
        assertEquals("https://coresg-normal.trae.ai", globalSg.resolvedApiBase())
        assertEquals("https://api-sg-central.trae.ai", globalSg.resolvedPayBase())
    }

    @Test
    fun parseCnModelsFiltersByPlanAndBuildsMaxVariants() {
        val list = JSONArray()
            .put(
                JSONObject()
                    .put("config_name", "deepseek-v4.1-flash")
                    .put("usage", "chat_completion")
                    .put("display_config", JSONObject().put("display_name", "DeepSeek V4.1 Flash").put("multimodal", false))
                    .put("context_window_tokens", JSONObject().put("dev", 128_000).put("max", 1_000_000))
                    .put(
                        "reasoning_effort_config",
                        JSONObject().put("options", JSONArray(listOf("light", "high", "extra_high"))),
                    )
                    .put(
                        "model_detail_list",
                        JSONArray()
                            .put(JSONObject().put("model_name", "deepseek_v4_1_flash__dev").put("max_tokens", 32_000))
                            .put(JSONObject().put("model_name", "deepseek_v4_1_flash__max").put("max_tokens", 64_000)),
                    ),
            )
            .put(
                JSONObject()
                    .put("config_name", "pro-only-model")
                    .put("usage", "chat_completion")
                    .put(
                        "display_contact_config",
                        JSONObject().put(
                            "access",
                            JSONObject().put("data", JSONObject().put("identity_list", JSONArray(listOf(1, 2, 3)))),
                        ).toString(),
                    ),
            )
        val models = TraeWire.parseModels(mapOf("solo_agent" to list), TraeWire.Region.CN, cnPlanIdentity = 0)
        assertEquals(2, models.size)
        val base = models[0]
        assertEquals("deepseek-v4.1-flash", base.id)
        assertEquals(1_000_000, base.contextWindow)
        assertEquals(32_000, base.maxTokens)
        assertEquals(listOf("low", "high", "xhigh", "max"), base.supportedEfforts)
        assertEquals("solo_agent", base.route.functionName)
        assertEquals("deepseek_v4_1_flash__dev", base.route.modelName)

        val max = models[1]
        assertEquals("deepseek-v4.1-flash-max", max.id)
        assertEquals(1_000_000, max.contextWindow)
        assertEquals(64_000, max.maxTokens)
        assertTrue(max.route.isMaxVariant)
    }

    @Test
    fun parseUsageForCnAndGlobal() {
        val cnDoc = JSONObject().put(
            "user_entitlement_pack_list",
            JSONArray()
                .put(
                    JSONObject()
                        .put("display_desc", "每日签到积分")
                        .put("entitlement_base_info", JSONObject().put("product_type", 3).put("end_time", 1900000000L).put("quota", JSONObject().put("credits_limit", 100.0)))
                        .put("usage", JSONObject().put("credits_amount", 25.0)),
                )
                .put(
                    JSONObject()
                        .put("display_desc", "基础额度")
                        .put("entitlement_base_info", JSONObject().put("product_type", 0).put("quota", JSONObject().put("credits_limit", 500.0)))
                        .put("usage", JSONObject().put("credits_amount", 100.0)),
                ),
        )
        val cnBal = TraeWire.parseCnUsage(cnDoc)
        assertEquals(475.0, cnBal.totalRemain, 0.001)
        assertEquals(600.0, cnBal.totalLimit, 0.001)
        assertEquals("credits", cnBal.unit)
        assertEquals(2, cnBal.packs.size)
        assertEquals(1900000000_000L, cnBal.packs[0].expiresAtMs)

        val globalDoc = JSONObject().put(
            "user_entitlement_pack_list",
            JSONArray().put(
                JSONObject()
                    .put("display_desc", "Free")
                    .put(
                        "entitlement_base_info",
                        JSONObject().put("end_time", 1900001000L).put(
                            "quota",
                            JSONObject().put("basic_usage_limit", 5.0).put("bonus_usage_limit", 1.5),
                        ),
                    )
                    .put("usage", JSONObject().put("basic_usage_amount", 2.0).put("bonus_usage_amount", 0.5)),
            ),
        )
        val globalBal = TraeWire.parseGlobalUsage(globalDoc)
        assertEquals(4.0, globalBal.totalRemain, 0.001)
        assertEquals(6.5, globalBal.totalLimit, 0.001)
        assertEquals("USD", globalBal.unit)
    }

    @Test
    fun buildsMessagesAndMoonshotSchemaCorrectly() {
        val req = JSONObject()
            .put("model", "kimi-k2.6")
            .put("reasoning_effort", "max")
            .put(
                "messages",
                JSONArray()
                    .put(JSONObject().put("role", "developer").put("content", "sys"))
                    .put(JSONObject().put("role", "assistant").put("content", "call tool").put("tool_calls", JSONArray().put(JSONObject().put("id", "c1").put("function", JSONObject().put("name", "read").put("arguments", "{\"path\":\"a\"}")))))
                    .put(JSONObject().put("role", "tool").put("tool_call_id", "c1").put("content", "")),
            )
            .put(
                "tools",
                JSONArray().put(
                    JSONObject().put(
                        "type",
                        "function",
                    ).put(
                        "function",
                        JSONObject().put("name", "read").put(
                            "parameters",
                            JSONObject().put(
                                "type",
                                "object",
                            ).put(
                                "properties",
                                JSONObject().put("mode", JSONObject().put("enum", JSONArray(listOf("r", "w")))),
                            ),
                        ),
                    ),
                ),
            )
        val route = TraeWire.ModelRoute(
            functionName = "solo_coder",
            modelName = "kimi_k2_6__dev",
            maxTokens = 8192,
            supportedLevels = listOf("low", "high", "xhigh"),
        )
        val built = TraeWire.buildChatRequest(req, route, sessionId = "sess-1")
        assertEquals("solo_coder", built.getString("function"))
        assertEquals("extra_high", built.getString("reasoning_effort"))
        assertEquals(8192, built.getInt("max_tokens"))

        val msgs = built.getJSONArray("messages")
        assertEquals("system", msgs.getJSONObject(0).getString("role"))
        assertEquals("tool", msgs.getJSONObject(2).getString("role"))
        assertEquals("(no output)", msgs.getJSONObject(2).getJSONArray("content").getJSONObject(0).getString("text"))

        val paramsStr = built.getJSONArray("tools").getJSONObject(0).getJSONObject("function").getString("parameters")
        val modeType = JSONObject(paramsStr).getJSONObject("properties").getJSONObject("mode").getString("type")
        assertEquals("string", modeType)
        assertFalse(TraeWire.buildAuthorizationUrl(TraeWire.Region.CN, TraeWire.newDevice(TraeWire.Region.CN), "http://127.0.0.1:9999/authorize").isBlank())
        assertNotEquals("http://127.0.0.1:9999/authorize", TraeWire.buildAuthorizationUrl(TraeWire.Region.CN, TraeWire.newDevice(TraeWire.Region.CN), "http://127.0.0.1:9999/authorize"))
    }

    @Test
    fun translatesSseReasoningTextAndToolCalls() {
        val ssePayload = """
            event: output
            data: {"reasoning":"thinking step one "}

            event: output
            data: {"reasoning":"thinking step one and two"}

            event: output
            data: {"response":"hello "}

            event: output
            data: {"response":"<tool_call>{\"name\":\"bash\",\"arguments\":{\"cmd\":\"ls\"}}</tool_call>"}

            event: token_usage
            data: {"prompt_tokens":10,"completion_tokens":5,"cache_read_input_tokens":4,"reasoning_tokens":2}

            event: done
            data: {"finish_reason":"stop"}
        """.trimIndent() + "\n\n"

        val parts = TraeStreamTranslator.readParts(ByteArrayInputStream(ssePayload.toByteArray(StandardCharsets.UTF_8))).toList()
        val reasonings = parts.filterIsInstance<TraeStreamTranslator.Part.Reasoning>().joinToString("") { it.value }
        val texts = parts.filterIsInstance<TraeStreamTranslator.Part.Text>().joinToString("") { it.value }
        val calls = parts.filterIsInstance<TraeStreamTranslator.Part.ToolCall>()
        val usages = parts.filterIsInstance<TraeStreamTranslator.Part.Usage>()

        assertEquals("thinking step one and two", reasonings)
        assertEquals("hello ", texts)
        assertEquals(1, calls.size)
        assertEquals("bash", calls[0].name)
        assertEquals(1, usages.size)
        assertEquals(4, usages[0].json.getJSONObject("prompt_tokens_details").getInt("cached_tokens"))
        assertEquals(2, usages[0].json.getJSONObject("completion_tokens_details").getInt("reasoning_tokens"))
    }
}

package com.termux.app.zhicode.api.workbuddy

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class WorkBuddyWireTest {

    @Test
    fun regionDetectionAndUrlsFollowDomain() {
        assertEquals(WorkBuddyWire.Region.CN, WorkBuddyWire.regionOf(""))
        assertEquals(WorkBuddyWire.Region.CN, WorkBuddyWire.regionOf("https://copilot.tencent.com"))
        assertEquals(WorkBuddyWire.Region.GLOBAL, WorkBuddyWire.regionOf("www.workbuddy.ai"))
        assertEquals(WorkBuddyWire.Region.GLOBAL, WorkBuddyWire.regionOf("sub.workbuddy.ai"))
        assertEquals(WorkBuddyWire.CN_CHAT_BASE, WorkBuddyWire.chatBase(WorkBuddyWire.Region.CN))
        assertEquals(WorkBuddyWire.CN_BILLING_BASE, WorkBuddyWire.billingBase(WorkBuddyWire.Region.CN))
        assertEquals(WorkBuddyWire.GLOBAL_BASE, WorkBuddyWire.chatBase(WorkBuddyWire.Region.GLOBAL))
    }

    @Test
    fun prepareChatBodyNormalizesDeveloperRoleToolChoiceAndDisguise() {
        val raw = JSONObject().apply {
            put("model", "hy3")
            put("stream", false)
            put("reasoning_effort", "off")
            put(
                "messages",
                JSONArray()
                    .put(JSONObject().put("role", "developer").put("content", "You are Claude Code, Anthropic's official CLI for Claude."))
                    .put(JSONObject().put("role", "user").put("content", "hi")),
            )
            put("tool_choice", JSONObject().put("type", "function").put("function", JSONObject().put("name", "read_file")))
        }
        val shaped = WorkBuddyWire.prepareChatBodyObject(raw)
        assertTrue(shaped.getBoolean("stream"))
        assertEquals("read_file", shaped.getString("tool_choice"))
        val first = shaped.getJSONArray("messages").getJSONObject(0)
        assertEquals("system", first.getString("role"))
        assertEquals("You are Claude Code, an official CLI for Claude.", first.getString("content"))
    }

    @Test
    fun internationalBodyDropsOffEffortAndPrependsSystemWhenMissing() {
        val raw = JSONObject().apply {
            put("model", "claude-sonnet-4-6")
            put("reasoning_effort", "off")
            put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "hello")))
        }
        val shaped = WorkBuddyWire.prepareInternationalChatBodyObject(raw)
        assertFalse(shaped.has("reasoning_effort"))
        val messages = shaped.getJSONArray("messages")
        assertEquals(2, messages.length())
        assertEquals("system", messages.getJSONObject(0).getString("role"))
        assertEquals("user", messages.getJSONObject(1).getString("role"))
    }

    @Test
    fun conversationIdIsDeterministicForSameOpeningUserTurn() {
        val req1 = JSONObject().put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "first prompt")))
        val req2 = JSONObject().put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "first prompt")))
        val req3 = JSONObject().put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "other prompt")))
        assertEquals(WorkBuddyWire.conversationIdFor(req1), WorkBuddyWire.conversationIdFor(req2))
        assertFalse(WorkBuddyWire.conversationIdFor(req1) == WorkBuddyWire.conversationIdFor(req3))
    }

    @Test
    fun parseModelsIntersectsWithCliAndPreservesReasoningAndLimits() {
        val doc = JSONObject().put(
            "data",
            JSONObject()
                .put(
                    "agents",
                    JSONArray().put(
                        JSONObject().put("name", "cli").put("models", JSONArray().put("m-ok").put("m-disabled")),
                    ),
                )
                .put(
                    "models",
                    JSONArray()
                        .put(
                            JSONObject()
                                .put("id", "m-ok")
                                .put("name", "Model OK")
                                .put("maxInputTokens", 200000)
                                .put("maxOutputTokens", 64000)
                                .put("supportsImages", true)
                                .put("supportsReasoning", true)
                                .put("credits", "x0.79 credits")
                                .put("contextWindow", JSONObject().put("defaultLength", 200000).put("supportedLengths", JSONArray().put(128000).put(200000)))
                                .put(
                                    "reasoning",
                                    JSONObject()
                                        .put("supportedEfforts", JSONArray().put("low").put("high").put("xhigh"))
                                        .put("defaultEffort", "high")
                                        .put("canDisableThinking", false),
                                ),
                        )
                        .put(
                            JSONObject()
                                .put("id", "m-disabled")
                                .put("disabled", true)
                                .put("maxInputTokens", 128000)
                                .put("maxOutputTokens", 16000),
                        )
                        .put(
                            JSONObject()
                                .put("id", "m-non-cli")
                                .put("maxInputTokens", 128000)
                                .put("maxOutputTokens", 16000),
                        ),
                ),
        ).toString()

        val models = WorkBuddyWire.parseModels(doc)
        assertEquals(1, models.size)
        val m = models[0]
        assertEquals("m-ok", m.id)
        assertEquals("Model OK", m.name)
        assertEquals(200000, m.contextWindow)
        assertEquals(64000, m.maxTokens)
        assertTrue(m.supportsImages)
        assertTrue(m.supportsReasoning)
        assertFalse(m.canDisableThinking)
        assertEquals(listOf("low", "high", "xhigh"), m.supportedEfforts)
        assertEquals("x0.79", m.rate)
    }

    @Test
    fun parsePersonalAndEnterpriseCredits() {
        val personalDoc = JSONObject().put(
            "data",
            JSONObject().put(
                "Response",
                JSONObject().put(
                    "Data",
                    JSONObject().put(
                        "Accounts",
                        JSONArray()
                            .put(
                                JSONObject()
                                    .put("PackageName", "月度包")
                                    .put("CycleCapacitySize", 1000.0)
                                    .put("CycleCapacityRemain", 420.5)
                                    .put("CycleEndTime", "2026-12-31 23:59:59"),
                            )
                            .put(
                                JSONObject()
                                    .put("PackageName", "赠礼包")
                                    .put("CapacityRemain", 80.0)
                                    .put("PackageEndTime", "2027-01-15 00:00:00"),
                            ),
                    ),
                ),
            ),
        )
        val personal = WorkBuddyWire.parsePersonalCredits(personalDoc)
        assertEquals(500.5, personal.total, 0.001)
        assertEquals(2, personal.accounts.size)
        assertEquals("2026-12-31 23:59:59", personal.accounts[0].cycleEnd)
        assertEquals("2027-01-15 00:00:00", personal.accounts[1].packageEnd)

        val unlimitedDoc = JSONObject().put("data", JSONObject().put("limitNum", -1.0))
        val unlimited = WorkBuddyWire.parseEnterpriseCredits(unlimitedDoc)
        assertTrue(unlimited.unlimited)
    }

    @Test
    fun credentialJsonAndJwtExtractionRoundTrip() {
        val payload = """{"sub":"user-42","exp":1900000000}"""
        val b64 = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(payload.toByteArray(StandardCharsets.UTF_8))
        val jwt = "eyJhbGciOiJub25lIn0.$b64.sig"
        val cred = WorkBuddyWire.Credential(
            accessToken = jwt,
            refreshToken = "rf-1",
            expiresAt = 0L,
            domain = "www.workbuddy.ai",
            uid = "",
            nickname = "tester",
            regionOverride = WorkBuddyWire.Region.GLOBAL,
        )
        val parsed = WorkBuddyWire.Credential.fromJson(cred.toJson())
        assertNotNull(parsed)
        assertEquals("user-42", parsed!!.uid)
        assertEquals(1900000000L, parsed.expiresAt)
        assertEquals(WorkBuddyWire.Region.GLOBAL, parsed.region)
        assertFalse(parsed.needsRefresh(1800000000L))
        assertTrue(parsed.needsRefresh(1899999900L))
        assertNull(WorkBuddyWire.Credential.fromJson("{}"))
    }

    @Test
    fun gzipCompressesLargeBodyAndClassifiesRejection() {
        val large = "x".repeat(2048)
        val encoded = WorkBuddyGzip.encode(large)
        assertTrue(encoded.compressed)
        assertTrue(encoded.bytes.size < large.length)
        assertTrue(WorkBuddyGzip.looksLikeRejectedEncoding(415, "Unsupported Media Type"))
        assertFalse(WorkBuddyGzip.looksLikeRejectedEncoding(400, """{"code":11128,"msg":"invalid"}"""))
    }
}

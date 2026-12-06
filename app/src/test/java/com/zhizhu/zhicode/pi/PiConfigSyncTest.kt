package com.zhizhu.zhicode.pi

import com.termux.app.zhicode.model.ApiProfile
import com.termux.app.zhicode.model.SessionConfig
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PiConfigSyncTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun nativeSubscriptionKeepsPiProviderCatalogAndCredentialsSeparate() {
        PiSubscription.entries.forEach { subscription ->
            val native = PiConfigSync.PiProviderSnapshot(
                profileId = "native",
                key = subscription.id,
                name = subscription.title,
                api = PiApiFormat.fromWire(subscription.protocol),
                baseUrl = "https://api.example.test",
                apiKey = "unused",
                extraHeaders = "",
                compatJson = "",
                models = listOf(PiModelConfig("example-model")),
                envVarName = "ZHICODE_KEY_0",
                subscription = subscription,
            )
            val reserved = PiSubscription.entries.mapTo(HashSet()) { it.id }
            val customKey = PiConfigSync.allocateUniqueKey(subscription.id, "provider", reserved)
            val custom = native.copy(key = customKey, subscription = null, envVarName = "ZHICODE_KEY_1")
            val providers = PiConfigSync.buildMultiProviderModelsJson(listOf(native, custom)).getJSONObject("providers")
            assertFalse(providers.has(subscription.id))
            assertTrue(providers.has(customKey))
            val env = PiConfigSync.buildProcessEnv(SessionConfig(), "default", listOf(native, custom))
            assertFalse(env.containsKey(native.envVarName))
            assertTrue(env.containsKey(custom.envVarName))
        }
    }

    @Test
    fun subscriptionFieldRoundTripsAndIsAbsentInLegacyProfiles() {
        val profile = ApiProfile().apply { piSubscription = PiSubscription.CHATGPT.id }
        assertEquals(PiSubscription.CHATGPT.id, ApiProfile.fromJson(profile.copy().toJson()).piSubscription)
        assertEquals("", ApiProfile.fromJson(JSONObject()).piSubscription)
    }

    @Test
    fun buildModelsJson_mapsAllProtocolsCorrectly() {
        val anthropicCfg = SessionConfig().apply {
            protocol = "anthropic"
            baseUrl = "https://api.anthropic.com/v1/"
            model = "claude-sonnet-4-5"
            visionEnabled = true
        }
        val anth = PiConfigSync.buildModelsJson(anthropicCfg)
            .getJSONObject("providers")
            .getJSONObject("zhicode")
        assertEquals("https://api.anthropic.com", anth.getString("baseUrl"))
        assertEquals("anthropic-messages", anth.getString("api"))
        assertFalse(anth.getBoolean("authHeader"))
        assertEquals("\$ZHICODE_API_KEY", anth.getString("apiKey"))

        val codexCfg = SessionConfig().apply {
            protocol = "codex-responses"
            baseUrl = "https://chatgpt.com/backend-api/codex/"
            model = "gpt-5.4"
        }
        val codex = PiConfigSync.buildModelsJson(codexCfg)
            .getJSONObject("providers")
            .getJSONObject("zhicode")
        assertEquals("openai-codex-responses", codex.getString("api"))
        assertFalse(codex.getJSONObject("compat").getBoolean("supportsMaxOutputTokens"))

        val zcodeCfg = SessionConfig().apply {
            protocol = "zcode"
            baseUrl = "https://zcode.example.com/"
            model = "glm-5"
        }
        val zcode = PiConfigSync.buildModelsJson(zcodeCfg, deviceMid = "dev-123")
            .getJSONObject("providers")
            .getJSONObject("zhicode")
        assertEquals("https://zcode.example.com/anthropic", zcode.getString("baseUrl"))
        assertEquals("anthropic-messages", zcode.getString("api"))
        assertTrue(zcode.getBoolean("authHeader"))
        assertEquals("dev-123", zcode.getJSONObject("headers").getString("x-device-mid"))
    }

    @Test
    fun modelRequestDefaultsAllowOneVisibleRetryAndPreserveExplicitSettings() {
        val config = SessionConfig()
        val defaults = PiConfigSync.buildSettingsJson(config)
        assertEquals(60_000, defaults.getInt("httpIdleTimeoutMs"))
        assertEquals(1, defaults.getJSONObject("retry").getInt("maxRetries"))
        assertEquals(0, defaults.getJSONObject("retry").getJSONObject("provider").getInt("maxRetries"))

        val existing = JSONObject("""{"httpIdleTimeoutMs":120000,"retry":{"enabled":false,"maxRetries":2,"provider":{"maxRetries":1}}}""")
        val custom = PiConfigSync.buildSettingsJson(config, existing)
        assertEquals(120_000, custom.getInt("httpIdleTimeoutMs"))
        assertFalse(custom.getJSONObject("retry").getBoolean("enabled"))
        assertEquals(2, custom.getJSONObject("retry").getInt("maxRetries"))
        assertEquals(1, custom.getJSONObject("retry").getJSONObject("provider").getInt("maxRetries"))
    }

    @Test
    fun mutateSettingsJson_leavesMalformedSettingsUntouched() {
        val file = tempFolder.newFile("malformed-settings.json")
        val original = """{"customFlag":true,"broken":"""
        file.writeText(original)

        assertThrows(java.io.IOException::class.java) {
            PiConfigSync.mutateSettingsJson(file) { it.put("newFlag", true) }
        }
        assertEquals(original, file.readText())
    }

    @Test
    fun mutateSettingsJson_preservesSkillsArrayWhenUpdatingCompaction() {
        val dir = tempFolder.newFolder("pi-agent-settings-skills")
        val settingsFile = File(dir, "settings.json")
        PiConfigSync.mutateSettingsJson(settingsFile) {
            it.put("skills", org.json.JSONArray().put("-skills/demo-skill"))
        }
        PiConfigSync.mutateSettingsJson(settingsFile) { existing ->
            val updated = PiConfigSync.buildSettingsJson(SessionConfig().apply { autoCompact = true }, existing, 2048)
            val keys = updated.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                existing.put(k, updated.get(k))
            }
        }
        val reread = PiConfigSync.readSettingsJson(settingsFile)
        assertEquals(1, reread.getJSONArray("skills").length())
        assertEquals("-skills/demo-skill", reread.getJSONArray("skills").getString(0))
        assertTrue(reread.getJSONObject("compaction").getBoolean("enabled"))
    }

    @Test
    fun buildAppendSystemPrompt_includesPrivilegesAndRoleCardWithoutDuplicatingAgentsDoc() {
        val dir = tempFolder.newFolder("proj")
        File(dir, "ZhiCode.md").writeText("Legacy doc should not inject")
        val cfg = SessionConfig().apply {
            rootExecutionEnabled = true
            shizukuExecutionEnabled = false
            customSystemPrompt = "Always answer in Chinese."
            roleCard = "Android systems engineer"
        }

        val prompt = PiConfigSync.buildAppendSystemPrompt(cfg, dir)
        assertTrue(prompt.contains("AndroidShell"))
        assertTrue(prompt.contains("Agent Root is ENABLED"))
        assertTrue(prompt.contains("Shizuku is DISABLED"))
        assertTrue(prompt.contains("call the `Root` tool directly"))
        assertFalse(prompt.contains("zhi-root"))
        assertTrue(prompt.contains("Always answer in Chinese."))
        assertTrue(prompt.contains("<role_card>"))
        assertTrue(prompt.contains("Android systems engineer"))
        assertFalse(prompt.contains("Legacy doc should not inject"))
    }

    @Test
    fun cleanInaccessibleFiles_keepsWritableAndDeletesReadOnlyOnPosix() {
        val dir = tempFolder.newFolder("pi-agent")
        val writable = File(dir, "auth.json").apply { writeText("{}") }
        PiConfigSync.cleanInaccessibleFiles(dir, "auth.json", "models-store.json")
        assertTrue(writable.exists())

        val readOnly = File(dir, "models-store.json").apply {
            writeText("{}")
            setWritable(false)
        }
        PiConfigSync.cleanInaccessibleFiles(dir, "auth.json", "models-store.json")
        assertFalse(readOnly.canWrite() && readOnly.exists())
    }

    @Test
    fun mutateSettingsJson_preservesPackagesWhenUpdatingCompaction() {
        val dir = tempFolder.newFolder("pi-agent-settings")
        val settingsFile = File(dir, "settings.json")
        PiConfigSync.mutateSettingsJson(settingsFile) {
            it.put("packages", org.json.JSONArray().put("npm:@acme/pi-ext"))
        }
        PiConfigSync.mutateSettingsJson(settingsFile) { existing ->
            val updated = PiConfigSync.buildSettingsJson(SessionConfig().apply { autoCompact = false }, existing, 4096)
            val keys = updated.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                existing.put(k, updated.get(k))
            }
        }
        val reread = PiConfigSync.readSettingsJson(settingsFile)
        assertEquals(1, reread.getJSONArray("packages").length())
        assertEquals("npm:@acme/pi-ext", reread.getJSONArray("packages").getString(0))
        assertFalse(reread.getJSONObject("compaction").getBoolean("enabled"))
    }

    @Test
    fun workBuddyUsesLoopbackBridgeUrlAndBridgeSecretInModelsJson() {
        val snap1 = PiConfigSync.PiProviderSnapshot(
            profileId = "wb-cn-1",
            key = "workbuddy",
            name = "WorkBuddy（国内版）· 一号",
            api = PiApiFormat.WORKBUDDY,
            baseUrl = "https://copilot.tencent.com",
            apiKey = """{"accessToken":"real-secret-1"}""",
            extraHeaders = "",
            compatJson = "",
            models = listOf(PiModelConfig("hy3", "混元 3")),
            envVarName = "ZHICODE_KEY_0",
        )
        val snap2 = PiConfigSync.PiProviderSnapshot(
            profileId = "wb-global-2",
            key = "workbuddy-2",
            name = "WorkBuddy（国际版）· 二号",
            api = PiApiFormat.WORKBUDDY,
            baseUrl = "https://www.workbuddy.ai",
            apiKey = """{"accessToken":"real-secret-2"}""",
            extraHeaders = "",
            compatJson = "",
            models = listOf(PiModelConfig("claude-sonnet-4-6", "Claude Sonnet 4.6")),
            envVarName = "ZHICODE_KEY_1",
        )

        val providers = PiConfigSync.buildMultiProviderModelsJson(
            snapshots = listOf(snap1, snap2),
            workBuddyBaseUrl = { "http://127.0.0.1:43210/p/${it.profileId}/v1" },
        ).getJSONObject("providers")

        val p1 = providers.getJSONObject("workbuddy")
        assertEquals("http://127.0.0.1:43210/p/wb-cn-1/v1", p1.getString("baseUrl"))
        assertEquals("openai-completions", p1.getString("api"))
        assertFalse(p1.getBoolean("authHeader"))

        val p2 = providers.getJSONObject("workbuddy-2")
        assertEquals("http://127.0.0.1:43210/p/wb-global-2/v1", p2.getString("baseUrl"))

        val cfg = SessionConfig().apply { protocol = "workbuddy"; apiKey = """{"accessToken":"real-secret-1"}""" }
        val env = PiConfigSync.buildProcessEnv(cfg, "default", listOf(snap1, snap2), workBuddyBridgeSecret = "bridge-sec")
        assertEquals("bridge-sec", env["ZHICODE_API_KEY"])
        assertEquals("bridge-sec", env["ZHICODE_KEY_0"])
        assertEquals("bridge-sec", env["ZHICODE_KEY_1"])
    }

    @Test
    fun traeUsesLoopbackBridgeUrlAndBridgeSecretInModelsJson() {
        val snapCn = PiConfigSync.PiProviderSnapshot(
            profileId = "trae-cn-1",
            key = "trae",
            name = "Trae（国内版）· 一号",
            api = PiApiFormat.TRAE,
            baseUrl = "https://trae-api-cn.mchost.guru",
            apiKey = """{"accessToken":"trae-jwt-1"}""",
            extraHeaders = "",
            compatJson = "",
            models = listOf(PiModelConfig("glm-5", "GLM-5")),
            envVarName = "ZHICODE_KEY_0",
        )
        val snapGlobal = PiConfigSync.PiProviderSnapshot(
            profileId = "trae-global-2",
            key = "trae-2",
            name = "Trae（国际版）· 二号",
            api = PiApiFormat.TRAE,
            baseUrl = "https://coresg-normal.trae.ai",
            apiKey = """{"accessToken":"trae-jwt-2"}""",
            extraHeaders = "",
            compatJson = "",
            models = listOf(PiModelConfig("gpt-5.4", "GPT-5.4")),
            envVarName = "ZHICODE_KEY_1",
        )

        val providers = PiConfigSync.buildMultiProviderModelsJson(
            snapshots = listOf(snapCn, snapGlobal),
            traeBaseUrl = { "http://127.0.0.1:44444/p/${it.profileId}/v1" },
        ).getJSONObject("providers")

        val p1 = providers.getJSONObject("trae")
        assertEquals("http://127.0.0.1:44444/p/trae-cn-1/v1", p1.getString("baseUrl"))
        assertEquals("openai-completions", p1.getString("api"))

        val p2 = providers.getJSONObject("trae-2")
        assertEquals("http://127.0.0.1:44444/p/trae-global-2/v1", p2.getString("baseUrl"))

        val cfg = SessionConfig().apply { protocol = "trae"; apiKey = """{"accessToken":"trae-jwt-1"}""" }
        val env = PiConfigSync.buildProcessEnv(cfg, "default", listOf(snapCn, snapGlobal), traeBridgeSecret = "trae-sec")
        assertEquals("trae-sec", env["ZHICODE_API_KEY"])
        assertEquals("trae-sec", env["ZHICODE_KEY_0"])
        assertEquals("trae-sec", env["ZHICODE_KEY_1"])
    }

    @Test
    fun kiloFreeUsesPublicGatewayAnonymouslyAndPreservesOffDisablingMap() {
        val liquid = PiModelConfig(
            id = "liquid/lfm-3-1.7b:free",
            reasoning = true,
            thinkingLevelMap = mapOf(PiThinkingLevel.OFF to null),
        )
        val snapshot = PiConfigSync.PiProviderSnapshot(
            profileId = KiloFreeCatalog.ID,
            key = KiloFreeCatalog.ID,
            name = KiloFreeCatalog.NAME,
            api = PiApiFormat.fromWire(KiloFreeCatalog.ID),
            baseUrl = "https://example.invalid",
            apiKey = "stored-key",
            extraHeaders = """{"Authorization":"Bearer stored-key"}""",
            compatJson = "",
            models = listOf(PiModelConfig("openrouter/free", reasoning = false), liquid),
            envVarName = "ZHICODE_KEY_0",
        )
        val config = SessionConfig().apply { protocol = KiloFreeCatalog.ID; apiKey = "stored-key" }
        val modelConfig = PiConfigSync.buildMultiProviderModelsJson(listOf(snapshot))
            .getJSONObject("providers").getJSONObject(KiloFreeCatalog.ID)
        val env = PiConfigSync.buildProcessEnv(config, "default", listOf(snapshot))

        assertEquals(KiloFreeCatalog.BASE_URL, modelConfig.getString("baseUrl"))
        assertEquals("openai-completions", modelConfig.getString("api"))
        assertEquals(KiloFreeCatalog.PI_KEY_PLACEHOLDER, modelConfig.getString("apiKey"))
        assertTrue(modelConfig.getBoolean("authHeader"))
        assertFalse(modelConfig.has("headers"))
        val modelsArr = modelConfig.getJSONArray("models")
        assertEquals("openrouter/free", modelsArr.getJSONObject(0).getString("id"))
        assertTrue(modelsArr.getJSONObject(1).getJSONObject("thinkingLevelMap").isNull("off"))
        assertFalse(env.containsKey("ZHICODE_KEY_0"))
        assertEquals("", env["ZHICODE_API_KEY"])
        assertEquals(0, PiConfigSync.buildModelsJson(config).getJSONObject("providers").length())
    }

    @Test
    fun blankBaseUrlGetsPlaceholderSoPiStarts() {
        val snapshot = PiConfigSync.PiProviderSnapshot(
            profileId = "p1",
            key = PiConfigSync.PROVIDER_ID,
            name = "zhicode",
            api = PiApiFormat.OPENAI_RESPONSES,
            baseUrl = "",
            apiKey = "",
            extraHeaders = "",
            compatJson = "",
            models = listOf(PiModelConfig("default")),
            envVarName = "ZHICODE_API_KEY",
        )

        val provider = PiConfigSync.buildMultiProviderModelsJson(listOf(snapshot))
            .getJSONObject("providers").getJSONObject(PiConfigSync.PROVIDER_ID)

        assertEquals(PiConfigSync.UNCONFIGURED_BASE_URL, provider.getString("baseUrl"))
    }

    @Test
    fun resolveActiveApiFormat_tracksSelectedProviderRatherThanUnusedSavedProfiles() {
        val openai = PiConfigSync.PiProviderSnapshot(
            profileId = "openai-1",
            key = "openai",
            name = "OpenAI",
            api = PiApiFormat.OPENAI_RESPONSES,
            baseUrl = "https://api.openai.com/v1",
            apiKey = "sk-test",
            extraHeaders = "",
            compatJson = "",
            models = listOf(PiModelConfig("gpt-5.4")),
            envVarName = "ZHICODE_KEY_0",
        )
        val wb = openai.copy(
            profileId = "wb-1",
            key = "workbuddy",
            name = "WorkBuddy",
            api = PiApiFormat.WORKBUDDY,
            envVarName = "ZHICODE_KEY_1",
        )
        val trae = openai.copy(
            profileId = "trae-1",
            key = "trae",
            name = "Trae",
            api = PiApiFormat.TRAE,
            envVarName = "ZHICODE_KEY_2",
        )
        val snapshots = listOf(openai, wb, trae)

        assertEquals(
            PiApiFormat.OPENAI_RESPONSES,
            PiConfigSync.resolveActiveApiFormat(SessionConfig().apply { protocol = "openai-responses" }, "openai", snapshots),
        )
        assertEquals(
            PiApiFormat.WORKBUDDY,
            PiConfigSync.resolveActiveApiFormat(SessionConfig().apply { protocol = "workbuddy" }, "workbuddy", snapshots),
        )
        assertEquals(
            PiApiFormat.TRAE,
            PiConfigSync.resolveActiveApiFormat(SessionConfig().apply { protocol = "trae" }, "trae", snapshots),
        )
        assertEquals(
            PiApiFormat.ANTHROPIC_MESSAGES,
            PiConfigSync.resolveActiveApiFormat(SessionConfig().apply { protocol = "anthropic" }, "", emptyList()),
        )
    }
}

package com.zhizhu.zhicode.pi

import com.termux.app.zhicode.model.ApiProfile
import com.termux.app.zhicode.model.SessionConfig
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
}

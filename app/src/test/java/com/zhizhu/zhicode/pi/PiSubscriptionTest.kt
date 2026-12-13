package com.zhizhu.zhicode.pi

import java.io.Closeable
import java.io.File
import java.nio.file.Files
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class PiSubscriptionTest {
    @Test
    fun accountProvidersIncludeAllUpstreamLoginMethods() {
        assertEquals(
            setOf("anthropic", "openai", "openai-codex", "github-copilot", "kimi-coding", "meta", "xai", "openrouter", "radius", "google-ai-ultra"),
            PiSubscription.entries.map { it.id }.toSet(),
        )
        PiSubscription.entries.forEach { assertEquals(it, PiSubscription.byId(it.id)) }
        assertEquals(PiApiFormat.OPENAI_RESPONSES, PiApiFormat.fromWire(PiSubscription.byId("openai")!!.protocol))
        assertEquals(PiApiFormat.OPENAI_CODEX_RESPONSES, PiApiFormat.fromWire(PiSubscription.CHATGPT.protocol))
        assertEquals(PiApiFormat.OPENAI_COMPLETIONS, PiApiFormat.fromWire(PiSubscription.byId("kimi-coding")!!.protocol))
        assertEquals(PiApiFormat.GOOGLE_INTERACTIONS, PiApiFormat.fromWire(PiSubscription.GOOGLE_AI_ULTRA.protocol))
    }

    @Test
    fun helperWaitsForSelectedMethodAndIgnoresInvalidOrStaleAnswers() {
        Helper("select").use { helper ->
            val prompt = helper.next("prompt")
            assertEquals("Choose login method", prompt.getString("message"))
            assertEquals("device", prompt.getJSONArray("options").getJSONObject(1).getString("id"))
            helper.raw("null\ninvalid json\n")
            helper.answer(prompt.getInt("id") - 1, "browser")
            helper.answer(prompt.getInt("id"), "invalid")
            helper.answer(prompt.getInt("id"), "device")
            helper.next("prompt_closed")
            assertEquals("ABCD", helper.next("browser").getString("code"))
            helper.next("authorized")
            val result = helper.next("success")
            assertEquals("test-model", result.getJSONArray("models").getJSONObject(0).getString("id"))
            assertEquals("https://example.test/v1", result.getString("baseUrl"))
        }
    }

    @Test
    fun helperSupportsBlankEnterpriseDomain() {
        Helper("text").use { helper ->
            val prompt = helper.next("prompt")
            assertTrue(prompt.getBoolean("allowEmpty"))
            helper.answer(prompt.getInt("id"), "")
            helper.next("prompt_closed")
            helper.next("authorized")
            helper.next("success")
        }
    }

    @Test
    fun callbackCancelsManualPromptWithoutFailingLogin() {
        Helper("callback").use { helper ->
            helper.next("browser")
            val prompt = helper.next("prompt")
            assertFalse(prompt.getBoolean("allowEmpty"))
            assertEquals(prompt.getInt("id"), helper.next("prompt_closed").getInt("id"))
            helper.next("authorized")
            helper.next("success")
        }
    }

    @Test
    fun helperDoesNotExposeCredentialErrors() {
        Helper("error").use { helper ->
            val error = helper.next("error")
            assertEquals("login", error.getString("reason"))
            assertFalse(error.toString().contains("private-token"))
        }
    }

    @Test
    fun accountProvidersMatchBundledPiOAuthCatalog() {
        val entry = System.getenv("ZHI_TEST_PI_ENTRY")
        assumeTrue("Set ZHI_TEST_PI_ENTRY to check the bundled provider catalog", !entry.isNullOrBlank())
        val root = File("tmp").absoluteFile.let { it.mkdirs(); Files.createTempDirectory(it.toPath(), "subscription-catalog-").toFile() }
        try {
            val script = """
                const { pathToFileURL } = await import('node:url');
                const { join } = await import('node:path');
                const { ModelRuntime } = await import(pathToFileURL(process.env.ZHI_TEST_PI_SDK).href);
                const root = process.env.ZHI_TEST_AGENT_DIR;
                const runtime = await ModelRuntime.create({
                    authPath: join(root, 'auth.json'), modelsPath: join(root, 'models.json'),
                    modelsStorePath: join(root, 'models-store.json'), refreshOnCreate: false,
                });
                console.log(JSON.stringify(runtime.getProviders().filter(p => p.auth.oauth).map(p => p.id)));
            """.trimIndent()
            val process = ProcessBuilder("node", "--input-type=module", "-e", script).apply {
                environment()["ZHI_TEST_PI_SDK"] = checkNotNull(File(checkNotNull(entry)).parentFile?.parentFile).resolve("index.js").path
                environment()["ZHI_TEST_AGENT_DIR"] = root.path
                redirectErrorStream(true)
            }.start()
            try {
                assertTrue(process.waitFor(15, TimeUnit.SECONDS))
                val output = process.inputStream.bufferedReader().readText().trim()
                assertEquals(output, 0, process.exitValue())
                val ids = org.json.JSONArray(output)
                assertEquals(PiSubscription.entries.map { it.id }.toSet(), (0 until ids.length()).map { ids.getString(it) }.toSet())
            } finally {
                process.destroyForcibly()
            }
        } finally {
            root.deleteRecursively()
        }
    }

    private class Helper(scenario: String) : Closeable {
        private val root = File("tmp").absoluteFile.let { it.mkdirs(); Files.createTempDirectory(it.toPath(), "subscription-").toFile() }
        private val events = LinkedBlockingQueue<JSONObject>()
        private val process = ProcessBuilder(
            "node", File("app/src/main/assets/pi/zhicode-subscription.mjs").absolutePath,
            File("app/src/test/resources/pi/subscription-sdk.mjs").absolutePath, "test-provider", "login",
        ).apply {
            environment()["ZHI_TEST_AGENT_DIR"] = root.path
            environment()["ZHI_TEST_LOGIN_SCENARIO"] = scenario
            redirectErrorStream(true)
        }.start()

        init {
            Thread {
                process.inputStream.bufferedReader().useLines { lines ->
                    lines.filter { it.startsWith("ZHICODE_SUBSCRIPTION:") }.forEach {
                        events.offer(JSONObject(it.removePrefix("ZHICODE_SUBSCRIPTION:")))
                    }
                }
            }.apply { isDaemon = true; start() }
        }

        fun next(type: String): JSONObject {
            val event = checkNotNull(events.poll(5, TimeUnit.SECONDS)) { "Missing $type event" }
            assertEquals(type, event.getString("type"))
            return event
        }

        fun answer(id: Int, value: String) {
            raw(JSONObject().put("id", id).put("value", value).toString() + "\n")
        }

        fun raw(value: String) {
            process.outputStream.write(value.toByteArray())
            process.outputStream.flush()
        }

        override fun close() {
            process.destroyForcibly()
            process.waitFor(5, TimeUnit.SECONDS)
            root.deleteRecursively()
        }
    }
}

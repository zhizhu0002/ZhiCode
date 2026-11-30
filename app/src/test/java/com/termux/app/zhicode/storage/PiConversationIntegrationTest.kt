package com.termux.app.zhicode.storage

import com.sun.net.httpserver.HttpServer
import com.zhizhu.zhicode.compose.model.Attachment
import com.zhizhu.zhicode.compose.model.ChatItem
import com.zhizhu.zhicode.compose.model.ChatKind
import com.zhizhu.zhicode.compose.state.ComposerQueue
import com.zhizhu.zhicode.compose.state.buildPromptWithTextAttachments
import com.zhizhu.zhicode.pi.PiTurnInput
import com.zhizhu.zhicode.pi.findPiForkEntry
import java.io.Closeable
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.UUID
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class PiConversationIntegrationTest {
    @Test(timeout = 60_000)
    fun attachmentCancellationForkAndImportedHistoryReachTheExpectedModel() {
        val entryPath = System.getenv("ZHI_TEST_PI_ENTRY")
        assumeTrue("Set ZHI_TEST_PI_ENTRY to the bundled Pi RPC entry", !entryPath.isNullOrBlank())
        val entry = File(checkNotNull(entryPath)).absoluteFile
        check(entry.isFile) { "Bundled Pi RPC entry not found: $entry" }
        val fixtureParent = File(checkNotNull(System.getenv("ZHI_TEST_PI_TMP")))
        val root = Files.createTempDirectory(fixtureParent.toPath(), "rpc-").toFile()
        val model = LoopbackModel()
        try {
            PiProcess(entry, root, model.port).use { pi ->
                val attachment = Attachment("notes", "notes.txt", "", false, "ATTACHMENT_BODY")
                val firstPrompt = buildPromptWithTextAttachments("FIRST_QUESTION", listOf(attachment))
                val queue = ComposerQueue()
                pi.begin(firstPrompt)
                queue.add(
                    ComposerQueue.Message(
                        ChatItem("cancelled", ChatKind.USER, body = "CANCELLED_QUESTION"),
                        "CANCELLED_QUESTION", JSONArray(), emptyList(), emptyMap(),
                    ),
                )
                queue.remove("cancelled")
                pi.settled()
                assertEquals(null, queue.takeNext())
                assertTrue(model.takeUserMessages().contains("ATTACHMENT_BODY"))

                pi.prompt("ORIGINAL_QUESTION")
                val originalRequest = model.takeUserMessages()
                assertTrue(originalRequest.contains("FIRST_QUESTION"))
                assertFalse(originalRequest.contains("CANCELLED_QUESTION"))
                val original = pi.sessionFile()
                val originalHistory = original.readText()
                val messages = pi.rpc("get_fork_messages").getJSONArray("messages")
                val target = checkNotNull(findPiForkEntry(messages, listOf(firstPrompt, "ORIGINAL_QUESTION"), 1))
                assertFalse(pi.rpc("fork", JSONObject().put("entryId", target)).getBoolean("cancelled"))
                pi.prompt("EDITED_QUESTION")
                val editedRequest = model.takeUserMessages()
                assertTrue(editedRequest.contains("FIRST_QUESTION") && editedRequest.contains("EDITED_QUESTION"))
                assertFalse(editedRequest.contains("ORIGINAL_QUESTION"))
                assertNotEquals(original, pi.sessionFile())
                assertEquals(originalHistory, original.readText())

                val imported = PiArchiveHistory(root, UUID.randomUUID().toString(), root.absolutePath).use { archive ->
                    PiArchiveHistory.read(original, archive::append)
                    val path = archive.publish()
                    archive.keep()
                    checkNotNull(PiArchiveHistory.findSource(root, listOf(path)))
                }
                pi.switchTo(imported)
                pi.prompt("IMPORTED_CONTINUATION")
                val importedRequest = model.takeUserMessages()
                assertTrue(importedRequest.contains("ORIGINAL_QUESTION") && importedRequest.contains("IMPORTED_CONTINUATION"))
                assertFalse(importedRequest.contains("EDITED_QUESTION"))
                assertEquals(originalHistory, original.readText())

                pi.switchTo(original)
                pi.prompt("ORIGINAL_CONTINUATION")
                val resumedRequest = model.takeUserMessages()
                assertTrue(resumedRequest.contains("ORIGINAL_QUESTION") && resumedRequest.contains("ORIGINAL_CONTINUATION"))
                assertFalse(resumedRequest.contains("IMPORTED_CONTINUATION"))
                assertTrue(model.requests.isEmpty())
            }
        } finally {
            model.close()
            root.deleteRecursively()
        }
    }

    private class PiProcess(entry: File, root: File, port: Int) : Closeable {
        private val events = LinkedBlockingQueue<JSONObject>()
        private val diagnostics = LinkedBlockingQueue<String>(16)
        private var sequence = 0
        private val child: Process

        init {
            val config = File(root, "config").apply { mkdir() }
            File(config, "models.json").writeText(JSONObject().put("providers", JSONObject().put("fixture", JSONObject()
                .put("baseUrl", "http://127.0.0.1:$port/v1")
                .put("api", "openai-completions")
                .put("apiKey", "fixture-key")
                .put("models", JSONArray().put(JSONObject().put("id", "fixture-model")))))
                .toString())
            child = ProcessBuilder(
                "node", entry.absolutePath, "--provider", "fixture", "--model", "fixture-model",
                "--session-dir", File(root, "sessions").absolutePath, "--offline", "--no-approve",
                "--no-tools", "--no-mcp", "--no-extensions", "--no-skills", "--no-prompt-templates", "--no-context-files",
            ).directory(root).redirectErrorStream(true).apply {
                environment()["PI_CODING_AGENT_DIR"] = config.absolutePath
                environment()["NO_PROXY"] = "127.0.0.1"
            }.start()
            Thread {
                child.inputStream.bufferedReader(Charsets.UTF_8).useLines { lines ->
                    for (line in lines) {
                        val event = runCatching { JSONObject(line) }.getOrNull()
                        if (event != null) events.add(event)
                        else if (!diagnostics.offer(line)) {
                            diagnostics.poll()
                            diagnostics.offer(line)
                        }
                    }
                }
            }.apply { isDaemon = true }.start()
        }

        fun begin(prompt: String) {
            val payload = PiTurnInput.prepare(prompt, null, emptyList(), false).toCommand()
            assertEquals("started", rpc("prompt", payload).getString("disposition"))
        }

        fun prompt(text: String) {
            begin(text)
            settled()
        }

        fun settled() { await { it.optString("type") == "agent_settled" } }

        fun sessionFile() = File(rpc("get_state").getString("sessionFile"))

        fun switchTo(file: File) {
            assertFalse(rpc("switch_session", JSONObject().put("sessionPath", file.absolutePath)).getBoolean("cancelled"))
        }

        fun rpc(type: String, data: JSONObject = JSONObject()): JSONObject {
            val id = "fixture-${++sequence}"
            child.outputStream.apply {
                write((data.put("type", type).put("id", id).toString() + "\n").toByteArray(Charsets.UTF_8))
                flush()
            }
            val response = await { it.optString("id") == id && it.optString("type") == "response" }
            check(response.optBoolean("success")) { response.toString() }
            return response.getJSONObject("data")
        }

        private fun await(match: (JSONObject) -> Boolean): JSONObject {
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
            while (true) {
                val event = events.poll(deadline - System.nanoTime(), TimeUnit.NANOSECONDS)
                    ?: error("Pi RPC timed out: ${diagnostics.joinToString("\n")}")
                if (match(event)) return event
            }
        }

        override fun close() {
            child.outputStream.close()
            if (!child.waitFor(5, TimeUnit.SECONDS)) {
                child.destroyForcibly()
                child.waitFor(5, TimeUnit.SECONDS)
            }
        }
    }

    private class LoopbackModel : Closeable {
        val requests = LinkedBlockingQueue<JSONObject>()
        private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val port get() = server.address.port

        init {
            server.createContext("/v1/chat/completions") { exchange ->
                requests.add(JSONObject(exchange.requestBody.bufferedReader(Charsets.UTF_8).use { it.readText() }))
                exchange.responseHeaders.set("Content-Type", "text/event-stream")
                exchange.sendResponseHeaders(200, 0)
                exchange.responseBody.bufferedWriter(Charsets.UTF_8).use { body ->
                    body.append("data: {\"id\":\"test\",\"model\":\"fixture-model\",\"choices\":[{\"index\":0,\"delta\":{\"role\":\"assistant\",\"content\":\"Fixture answer\"},\"finish_reason\":null}]}\n\n")
                    body.append("data: {\"id\":\"test\",\"model\":\"fixture-model\",\"choices\":[{\"index\":0,\"delta\":{},\"finish_reason\":\"stop\"}]}\n\n")
                    body.append("data: [DONE]\n\n")
                }
            }
            server.start()
        }

        fun takeUserMessages(): String {
            val request = checkNotNull(requests.poll(5, TimeUnit.SECONDS)) { "No request reached the loopback model" }
            val messages = request.getJSONArray("messages")
            return (0 until messages.length()).map(messages::getJSONObject)
                .filter { it.optString("role") == "user" }
                .joinToString("\n") { it.get("content").toString() }
        }

        override fun close() = server.stop(0)
    }
}

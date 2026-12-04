package com.termux.app.zhicode.storage

import com.sun.net.httpserver.HttpServer
import com.zhizhu.zhicode.compose.model.Attachment
import com.zhizhu.zhicode.compose.model.ChatItem
import com.zhizhu.zhicode.compose.model.ChatKind
import com.zhizhu.zhicode.compose.model.DiffLineKind
import com.zhizhu.zhicode.compose.model.parseDiffLines
import com.zhizhu.zhicode.compose.state.ComposerQueue
import com.zhizhu.zhicode.compose.state.buildPromptWithTextAttachments
import com.zhizhu.zhicode.pi.PiRpcBackend
import com.zhizhu.zhicode.pi.PiTurnInput
import com.zhizhu.zhicode.pi.findPiForkEntry
import java.io.Closeable
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.UUID
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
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
    fun abortSettlesWithoutWaitingForTheModelAndReusesTheSession() {
        val entryPath = System.getenv("ZHI_TEST_PI_ENTRY")
        assumeTrue("Set ZHI_TEST_PI_ENTRY to the bundled Pi RPC entry", !entryPath.isNullOrBlank())
        val root = Files.createTempDirectory(
            File(checkNotNull(System.getenv("ZHI_TEST_PI_TMP"))).toPath(), "interrupt-",
        ).toFile()
        val gate = CountDownLatch(1)
        val model = LoopbackModel()
        try {
            PiProcess(File(checkNotNull(entryPath)), root, model.port).use { pi ->
                model.responseGate.set(gate)
                pi.begin("INTERRUPTED_QUESTION")
                assertTrue(model.takeUserMessages().contains("INTERRUPTED_QUESTION"))
                val session = pi.sessionFile()
                val started = System.nanoTime()
                pi.abort()
                pi.settled()
                val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)
                assertEquals(1L, gate.count)
                gate.countDown()
                pi.prompt("PRIORITY_QUESTION")
                assertTrue(model.takeUserMessages().contains("PRIORITY_QUESTION"))
                assertEquals(session, pi.sessionFile())
                println("Abort settled in ${elapsedMs}ms; next prompt used the same Pi process and session")
            }
        } finally {
            gate.countDown()
            model.close()
            root.deleteRecursively()
        }
    }

    @Test(timeout = 60_000)
    fun writeReturnsTheActualFileDiffThroughRpc() {
        val entryPath = System.getenv("ZHI_TEST_PI_ENTRY")
        assumeTrue("Set ZHI_TEST_PI_ENTRY to the bundled Pi RPC entry", !entryPath.isNullOrBlank())
        val entry = File(checkNotNull(entryPath)).absoluteFile
        val fixtureParent = File(checkNotNull(System.getenv("ZHI_TEST_PI_TMP")))
        val root = Files.createTempDirectory(fixtureParent.toPath(), "write-").toFile()
        val file = File(root, "calc.txt")
        val bridge = File("app/src/main/assets/pi/zhicode-bridge.ts").absoluteFile

        try {
            LoopbackModel().use { model ->
                PiProcess(entry, root, model.port, bridge).use { pi ->
                    fun write(content: String, target: File = file): JSONObject =
                        pi.callTool(model, "write", JSONObject().put("path", target.name).put("content", content))

                    fun JSONObject.diff(): String =
                        getJSONObject("result").optJSONObject("details")?.optString("diff").orEmpty()

                    val created = write("1+1")
                    assertFalse(created.getBoolean("isError"))
                    assertEquals("1+1", file.readText())
                    assertTrue(created.diff().startsWith("--- /dev/null\n"))
                    val createdRows = parseDiffLines(created.diff())
                    assertEquals(listOf("1+1"), createdRows.filter { it.kind == DiffLineKind.ADD }.map { it.code })
                    assertTrue(createdRows.none { it.kind == DiffLineKind.DEL })

                    val overwritten = write("2\n")
                    assertFalse(overwritten.getBoolean("isError"))
                    assertEquals("2\n", file.readText())
                    val overwrittenRows = parseDiffLines(overwritten.diff())
                    assertEquals(listOf("1+1"), overwrittenRows.filter { it.kind == DiffLineKind.DEL }.map { it.code })
                    assertEquals(listOf("2"), overwrittenRows.filter { it.kind == DiffLineKind.ADD }.map { it.code })

                    val unchanged = write("2\n")
                    assertFalse(unchanged.getBoolean("isError"))
                    assertEquals("", unchanged.diff())

                    val empty = File(root, "empty.txt")
                    val createdEmpty = write("", empty)
                    assertFalse(createdEmpty.getBoolean("isError"))
                    assertTrue(empty.isFile && empty.length() == 0L)
                    assertTrue(createdEmpty.diff().startsWith("--- /dev/null\n"))

                    val directory = File(root, "folder")
                    assertTrue(directory.mkdir())
                    val failed = write("3", directory)
                    assertTrue(failed.getBoolean("isError"))
                    assertEquals("", failed.diff())

                    val large = File(root, "large.txt").apply { writeText("x".repeat(128 * 1024)) }
                    val overwrittenLarge = write("4", large)
                    assertFalse(overwrittenLarge.getBoolean("isError"))
                    assertEquals("4", large.readText())
                    assertEquals("", overwrittenLarge.diff())

                    val dense = File(root, "dense.txt").apply { writeText("a\n".repeat(2_500)) }
                    val replacement = "b\n".repeat(2_500)
                    val overwrittenDense = write(replacement, dense)
                    assertFalse(overwrittenDense.getBoolean("isError"))
                    assertEquals(replacement, dense.readText())
                    assertEquals("", overwrittenDense.diff())
                }
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test(timeout = 60_000)
    fun bashReturnsOutputAndTheActualExitCodeThroughRpc() {
        val entryPath = System.getenv("ZHI_TEST_PI_ENTRY")
        assumeTrue("Set ZHI_TEST_PI_ENTRY to the bundled Pi RPC entry", !entryPath.isNullOrBlank())
        val entry = File(checkNotNull(entryPath)).absoluteFile
        val fixtureParent = File(checkNotNull(System.getenv("ZHI_TEST_PI_TMP")))
        val root = Files.createTempDirectory(fixtureParent.toPath(), "bash-").toFile()
        val bridge = File("app/src/main/assets/pi/zhicode-bridge.ts").absoluteFile
        try {
            LoopbackModel().use { model ->
                PiProcess(entry, root, model.port, bridge).use { pi ->
                    fun bash(command: String): Pair<String, Int> {
                        val event = pi.callTool(model, "bash", JSONObject().put("command", command))
                        return PiRpcBackend.extractToolResultOutput(event.getJSONObject("result"), event.getBoolean("isError"))
                    }

                    val (output, success) = bash("printf '%s' 'result from shell'")
                    assertEquals("result from shell", output.trimEnd())
                    assertEquals(0, success)
                    assertEquals("" to 0, bash("true"))

                    val (diagnostic, failure) = bash("printf '%s' 'error from shell' >&2; exit 7")
                    assertTrue(diagnostic.contains("error from shell"))
                    assertEquals(7, failure)
                }
            }
        } finally {
            root.deleteRecursively()
        }
    }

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

    private class PiProcess(entry: File, root: File, port: Int, bridge: File? = null) : Closeable {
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
            val args = mutableListOf(
                "node", entry.absolutePath, "--provider", "fixture", "--model", "fixture-model",
                "--session-dir", File(root, "sessions").absolutePath, "--offline", "--no-approve",
                "--no-mcp", "--no-extensions", "--no-skills", "--no-prompt-templates", "--no-context-files",
            )
            if (bridge == null) args += "--no-tools"
            else args += listOf("-e", bridge.absolutePath)
            child = ProcessBuilder(args).directory(root).redirectErrorStream(true).apply {
                environment()["PI_CODING_AGENT_DIR"] = config.absolutePath
                environment()["NO_PROXY"] = "127.0.0.1"
                if (bridge != null) environment()["ZHICODE_PERMISSION_MODE"] = "bypassPermissions"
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

        fun abort() {
            val command = JSONObject().put("type", "abort").put("id", "fixture-${++sequence}")
            child.outputStream.apply {
                write((command.toString() + "\n").toByteArray(Charsets.UTF_8))
                flush()
            }
        }

        fun callTool(model: LoopbackModel, name: String, arguments: JSONObject): JSONObject {
            val id = "call_" + UUID.randomUUID()
            model.nextToolCall.set(JSONObject()
                .put("index", 0)
                .put("type", "function")
                .put("id", id)
                .put("function", JSONObject().put("name", name).put("arguments", arguments.toString())))
            begin("Call $name")
            val result = await { it.optString("type") == "tool_execution_end" && it.optString("toolCallId") == id }
            settled()
            return result
        }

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
        val nextToolCall = AtomicReference<JSONObject?>()
        val responseGate = AtomicReference<CountDownLatch?>()
        private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val port get() = server.address.port

        init {
            server.createContext("/v1/chat/completions") { exchange ->
                requests.add(JSONObject(exchange.requestBody.bufferedReader(Charsets.UTF_8).use { it.readText() }))
                exchange.responseHeaders.set("Content-Type", "text/event-stream")
                exchange.sendResponseHeaders(200, 0)
                responseGate.getAndSet(null)?.await(15, TimeUnit.SECONDS)
                exchange.responseBody.bufferedWriter(Charsets.UTF_8).use { body ->
                    val toolCall = nextToolCall.getAndSet(null)
                    val delta = JSONObject().put("role", "assistant")
                    val finish = if (toolCall == null) {
                        delta.put("content", "Fixture answer")
                        "stop"
                    } else {
                        delta.put("tool_calls", JSONArray().put(toolCall))
                        "tool_calls"
                    }
                    fun sendChunk(delta: JSONObject, finish: Any) {
                        val choice = JSONObject().put("index", 0).put("delta", delta).put("finish_reason", finish)
                        val chunk = JSONObject().put("id", "test").put("model", "fixture-model")
                            .put("choices", JSONArray().put(choice))
                        body.append("data: $chunk\n\n")
                    }
                    sendChunk(delta, JSONObject.NULL)
                    sendChunk(JSONObject(), finish)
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

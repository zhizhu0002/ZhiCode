package com.termux.app.zhicode.api.workbuddy

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedInputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicInteger

class WorkBuddyBridgeServerTest {

    @Test
    fun loopbackBridgeRelaysSseAndRefreshesOn401() {
        val upstreamHits = AtomicInteger(0)
        val seenAuths = mutableListOf<String>()
        val seenBodies = mutableListOf<JSONObject>()

        val upstreamServer = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        val upstreamPort = upstreamServer.localPort
        val upstreamThread = Thread {
            while (!upstreamServer.isClosed) {
                val sock = runCatching { upstreamServer.accept() }.getOrNull() ?: break
                try {
                    val input = BufferedInputStream(sock.getInputStream())
                    val line = readLine(input) ?: continue
                    val headers = HashMap<String, String>()
                    while (true) {
                        val h = readLine(input) ?: break
                        if (h.isEmpty()) break
                        val idx = h.indexOf(':')
                        if (idx > 0) headers[h.substring(0, idx).trim().lowercase()] = h.substring(idx + 1).trim()
                    }
                    val len = headers["content-length"]?.toIntOrNull() ?: 0
                    val buf = ByteArray(len)
                    var read = 0
                    while (read < len) {
                        val n = input.read(buf, read, len - read)
                        if (n < 0) break
                        read += n
                    }
                    val bodyText = String(buf, 0, read, StandardCharsets.UTF_8)
                    val hit = upstreamHits.incrementAndGet()
                    synchronized(seenAuths) {
                        seenAuths += headers["authorization"].orEmpty()
                        seenBodies += JSONObject(bodyText)
                    }
                    val out = sock.getOutputStream()
                    if (hit == 1 && line.startsWith("POST /v2/chat/completions")) {
                        val err = """{"code":401,"msg":"expired"}""".toByteArray(StandardCharsets.UTF_8)
                        out.write(
                            ("HTTP/1.1 401 Unauthorized\r\nContent-Type: application/json\r\nContent-Length: ${err.size}\r\nConnection: close\r\n\r\n")
                                .toByteArray(StandardCharsets.US_ASCII),
                        )
                        out.write(err)
                    } else {
                        val sse = "data: {\"choices\":[{\"delta\":{\"content\":\"ok\"}}]}\n\ndata: [DONE]\n\n"
                            .toByteArray(StandardCharsets.UTF_8)
                        out.write(
                            ("HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\nContent-Length: ${sse.size}\r\nConnection: close\r\n\r\n")
                                .toByteArray(StandardCharsets.US_ASCII),
                        )
                        out.write(sse)
                    }
                    out.flush()
                } finally {
                    runCatching { sock.close() }
                }
            }
        }.apply { isDaemon = true; start() }

        val refreshCount = AtomicInteger(0)
        val client = WorkBuddyUpstreamClient(
            chatBaseOverride = { "http://127.0.0.1:$upstreamPort" },
            billingBaseOverride = { "http://127.0.0.1:$upstreamPort" },
        )
        val bridge = WorkBuddyBridgeServer(
            secret = "local-secret",
            resolveCredential = { profileId, forceRefresh ->
                assertEquals("acc-1", profileId)
                if (forceRefresh) {
                    refreshCount.incrementAndGet()
                    WorkBuddyWire.Credential(accessToken = "tok-fresh", expiresAt = 9999999999L, uid = "u1")
                } else {
                    WorkBuddyWire.Credential(accessToken = "tok-stale", expiresAt = 9999999999L, uid = "u1")
                }
            },
            listModels = { listOf("hy3", "claude-sonnet-4-6") },
            client = client,
        )

        try {
            val port = bridge.start()

            // 未带有效内部密钥时拒绝请求
            val unauth = URL("http://127.0.0.1:$port/p/acc-1/v1/models").openConnection() as HttpURLConnection
            unauth.setRequestProperty("Authorization", "Bearer wrong")
            assertEquals(401, unauth.responseCode)
            unauth.disconnect()

            // 模型列表返回
            val modelsConn = URL("http://127.0.0.1:$port/p/acc-1/v1/models").openConnection() as HttpURLConnection
            modelsConn.setRequestProperty("Authorization", "Bearer local-secret")
            assertEquals(200, modelsConn.responseCode)
            val modelsJson = JSONObject(modelsConn.inputStream.bufferedReader().readText())
            assertEquals(2, modelsJson.getJSONArray("data").length())
            modelsConn.disconnect()

            // 聊天请求：首次上游 401 -> 刷新一次凭证 -> 自动重试成功并透传 SSE
            val chatConn = URL("http://127.0.0.1:$port/p/acc-1/v1/chat/completions").openConnection() as HttpURLConnection
            chatConn.requestMethod = "POST"
            chatConn.doOutput = true
            chatConn.setRequestProperty("Authorization", "Bearer local-secret")
            chatConn.setRequestProperty("Content-Type", "application/json")
            val payload = JSONObject()
                .put("model", "hy3")
                .put(
                    "messages",
                    JSONArray()
                        .put(JSONObject().put("role", "developer").put("content", "sys"))
                        .put(JSONObject().put("role", "user").put("content", "ping")),
                )
            chatConn.outputStream.use { it.write(payload.toString().toByteArray(StandardCharsets.UTF_8)) }

            assertEquals(200, chatConn.responseCode)
            val sseText = chatConn.inputStream.bufferedReader().readText()
            assertTrue(sseText.contains("\"content\":\"ok\""))
            assertTrue(sseText.contains("[DONE]"))
            chatConn.disconnect()

            assertEquals(1, refreshCount.get())
            assertEquals(listOf("Bearer tok-stale", "Bearer tok-fresh"), seenAuths)
            assertEquals("system", seenBodies[1].getJSONArray("messages").getJSONObject(0).getString("role"))
        } finally {
            bridge.stop()
            runCatching { upstreamServer.close() }
            upstreamThread.interrupt()
        }
    }

    private fun readLine(input: InputStream): String? {
        val buffer = StringBuilder()
        while (true) {
            val b = input.read()
            if (b < 0) return if (buffer.isEmpty()) null else buffer.toString()
            if (b == '\n'.code) return buffer.toString().removeSuffix("\r")
            buffer.append(b.toChar())
        }
    }
}

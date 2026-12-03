package com.termux.app.zhicode.api.trae

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

class TraeBridgeServerTest {

    @Test
    fun authCallbackAndLoopbackBridgeWithRefreshAndFunctionRetry() {
        val upstreamCalls = AtomicInteger(0)
        val mockUpstream = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        val mockPort = mockUpstream.localPort
        val mockThread = thread(isDaemon = true) {
            while (!mockUpstream.isClosed) {
                val sock = runCatching { mockUpstream.accept() }.getOrNull() ?: break
                sock.use { s ->
                    val input = s.getInputStream()
                    val headerSb = StringBuilder()
                    var prev = -1
                    var contentLength = 0
                    while (true) {
                        val b = input.read()
                        if (b < 0) break
                        headerSb.append(b.toChar())
                        val len = headerSb.length
                        if (len >= 4 && headerSb.substring(len - 4) == "\r\n\r\n") break
                    }
                    for (line in headerSb.toString().split("\r\n")) {
                        if (line.lowercase().startsWith("content-length:")) {
                            contentLength = line.substringAfter(':').trim().toIntOrNull() ?: 0
                        }
                    }
                    val reqBody = String(input.readNBytes(contentLength), StandardCharsets.UTF_8)
                    val reqJson = runCatching { JSONObject(reqBody) }.getOrElse { JSONObject() }
                    val n = upstreamCalls.incrementAndGet()
                    val out = s.getOutputStream()
                    when (n) {
                        1 -> {
                            // First attempt fails with 401 (expired JWT)
                            val err = """{"code":1001,"message":"not logged in"}"""
                            out.write("HTTP/1.1 401 Unauthorized\r\nContent-Type: application/json\r\nContent-Length: ${err.length}\r\nConnection: close\r\n\r\n$err".toByteArray(StandardCharsets.UTF_8))
                        }
                        2 -> {
                            // Second attempt returns 400 wrong function (4001) on first function
                            val err = """{"code":4001,"message":"invalid param for function"}"""
                            out.write("HTTP/1.1 400 Bad Request\r\nContent-Type: application/json\r\nContent-Length: ${err.length}\r\nConnection: close\r\n\r\n$err".toByteArray(StandardCharsets.UTF_8))
                        }
                        else -> {
                            // Third attempt succeeds on fallback function with Trae SSE
                            val fn = reqJson.optString("function")
                            val sse = "event: output\ndata: {\"response\":\"ok-$fn\"}\n\nevent: done\ndata: {\"finish_reason\":\"stop\"}\n\n"
                            val bytes = sse.toByteArray(StandardCharsets.UTF_8)
                            out.write("HTTP/1.1 200 OK\r\nContent-Type: text/event-stream; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray(StandardCharsets.US_ASCII))
                            out.write(bytes)
                        }
                    }
                    out.flush()
                }
            }
        }

        val authServer = TraeAuthServer(TraeWire.Region.CN)
        val authUrl = authServer.start()
        assertTrue(authUrl.contains("http%3A%2F%2F127.0.0.1%3A${authServer.port}%2Fauthorize"))
        val userJwt = JSONObject()
            .put("Token", "tok-old")
            .put("RefreshToken", "rf-init")
            .put("TokenExpireAt", 1900000000L)
        val userInfo = JSONObject()
            .put("UserID", "uid-9")
            .put("ScreenName", "Tester")
        val parsedCred = authServer.buildCredential(
            mapOf(
                "userJwt" to userJwt.toString(),
                "userInfo" to userInfo.toString(),
            ),
        )
        assertEquals("uid-9", parsedCred.uid)
        authServer.close()

        val client = TraeUpstreamClient(
            apiBaseOverride = { "http://127.0.0.1:$mockPort" },
        )
        val bridge = TraeBridgeServer(
            secret = "sec-trae",
            resolveCredential = { id, force ->
                if (id != "p-1") null
                else parsedCred.copy(accessToken = if (force) "tok-new" else "tok-old")
            },
            listModels = { listOf("glm-5") },
            client = client,
        )
        try {
            val port = bridge.start()
            val conn = (URL("http://127.0.0.1:$port/p/p-1/v1/chat/completions").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Authorization", "Bearer sec-trae")
                setRequestProperty("Content-Type", "application/json")
                doOutput = true
            }
            val payload = JSONObject()
                .put("model", "glm-5")
                .put("stream", true)
                .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "hi")))
                .toString()
            OutputStreamWriter(conn.outputStream, StandardCharsets.UTF_8).use { it.write(payload) }

            assertEquals(200, conn.responseCode)
            val body = conn.inputStream.bufferedReader().readText()
            assertTrue(body.contains("ok-solo_work_lite"))
            assertTrue(body.contains("data: [DONE]"))
            assertEquals(3, upstreamCalls.get())
        } finally {
            bridge.close()
            mockUpstream.close()
            mockThread.interrupt()
        }
    }
}

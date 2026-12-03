package com.termux.app.zhicode.api.workbuddy

import com.termux.app.zhicode.api.StoppableBridge
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/** 本地 Loopback 转发网关，把标准 OpenAI Chat Completions 流式请求转为 WorkBuddy 上游调用。 */
class WorkBuddyBridgeServer(
    private val secret: String,
    private val resolveCredential: (profileId: String, forceRefresh: Boolean) -> WorkBuddyWire.Credential?,
    private val listModels: (profileId: String) -> List<String> = { emptyList() },
    private val client: WorkBuddyUpstreamClient = WorkBuddyUpstreamClient(),
    private val requestedPort: Int = 0,
    private val logger: ((String, Throwable?) -> Unit)? = null,
) : StoppableBridge {

    private val loopbackHosts = setOf("127.0.0.1", "localhost", "[::1]")
    private val requestBodyLimit = 64 * 1024 * 1024
    private val running = AtomicBoolean(false)
    private val inFlight = AtomicInteger(0)
    private val pool = Executors.newCachedThreadPool()
    private var server: ServerSocket? = null

    override val port: Int
        get() = server?.localPort ?: -1

    override val inFlightCount: Int
        get() = inFlight.get()

    fun start(): Int {
        if (running.getAndSet(true)) return port
        val socket = try {
            ServerSocket(requestedPort, 64, InetAddress.getByName("127.0.0.1"))
        } catch (e: Exception) {
            running.set(false)
            throw IllegalStateException("无法启动本地 WorkBuddy 转发服务", e)
        }
        server = socket
        acceptLoop(socket)
        return socket.localPort
    }

    fun stop() {
        running.set(false)
        runCatching { server?.close() }
        server = null
        pool.shutdownNow()
    }

    override fun close() = stop()

    private fun acceptLoop(listener: ServerSocket) {
        Thread {
            while (running.get()) {
                val accepted = try {
                    listener.accept()
                } catch (_: SocketException) {
                    break
                } catch (e: Exception) {
                    if (running.get()) logger?.invoke("accept failed", e)
                    continue
                }
                inFlight.incrementAndGet()
                try {
                    pool.submit {
                        try {
                            handle(accepted)
                        } finally {
                            inFlight.decrementAndGet()
                        }
                    }
                } catch (_: Exception) {
                    inFlight.decrementAndGet()
                    runCatching { accepted.close() }
                }
            }
        }.apply {
            isDaemon = true
            name = "wb-bridge-accept"
            start()
        }
    }

    private fun handle(socket: Socket) {
        val input = BufferedInputStream(socket.getInputStream())
        val output = BufferedOutputStream(socket.getOutputStream())
        try {
            socket.soTimeout = 30_000
            val requestLine = readLine(input) ?: return
            val headers = HashMap<String, String>()
            while (true) {
                val line = readLine(input) ?: return
                if (line.isEmpty()) break
                val idx = line.indexOf(':')
                if (idx > 0) {
                    headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
                }
            }
            val body = readRequestBody(input, headers) ?: run {
                sendJson(output, 413, """{"error":{"message":"request too large","type":"too_large"}}""")
                return
            }

            if (!(socket.inetAddress?.isLoopbackAddress ?: false)) {
                sendJson(output, 403, """{"error":{"message":"loopback only","type":"forbidden"}}""")
                return
            }
            if (!hostIsAllowed(headers["host"])) {
                sendJson(output, 403, """{"error":{"message":"host not allowed","type":"host_not_allowed"}}""")
                return
            }

            val auth = headers["authorization"].orEmpty().trim()
            val presented = if (auth.startsWith("Bearer ", ignoreCase = true)) auth.substring(7).trim() else auth
            if (presented != secret) {
                sendJson(output, 401, """{"error":{"message":"invalid api key","type":"unauthorized"}}""")
                return
            }

            val parts = requestLine.split(" ")
            val method = parts.getOrNull(0).orEmpty()
            val rawPath = parts.getOrNull(1).orEmpty().substringBefore('?')

            if (method == "GET" && rawPath == "/healthz") {
                sendJson(output, 200, """{"ok":true}""")
                return
            }

            val route = parseProfileRoute(rawPath)
            if (route == null) {
                sendJson(output, 404, """{"error":{"message":"not found","type":"not_found"}}""")
                return
            }

            when {
                method == "GET" && route.leaf == "/v1/models" -> {
                    val items = listModels(route.profileId).joinToString(",") {
                        """{"id":${JSONObject.quote(it)},"object":"model","owned_by":"workbuddy"}"""
                    }
                    sendJson(output, 200, """{"object":"list","data":[$items]}""")
                }
                method == "POST" && route.leaf == "/v1/chat/completions" -> {
                    chat(output, route.profileId, body, headers["content-type"])
                }
                else -> sendJson(output, 404, """{"error":{"message":"not found","type":"not_found"}}""")
            }
        } catch (e: Exception) {
            logger?.invoke("bridge request failed", e)
            runCatching { sendJson(output, 500, """{"error":{"message":"internal"}}""") }
        } finally {
            runCatching { socket.close() }
        }
    }

    private data class ProfileRoute(val profileId: String, val leaf: String)

    private fun parseProfileRoute(path: String): ProfileRoute? {
        if (!path.startsWith("/p/")) return null
        val rest = path.removePrefix("/p/")
        val slash = rest.indexOf('/')
        if (slash <= 0) return null
        val profileId = rest.substring(0, slash)
        val leaf = rest.substring(slash)
        return ProfileRoute(profileId, leaf)
    }

    private fun readRequestBody(input: InputStream, headers: Map<String, String>): String? {
        val transferEncoding = headers["transfer-encoding"].orEmpty().lowercase()
        if (transferEncoding.contains("chunked")) {
            val out = ByteArrayOutputStream()
            while (true) {
                val sizeLine = readLine(input) ?: break
                val size = sizeLine.substringBefore(';').trim().toIntOrNull(16) ?: break
                if (size == 0) {
                    while (true) {
                        val trailer = readLine(input)
                        if (trailer.isNullOrEmpty()) break
                    }
                    break
                }
                if (out.size() + size > requestBodyLimit) return null
                val chunk = ByteArray(size)
                var read = 0
                while (read < size) {
                    val n = input.read(chunk, read, size - read)
                    if (n < 0) break
                    read += n
                }
                out.write(chunk, 0, read)
                readLine(input)
            }
            return out.toString(StandardCharsets.UTF_8.name())
        }
        val length = headers["content-length"]?.toIntOrNull() ?: 0
        if (length > requestBodyLimit) return null
        if (length <= 0) return ""
        val buffer = ByteArray(length)
        var read = 0
        while (read < length) {
            val n = input.read(buffer, read, length - read)
            if (n < 0) break
            read += n
        }
        return String(buffer, 0, read, StandardCharsets.UTF_8)
    }

    private fun chat(output: OutputStream, profileId: String, body: String, contentType: String?) {
        if (contentType == null || !contentType.trim().lowercase().startsWith("application/json")) {
            sendJson(output, 415, """{"error":{"message":"Content-Type must be application/json","type":"unsupported_media_type"}}""")
            return
        }
        val request = runCatching { JSONObject(body) }.getOrNull() ?: run {
            sendJson(output, 400, """{"error":{"message":"invalid json"}}""")
            return
        }
        val cred = resolveCredential(profileId, false) ?: run {
            sendJson(output, 401, """{"error":{"message":"WorkBuddy 账号未登录或凭证已失效","type":"not_signed_in"}}""")
            return
        }

        // 复制一份发送，401 刷新重试时仍用原始解析好的结构。
        var result = client.chatStream(cred, JSONObject(request.toString()))
        if (result is WorkBuddyUpstreamClient.ChatResult.Failed && result.kind == WorkBuddyWire.ErrorKind.SESSION_DEAD) {
            val refreshed = resolveCredential(profileId, true)
            if (refreshed != null) {
                result = client.chatStream(refreshed, JSONObject(request.toString()))
            }
        }

        when (result) {
            is WorkBuddyUpstreamClient.ChatResult.Failed -> {
                val detail = WorkBuddyWire.displayError(result.message) ?: result.message.take(200)
                val note = if (result.status == 401) " (http 401)" else ""
                val status = KIND_STATUS.getValue(result.kind)
                sendJson(
                    output,
                    status,
                    """{"error":{"message":"workbuddy ${result.kind.name.lowercase()}$note: ${detail.replace("\"", "'")}","type":"${result.kind.name.lowercase()}"}}""",
                )
            }
            is WorkBuddyUpstreamClient.ChatResult.Ok -> {
                try {
                    relayRaw(output, result)
                } finally {
                    runCatching { result.connection.disconnect() }
                }
            }
        }
    }

    private fun relayRaw(output: OutputStream, result: WorkBuddyUpstreamClient.ChatResult.Ok) {
        output.write(
            (
                "HTTP/1.1 200 OK\r\n" +
                    "Content-Type: text/event-stream; charset=utf-8\r\n" +
                    "Cache-Control: no-cache\r\n" +
                    "Connection: close\r\n" +
                    "\r\n"
                ).toByteArray(StandardCharsets.US_ASCII),
        )
        output.flush()
        val buffer = ByteArray(4096)
        while (true) {
            val read = result.stream.read(buffer)
            if (read < 0) break
            output.write(buffer, 0, read)
            output.flush()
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

    private fun hostIsAllowed(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        var name = host.trim().lowercase()
        if (name.startsWith("[")) {
            val end = name.indexOf(']')
            if (end != -1) name = name.substring(0, end + 1)
        } else {
            val colon = name.lastIndexOf(':')
            if (colon != -1 && !name.substring(0, colon).contains(":") &&
                name.substring(colon + 1).all { it.isDigit() }
            ) {
                name = name.substring(0, colon)
            }
        }
        return name in loopbackHosts
    }

    private fun sendJson(output: OutputStream, code: Int, payload: String) {
        val bytes = payload.toByteArray(StandardCharsets.UTF_8)
        val head = (
            "HTTP/1.1 $code ${statusText(code)}\r\n" +
                "Content-Type: application/json; charset=utf-8\r\n" +
                "Content-Length: ${bytes.size}\r\n" +
                "Connection: close\r\n" +
                "\r\n"
            ).toByteArray(StandardCharsets.US_ASCII)
        runCatching {
            output.write(head)
            output.write(bytes)
            output.flush()
        }
    }

    private fun statusText(code: Int): String = when (code) {
        200 -> "OK"
        400 -> "Bad Request"
        401 -> "Unauthorized"
        403 -> "Forbidden"
        404 -> "Not Found"
        413 -> "Payload Too Large"
        415 -> "Unsupported Media Type"
        429 -> "Too Many Requests"
        500 -> "Internal Server Error"
        502 -> "Bad Gateway"
        else -> "OK"
    }

    private companion object {
        val KIND_STATUS = mapOf(
            WorkBuddyWire.ErrorKind.HARD_CREDIT to 402,
            WorkBuddyWire.ErrorKind.SOFT_RATE to 429,
            WorkBuddyWire.ErrorKind.SESSION_DEAD to 401,
            WorkBuddyWire.ErrorKind.NOT_FOUND to 502,
            WorkBuddyWire.ErrorKind.SERVER to 502,
            WorkBuddyWire.ErrorKind.CLIENT to 400,
        )
    }
}

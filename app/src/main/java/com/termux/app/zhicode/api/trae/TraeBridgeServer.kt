package com.termux.app.zhicode.api.trae

import com.termux.app.zhicode.api.StoppableBridge
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/** 进程内 Trae Loopback OpenAI 兼容网关（127.0.0.1），将标准对话请求转换为 llm_utils_chat 并翻译响应。 */
class TraeBridgeServer(
    private val secret: String,
    private val resolveCredential: (profileId: String, forceRefresh: Boolean) -> TraeWire.Credential?,
    private val listModels: (profileId: String) -> List<String>,
    private val resolveRoutes: (profileId: String, credential: TraeWire.Credential) -> Map<String, TraeWire.ModelRoute> = { _, _ -> emptyMap() },
    private val client: TraeUpstreamClient = TraeUpstreamClient(),
    private val logger: ((String, Throwable?) -> Unit)? = null,
) : StoppableBridge {

    private var serverSocket: ServerSocket? = null
    private val inFlight = AtomicInteger(0)
    private val pool: ExecutorService = Executors.newCachedThreadPool { r ->
        Thread(r, "ZhiTraeBridgeWorker").apply { isDaemon = true }
    }
    private val loopbackHosts = setOf("127.0.0.1", "localhost", "[::1]", "::1")
    private val routePrefix = "/p/"
    private val maxBodyBytes = 16 * 1024 * 1024
    private val candidateFunctions = listOf("chat_v3", "solo_work_lite", "solo_agent", "solo_agent_lite", "solo_coder")

    @Volatile
    override var port: Int = -1
        private set

    override val inFlightCount: Int
        get() = inFlight.get()

    fun start(): Int {
        val sock = ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"))
        serverSocket = sock
        port = sock.localPort
        thread(isDaemon = true, name = "ZhiTraeBridgeAccept") {
            while (!sock.isClosed) {
                val conn = runCatching { sock.accept() }.getOrNull() ?: break
                inFlight.incrementAndGet()
                try {
                    pool.submit {
                        try {
                            handleSocket(conn)
                        } finally {
                            inFlight.decrementAndGet()
                        }
                    }
                } catch (_: Exception) {
                    inFlight.decrementAndGet()
                    runCatching { conn.close() }
                }
            }
        }
        return port
    }

    override fun close() {
        port = -1
        runCatching { serverSocket?.close() }
        serverSocket = null
        pool.shutdownNow()
    }

    private fun handleSocket(socket: Socket) {
        socket.use { s ->
            runCatching {
                s.soTimeout = 120_000
                val input = s.getInputStream()
                val output = s.getOutputStream()
                val reqLine = readLine(input) ?: return
                val parts = reqLine.split(' ')
                if (parts.size < 2) {
                    sendJson(output, 400, """{"error":{"message":"bad request"}}""")
                    return
                }
                val method = parts[0].uppercase()
                val rawPath = parts[1].substringBefore('?')
                val headers = linkedMapOf<String, String>()
                while (true) {
                    val line = readLine(input) ?: break
                    if (line.isEmpty()) break
                    val idx = line.indexOf(':')
                    if (idx > 0) headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
                }
                if (!hostIsAllowed(headers["host"])) {
                    sendJson(output, 403, """{"error":{"message":"forbidden host"}}""")
                    return
                }
                if (headers["authorization"] != "Bearer $secret") {
                    sendJson(output, 401, """{"error":{"message":"unauthorized bridge request"}}""")
                    return
                }

                val len = headers["content-length"]?.toIntOrNull() ?: 0
                if (len < 0 || len > maxBodyBytes) {
                    sendJson(output, 413, """{"error":{"message":"request body too large"}}""")
                    return
                }
                val body = if (len > 0) String(input.readNBytes(len), StandardCharsets.UTF_8) else ""

                if (!rawPath.startsWith(routePrefix)) {
                    sendJson(output, 404, """{"error":{"message":"missing profile prefix"}}""")
                    return
                }
                val rest = rawPath.removePrefix(routePrefix)
                val slash = rest.indexOf('/')
                if (slash <= 0) {
                    sendJson(output, 404, """{"error":{"message":"invalid profile route"}}""")
                    return
                }
                val profileId = rest.substring(0, slash)
                val endpoint = rest.substring(slash)
                when {
                    method == "GET" && endpoint == "/v1/models" -> handleModels(output, profileId)
                    method == "POST" && endpoint == "/v1/chat/completions" -> {
                        val contentType = headers["content-type"].orEmpty()
                        if (!contentType.lowercase().contains("application/json")) {
                            sendJson(output, 415, """{"error":{"message":"Content-Type must be application/json"}}""")
                            return
                        }
                        handleChat(output, profileId, body)
                    }
                    else -> sendJson(output, 404, """{"error":{"message":"not found: $endpoint"}}""")
                }
            }.onFailure { err ->
                logger?.invoke("Trae bridge socket failure", err)
            }
        }
    }

    private fun handleModels(output: OutputStream, profileId: String) {
        val ids = listModels(profileId)
        val data = JSONArray()
        for (id in ids) {
            data.put(JSONObject().put("id", id).put("object", "model").put("owned_by", "trae"))
        }
        sendJson(output, 200, JSONObject().put("object", "list").put("data", data).toString())
    }

    private fun handleChat(output: OutputStream, profileId: String, body: String) {
        val request = runCatching { JSONObject(body) }.getOrNull() ?: run {
            sendJson(output, 400, """{"error":{"message":"invalid json"}}""")
            return
        }
        var cred = resolveCredential(profileId, false) ?: run {
            sendJson(output, 401, """{"error":{"message":"Trae 账号未登录或凭证已失效","type":"not_signed_in"}}""")
            return
        }
        val modelId = request.optString("model")
        val routes = runCatching { resolveRoutes(profileId, cred) }.getOrDefault(emptyMap())
        val route = routes[modelId] ?: TraeWire.ModelRoute(
            functionName = "chat_v3",
            rawConfigName = modelId.removeSuffix("-max"),
            isMaxVariant = modelId.endsWith("-max"),
        )
        val fnsToTry = buildList {
            if (route.functionName.isNotEmpty()) add(route.functionName)
            for (fn in candidateFunctions) if (fn !in this) add(fn)
        }
        val sessionId = TraeWire.conversationId(request, cred.uid.ifEmpty { cred.nickname.ifEmpty { profileId } })
        val wantStream = request.optBoolean("stream", true)

        var refreshed = false
        var lastStatus = 502
        var lastType = "api_error"
        var lastMessage = "Trae 请求失败"

        for (fn in fnsToTry) {
            while (true) {
                when (val res = client.openChatStream(cred, request, route, fn, sessionId)) {
                    is TraeUpstreamClient.ChatResult.Failed -> {
                        if (res.kind == TraeWire.ErrorKind.LAPSED && !refreshed) {
                            val next = resolveCredential(profileId, true)
                            if (next != null) {
                                cred = next
                                refreshed = true
                                continue
                            }
                        }
                        lastStatus = statusForKind(res.kind, res.status)
                        lastType = res.kind.name.lowercase()
                        lastMessage = res.message
                        if (TraeWire.isWrongFunction(res.code) && res.kind != TraeWire.ErrorKind.LAPSED) {
                            break
                        }
                        sendJson(output, lastStatus, errorPayload(lastMessage, lastType))
                        return
                    }
                    is TraeUpstreamClient.ChatResult.Ok -> {
                        val outcome = try {
                            TraeStreamTranslator.probeFirst(res.stream)
                        } catch (e: Exception) {
                            runCatching { res.connection.disconnect() }
                            sendJson(output, 502, errorPayload(e.message ?: "流式解析失败", "stream_error"))
                            return
                        }
                        when (outcome) {
                            is TraeStreamTranslator.FirstOutcome.Error -> {
                                runCatching { res.connection.disconnect() }
                                val kind = TraeWire.classify(502, outcome.code, outcome.message, cred.region)
                                if (kind == TraeWire.ErrorKind.LAPSED && !refreshed) {
                                    val next = resolveCredential(profileId, true)
                                    if (next != null) {
                                        cred = next
                                        refreshed = true
                                        continue
                                    }
                                }
                                lastStatus = statusForKind(kind, 502)
                                lastType = kind.name.lowercase()
                                lastMessage = outcome.message
                                if (TraeWire.isWrongFunction(outcome.code) && kind != TraeWire.ErrorKind.LAPSED) {
                                    break
                                }
                                sendJson(output, lastStatus, errorPayload(lastMessage, lastType))
                                return
                            }
                            is TraeStreamTranslator.FirstOutcome.Ready -> {
                                try {
                                    TraeStreamTranslator.writeOpenAiResponse(
                                        output = output,
                                        model = modelId,
                                        streamResponse = wantStream,
                                        pending = outcome.pending,
                                        iterator = outcome.iterator,
                                    )
                                } finally {
                                    runCatching { res.connection.disconnect() }
                                }
                                return
                            }
                        }
                    }
                }
            }
        }
        sendJson(output, lastStatus, errorPayload(lastMessage, lastType))
    }

    private fun statusForKind(kind: TraeWire.ErrorKind, upstreamStatus: Int): Int = when (kind) {
        TraeWire.ErrorKind.LAPSED -> 401
        TraeWire.ErrorKind.QUOTA -> 429
        TraeWire.ErrorKind.WRONG_FUNCTION -> 400
        TraeWire.ErrorKind.CLIENT -> if (upstreamStatus in 400..499) upstreamStatus else 400
        TraeWire.ErrorKind.SERVER -> 502
    }

    private fun errorPayload(message: String, type: String): String =
        JSONObject().put("error", JSONObject().put("message", message).put("type", type)).toString()

    private fun readLine(input: InputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val b = input.read()
            if (b < 0) return if (sb.isEmpty()) null else sb.toString()
            if (b == '\n'.code) return sb.toString().removeSuffix("\r")
            sb.append(b.toChar())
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
        val statusText = when (code) {
            200 -> "OK"
            400 -> "Bad Request"
            401 -> "Unauthorized"
            403 -> "Forbidden"
            404 -> "Not Found"
            413 -> "Payload Too Large"
            415 -> "Unsupported Media Type"
            429 -> "Too Many Requests"
            else -> "Bad Gateway"
        }
        val head = (
            "HTTP/1.1 $code $statusText\r\n" +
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
}

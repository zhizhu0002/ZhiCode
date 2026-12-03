package com.termux.app.zhicode.api.trae

import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** 临时本地 127.0.0.1 OAuth 回调服务端：接收 Trae 浏览器授权回跳并完成凭证交换/设备绑定。 */
class TraeAuthServer(
    val region: TraeWire.Region,
    private val upstream: TraeUpstreamClient = TraeUpstreamClient(),
) : AutoCloseable {

    val device: TraeWire.Device = TraeWire.newDevice(region)
    private var serverSocket: ServerSocket? = null
    private val result = CompletableFuture<TraeWire.Credential>()

    @Volatile
    var port: Int = -1
        private set

    fun start(): String {
        val sock = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        serverSocket = sock
        port = sock.localPort
        thread(isDaemon = true, name = "TraeAuthCallback") {
            while (!sock.isClosed && !result.isDone) {
                val client = runCatching { sock.accept() }.getOrNull() ?: break
                handleClient(client)
            }
        }
        val callback = "http://127.0.0.1:$port/authorize"
        return TraeWire.buildAuthorizationUrl(region, device, callback)
    }

    fun awaitCredential(timeoutMs: Long = 300_000L): TraeWire.Credential {
        return try {
            result.get(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (e: java.util.concurrent.ExecutionException) {
            throw (e.cause ?: e)
        }
    }

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            s.soTimeout = 10_000
            val input = s.getInputStream()
            val output = s.getOutputStream()
            val requestLine = readLine(input) ?: return
            while (true) {
                val line = readLine(input) ?: break
                if (line.isEmpty()) break
            }
            val parts = requestLine.split(' ')
            if (parts.size < 2) return
            val method = parts[0].uppercase()
            val target = parts[1]

            if (method == "OPTIONS") {
                sendOptions(output)
                return
            }
            val qIdx = target.indexOf('?')
            val path = if (qIdx >= 0) target.substring(0, qIdx) else target
            if (path != "/authorize") {
                sendHtml(output, 404, false, "无效回调路径", "请从 ZhiCode 重新发起 Trae 登录。")
                return
            }
            if (result.isDone) {
                sendHtml(output, 200, false, "登录已结束", "本次登录已完成或已过期，请返回 ZhiCode。")
                return
            }

            val query = parseQuery(if (qIdx >= 0) target.substring(qIdx + 1) else "")
            val errParam = query["error"].orEmpty()
            if (errParam.isNotEmpty()) {
                val desc = query["error_description"]?.ifEmpty { errParam } ?: errParam
                result.completeExceptionally(IllegalStateException("Trae 授权失败：$desc"))
                sendHtml(output, 200, false, "登录未完成", desc)
                close()
                return
            }

            val userJwtRaw = query["userJwt"].orEmpty()
            val refreshRaw = query["refreshToken"].orEmpty()
            if (userJwtRaw.isEmpty() && refreshRaw.isEmpty()) {
                sendHtml(output, 200, false, "未收到授权凭证", "${region.webHost} 未返回有效令牌，请重试。")
                return
            }

            try {
                val cred = buildCredential(query)
                val name = cred.nickname.ifEmpty { cred.uid.ifEmpty { region.label } }
                sendHtml(output, 200, true, "Trae 登录成功", "$name 已授权，可关闭此标签页并返回 ZhiCode。")
                result.complete(cred)
                close()
            } catch (e: Exception) {
                val msg = e.message ?: "凭证交换失败"
                sendHtml(output, 200, false, "登录失败", msg)
                result.completeExceptionally(e)
                close()
            }
        }
    }

    internal fun buildCredential(query: Map<String, String>): TraeWire.Credential {
        val jwt = runCatching { JSONObject(query["userJwt"].orEmpty()) }.getOrElse { JSONObject() }
        val info = runCatching { JSONObject(query["userInfo"].orEmpty()) }.getOrElse { JSONObject() }

        val namedHosts = listOf(query["host"], info.optString("Host"), query["consoleHost"])
        val host = namedHosts.asSequence()
            .map { TraeWire.sanitizeTraeHost(it) }
            .firstOrNull { it.isNotEmpty() }
            .orEmpty()
        val authHost = TraeWire.sanitizeAuthHost(
            query["authHost"] ?: query["auth_host"] ?: info.optString("AuthHost").ifEmpty { info.optString("authHost") },
            region,
        )

        var token = jwt.optString("Token").ifEmpty { jwt.optString("token") }
        var refresh = jwt.optString("RefreshToken")
            .ifEmpty { jwt.optString("refreshToken") }
            .ifEmpty { query["refreshToken"].orEmpty() }
        val expMs = TraeWire.parseEpochMs(jwt.opt("TokenExpireAt") ?: jwt.opt("tokenExpireAt"))
        var expSec = if (expMs > 0L) expMs / 1000L else 0L
        var clientId = jwt.optString("ClientID")
            .ifEmpty { jwt.optString("clientId") }
            .ifEmpty { query["clientId"].orEmpty() }
            .ifEmpty { region.clientId }
        var uid = info.optString("UserID").ifEmpty { info.optString("userId") }.ifEmpty { query["userId"].orEmpty() }
        var nickname = info.optString("ScreenName").ifEmpty { info.optString("screenName") }
        var aiRegion = listOf(
            info.optString("region"),
            info.optString("aiRegion"),
            info.optString("Region"),
            info.optString("AIRegion"),
        ).firstOrNull { it.isNotBlank() }.orEmpty()

        var cred = TraeWire.Credential(
            accessToken = token,
            refreshToken = refresh,
            expiresAt = expSec,
            uid = uid,
            nickname = nickname,
            clientId = clientId,
            deviceId = device.deviceId,
            machineId = device.machineId,
            devicePublicKey = device.devicePublicKey,
            devicePrivateKey = device.devicePrivateKey,
            apiHost = host,
            host = host,
            authHost = authHost,
            aiRegion = aiRegion,
            region = region,
        )

        if (cred.accessToken.isEmpty() && cred.refreshToken.isNotEmpty()) {
            cred = upstream.plainExchange(cred)
        }
        if (cred.accessToken.isEmpty()) error("${region.webHost} 未返回访问令牌")
        if (cred.refreshToken.isEmpty()) error("${region.webHost} 未返回刷新令牌")
        if (cred.expiresAt <= 0L) {
            cred = cred.copy(expiresAt = TraeWire.expiryFromJwt(cred.accessToken))
        }
        if (region == TraeWire.Region.CN) {
            cred = runCatching { upstream.bindDeviceToken(cred) }.getOrDefault(cred)
        }
        return cred
    }

    override fun close() {
        result.cancel(false)
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    private fun readLine(input: InputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val b = input.read()
            if (b < 0) return if (sb.isEmpty()) null else sb.toString()
            if (b == '\n'.code) return sb.toString().removeSuffix("\r")
            sb.append(b.toChar())
        }
    }

    private fun parseQuery(raw: String): Map<String, String> {
        if (raw.isEmpty()) return emptyMap()
        val out = linkedMapOf<String, String>()
        for (pair in raw.split('&')) {
            if (pair.isEmpty()) continue
            val eq = pair.indexOf('=')
            val k = urlDecode(if (eq >= 0) pair.substring(0, eq) else pair)
            val v = urlDecode(if (eq >= 0) pair.substring(eq + 1) else "")
            if (k.isNotEmpty()) out[k] = v
        }
        return out
    }

    private fun urlDecode(s: String): String =
        runCatching { URLDecoder.decode(s, StandardCharsets.UTF_8.name()) }.getOrDefault(s)

    private fun sendOptions(output: OutputStream) {
        val res = (
            "HTTP/1.1 204 No Content\r\n" +
                "Access-Control-Allow-Origin: *\r\n" +
                "Access-Control-Allow-Methods: GET, OPTIONS\r\n" +
                "Access-Control-Allow-Headers: Content-Type\r\n" +
                "Connection: close\r\n" +
                "\r\n"
            ).toByteArray(StandardCharsets.US_ASCII)
        runCatching {
            output.write(res)
            output.flush()
        }
    }

    private fun sendHtml(output: OutputStream, status: Int, ok: Boolean, title: String, detail: String) {
        val color = if (ok) "#2a9d58" else "#d1453b"
        val escaped = detail.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        val html = """<!doctype html><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>$title</title>
<style>body{font:15px/1.5 -apple-system,system-ui,sans-serif;margin:0;display:grid;place-items:center;min-height:100vh;background:#f6f6f4;color:#222}
@media(prefers-color-scheme:dark){body{background:#1c1c1c;color:#eee}}main{max-width:420px;padding:24px}h1{font-size:20px;margin:0 0 8px}p{margin:0;opacity:.75}
.dot{display:inline-block;width:10px;height:10px;border-radius:50%;margin-right:8px;background:$color}</style>
<main><h1><span class="dot"></span>$title</h1><p>$escaped</p></main>"""
        val bytes = html.toByteArray(StandardCharsets.UTF_8)
        val statusText = if (status == 200) "OK" else "Not Found"
        val head = (
            "HTTP/1.1 $status $statusText\r\n" +
                "Access-Control-Allow-Origin: *\r\n" +
                "Content-Type: text/html; charset=utf-8\r\n" +
                "Cache-Control: no-store\r\n" +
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

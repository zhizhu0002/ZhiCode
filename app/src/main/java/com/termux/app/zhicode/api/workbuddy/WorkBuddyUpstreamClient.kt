package com.termux.app.zhicode.api.workbuddy

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** WorkBuddy 上游 HTTP 客户端：对话流、令牌刷新、模型目录、积分查询与每日签到。 */
class WorkBuddyUpstreamClient(
    private val chatBaseOverride: ((WorkBuddyWire.Region) -> String)? = null,
    private val billingBaseOverride: ((WorkBuddyWire.Region) -> String)? = null,
    private val logger: ((String, Throwable?) -> Unit)? = null,
) {

    sealed class ChatResult {
        data class Ok(val connection: HttpURLConnection, val stream: java.io.InputStream) : ChatResult()
        data class Failed(val status: Int, val kind: WorkBuddyWire.ErrorKind, val message: String) : ChatResult()
    }

    private fun chatBase(region: WorkBuddyWire.Region): String =
        chatBaseOverride?.invoke(region) ?: WorkBuddyWire.chatBase(region)

    private fun billingBase(region: WorkBuddyWire.Region): String =
        billingBaseOverride?.invoke(region) ?: WorkBuddyWire.billingBase(region)

    fun chatStream(credential: WorkBuddyWire.Credential, request: JSONObject): ChatResult {
        val region = credential.region
        if (region == WorkBuddyWire.Region.GLOBAL) {
            WorkBuddyWire.prepareInternationalChatBodyObject(request)
        } else {
            WorkBuddyWire.prepareChatBodyObject(request)
        }
        val body = request.toString()
        val identity = WorkBuddyWire.ChatIdentity.forRegion(region)
        val conversationId = WorkBuddyWire.conversationIdFor(request)
        val attempt = WorkBuddyGzip.postChat(region, body) { bytes, compressed ->
            attemptChat(region, credential, identity, bytes, compressed, conversationId)
        }
        return attempt.value
    }

    private fun attemptChat(
        region: WorkBuddyWire.Region,
        credential: WorkBuddyWire.Credential,
        identity: WorkBuddyWire.ChatIdentity,
        body: ByteArray,
        compressed: Boolean,
        conversationId: String,
    ): WorkBuddyGzip.Attempt<ChatResult> {
        val headers = WorkBuddyWire.chatHeaders(
            region = region,
            accessToken = credential.accessToken,
            uid = credential.uid,
            domain = credential.domain,
            enterpriseId = credential.enterpriseId,
            userAgent = identity.userAgent,
            clientVersion = identity.clientVersion,
            conversationId = conversationId,
        ).toMutableMap()
        if (compressed) headers["Content-Encoding"] = "gzip"
        val conn = open(
            "${chatBase(region)}/v2/chat/completions",
            "POST",
            headers,
            body,
            readTimeoutMs = 0,
        ) ?: return WorkBuddyGzip.Attempt(
            ChatResult.Failed(0, WorkBuddyWire.ErrorKind.SERVER, "transport error"),
            0,
        )

        val status = runCatching { conn.responseCode }.getOrElse {
            conn.disconnect()
            return WorkBuddyGzip.Attempt(
                ChatResult.Failed(0, WorkBuddyWire.ErrorKind.SERVER, "transport error: ${it.message}"),
                0,
            )
        }
        if (status in 200..299) {
            return WorkBuddyGzip.Attempt(ChatResult.Ok(conn, conn.inputStream), status)
        }
        val text = runCatching { conn.errorStream?.readBytes()?.toString(StandardCharsets.UTF_8).orEmpty() }
            .getOrDefault("").take(WorkBuddyWire.ERROR_BODY_LIMIT)
        conn.disconnect()
        return WorkBuddyGzip.Attempt(
            ChatResult.Failed(status, WorkBuddyWire.classify(status, text), text),
            status,
            text,
        )
    }

    fun refreshToken(credential: WorkBuddyWire.Credential): WorkBuddyWire.Credential {
        val region = credential.region
        val text = request(
            "${chatBase(region)}/v2/plugin/auth/token/refresh",
            "POST",
            WorkBuddyWire.refreshHeaders(region, credential.refreshToken, credential.enterpriseId),
            "",
        )
        val envelope = Envelope.parse(text)
        if (envelope.code != 0) throw IllegalStateException("refresh refused: ${envelope.msg}")
        val data = envelope.dataOrEmpty()
        val accessToken = data.optString("accessToken")
        if (accessToken.isEmpty()) throw IllegalStateException("refresh returned no access token")
        val expiresIn = data.optInt("expiresIn", 0)
        return credential.copy(
            accessToken = accessToken,
            refreshToken = data.optString("refreshToken").ifEmpty { credential.refreshToken },
            expiresAt = if (expiresIn > 0) System.currentTimeMillis() / 1000 + expiresIn else credential.expiresAt,
            domain = data.optString("domain").ifEmpty { credential.domain },
        )
    }

    fun fetchModels(credential: WorkBuddyWire.Credential): List<WorkBuddyWire.Model> {
        val region = credential.region
        val headers = mutableMapOf(
            "Authorization" to "Bearer ${credential.accessToken}",
            "Accept" to "application/json",
            "Origin" to WorkBuddyWire.originOf(region),
            "Referer" to "${WorkBuddyWire.originOf(region)}/",
        )
        headers["User-Agent"] = if (region == WorkBuddyWire.Region.GLOBAL) {
            headers["X-Requested-With"] = "XMLHttpRequest"
            headers["X-Product"] = "SaaS"
            WorkBuddyWire.ChatIdentity.forRegion(region).appUserAgent
        } else {
            WorkBuddyWire.CLIENT_UA
        }
        val response = requestDetailed("${chatBase(region)}/v3/config", "GET", headers, null)
        if (response.status == 401) throw UnauthorizedException("HTTP 401")
        val envelope = Envelope.parse(response.body)
        if (envelope.code != 0) throw IllegalStateException("获取模型失败：${envelope.msg}")
        return WorkBuddyWire.parseModels(response.body)
    }

    fun fetchCredits(credential: WorkBuddyWire.Credential): WorkBuddyWire.Balance =
        if (credential.region == WorkBuddyWire.Region.CN && !credential.enterpriseId.isNullOrEmpty()) {
            fetchEnterpriseCredits(credential)
        } else {
            fetchPersonalCredits(credential)
        }

    fun checkin(credential: WorkBuddyWire.Credential): WorkBuddyWire.CheckinOutcome {
        val region = credential.region
        val response = requestDetailed(
            "${chatBase(region)}/billing/meter/daily-checkin",
            "POST",
            WorkBuddyWire.billingHeaders(credential.accessToken, credential.uid, credential.domain, credential.enterpriseId),
            "{}",
        )
        if (response.status == 401) throw UnauthorizedException("HTTP 401")
        val envelope = Envelope.parse(response.body)
        return WorkBuddyWire.CheckinOutcome(
            ok = envelope.code == 0,
            message = envelope.msg.ifEmpty { response.body.take(120) },
        )
    }

    private fun fetchPersonalCredits(credential: WorkBuddyWire.Credential): WorkBuddyWire.Balance {
        val region = credential.region
        val now = Date()
        val body = JSONObject().apply {
            put("PageNumber", 1)
            put("PageSize", 100)
            put("ProductCode", "p_tcaca")
            put("Status", JSONArray().apply { put(0); put(3) })
            put("PackageEndTimeRangeBegin", formatTime(now))
            put("PackageEndTimeRangeEnd", formatTime(Date(now.time + 365L * 101 * 24 * 3600 * 1000)))
        }.toString()
        val response = requestDetailed(
            "${billingBase(region)}/v2/billing/meter/get-user-resource",
            "POST",
            WorkBuddyWire.billingHeaders(credential.accessToken, credential.uid, credential.domain, credential.enterpriseId),
            body,
        )
        if (response.status == 401) throw UnauthorizedException("HTTP 401")
        val envelope = Envelope.parse(response.body)
        if (envelope.code != 0) throw IllegalStateException("查询积分失败：${envelope.msg}")
        return WorkBuddyWire.parsePersonalCredits(envelope.document)
    }

    private fun fetchEnterpriseCredits(credential: WorkBuddyWire.Credential): WorkBuddyWire.Balance {
        val region = credential.region
        val response = requestDetailed(
            "${billingBase(region)}/v2/billing/meter/get-enterprise-user-usage",
            "POST",
            WorkBuddyWire.billingHeaders(credential.accessToken, credential.uid, credential.domain, credential.enterpriseId),
            "",
        )
        if (response.status == 401) throw UnauthorizedException("HTTP 401")
        val envelope = Envelope.parse(response.body)
        if (envelope.code != 0) throw IllegalStateException("查询企业积分失败：${envelope.msg}")
        return WorkBuddyWire.parseEnterpriseCredits(envelope.document)
    }

    private fun open(
        url: String,
        method: String,
        headers: Map<String, String>,
        body: ByteArray?,
        readTimeoutMs: Int = WorkBuddyWire.JSON_TIMEOUT_MS,
    ): HttpURLConnection? = runCatching {
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            this.readTimeout = readTimeoutMs
            instanceFollowRedirects = false
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
            if (body != null) {
                doOutput = true
                outputStream.use { it.write(body) }
            }
        }
    }.onFailure { logger?.invoke("connect failed: $url", it) }.getOrNull()

    private data class HttpAnswer(val status: Int, val body: String)

    private fun requestDetailed(
        url: String,
        method: String,
        headers: Map<String, String>,
        body: String?,
    ): HttpAnswer {
        val conn = open(url, method, headers, body?.toByteArray(StandardCharsets.UTF_8))
            ?: throw IllegalStateException("无法连接 WorkBuddy：$url")
        return try {
            val status = conn.responseCode
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
            HttpAnswer(status, text)
        } finally {
            conn.disconnect()
        }
    }

    private fun request(url: String, method: String, headers: Map<String, String>, body: String?): String =
        requestDetailed(url, method, headers, body).body

    private fun formatTime(date: Date): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(date)

    class UnauthorizedException(message: String) : IllegalStateException(message)

    private class Envelope(val code: Int, val msg: String, val document: JSONObject) {
        fun dataOrEmpty(): JSONObject = document.optJSONObject("data") ?: JSONObject()

        companion object {
            fun parse(text: String): Envelope {
                val document = runCatching { JSONObject(text) }.getOrElse {
                    throw IllegalStateException("WorkBuddy 返回了非 JSON 响应：${text.take(160)}")
                }
                return Envelope(
                    code = if (document.has("code")) document.optInt("code") else 0,
                    msg = document.optString("msg"),
                    document = document,
                )
            }
        }
    }
}

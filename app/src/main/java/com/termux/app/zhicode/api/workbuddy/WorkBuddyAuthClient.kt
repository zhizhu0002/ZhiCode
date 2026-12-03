package com.termux.app.zhicode.api.workbuddy

import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

/** WorkBuddy CLI OAuth 浏览器登录与轮询取令牌客户端。 */
object WorkBuddyAuthClient {

    private const val STATE_PATH = "/v2/plugin/auth/state"
    private const val TOKEN_PATH = "/v2/plugin/auth/token"
    private const val ACCOUNT_PATH = "/v2/plugin/login/account"
    private const val CODE_PENDING = 11217

    data class Session(val state: String, val authUrl: String, val region: WorkBuddyWire.Region)

    sealed class Poll {
        data object Pending : Poll()
        data class Done(val credential: WorkBuddyWire.Credential) : Poll()
        data class Failed(val message: String) : Poll()
    }

    fun start(
        region: WorkBuddyWire.Region,
        baseOverride: String? = null,
    ): Session {
        val base = baseOverride ?: WorkBuddyWire.chatBase(region)
        val conn = open("$base$STATE_PATH?platform=CLI", region).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json")
            doOutput = true
        }
        val text = try {
            OutputStreamWriter(conn.outputStream, StandardCharsets.UTF_8).use { it.write("{}") }
            read(conn)
        } finally {
            conn.disconnect()
        }
        val data = JSONObject(text).optJSONObject("data")
            ?: throw RuntimeException("auth/state 返回异常")
        val state = data.optString("state")
        val authUrl = data.optString("authUrl")
        if (state.isEmpty() || authUrl.isEmpty()) throw RuntimeException("缺少 state 或 authUrl")
        return Session(state, authUrl, region)
    }

    fun poll(
        state: String,
        region: WorkBuddyWire.Region,
        baseOverride: String? = null,
    ): Poll {
        val base = baseOverride ?: WorkBuddyWire.chatBase(region)
        val conn = open("$base$TOKEN_PATH?state=$state", region).apply { requestMethod = "GET" }
        val text = try {
            read(conn)
        } catch (_: Exception) {
            return Poll.Pending
        } finally {
            conn.disconnect()
        }
        val payload = runCatching { JSONObject(text) }.getOrNull() ?: return Poll.Pending
        val code = payload.optInt("code", -1)
        if (code == CODE_PENDING) return Poll.Pending
        if (code != 0) return Poll.Failed(payload.optString("msg", "code=$code"))
        val data = payload.optJSONObject("data") ?: return Poll.Pending
        val token = data.optString("accessToken")
        if (token.isEmpty()) return Poll.Pending
        val exp = data.optLong("expiresAt", 0L).let { if (it > 0L) it else WorkBuddyWire.expiryFromJwt(token) }
        return Poll.Done(
            WorkBuddyWire.Credential(
                accessToken = token,
                refreshToken = data.optString("refreshToken"),
                expiresAt = exp,
                domain = data.optString("domain").ifEmpty { WorkBuddyWire.defaultDomain(region) },
                uid = WorkBuddyWire.uidFromJwt(token),
                nickname = fetchNickname(state, token, region, base) ?: "",
                enterpriseId = data.optString("enterpriseId").ifEmpty { null },
                regionOverride = region,
            ),
        )
    }

    private fun fetchNickname(
        state: String,
        token: String,
        region: WorkBuddyWire.Region,
        base: String,
    ): String? = runCatching {
        val conn = open("$base$ACCOUNT_PATH?state=$state", region).apply {
            requestMethod = "GET"
            setRequestProperty("Authorization", "Bearer $token")
        }
        val text = try {
            read(conn)
        } finally {
            conn.disconnect()
        }
        JSONObject(text).optJSONObject("data")?.optString("nickname")?.takeIf { it.isNotEmpty() }
    }.getOrNull()

    private fun userAgent(region: WorkBuddyWire.Region): String =
        if (region == WorkBuddyWire.Region.GLOBAL) "WorkBuddy/5.5.2" else "WorkBuddy/5.5.6"

    private fun open(url: String, region: WorkBuddyWire.Region): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Accept", "application/json, text/plain, */*")
            setRequestProperty("X-Requested-With", "XMLHttpRequest")
            setRequestProperty("User-Agent", userAgent(region))
            setRequestProperty("Origin", WorkBuddyWire.originOf(region))
            setRequestProperty("Referer", "${WorkBuddyWire.originOf(region)}/")
        }

    private fun read(conn: HttpURLConnection): String {
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        return BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).use { it.readText() }
    }
}

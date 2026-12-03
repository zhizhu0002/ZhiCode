package com.termux.app.zhicode.api.trae

import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.UUID

/** Trae 上游 HTTP 客户端：Token 刷新/设备绑定、模型目录、额度查询、CN 每日签到与对话流请求。 */
class TraeUpstreamClient(
    private val authBaseOverride: ((TraeWire.Region) -> String)? = null,
    private val apiBaseOverride: ((TraeWire.Credential) -> String)? = null,
    private val payBaseOverride: ((TraeWire.Credential) -> String)? = null,
    private val logger: ((String, Throwable?) -> Unit)? = null,
) {

    class UnauthorizedException(message: String) : RuntimeException(message)

    sealed class ChatResult {
        data class Ok(val connection: HttpURLConnection, val stream: InputStream) : ChatResult()
        data class Failed(
            val status: Int,
            val kind: TraeWire.ErrorKind,
            val code: String,
            val message: String,
        ) : ChatResult()
    }

    private fun authBase(cred: TraeWire.Credential): String =
        authBaseOverride?.invoke(cred.region) ?: cred.resolvedAuthBase()

    private fun apiBase(cred: TraeWire.Credential): String =
        apiBaseOverride?.invoke(cred) ?: cred.resolvedApiBase()

    private fun payBase(cred: TraeWire.Credential): String =
        payBaseOverride?.invoke(cred) ?: cred.resolvedPayBase()

    fun refreshToken(credential: TraeWire.Credential): TraeWire.Credential {
        val region = credential.region
        if (credential.refreshToken.isBlank()) {
            throw UnauthorizedException("缺少 RefreshToken，请重新登录")
        }
        val ensured = if (credential.devicePrivateKey.isBlank() || credential.devicePublicKey.isBlank()) {
            val (pub, priv) = TraeWire.newDeviceKeyPair()
            credential.copy(devicePublicKey = pub, devicePrivateKey = priv)
        } else {
            credential
        }
        if (region == TraeWire.Region.CN) {
            runCatching { return bindDeviceToken(ensured) }
                .onFailure { logger?.invoke("Trae CN boundExchange failed, falling back", it) }
        }
        return plainExchange(ensured)
    }

    fun bindDeviceToken(credential: TraeWire.Credential): TraeWire.Credential {
        val ensured = if (credential.devicePrivateKey.isBlank() || credential.devicePublicKey.isBlank()) {
            val (pub, priv) = TraeWire.newDeviceKeyPair()
            credential.copy(devicePublicKey = pub, devicePrivateKey = priv)
        } else {
            credential
        }
        val path = "/trae/api/v3/oauth/ExchangeToken"
        val host = authBase(ensured).trimEnd('/')
        var lastError: Exception? = null
        for (client in TraeWire.CN_DEVICE_EXCHANGE_CLIENTS) {
            try {
                val deviceInfo = JSONObject().apply {
                    put("DeviceID", ensured.deviceId)
                    put("MachineID", ensured.machineId)
                    put("PlatformCode", client.platform)
                    put("DeviceType", "PC")
                    put("DeviceName", "")
                    put("DeviceModel", "")
                    put("ClientVersion", client.version)
                    put("DevicePublicKey", ensured.devicePublicKey)
                    put("DeviceBrand", ensured.region.brand)
                    put("DeviceCPU", "AMD")
                    put("OSInfo", "Windows")
                    put("OSVersion", "10.0.22631")
                }
                val proof = TraeWire.proofOf(
                    path = path,
                    clientId = client.clientId,
                    refreshToken = ensured.refreshToken,
                    privateKeyPem = ensured.devicePrivateKey,
                )
                val body = JSONObject().apply {
                    put("ClientID", client.clientId)
                    put("ClientSecret", "")
                    put("RefreshToken", ensured.refreshToken)
                    put("DeviceInfo", deviceInfo)
                    put("DeviceProof", proof)
                    put("IDEVersion", client.version)
                }.toString()
                val headers = linkedMapOf("Content-Type" to "application/json")
                if (ensured.accessToken.isNotBlank()) {
                    headers["Authorization"] = "Cloud-IDE-JWT ${ensured.accessToken}"
                }
                val res = httpPost("$host$path", headers, body)
                val obj = runCatching { JSONObject(res.body) }.getOrElse { JSONObject() }
                val r = obj.optJSONObject("Result") ?: obj.optJSONObject("result") ?: JSONObject()
                val token = r.optString("Token").ifEmpty { r.optString("token") }
                if (res.status in 200..299 && token.isNotEmpty()) {
                    val rawExp = r.opt("TokenExpireAt") ?: r.opt("tokenExpireAt")
                    val expMs = TraeWire.parseEpochMs(rawExp)
                    val expSec = if (expMs > 0L) expMs / 1000L else TraeWire.expiryFromJwt(token)
                    return ensured.copy(
                        accessToken = token,
                        refreshToken = r.optString("RefreshToken").ifEmpty { r.optString("refreshToken") }.ifEmpty { ensured.refreshToken },
                        expiresAt = expSec,
                    )
                }
                val (_, msg) = TraeWire.parseError(res.body)
                lastError = IllegalStateException("HTTP ${res.status} ${msg.ifEmpty { res.body.take(160) }}")
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("Trae 设备绑定刷新失败")
    }

    fun plainExchange(credential: TraeWire.Credential): TraeWire.Credential {
        val host = authBase(credential).trimEnd('/')
        val body = JSONObject().apply {
            put("ClientID", credential.clientId.ifEmpty { credential.region.clientId })
            put("RefreshToken", credential.refreshToken)
            put("ClientSecret", "-")
            put("UserID", "")
        }.toString()
        val res = httpPost("$host/cloudide/api/v3/trae/oauth/ExchangeToken", mapOf("Content-Type" to "application/json"), body)
        val obj = runCatching { JSONObject(res.body) }.getOrElse { JSONObject() }
        val r = obj.optJSONObject("Result") ?: obj.optJSONObject("result") ?: obj
        val token = r.optString("Token").ifEmpty { r.optString("token") }
        if (res.status in 200..299 && token.isNotEmpty()) {
            val infoRaw = r.opt("UserInfo") ?: r.opt("userInfo")
            val info = when (infoRaw) {
                is JSONObject -> infoRaw
                is String -> runCatching { JSONObject(infoRaw) }.getOrElse { JSONObject() }
                else -> JSONObject()
            }
            val rawExp = r.opt("TokenExpireAt") ?: r.opt("tokenExpireAt")
            val expMs = TraeWire.parseEpochMs(rawExp)
            val expSec = if (expMs > 0L) expMs / 1000L else TraeWire.expiryFromJwt(token)
            val infoHost = info.optString("Host").trim()
            val sanitizedApi = TraeWire.sanitizeTraeHost(infoHost)
            return credential.copy(
                accessToken = token,
                refreshToken = r.optString("RefreshToken").ifEmpty { r.optString("refreshToken") }.ifEmpty { credential.refreshToken },
                expiresAt = expSec,
                clientId = r.optString("ClientID").ifEmpty { r.optString("clientId") }.ifEmpty { credential.clientId },
                uid = info.optString("UserID").ifEmpty { info.optString("userId") }.ifEmpty { r.optString("UserID") }.ifEmpty { credential.uid },
                nickname = info.optString("ScreenName").ifEmpty { info.optString("screenName") }.ifEmpty { credential.nickname },
                apiHost = sanitizedApi.ifEmpty { credential.apiHost },
                host = sanitizedApi.ifEmpty { credential.host },
                aiRegion = listOf(
                    info.optString("region"),
                    info.optString("aiRegion"),
                    info.optString("Region"),
                    info.optString("AIRegion"),
                ).firstOrNull { it.isNotBlank() } ?: credential.aiRegion,
            )
        }
        val (code, msg) = TraeWire.parseError(res.body)
        if (res.status in listOf(400, 401, 403) || code == "10101" ||
            Regex("refresh|expired|invalid|not matched|revoked|unauthori", RegexOption.IGNORE_CASE).containsMatchIn(msg)
        ) {
            throw UnauthorizedException("Trae 登录已过期，请重新登录（${msg.ifEmpty { "HTTP ${res.status}" }}）")
        }
        throw IllegalStateException("Trae Token 刷新失败：HTTP ${res.status} $msg".trim())
    }

    fun fetchModels(credential: TraeWire.Credential): List<TraeWire.Model> {
        val base = apiBase(credential).trimEnd('/')
        val fns = listOf("chat_v3", "solo_work_lite", "solo_agent", "solo_agent_lite", "solo_coder")
        val headers = TraeWire.ideHeaders(credential) + ("Accept" to "application/json")

        val byFn = linkedMapOf<String, JSONArray>()
        val batchBody = JSONObject().apply {
            put("functions", JSONArray(fns))
            put("agent_type", "")
            put("current_config_info", JSONObject().put("config_name", "").put("is_custom_model", false))
            put("mode_type", 0)
            put("access_type", 0)
            put("ab_force_vids", "")
            put("ab_autotest_advanced_mode", 0)
            put("show_custom_model", true)
        }.toString()

        val batchRes = runCatching { httpPost("$base/api/ide/v1/batch_get_detail_param", headers, batchBody) }.getOrNull()
        if (batchRes != null) {
            val (code, msg) = TraeWire.parseError(batchRes.body)
            if (TraeWire.classify(batchRes.status, code, msg, credential.region) == TraeWire.ErrorKind.LAPSED) {
                throw UnauthorizedException("Trae 登录已过期，请重新登录")
            }
            if (batchRes.status == 200) {
                val root = runCatching { JSONObject(batchRes.body) }.getOrNull()
                val groups = root?.optJSONArray("function_configs")
                    ?: root?.optJSONObject("data")?.optJSONArray("function_configs")
                if (groups != null) {
                    for (i in 0 until groups.length()) {
                        val g = groups.optJSONObject(i) ?: continue
                        val fn = g.optString("function")
                        val arr = g.optJSONArray("config_info_list") ?: continue
                        if (fn in fns && arr.length() > 0) {
                            byFn[fn] = arr
                        }
                    }
                }
            }
        }

        if (byFn.isEmpty()) {
            for (fn in fns) {
                val singleBody = JSONObject().apply {
                    put("function", fn)
                    put("config_names", JSONObject.NULL)
                    put("need_prompt", false)
                    put("current_config_info", JSONObject.NULL)
                    put("poly_prompt", true)
                    put("mode_type", JSONObject.NULL)
                    put("agent_type", JSONObject.NULL)
                }.toString()
                val singleRes = runCatching { httpPost("$base/api/ide/v1/get_detail_param", headers, singleBody) }.getOrNull()
                    ?: continue
                val (code, msg) = TraeWire.parseError(singleRes.body)
                if (TraeWire.classify(singleRes.status, code, msg, credential.region) == TraeWire.ErrorKind.LAPSED) {
                    throw UnauthorizedException("Trae 登录已过期，请重新登录")
                }
                if (singleRes.status == 200) {
                    val root = runCatching { JSONObject(singleRes.body) }.getOrNull()
                    val arr = root?.optJSONArray("config_info_list")
                        ?: root?.optJSONObject("data")?.optJSONArray("config_info_list")
                    if (arr != null && arr.length() > 0) byFn[fn] = arr
                }
            }
        }

        val cnPlanIdentity = if (credential.region == TraeWire.Region.CN && !credential.isEnterprise()) {
            runCatching {
                val usageRes = httpPost(
                    "${credential.region.authBase}/trae/api/v2/pay/ide_user_ent_usage",
                    TraeWire.ideHeaders(credential) + ("Accept" to "application/json"),
                    """{"require_usage":true,"req_source":0}""",
                )
                if (usageRes.status == 200) TraeWire.identityOfCnUsage(JSONObject(usageRes.body)) else null
            }.getOrNull()
        } else {
            null
        }

        return TraeWire.parseModels(byFn, credential.region, cnPlanIdentity)
    }

    fun fetchBalance(credential: TraeWire.Credential): TraeWire.Balance {
        val region = credential.region
        if (credential.isEnterprise()) {
            return fetchEnterpriseBalance(credential)
        }
        val headers = TraeWire.ideHeaders(credential) + ("Accept" to "application/json")
        return if (region == TraeWire.Region.CN) {
            val res = httpPost(
                "${authBase(credential).trimEnd('/')}/trae/api/v2/pay/ide_user_ent_usage",
                headers,
                """{"require_usage":true,"req_source":0}""",
            )
            checkUsageError(res, region)
            TraeWire.parseCnUsage(JSONObject(res.body))
        } else {
            val res = httpPost(
                "${payBase(credential).trimEnd('/')}/trae/api/v1/pay/user_current_entitlement_list",
                headers,
                "{}",
            )
            checkUsageError(res, region)
            TraeWire.parseGlobalUsage(JSONObject(res.body))
        }
    }

    fun checkin(credential: TraeWire.Credential): TraeWire.CheckinOutcome {
        if (!credential.region.hasCheckin) {
            return TraeWire.CheckinOutcome(ok = false, message = "国际版暂无每日签到功能")
        }
        val base = authBase(credential).trimEnd('/')
        val statusUrl = "$base/trae/api/v2/ug/checkin_credits/status"
        val claimUrl = "$base/trae/api/v2/ug/checkin_credits/claim"
        val payload = """{"req_source":1}"""

        val statusBefore = httpPost(statusUrl, TraeWire.ugHeaders(credential), payload)
        val statusJson = parseJsonStrict(statusBefore, credential.region, "查询签到状态")
        if (statusJson.optBoolean("checked_in", false)) {
            val credits = statusJson.optDouble("credits", 0.0)
            val suffix = if (credits > 0) "（+${credits.toInt()} 积分）" else ""
            return TraeWire.CheckinOutcome(ok = true, message = "今日已签到$suffix", alreadyCheckedIn = true)
        }
        if (!statusJson.optBoolean("enable", false)) {
            return TraeWire.CheckinOutcome(ok = false, message = "签到活动暂未开启")
        }

        var claimRes = httpPost(claimUrl, TraeWire.ugHeaders(credential), payload)
        var (claimCode, claimMsg) = TraeWire.parseError(claimRes.body)
        if (claimCode == "9074" && credential.uid.isNotBlank()) {
            claimRes = httpPost(claimUrl, TraeWire.clientShapeHeaders(credential), "{}")
            val parsed = TraeWire.parseError(claimRes.body)
            claimCode = parsed.first
            claimMsg = parsed.second
        }

        if (claimRes.status == 401 || claimCode in credential.region.lapsedCodes) {
            throw UnauthorizedException(claimMsg.ifEmpty { "Trae 登录已过期，请重新登录" })
        }
        if (claimCode == "9095") {
            return TraeWire.CheckinOutcome(ok = true, message = claimMsg.ifEmpty { "今日已完成签到" }, alreadyCheckedIn = true)
        }
        if (claimCode == "9074") {
            return TraeWire.CheckinOutcome(ok = false, message = "设备未通过签到校验（9074）")
        }
        if (claimRes.status != 200 || (claimCode.isNotEmpty() && claimCode != "0")) {
            return TraeWire.CheckinOutcome(ok = false, message = claimMsg.ifEmpty { "签到失败（HTTP ${claimRes.status}）" })
        }

        val statusAfter = runCatching {
            parseJsonStrict(httpPost(statusUrl, TraeWire.ugHeaders(credential), payload), credential.region, "回读签到状态")
        }.getOrNull()
        if (statusAfter != null && !statusAfter.optBoolean("checked_in", false)) {
            return TraeWire.CheckinOutcome(ok = false, message = "签到请求已受理，但状态尚未生效")
        }

        val claimJson = runCatching { JSONObject(claimRes.body) }.getOrNull()
        val gained = listOf(
            claimJson?.optDouble("credits", 0.0) ?: 0.0,
            claimJson?.optDouble("extra_credits", 0.0) ?: 0.0,
            statusAfter?.optDouble("credits", 0.0) ?: 0.0,
        ).firstOrNull { !it.isNaN() && it > 0.0 } ?: 0.0
        val suffix = if (gained > 0.0) " +${gained.toInt()} 积分" else ""
        return TraeWire.CheckinOutcome(ok = true, message = "签到成功$suffix")
    }

    fun openChatStream(
        credential: TraeWire.Credential,
        openAiReq: JSONObject,
        route: TraeWire.ModelRoute,
        functionOverride: String? = null,
        sessionId: String,
    ): ChatResult {
        val base = apiBase(credential).trimEnd('/')
        val body = TraeWire.buildChatRequest(openAiReq, route, functionOverride, sessionId).toString()
        val rid = UUID.randomUUID().toString()
        val headers = TraeWire.ideHeaders(credential, rid) + ("Accept" to "text/event-stream")

        val conn = (URL("$base/api/agent/v3/llm_utils_chat").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 0
            doOutput = true
            for ((k, v) in headers) setRequestProperty(k, v)
        }
        try {
            OutputStreamWriter(conn.outputStream, StandardCharsets.UTF_8).use { it.write(body) }
            val status = conn.responseCode
            val contentType = conn.contentType.orEmpty().lowercase()
            if (status !in 200..299) {
                val errText = runCatching { conn.errorStream?.readBytes()?.toString(StandardCharsets.UTF_8).orEmpty() }
                    .getOrDefault("").take(TraeWire.ERROR_BODY_LIMIT)
                conn.disconnect()
                val (code, msg) = TraeWire.parseError(errText)
                val kind = TraeWire.classify(status, code, msg.ifEmpty { errText }, credential.region)
                return ChatResult.Failed(status, kind, code, msg.ifEmpty { errText.ifEmpty { "HTTP $status" } })
            }
            if (!contentType.contains("event-stream") && contentType.contains("json")) {
                val jsonText = conn.inputStream.readBytes().toString(StandardCharsets.UTF_8).take(TraeWire.ERROR_BODY_LIMIT)
                conn.disconnect()
                val (code, msg) = TraeWire.parseError(jsonText)
                val kind = TraeWire.classify(502, code, msg.ifEmpty { jsonText }, credential.region)
                return ChatResult.Failed(502, kind, code, msg.ifEmpty { jsonText })
            }
            return ChatResult.Ok(conn, conn.inputStream)
        } catch (e: Exception) {
            runCatching { conn.disconnect() }
            return ChatResult.Failed(502, TraeWire.ErrorKind.SERVER, "", e.message ?: "网络请求失败")
        }
    }

    private fun fetchEnterpriseBalance(credential: TraeWire.Credential): TraeWire.Balance {
        val console = "https://${credential.region.consoleHost}"
        val headers = TraeWire.ideHeaders(credential) + ("Accept" to "application/json")
        val quotaRes = httpPost("$console/trae/gtm/tob/api/v1/config/get_personal_quota", headers, "{}")
        checkUsageError(quotaRes, credential.region, allowLapseThrow = credential.region == TraeWire.Region.CN)
        val spentRes = runCatching { httpPost("$console/trae/gtm/tob/api/v1/config/get_user_model_usage", headers, "{}") }.getOrNull()
        val coreRes = runCatching { httpPost("$console/trae/gtm/tob/api/v1/config/get_personal_core_data", headers, "{}") }.getOrNull()
        val quotaDoc = JSONObject(quotaRes.body)
        val spentDoc = spentRes?.takeIf { it.status == 200 }?.let { runCatching { JSONObject(it.body) }.getOrNull() }
        val coreDoc = coreRes?.takeIf { it.status == 200 }?.let { runCatching { JSONObject(it.body) }.getOrNull() }
        return TraeWire.parseEnterpriseUsage(quotaDoc, spentDoc, coreDoc, credential.region)
            ?: throw IllegalStateException("企业席位额度暂无可用数据")
    }

    private fun parseJsonStrict(res: HttpResponse, region: TraeWire.Region, action: String): JSONObject {
        checkUsageError(res, region)
        return runCatching { JSONObject(res.body) }.getOrElse {
            throw IllegalStateException("$action 返回格式异常")
        }
    }

    private fun checkUsageError(
        res: HttpResponse,
        region: TraeWire.Region,
        allowLapseThrow: Boolean = true,
    ) {
        val (code, msg) = TraeWire.parseError(res.body)
        if (allowLapseThrow && (res.status == 401 || code in region.lapsedCodes)) {
            throw UnauthorizedException(msg.ifEmpty { "Trae 登录已过期，请重新登录" })
        }
        if (res.status !in 200..299 || (code.isNotEmpty() && code != "0")) {
            throw IllegalStateException(msg.ifEmpty { "请求失败（HTTP ${res.status}）" })
        }
    }

    private data class HttpResponse(val status: Int, val body: String)

    private fun httpPost(url: String, headers: Map<String, String>, body: String): HttpResponse {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 20_000
            doOutput = true
            for ((k, v) in headers) setRequestProperty(k, v)
        }
        return try {
            OutputStreamWriter(conn.outputStream, StandardCharsets.UTF_8).use { it.write(body) }
            val status = conn.responseCode
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.readBytes()?.toString(StandardCharsets.UTF_8).orEmpty()
            HttpResponse(status, text)
        } finally {
            conn.disconnect()
        }
    }
}

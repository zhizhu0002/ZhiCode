package com.termux.app.zhicode.api.trae

import org.json.JSONArray
import org.json.JSONObject
import java.math.BigInteger
import java.net.URI
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Locale
import java.util.UUID

/** Trae 协议常量、区域配置、设备密钥、凭证序列化、请求整形与用量/模型解析工具。 */
object TraeWire {

    const val WIRE_NAME = "trae"
    const val ERROR_BODY_LIMIT = 4096
    const val REREAD_MS = 5 * 60_000L

    private val random = SecureRandom()
    private val processSalt = UUID.randomUUID().toString()
    private val traeDomains = listOf("trae.cn", "trae.ai", "mchost.guru")
    private val functions = listOf("chat_v3", "solo_work_lite", "solo_agent", "solo_agent_lite", "solo_coder")
    private val lapsedWords = Regex("not ?log(ged)? ?in|unauthori[sz]ed|token (is )?(expired|invalid)|jwt|未登录|登录(已)?(过期|失效)", RegexOption.IGNORE_CASE)
    private val quotaWords = Regex("quota|credit|insufficient|exceed|limit|额度|积分|次数|上限|用完", RegexOption.IGNORE_CASE)
    private val cnWidenedModels = setOf(
        "deepseek-v4.1-flash",
        "deepseek-v4-flash",
        "glm-5.4",
        "glm-5.3",
        "glm-5.3-flash",
        "glm-5.3-flashx",
        "glm-5.2",
        "doubao-seed-2.1-pro",
        "doubao-seed-evolving",
    )
    private val planOrder = listOf(100 to 100, 6 to 3, 4 to 2, 1 to 1, 8 to 5, 0 to 0)
    private val levelMap = linkedMapOf(
        "light" to "low",
        "medium" to "medium",
        "high" to "high",
        "extra_high" to "xhigh",
        "max" to "max",
    )
    private val usRegionRegex = Regex("^US(?:[-_ ]|$)", RegexOption.IGNORE_CASE)
    private val usHostRegex = Regex("coreva|api-us(?:[-.]|$)", RegexOption.IGNORE_CASE)
    private val devSuffixRegex = Regex("__dev$")
    private val maxSuffixRegex = Regex("__max$")

    enum class Region(
        val label: String,
        val webBase: String,
        val webHost: String,
        val authBase: String,
        val apiBase: String,
        val usApiBase: String? = null,
        val payBase: String? = null,
        val usPayBase: String? = null,
        val consoleHost: String,
        val clientId: String,
        val appId: String,
        val ideVersion: String,
        val clientVersion: String,
        val clientVersionCode: String,
        val pluginVersion: String,
        val brand: String,
        val deviceDigits: Int,
        val hidesInvisible: Boolean,
        val hasCheckin: Boolean,
        val lapsedCodes: Set<String>,
        val quotaCodes: Set<String>,
    ) {
        CN(
            label = "国内版",
            webBase = "https://www.trae.cn",
            webHost = "trae.cn",
            authBase = "https://api.trae.cn",
            apiBase = "https://trae-api-cn.mchost.guru",
            consoleHost = "console.enterprise.trae.cn",
            clientId = "ono9krqynydwx5",
            appId = "6eefa01c-1036-4c7e-9ca5-d891f63bfcd8",
            ideVersion = "3.3.65",
            clientVersion = "0.1.69",
            clientVersionCode = "20260917",
            pluginVersion = "2.3.24254",
            brand = "ASUS TUF Gaming A15 FA507RM_FA507RM",
            deviceDigits = 16,
            hidesInvisible = false,
            hasCheckin = true,
            lapsedCodes = setOf("1001", "401"),
            quotaCodes = setOf("4008", "1005"),
        ),
        GLOBAL(
            label = "国际版",
            webBase = "https://www.trae.ai",
            webHost = "trae.ai",
            authBase = "https://growsg-normal.trae.ai",
            apiBase = "https://coresg-normal.trae.ai",
            usApiBase = "https://coreva-normal.trae.ai",
            payBase = "https://api-sg-central.trae.ai",
            usPayBase = "https://api-us-east.trae.ai",
            consoleHost = "console.enterprise.trae.ai",
            clientId = "ono9krqynydwx5",
            appId = "6eefa01c-1036-4c7e-9ca5-d891f63bfcd8",
            ideVersion = "3.5.51",
            clientVersion = "0.1.69",
            clientVersionCode = "20260917",
            pluginVersion = "2.3.62834",
            brand = "ASUS TUF Gaming A15 FA507RM_FA507RM",
            deviceDigits = 19,
            hidesInvisible = true,
            hasCheckin = false,
            lapsedCodes = setOf("1001", "20101", "401"),
            quotaCodes = setOf("4008", "1005", "4011"),
        ),
    }

    enum class ErrorKind {
        LAPSED,
        QUOTA,
        WRONG_FUNCTION,
        SERVER,
        CLIENT,
    }

    data class Device(
        val deviceId: String,
        val machineId: String,
        val devicePublicKey: String,
        val devicePrivateKey: String,
    )

    data class Credential(
        val accessToken: String,
        val refreshToken: String,
        val expiresAt: Long,
        val uid: String = "",
        val nickname: String = "",
        val clientId: String = "ono9krqynydwx5",
        val deviceId: String = "",
        val machineId: String = "",
        val devicePublicKey: String = "",
        val devicePrivateKey: String = "",
        val apiHost: String = "",
        val host: String = "",
        val authHost: String = "",
        val aiRegion: String = "",
        val region: Region = Region.CN,
        val consoleChatBlocked: Boolean = false,
    ) {
        fun needsRefresh(nowEpochSec: Long = System.currentTimeMillis() / 1000L, leadSec: Long = 180L): Boolean =
            expiresAt > 0L && nowEpochSec + leadSec >= expiresAt

        fun resolvedAuthBase(): String = sanitizeAuthHost(authHost, region).ifEmpty { region.authBase }

        fun resolvedApiBase(): String {
            val cleanApi = sanitizeTraeHost(apiHost)
            if (region == Region.CN) {
                if (cleanApi.isNotEmpty()) {
                    val hostName = hostNameOf(cleanApi)
                    if (hostName == region.consoleHost) {
                        return if (consoleChatBlocked) region.apiBase else "https://${region.consoleHost}"
                    }
                    if (isModelHost(cleanApi, Region.CN)) return cleanApi
                }
                return region.apiBase
            }
            val hostName = if (cleanApi.isNotEmpty()) hostNameOf(cleanApi) else ""
            if (usHostRegex.containsMatchIn(hostName) || usRegionRegex.containsMatchIn(aiRegion)) {
                return region.usApiBase ?: region.apiBase
            }
            if (hostName.contains("coresg", ignoreCase = true)) return cleanApi
            if (isModelHost(cleanApi, Region.GLOBAL) && hostName != region.consoleHost) return cleanApi
            if (cleanApi.isNotEmpty() && hostName == region.consoleHost) {
                return if (consoleChatBlocked) region.apiBase else cleanApi
            }
            return region.apiBase
        }

        fun resolvedPayBase(): String {
            if (region == Region.CN) return region.authBase
            val useUs = usRegionRegex.containsMatchIn(aiRegion) || usHostRegex.containsMatchIn(apiHost)
            return if (useUs) (region.usPayBase ?: region.authBase) else (region.payBase ?: region.authBase)
        }

        fun isEnterprise(): Boolean = hostNameOf(host).equals(region.consoleHost, ignoreCase = true)

        fun toJson(): String = JSONObject().apply {
            put("accessToken", accessToken)
            put("refreshToken", refreshToken)
            put("expiresAt", expiresAt)
            put("region", region.name)
            put("uid", uid)
            put("nickname", nickname)
            put("clientId", clientId)
            put("deviceId", deviceId)
            put("machineId", machineId)
            put("devicePublicKey", devicePublicKey)
            put("devicePrivateKey", devicePrivateKey)
            if (apiHost.isNotEmpty()) put("apiHost", apiHost)
            if (host.isNotEmpty()) put("host", host)
            if (authHost.isNotEmpty()) put("authHost", authHost)
            if (aiRegion.isNotEmpty()) put("aiRegion", aiRegion)
            if (consoleChatBlocked) put("consoleChatBlocked", true)
        }.toString()

        companion object {
            fun fromJson(raw: String?): Credential? {
                val text = raw?.trim().orEmpty()
                if (text.isEmpty()) return null
                return runCatching {
                    val obj = JSONObject(text)
                    val token = obj.optString("accessToken").trim()
                    if (token.isEmpty()) return null
                    val region = Region.entries.firstOrNull {
                        it.name.equals(obj.optString("region").trim(), ignoreCase = true)
                    } ?: Region.CN
                    val exp = obj.optLong("expiresAt", 0L).let {
                        if (it > 0L) normalizeEpochSeconds(it) else expiryFromJwt(token)
                    }
                    val apiHost = obj.optString("apiHost").trim()
                    val host = obj.optString("host").trim()
                    val consoleDefault = if ((apiHost.isEmpty() || host.isEmpty()) && isSaasJwt(token)) {
                        "https://${region.consoleHost}"
                    } else {
                        ""
                    }
                    Credential(
                        accessToken = token,
                        refreshToken = obj.optString("refreshToken").trim(),
                        expiresAt = exp,
                        uid = obj.optString("uid").trim(),
                        nickname = obj.optString("nickname").trim(),
                        clientId = obj.optString("clientId").trim().ifEmpty { region.clientId },
                        deviceId = obj.optString("deviceId").trim(),
                        machineId = obj.optString("machineId").trim(),
                        devicePublicKey = obj.optString("devicePublicKey").trim(),
                        devicePrivateKey = obj.optString("devicePrivateKey").trim(),
                        apiHost = apiHost.ifEmpty { consoleDefault },
                        host = host.ifEmpty { consoleDefault },
                        authHost = obj.optString("authHost").trim(),
                        aiRegion = obj.optString("aiRegion").trim(),
                        region = region,
                        consoleChatBlocked = obj.optBoolean("consoleChatBlocked", false),
                    )
                }.getOrNull()
            }
        }
    }

    data class ModelRoute(
        val functionName: String,
        val modelName: String = "",
        val maxTokens: Int = 0,
        val contextWindow: Int = 128_000,
        val promptMaxTokens: Int = 0,
        val supportsImages: Boolean = false,
        val supportedLevels: List<String> = emptyList(),
        val isMaxVariant: Boolean = false,
        val isEnterprise: Boolean = false,
        val rawConfigName: String = "",
        val enterpriseProvider: String = "",
    )

    data class Model(
        val id: String,
        val name: String,
        val contextWindow: Int,
        val maxTokens: Int,
        val supportsImages: Boolean,
        val supportedEfforts: List<String>,
        val canDisableThinking: Boolean = false,
        val rateText: String = "",
        val route: ModelRoute,
    )

    data class CreditPack(
        val name: String,
        val remain: Double,
        val limit: Double,
        val used: Double,
        val unit: String = "credits",
        val expiresAtMs: Long = 0L,
        val unlimited: Boolean = false,
    )

    data class Balance(
        val totalRemain: Double = 0.0,
        val totalLimit: Double = 0.0,
        val unit: String = "credits",
        val plan: String = "",
        val packs: List<CreditPack> = emptyList(),
        val nextResetAtMs: Long = 0L,
        val unlimited: Boolean = false,
    )

    data class CheckinOutcome(val ok: Boolean, val message: String, val alreadyCheckedIn: Boolean = false)

    data class DeviceExchangeClient(val clientId: String, val platform: String, val version: String)

    val CN_DEVICE_EXCHANGE_CLIENTS = listOf(
        DeviceExchangeClient("en1oxy7wnw8j9n", "SOLO_PC", "0.1.64"),
        DeviceExchangeClient("ono9krqynydwx5", "IDE_PC", "3.3.99"),
    )

    fun newDevice(region: Region): Device {
        val keys = newDeviceKeyPair()
        return Device(
            deviceId = randomDigits(region.deviceDigits),
            machineId = randomHex(16),
            devicePublicKey = keys.first,
            devicePrivateKey = keys.second,
        )
    }

    fun newDeviceKeyPair(): Pair<String, String> {
        val generator = KeyPairGenerator.getInstance("EC")
        generator.initialize(ECGenParameterSpec("secp256r1"), random)
        val pair = generator.generateKeyPair()
        val pubPem = formatPem("PUBLIC KEY", pair.public.encoded)
        val privPem = formatPem("PRIVATE KEY", pair.private.encoded)
        return pubPem to privPem
    }

    fun proofOf(
        path: String,
        clientId: String,
        refreshToken: String,
        privateKeyPem: String,
        atSec: Long = System.currentTimeMillis() / 1000L,
        nonce: String = randomHex(16),
    ): JSONObject {
        val payload = listOf("POST", path, clientId, refreshToken, atSec.toString(), nonce).joinToString("\n")
        val key = parsePrivateKeyPem(privateKeyPem)
        val sig = Signature.getInstance("SHA256withECDSA").apply {
            initSign(key)
            update(payload.toByteArray(StandardCharsets.UTF_8))
        }.sign()
        return JSONObject().apply {
            put("Signature", Base64.getEncoder().encodeToString(sig))
            put("Timestamp", atSec)
            put("Nonce", nonce)
        }
    }

    fun ugDevice(deviceId: String, uid: String): String {
        val clean = deviceId.trim()
        if (clean.length == 15 && clean.all { it.isDigit() }) return clean
        if (clean.isEmpty() && uid.isEmpty()) return clean
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("trae-cn-device\u0000$clean\u0000$uid".toByteArray(StandardCharsets.UTF_8))
        val hex30 = digest.joinToString("") { "%02x".format(it) }.take(30)
        val n = BigInteger(hex30, 16)
        val span = BigInteger.valueOf(900_000_000_000_000L)
        val base = BigInteger.valueOf(100_000_000_000_000L)
        return base.add(n.mod(span)).toString()
    }

    fun shapeDevice(uid: String): String {
        val bytes = seededBytes(uid, "devid", 15)
        return bytes.joinToString("") { ((it.toInt() and 0xFF) % 10).toString() }
    }

    fun shapeMarketUser(uid: String): String {
        val b = seededBytes(uid, "market", 16)
        b[6] = ((b[6].toInt() and 0x0F) or 0x40).toByte()
        b[8] = ((b[8].toInt() and 0x3F) or 0x80).toByte()
        val h = b.joinToString("") { "%02x".format(it) }
        return "${h.substring(0, 8)}-${h.substring(8, 12)}-${h.substring(12, 16)}-${h.substring(16, 20)}-${h.substring(20)}"
    }

    fun ideHeaders(cred: Credential, requestId: String = UUID.randomUUID().toString()): Map<String, String> {
        val region = cred.region
        return linkedMapOf(
            "Content-Type" to "application/json",
            "Authorization" to "Cloud-IDE-JWT ${cred.accessToken}",
            "X-Cloudide-Token" to cred.accessToken,
            "x-ide-token" to cred.accessToken,
            "x-uid" to cred.uid,
            "x-app-id" to region.appId,
            "x-device-id" to cred.deviceId,
            "x-machine-id" to cred.machineId,
            "x-request-id" to requestId,
            "x-app-version" to region.clientVersion,
            "x-app-version-code" to region.clientVersionCode,
            "x-ide-version" to region.clientVersion,
            "x-ide-version-code" to region.clientVersionCode,
            "x-ide-version-type" to "stable",
            "x-device-cpu" to "AMD",
            "x-device-brand" to region.brand,
            "x-device-type" to "windows",
            "x-os-version" to "Windows 10",
            "x-system-type" to "Windows",
        )
    }

    fun ugHeaders(cred: Credential): Map<String, String> {
        val region = cred.region
        val device = if (region == Region.CN) ugDevice(cred.deviceId, cred.uid) else cred.deviceId
        return linkedMapOf(
            "Content-Type" to "application/json",
            "Accept" to "application/json",
            "Authorization" to "Cloud-IDE-JWT ${cred.accessToken}",
            "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) TRAE-SOLO-CN/${region.clientVersion} Chrome/120.0.6099.291 Electron/28.2.10 Safari/537.36",
            "x-device-id" to device,
            "x-device-brand" to region.brand,
            "x-device-type" to "Windows",
            "x-os-version" to "10.0.22631",
            "x-app-version" to region.clientVersion,
        )
    }

    fun clientShapeHeaders(cred: Credential): Map<String, String> {
        val uid = cred.uid
        val sessHex = seededBytes(uid, "sess", 32).joinToString("") { "%02x".format(it) }
        return linkedMapOf(
            "Authorization" to "Cloud-IDE-JWT ${cred.accessToken}",
            "Accept" to "*/*",
            "Accept-Language" to "zh-CN",
            "Content-Type" to "application/json",
            "User-Agent" to "VSCode 1.107.1 (TRAE SOLO CN)",
            "x-market-client-id" to "VSCode 1.107.1",
            "x-market-user-id" to shapeMarketUser(uid),
            "x-user-region" to "CN",
            "x-device-id" to shapeDevice(uid),
            "x-lgw-req-sdk-type" to "3",
            "package-type" to "stable_cn",
            "x-lscbd-aid" to "787976",
            "x-lscbd-platform" to "windows",
            "app-version" to "0.1.45",
            "x-tt-trace-id" to "00-${randomHex(8)}-01",
            "vscode-sessionid" to sessHex,
            "x-request-id" to UUID.randomUUID().toString(),
        )
    }

    fun buildAuthorizationUrl(region: Region, device: Device, callbackUrl: String): String {
        val traceId = UUID.randomUUID().toString()
        val params = linkedMapOf(
            "login_version" to "1",
            "auth_from" to "solo",
            "login_channel" to "native_ide",
            "plugin_version" to region.pluginVersion,
            "auth_type" to "local",
            "client_id" to region.clientId,
            "redirect" to "0",
            "login_trace_id" to traceId,
            "auth_callback_url" to callbackUrl,
            "machine_id" to device.machineId,
            "device_id" to device.deviceId,
            "x_device_id" to device.deviceId,
            "x_machine_id" to device.machineId,
            "x_device_brand" to region.brand,
            "x_device_type" to "windows",
            "x_os_version" to "Windows 10 Pro",
            "x_env" to "",
            "x_app_version" to region.ideVersion,
            "x_app_type" to "stable",
            "hide_saas_login" to "false",
        )
        val query = params.entries.joinToString("&") { (k, v) ->
            "${urlEncode(k)}=${urlEncode(v)}"
        }
        return "${region.webBase}/authorization?$query"
    }

    fun parseError(body: String): Pair<String, String> {
        val obj = runCatching { JSONObject(body) }.getOrNull() ?: return "" to ""
        val metaErr = obj.optJSONObject("ResponseMetadata")?.optJSONObject("Error")
        if (metaErr != null) {
            val code = metaErr.opt("Code")?.toString()?.trim().orEmpty()
            val msg = metaErr.optString("Message").ifEmpty { code }
            if (code.isNotEmpty() || msg.isNotEmpty()) return code to msg
        }
        val errObj = obj.optJSONObject("error") ?: obj
        val code = errObj.opt("code")?.toString()?.takeIf { it != "null" }
            ?: errObj.opt("Code")?.toString()?.takeIf { it != "null" }
            ?: obj.opt("code")?.toString()?.takeIf { it != "null" }
            ?: ""
        val message = errObj.optString("message").ifEmpty {
            errObj.optString("msg").ifEmpty {
                errObj.optString("Message").ifEmpty {
                    obj.optString("error").takeIf { it.isNotEmpty() && obj.optJSONObject("error") == null }.orEmpty()
                }
            }
        }
        return code.trim() to message.trim()
    }

    fun classify(status: Int, code: String, message: String, region: Region): ErrorKind {
        if (status == 401 || code in region.lapsedCodes || (status == 403 && lapsedWords.containsMatchIn(message))) {
            return ErrorKind.LAPSED
        }
        if (status == 429 || code in region.quotaCodes || quotaWords.containsMatchIn(message)) {
            return ErrorKind.QUOTA
        }
        if (code in setOf("4001", "4023")) return ErrorKind.WRONG_FUNCTION
        return if (status in 400..499 && status != 408 && status != 429) ErrorKind.CLIENT else ErrorKind.SERVER
    }

    fun isWrongFunction(code: String): Boolean = code in setOf("4001", "4023", "1005")

    fun parseEpochMs(raw: Any?): Long {
        if (raw == null || raw == JSONObject.NULL) return 0L
        val text = raw.toString().trim()
        if (text.isEmpty() || text == "0") return 0L
        text.toLongOrNull()?.let { n ->
            if (n <= 0L) return 0L
            return if (n < 100_000_000_000L) n * 1000L else n
        }
        text.toDoubleOrNull()?.toLong()?.let { n ->
            if (n <= 0L) return 0L
            return if (n < 100_000_000_000L) n * 1000L else n
        }
        return runCatching { Instant.parse(text).toEpochMilli() }.getOrDefault(0L)
    }

    fun normalizeEpochSeconds(raw: Long): Long = if (raw > 100_000_000_000L) raw / 1000L else raw

    fun expiryFromJwt(jwt: String): Long {
        val payload = jwtPayload(jwt) ?: return 0L
        return normalizeEpochSeconds(payload.optLong("exp", 0L))
    }

    fun isSaasJwt(jwt: String): Boolean {
        val payload = jwtPayload(jwt) ?: return false
        val scope = payload.optString("scope").ifEmpty {
            payload.optJSONObject("data")?.optString("scope").orEmpty()
        }
        return scope.equals("saas", ignoreCase = true)
    }

    fun sanitizeTraeHost(raw: String?): String {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return ""
        val withScheme = if (Regex("^[a-z][a-z0-9+.-]*://", RegexOption.IGNORE_CASE).containsMatchIn(text)) {
            text
        } else {
            "https://$text"
        }
        return runCatching {
            val uri = URI(withScheme)
            if (!"https".equals(uri.scheme, ignoreCase = true) || uri.userInfo != null || uri.port != -1 ||
                uri.query != null || uri.fragment != null
            ) {
                return@runCatching ""
            }
            val host = uri.host?.lowercase(Locale.US).orEmpty()
            if (traeDomains.none { host == it || host.endsWith(".$it") }) return@runCatching ""
            val path = uri.path.orEmpty().trimEnd('/')
            "https://$host$path"
        }.getOrDefault("")
    }

    fun sanitizeAuthHost(raw: String?, region: Region): String {
        val clean = sanitizeTraeHost(raw)
        if (clean.isEmpty()) return ""
        val host = hostNameOf(clean)
        return if (host == region.webHost || host.endsWith(".${region.webHost}")) clean else ""
    }

    fun isModelHost(raw: String, region: Region): Boolean {
        val clean = sanitizeTraeHost(raw)
        if (clean.isEmpty()) return false
        val host = hostNameOf(clean)
        return if (region == Region.CN) {
            host == "mchost.guru" || host.endsWith(".mchost.guru") || host.startsWith("trae-api-") ||
                (host.endsWith(".trae.cn") && !Regex("^(www|api|grow[^.]*)\\.", RegexOption.IGNORE_CASE).containsMatchIn(host))
        } else {
            host.endsWith(".trae.ai") || host == "trae.ai"
        }
    }

    fun identityOfCnUsage(doc: JSONObject): Int? {
        val packs = doc.optJSONArray("user_entitlement_pack_list")
            ?: doc.optJSONObject("data")?.optJSONArray("user_entitlement_pack_list")
            ?: return null
        var bestIdx = Int.MAX_VALUE
        var bestIdentity: Int? = null
        var bestStart = 0L
        for (i in 0 until packs.length()) {
            val p = packs.optJSONObject(i) ?: continue
            if (p.optBoolean("is_hide", false)) continue
            val bi = p.optJSONObject("entitlement_base_info") ?: continue
            val type = bi.optInt("product_type", -1)
            val idx = planOrder.indexOfFirst { it.first == type }
            if (idx < 0) continue
            val start = bi.optLong("start_time", 0L)
            if (idx < bestIdx || (idx == bestIdx && start > bestStart)) {
                bestIdx = idx
                bestIdentity = planOrder[idx].second
                bestStart = start
            }
        }
        return bestIdentity ?: 0
    }

    fun parseModels(
        listsByFn: Map<String, JSONArray>,
        region: Region,
        cnPlanIdentity: Int? = null,
    ): List<Model> {
        val presets = mutableSetOf<String>()
        for (fn in functions) {
            val arr = listsByFn[fn] ?: continue
            for (i in 0 until arr.length()) {
                val m = arr.optJSONObject(i) ?: continue
                if (isChatModel(m, region) && m.optInt("config_source", 1) != 2) {
                    presets += m.optString("config_name")
                }
            }
        }
        val nameFreq = linkedMapOf<String, MutableMap<String, Int>>()
        for (fn in functions) {
            val arr = listsByFn[fn] ?: continue
            for (i in 0 until arr.length()) {
                val m = arr.optJSONObject(i) ?: continue
                if (!isChatModel(m, region)) continue
                val id = keyOf(m, presets)
                val name = displayNameOf(m)
                val freq = nameFreq.getOrPut(id) { linkedMapOf() }
                freq[name] = (freq[name] ?: 0) + 1
            }
        }
        val agreedName = nameFreq.mapValues { (_, counts) ->
            val top = counts.values.maxOrNull() ?: 0
            val winners = counts.filterValues { it == top }.keys
            if (winners.size == 1) winners.first() else ""
        }

        data class Chosen(val obj: JSONObject, val fn: String, val score: Int)
        val chosen = linkedMapOf<String, Chosen>()
        val entriesById = linkedMapOf<String, MutableList<Pair<String, JSONObject>>>()

        for (fn in functions) {
            val arr = listsByFn[fn] ?: continue
            val fnEntries = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.filter { isChatModel(it, region) }
            for (m in fnEntries) {
                val id = keyOf(m, presets)
                entriesById.getOrPut(id) { mutableListOf() }.add(fn to m)
                val mName = displayNameOf(m)
                val isMisnamed = (nameFreq[id]?.size ?: 0) > 1 &&
                    fnEntries.any { o -> keyOf(o, presets) != id && displayNameOf(o) == mName }
                val score = ((if (devDetail(m) != null) 2 else 0) +
                    (if (isMisnamed) 0 else 1) +
                    (if (mName == agreedName[id]) 1 else 0)) * 2 +
                    (if (levelsOf(m).isNotEmpty()) 1 else 0)
                val prev = chosen[id]
                if (prev == null || score > prev.score) {
                    chosen[id] = Chosen(m, fn, score)
                }
            }
        }

        val result = mutableListOf<Model>()
        val seenIds = mutableSetOf<String>()
        for ((id, pick) in chosen) {
            val m = pick.obj
            if (!onPlan(m, cnPlanIdentity)) continue
            val baseModel = toModel(id, pick.fn, m, region)
            seenIds += baseModel.id

            val allEntries = entriesById[id].orEmpty()
                .sortedBy { if (displayNameOf(it.second) == agreedName[id]) 0 else 1 }
            val maxSpec = findMaxSpec(allEntries)
            if (maxSpec != null && region == Region.CN && baseModel.id.lowercase(Locale.US) in cnWidenedModels) {
                result += baseModel.copy(
                    contextWindow = maxOf(baseModel.contextWindow, maxSpec.window),
                    route = baseModel.route.copy(contextWindow = maxOf(baseModel.contextWindow, maxSpec.window)),
                )
            } else {
                result += baseModel
            }

            if (maxSpec != null && !chosen.containsKey("${id}-max") && seenIds.add("${id}-max")) {
                val maxId = "${id}-max"
                val maxTokens = maxSpec.mostTokens.takeIf { it > 0 } ?: baseModel.maxTokens
                result += baseModel.copy(
                    id = maxId,
                    name = "${baseModel.name} (Max)",
                    contextWindow = maxSpec.window,
                    maxTokens = maxTokens,
                    route = baseModel.route.copy(
                        functionName = maxSpec.fn,
                        modelName = maxSpec.modelName,
                        maxTokens = maxTokens,
                        contextWindow = maxSpec.window,
                        promptMaxTokens = maxOf(0, maxSpec.window - maxTokens),
                        isMaxVariant = true,
                    ),
                )
            }
        }
        return if (result.isNotEmpty()) result else fallbackModels(region)
    }

    fun fallbackModels(region: Region): List<Model> {
        data class Spec(val id: String, val name: String, val ctx: Int = 128_000, val out: Int = 0, val sees: Boolean = false)
        val specs = if (region == Region.CN) {
            listOf(
                Spec("glm-5.2", "GLM-5.2", 200_000, 32_000),
                Spec("glm-5", "GLM-5"),
                Spec("kimi-k2.6", "Kimi K2.6", 256_000, 0, true),
                Spec("qwen-3.7-plus", "Qwen 3.7 Plus", 128_000, 0, true),
                Spec("DeepSeek-V4-Pro", "DeepSeek V4 Pro"),
                Spec("DeepSeek-V4-Flash", "DeepSeek V4 Flash"),
            )
        } else {
            listOf(
                Spec("gpt-5.4", "GPT-5.4"),
                Spec("gemini-3-flash", "Gemini 3 Flash", 1_000_000),
                Spec("kimi-k2.5", "Kimi K2.5", 256_000),
                Spec("minimax-m2", "MiniMax M2"),
                Spec("deepseek-v3.2", "DeepSeek V3.2"),
            )
        }
        return specs.map { spec ->
            val maxTokens = spec.out.takeIf { it > 0 } ?: 16_384
            Model(
                id = spec.id,
                name = spec.name,
                contextWindow = spec.ctx,
                maxTokens = maxTokens,
                supportsImages = spec.sees,
                supportedEfforts = emptyList(),
                route = ModelRoute(
                    functionName = "chat_v3",
                    maxTokens = spec.out,
                    contextWindow = spec.ctx,
                    supportsImages = spec.sees,
                    rawConfigName = spec.id,
                ),
            )
        }
    }

    fun parseCnUsage(doc: JSONObject): Balance {
        val packsArr = doc.optJSONArray("user_entitlement_pack_list")
            ?: doc.optJSONObject("data")?.optJSONArray("user_entitlement_pack_list")
            ?: JSONArray()
        val packs = mutableListOf<CreditPack>()
        var totalLimit = 0.0
        var totalUsed = 0.0
        var unlimited = false
        var soonest = 0L
        val now = System.currentTimeMillis()
        for (i in 0 until packsArr.length()) {
            val p = packsArr.optJSONObject(i) ?: continue
            val bi = p.optJSONObject("entitlement_base_info") ?: continue
            val quota = bi.optJSONObject("quota") ?: continue
            val rawLimit = quota.optDouble("credits_limit", Double.NaN)
            if (rawLimit.isNaN()) continue
            val used = p.optJSONObject("usage")?.optDouble("credits_amount", 0.0)?.takeIf { !it.isNaN() } ?: 0.0
            val expMs = parseEpochMs(bi.opt("end_time"))
                .takeIf { it > 0L } ?: parseEpochMs(bi.opt("expire_time"))
                .takeIf { it > 0L } ?: parseEpochMs(p.opt("end_time"))
            val packName = p.optString("display_desc").trim()
                .ifEmpty { bi.optString("product_name").trim() }
                .ifEmpty { cnPackName(bi.optInt("product_type", -1)) }
            val packUnlimited = rawLimit == -1.0
            if (packUnlimited) {
                unlimited = true
            } else if (rawLimit >= 0.0) {
                totalLimit += rawLimit
            }
            if (used > 0.0) totalUsed += used
            val remain = if (packUnlimited) 0.0 else (rawLimit - used).coerceAtLeast(0.0)
            if (expMs > now && (packUnlimited || remain > 0.0) && (soonest == 0L || expMs < soonest)) {
                soonest = expMs
            }
            packs += CreditPack(
                name = packName,
                remain = remain,
                limit = if (packUnlimited) 0.0 else rawLimit,
                used = used,
                unit = "credits",
                expiresAtMs = expMs,
                unlimited = packUnlimited,
            )
        }
        val plan = if (doc.optBoolean("is_credits_billing", false)) "Credits" else "Free"
        return Balance(
            totalRemain = if (unlimited) 0.0 else (totalLimit - totalUsed).coerceAtLeast(0.0),
            totalLimit = totalLimit,
            unit = "credits",
            plan = plan,
            packs = packs,
            nextResetAtMs = soonest,
            unlimited = unlimited,
        )
    }

    fun parseGlobalUsage(doc: JSONObject): Balance {
        val list = doc.optJSONArray("user_entitlement_pack_list") ?: JSONArray()
        val packs = mutableListOf<CreditPack>()
        var totalLimit = 0.0
        var totalUsed = 0.0
        var plan = "Free"
        var soonest = 0L
        for (i in 0 until list.length()) {
            val p = list.optJSONObject(i) ?: continue
            val bi = p.optJSONObject("entitlement_base_info")
            val quota = bi?.optJSONObject("quota") ?: continue
            val usage = p.optJSONObject("usage")
            val basicLimit = quota.optDouble("basic_usage_limit", 0.0).takeIf { !it.isNaN() } ?: 0.0
            val bonusLimit = quota.optDouble("bonus_usage_limit", 0.0).takeIf { !it.isNaN() } ?: 0.0
            val basicUsed = usage?.optDouble("basic_usage_amount", 0.0)?.takeIf { !it.isNaN() } ?: 0.0
            val bonusUsed = usage?.optDouble("bonus_usage_amount", 0.0)?.takeIf { !it.isNaN() } ?: 0.0
            val limit = (basicLimit + bonusLimit).coerceAtLeast(0.0)
            val used = (basicUsed + bonusUsed).coerceAtLeast(0.0)
            val remain = (limit - used).coerceAtLeast(0.0)
            val expMs = parseEpochMs(bi.opt("end_time"))
            val name = p.optString("display_desc").trim().ifEmpty { "Dollar Usage" }
            if (i == 0 && name.isNotEmpty()) plan = name
            totalLimit += limit
            totalUsed += used
            if (expMs > 0L && (soonest == 0L || expMs < soonest)) soonest = expMs
            packs += CreditPack(
                name = name,
                remain = remain,
                limit = limit,
                used = used,
                unit = "USD",
                expiresAtMs = expMs,
            )
        }
        return Balance(
            totalRemain = (totalLimit - totalUsed).coerceAtLeast(0.0),
            totalLimit = totalLimit,
            unit = "USD",
            plan = plan,
            packs = packs,
            nextResetAtMs = soonest,
        )
    }

    fun parseEnterpriseUsage(
        quotaDoc: JSONObject,
        spentDoc: JSONObject?,
        coreDoc: JSONObject?,
        region: Region,
    ): Balance? {
        val quota = quotaDoc.optJSONObject("user_model_quota") ?: return null
        val raw = quota.opt("seat_pool_currency_quota")?.takeIf { it != JSONObject.NULL && it.toString().isNotBlank() }
            ?: return null
        val limit = raw.toString().toDoubleOrNull() ?: return null
        val unlimited = limit < 0 || limit >= 1_000_000_000.0
        val unit = if (region == Region.CN) "CNY" else "USD"
        val uid = quota.opt("user_id")?.toString()?.takeIf { it != "null" && it.isNotBlank() }
        val spent = computeEnterpriseSpent(spentDoc, uid) ?: 0.0
        val resetMs = parseEpochMs(coreDoc?.optJSONObject("Data")?.opt("ResetTime"))
        val remain = if (unlimited) 0.0 else (limit - spent).coerceAtLeast(0.0)
        return Balance(
            totalRemain = remain,
            totalLimit = if (unlimited) 0.0 else limit,
            unit = unit,
            plan = "Enterprise",
            packs = listOf(
                CreditPack(
                    name = "企业席位额度",
                    remain = remain,
                    limit = if (unlimited) 0.0 else limit,
                    used = spent,
                    unit = unit,
                    expiresAtMs = resetMs,
                    unlimited = unlimited,
                ),
            ),
            nextResetAtMs = resetMs,
            unlimited = unlimited,
        )
    }

    fun buildChatRequest(
        openAiReq: JSONObject,
        route: ModelRoute,
        functionOverride: String? = null,
        sessionId: String,
    ): JSONObject {
        val fn = functionOverride ?: route.functionName.ifEmpty { "chat_v3" }
        val rawModel = openAiReq.optString("model")
        val configName = when {
            route.rawConfigName.isNotEmpty() -> route.rawConfigName
            rawModel.endsWith("-max") -> rawModel.removeSuffix("-max")
            else -> rawModel
        }
        val toolsArr = openAiReq.optJSONArray("tools")
        val toolChoice = openAiReq.opt("tool_choice")
        val hasNativeTools = toolsArr != null && toolsArr.length() > 0 && toolChoice?.toString() != "none"

        val body = JSONObject().apply {
            put("messages", buildTraeMessages(openAiReq.optJSONArray("messages") ?: JSONArray(), hasNativeTools, route.supportsImages))
            put("function", fn)
            put("config_name", configName)
            put("model", configName)
            if (route.modelName.isNotEmpty()) put("model_name", route.modelName)
            put("stream", true)
            put("request_id", UUID.randomUUID().toString())
            put("session_id", sessionId.ifEmpty { UUID.randomUUID().toString() })
        }

        val reqEffort = openAiReq.optString("reasoning_effort")
            .ifEmpty { openAiReq.optString("reasoningEffort") }
        mapReasoningEffort(route.supportedLevels, reqEffort)?.let { body.put("reasoning_effort", it) }

        val askedMax = when {
            openAiReq.optInt("max_completion_tokens", 0) > 0 -> openAiReq.optInt("max_completion_tokens")
            openAiReq.optInt("max_tokens", 0) > 0 -> openAiReq.optInt("max_tokens")
            else -> 0
        }
        val effectiveMax = when {
            askedMax > 0 && route.maxTokens > 0 -> minOf(askedMax, route.maxTokens)
            askedMax > 0 -> askedMax
            route.maxTokens > 0 -> route.maxTokens
            else -> 0
        }
        if (effectiveMax > 0) body.put("max_tokens", effectiveMax)
        if (route.isMaxVariant && route.contextWindow > 0) {
            body.put(
                "user_message_context",
                JSONObject().put(
                    "model_info",
                    JSONObject().put("prompt_max_tokens", (route.contextWindow - effectiveMax).coerceAtLeast(1024)),
                ),
            )
        }
        if (route.isEnterprise) {
            body.put("config_source", 2)
            body.put("is_custom_model", true)
            if (route.enterpriseProvider.isNotEmpty()) body.put("provider", route.enterpriseProvider)
            if (effectiveMax > 0) {
                body.put(
                    "enterprise_custom_hyper_params",
                    JSONObject().apply {
                        put("max_tokens", effectiveMax)
                        if (route.promptMaxTokens > 0) put("prompt_max_tokens", route.promptMaxTokens)
                        put("multimodal", route.supportsImages)
                    },
                )
            }
        }
        val temp = openAiReq.optDouble("temperature", Double.NaN)
        if (!temp.isNaN()) body.put("temperature", temp)

        if (hasNativeTools) {
            val isMoonshot = listOf(configName, route.modelName, rawModel)
                .any { it.contains("kimi", ignoreCase = true) || it.contains("moonshot", ignoreCase = true) }
            body.put("tools", buildNativeTools(toolsArr, isMoonshot))
            when (toolChoice) {
                is JSONObject -> {
                    val name = toolChoice.optJSONObject("function")?.optString("name").orEmpty()
                        .ifEmpty { toolChoice.optString("name") }
                    body.put("tool_choice", name.ifEmpty { "auto" })
                }
                is String -> body.put("tool_choice", toolChoice)
            }
            if (openAiReq.has("parallel_tool_calls")) {
                body.put("parallel_tool_calls", openAiReq.optBoolean("parallel_tool_calls"))
            }
        }
        return body
    }

    fun conversationId(request: JSONObject, accountKey: String): String {
        val messages = request.optJSONArray("messages") ?: return UUID.randomUUID().toString()
        var firstUserText = ""
        for (i in 0 until messages.length()) {
            val m = messages.optJSONObject(i) ?: continue
            if ("user" == m.optString("role")) {
                firstUserText = extractPlainText(m.opt("content")).trim()
                if (firstUserText.isNotEmpty()) break
            }
        }
        if (firstUserText.isEmpty()) return UUID.randomUUID().toString()
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$processSalt|trae-first|${accountKey.trim()}|$firstUserText".toByteArray(StandardCharsets.UTF_8))
        val b = digest.copyOf(16)
        b[6] = ((b[6].toInt() and 0x0F) or 0x40).toByte()
        b[8] = ((b[8].toInt() and 0x3F) or 0x80).toByte()
        val h = b.joinToString("") { "%02x".format(it) }
        return "${h.substring(0, 8)}-${h.substring(8, 12)}-${h.substring(12, 16)}-${h.substring(16, 20)}-${h.substring(20)}"
    }

    fun formatDateTimeMs(epochMs: Long): String {
        if (epochMs <= 0L) return ""
        return DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.US)
            .withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochMilli(epochMs))
    }

    private fun buildTraeMessages(raw: JSONArray, nativeTools: Boolean, seesImages: Boolean): JSONArray {
        data class Item(
            val role: String,
            var text: String = "",
            val images: MutableList<JSONObject> = mutableListOf(),
            var calls: MutableList<JSONObject>? = null,
            val toolCallId: String = "",
        )

        val callNames = mutableMapOf<String, String>()
        val droppedIds = mutableSetOf<String>()
        val items = mutableListOf<Item>()
        val pendingToolImages = mutableListOf<JSONObject>()

        fun flushToolImages() {
            if (pendingToolImages.isNotEmpty()) {
                items += Item(role = "user", images = pendingToolImages.toMutableList())
                pendingToolImages.clear()
            }
        }

        for (i in 0 until raw.length()) {
            val m = raw.optJSONObject(i) ?: continue
            val role = m.optString("role").let { if (it == "developer") "system" else it }
            val (text, images) = splitContentParts(m.opt("content"), seesImages)

            if (!nativeTools && role == "assistant") {
                val tcs = m.optJSONArray("tool_calls")
                if (tcs != null && tcs.length() > 0) {
                    val blocks = mutableListOf<String>()
                    if (text.isNotEmpty()) blocks += text
                    for (j in 0 until tcs.length()) {
                        val c = tcs.optJSONObject(j) ?: continue
                        val cid = c.optString("id")
                        val fnName = c.optJSONObject("function")?.optString("name").orEmpty()
                        callNames[cid] = fnName
                        val argsRaw = c.optJSONObject("function")?.opt("arguments") ?: "{}"
                        val argsVal: Any = runCatching { JSONObject(argsRaw.toString()) }.getOrElse { argsRaw.toString() }
                        blocks += "<tool_call>${JSONObject().put("name", fnName).put("arguments", argsVal)}</tool_call>"
                    }
                    items += Item(role = "assistant", text = blocks.joinToString("\n"))
                    continue
                }
            }

            if (role == "assistant") {
                val tcs = m.optJSONArray("tool_calls")
                if (tcs != null && tcs.length() > 0) {
                    val calls = mutableListOf<JSONObject>()
                    for (j in 0 until tcs.length()) {
                        val c = tcs.optJSONObject(j) ?: continue
                        val fn = c.optJSONObject("function")
                        val name = (fn?.optString("name").orEmpty().ifEmpty { c.optString("name") }).trim()
                        val cid = c.optString("id").ifEmpty { "call_${callNames.size + 1}" }
                        if (name.isEmpty()) {
                            if (c.has("id")) droppedIds += cid
                            continue
                        }
                        callNames[cid] = name
                        val argsRaw = fn?.opt("arguments") ?: c.opt("arguments") ?: "{}"
                        val argsStr = if (argsRaw is String) argsRaw else argsRaw.toString()
                        calls += JSONObject().apply {
                            put("id", cid)
                            put("type", "function")
                            put("function_call", JSONObject().put("name", name).put("arguments", argsStr))
                        }
                    }
                    flushToolImages()
                    if (calls.isNotEmpty()) {
                        items += Item(role = "assistant", text = text, images = images.toMutableList(), calls = calls)
                    } else if (text.isNotEmpty() || images.isNotEmpty()) {
                        items += Item(role = "assistant", text = text, images = images.toMutableList())
                    }
                    continue
                }
                flushToolImages()
                items += Item(role = "assistant", text = text, images = images.toMutableList())
                continue
            }

            if (role == "tool") {
                val cid = m.optString("tool_call_id")
                if (cid in droppedIds) continue
                if (!nativeTools || !callNames.containsKey(cid)) {
                    flushToolImages()
                    val label = callNames[cid] ?: m.optString("name").ifEmpty { "the tool" }
                    val fallbackText = "Result of $label (call ${cid.ifEmpty { "?" }}):\n$text"
                    items += Item(role = "user", text = fallbackText, images = images.toMutableList())
                    continue
                }
                if (images.isNotEmpty()) pendingToolImages.addAll(images)
                val toolText = text.ifEmpty { if (images.isNotEmpty()) "(the result's image follows)" else "(no output)" }
                items += Item(role = "tool", text = toolText, toolCallId = cid)
                continue
            }

            flushToolImages()
            val mappedRole = if (role == "system") "system" else "user"
            items += Item(role = mappedRole, text = text, images = images.toMutableList())
        }
        flushToolImages()

        val merged = mutableListOf<Item>()
        for (item in items) {
            if (item.role == "tool") {
                merged += item
                continue
            }
            if (item.role == "assistant") {
                val last = merged.lastOrNull()
                if (last != null && last.role == "assistant") {
                    last.text = listOf(last.text, item.text).filter { it.isNotEmpty() }.joinToString("\n\n")
                    last.images += item.images
                    if (item.calls != null) {
                        last.calls = ((last.calls ?: mutableListOf()) + item.calls!!).toMutableList()
                    }
                    if (last.text.isEmpty() && last.images.isEmpty() && last.calls == null) merged.removeAt(merged.lastIndex)
                    continue
                }
                if (item.text.isEmpty() && item.images.isEmpty() && item.calls == null) continue
                merged += item
                continue
            }
            if (item.text.isEmpty() && item.images.isEmpty()) continue
            val last = merged.lastOrNull()
            if (last != null && last.role == item.role && item.role != "system") {
                last.text = listOf(last.text, item.text).filter { it.isNotEmpty() }.joinToString("\n\n")
                last.images += item.images
            } else {
                merged += item
            }
        }

        val out = JSONArray()
        for (m in merged) {
            val parts = JSONArray()
            if (m.text.isNotEmpty()) parts.put(JSONObject().put("type", "text").put("text", m.text))
            for (img in m.images) parts.put(img)
            val obj = JSONObject()
            if (m.calls != null) {
                obj.put("role", "assistant")
                obj.put("content", if (parts.length() > 0) parts else JSONObject.NULL)
                obj.put("tool_calls", JSONArray(m.calls))
            } else if (m.role == "tool") {
                obj.put("role", "tool")
                obj.put("tool_call_id", m.toolCallId)
                obj.put("content", parts)
            } else {
                obj.put("role", m.role)
                obj.put("content", parts)
            }
            out.put(obj)
        }
        return out
    }

    private fun buildNativeTools(tools: JSONArray, isMoonshot: Boolean): JSONArray {
        val out = JSONArray()
        for (i in 0 until tools.length()) {
            val t = tools.optJSONObject(i) ?: continue
            val f = t.optJSONObject("function") ?: t
            val rawParams: Any? = f.opt("parameters")
            val paramsStr = when (rawParams) {
                is JSONObject -> {
                    val copy = JSONObject(rawParams.toString())
                    if (isMoonshot) rewriteMoonshotSchema(copy)
                    copy.toString()
                }
                is String -> rawParams
                null -> "{}"
                else -> "{}"
            }
            out.put(
                JSONObject().apply {
                    put("type", "function")
                    put(
                        "function",
                        JSONObject().apply {
                            put("name", f.optString("name"))
                            put("description", f.optString("description"))
                            put("parameters", paramsStr)
                        },
                    )
                },
            )
        }
        return out
    }

    internal fun rewriteMoonshotSchema(root: JSONObject) {
        val mapKeys = listOf("properties", "\$defs", "definitions", "dependentSchemas", "patternProperties")
        val subKeys = listOf("items", "additionalProperties", "contains", "propertyNames", "not", "if", "then", "else", "allOf", "anyOf", "oneOf", "prefixItems", "unevaluatedProperties", "unevaluatedItems", "contentSchema")

        fun visit(node: Any?, fn: (JSONObject) -> Unit) {
            when (node) {
                is JSONArray -> for (i in 0 until node.length()) visit(node.opt(i), fn)
                is JSONObject -> {
                    fn(node)
                    for (k in mapKeys) {
                        val map = node.optJSONObject(k) ?: continue
                        val keys = map.keys()
                        while (keys.hasNext()) visit(map.opt(keys.next()), fn)
                    }
                    for (k in subKeys) {
                        if (node.has(k)) visit(node.opt(k), fn)
                    }
                }
            }
        }

        fun valueType(v: Any?): String = when (v) {
            null, JSONObject.NULL -> "null"
            is String -> "string"
            is Boolean -> "boolean"
            is Int, is Long -> "integer"
            is Number -> if (v.toDouble() % 1.0 == 0.0) "integer" else "number"
            is JSONArray -> "array"
            else -> "object"
        }

        fun enumType(vals: List<Any?>): Any? {
            var base: String? = null
            var hasNull = false
            for (v in vals) {
                val vt = valueType(v)
                if (vt == "null") {
                    hasNull = true
                    continue
                }
                if (vt == "array" || vt == "object") return null
                base = when {
                    base == null -> vt
                    base == vt -> base
                    (base == "integer" && vt == "number") || (base == "number" && vt == "integer") -> "number"
                    else -> return null
                }
            }
            if (base == null) return null
            return if (hasNull) JSONArray(listOf(base, "null")) else base
        }

        visit(root) { s ->
            if (s.has("\$ref") && s.has("type")) s.remove("type")
            if (s.optJSONArray("anyOf") != null && s.has("type")) s.remove("type")
        }
        visit(root) { s ->
            if (s.has("type")) return@visit
            val enumArr = s.optJSONArray("enum")
            val vals = when {
                enumArr != null -> (0 until enumArr.length()).map { enumArr.opt(it) }
                s.has("const") -> listOf(s.opt("const"))
                else -> return@visit
            }
            enumType(vals)?.let { s.put("type", it) }
        }
    }

    private fun mapReasoningEffort(levels: List<String>, requested: String?): String? {
        if (requested.isNullOrBlank() || levels.isEmpty()) return null
        val normalized = when {
            requested in levelMap.values -> requested
            levelMap.containsKey(requested) -> levelMap.getValue(requested)
            else -> return null
        }
        val topsAtXhigh = "xhigh" in levels && "max" !in levels
        if (normalized == "max" && topsAtXhigh) return "extra_high"
        if (normalized !in levels) return null
        return levelMap.entries.firstOrNull { it.value == normalized }?.key
    }

    private fun extractPlainText(content: Any?): String {
        if (content is String) return content
        if (content !is JSONArray) return content?.takeIf { it != JSONObject.NULL }?.toString().orEmpty()
        return buildString {
            for (i in 0 until content.length()) {
                val item = content.opt(i)
                val piece = when {
                    item is String -> item
                    item is JSONObject -> {
                        val t = item.optString("type")
                        when (t) {
                            "text", "input_text" -> item.optString("text")
                            "image_url", "input_image" -> "[an image, which this model can't see]"
                            else -> ""
                        }
                    }
                    else -> ""
                }
                if (piece.isNotEmpty()) {
                    if (isNotEmpty()) append('\n')
                    append(piece)
                }
            }
        }
    }

    private fun splitContentParts(content: Any?, seesImages: Boolean): Pair<String, List<JSONObject>> {
        if (!seesImages || content !is JSONArray) {
            return extractPlainText(content) to emptyList()
        }
        val textParts = mutableListOf<String>()
        val images = mutableListOf<JSONObject>()
        for (i in 0 until content.length()) {
            val item = content.opt(i)
            if (item is String) {
                if (item.isNotEmpty()) textParts += item
                continue
            }
            if (item !is JSONObject) continue
            val t = item.optString("type")
            if (t == "image_url" || t == "input_image") {
                val img: Any? = item.opt("image_url")
                val url = when (img) {
                    is String -> img
                    is JSONObject -> img.optString("url")
                    null -> item.optString("url")
                    else -> item.optString("url")
                }
                if (url.isNotEmpty()) {
                    images += JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", url))
                }
            } else if (t == "text" || t == "input_text") {
                val txt = item.optString("text")
                if (txt.isNotEmpty()) textParts += txt
            }
        }
        return textParts.joinToString("\n") to images
    }

    private data class MaxSpec(val fn: String, val modelName: String, val mostTokens: Int, val window: Int)

    private fun findMaxSpec(entries: List<Pair<String, JSONObject>>): MaxSpec? {
        for ((fn, obj) in entries) {
            val details = obj.optJSONArray("model_detail_list") ?: continue
            for (i in 0 until details.length()) {
                val d = details.optJSONObject(i) ?: continue
                val mName = d.optString("model_name")
                if (maxSuffixRegex.containsMatchIn(mName)) {
                    val maxWin = firstWindow(entries, "max")
                    val devWin = firstWindow(entries, "dev")
                    if (maxWin > devWin) {
                        return MaxSpec(fn, mName, d.optInt("max_tokens", 0), maxWin)
                    }
                }
            }
        }
        return null
    }

    private fun firstWindow(entries: List<Pair<String, JSONObject>>, key: String): Int {
        for ((_, obj) in entries) {
            val v = obj.optJSONObject("context_window_tokens")?.optInt(key, 0) ?: 0
            if (v > 0) return v
        }
        return 0
    }

    private fun toModel(id: String, fn: String, obj: JSONObject, region: Region): Model {
        val cwObj = obj.optJSONObject("context_window_tokens")
        val cSize = obj.optJSONObject("context_window_size")
        val maxFromSize = cSize?.optJSONArray("max")?.optInt(0, 0) ?: cSize?.optInt("max", 0) ?: 0
        val ctx = listOf(
            cwObj?.optInt("dev", 0) ?: 0,
            maxFromSize,
            cwObj?.optInt("max", 0) ?: 0,
            obj.optInt("prompt_max_tokens", 0),
        ).firstOrNull { it > 0 } ?: 128_000

        val enterprise = obj.optInt("config_source", 1) == 2
        val detail = if (enterprise) {
            devDetail(obj) ?: firstNamedDetail(obj)
        } else {
            devDetail(obj)
        }
        val rawOut = detail?.optInt("max_tokens", 0) ?: 0
        val out = if (rawOut > 0) rawOut else 16_384
        val sees = seesOf(obj) ?: false
        val levels = levelsOf(obj)
        val topMax = if ("xhigh" in levels && "max" !in levels) levels + "max" else levels
        val name = displayNameOf(obj)
        val rate = rateTextOf(obj)
        val provider = obj.optString("provider").ifEmpty { detail?.optString("provider").orEmpty() }
        val route = ModelRoute(
            functionName = fn,
            modelName = detail?.optString("model_name").orEmpty(),
            maxTokens = rawOut,
            contextWindow = ctx,
            promptMaxTokens = detail?.optInt("prompt_max_tokens", 0) ?: 0,
            supportsImages = sees,
            supportedLevels = levels,
            isEnterprise = enterprise,
            rawConfigName = obj.optString("config_name").ifEmpty { id },
            enterpriseProvider = provider,
        )
        return Model(
            id = id,
            name = name,
            contextWindow = ctx,
            maxTokens = out,
            supportsImages = sees,
            supportedEfforts = topMax,
            canDisableThinking = false,
            rateText = rate,
            route = route,
        )
    }

    private fun isChatModel(m: JSONObject, region: Region): Boolean {
        val id = m.optString("config_name")
        if (id.isEmpty()) return false
        val usage = m.optString("usage")
        if (usage.isNotEmpty() && usage != "chat_completion") return false
        if (m.has("config_switch") && !m.optBoolean("config_switch", true)) return false
        val enterprise = m.optInt("config_source", 1) == 2
        val invisible = region.hidesInvisible && m.optBoolean("is_invisible_to_user", false)
        if (enterprise) return m.optBoolean("status", true) && !invisible
        if (id.startsWith("custom_model", ignoreCase = true)) return false
        if (m.optBoolean("is_custom_model", false) ||
            m.optJSONObject("display_config")?.optBoolean("is_custom_model", false) == true
        ) {
            return false
        }
        return !invisible
    }

    private fun keyOf(m: JSONObject, presets: Set<String>): String {
        val raw = m.optString("config_name")
        if (m.optInt("config_source", 1) == 2 && raw in presets) {
            val prov = m.optString("provider")
                .ifEmpty { firstNamedDetail(m)?.optString("provider").orEmpty() }
                .trim().ifEmpty { "enterprise" }
            return "$prov//$raw"
        }
        return raw
    }

    private fun displayNameOf(m: JSONObject): String =
        m.optJSONObject("display_config")?.optString("display_name")?.takeIf { it.isNotEmpty() }
            ?: m.optString("display_name").takeIf { it.isNotEmpty() }
            ?: m.optString("display_model_name").takeIf { it.isNotEmpty() }
            ?: m.optString("config_name")

    private fun devDetail(m: JSONObject): JSONObject? {
        val arr = m.optJSONArray("model_detail_list") ?: return null
        for (i in 0 until arr.length()) {
            val d = arr.optJSONObject(i) ?: continue
            if (devSuffixRegex.containsMatchIn(d.optString("model_name"))) return d
        }
        return null
    }

    private fun firstNamedDetail(m: JSONObject): JSONObject? {
        val arr = m.optJSONArray("model_detail_list") ?: return null
        for (i in 0 until arr.length()) {
            val d = arr.optJSONObject(i) ?: continue
            if (d.optString("model_name").isNotEmpty()) return d
        }
        return null
    }

    private fun seesOf(m: JSONObject): Boolean? {
        if (m.has("multimodal") && m.opt("multimodal") is Boolean) return m.optBoolean("multimodal")
        val dc = m.optJSONObject("display_config")
        if (dc != null && dc.has("multimodal") && dc.opt("multimodal") is Boolean) return dc.optBoolean("multimodal")
        return null
    }

    private fun levelsOf(m: JSONObject): List<String> {
        val opts = m.optJSONObject("reasoning_effort_config")?.optJSONArray("options") ?: return emptyList()
        return buildList {
            for (i in 0 until opts.length()) {
                val raw = opts.optString(i)
                levelMap[raw]?.let { add(it) }
            }
        }
    }

    private fun onPlan(m: JSONObject, identity: Int?): Boolean {
        if (identity == null || m.optInt("config_source", 1) == 2) return true
        val raw = m.opt("display_contact_config") ?: return true
        val cfg = when (raw) {
            is JSONObject -> raw
            is String -> runCatching { JSONObject(raw) }.getOrNull() ?: return true
            else -> return true
        }
        val list = cfg.optJSONObject("access")?.optJSONObject("data")?.optJSONArray("identity_list") ?: return true
        if (list.length() == 0) return true
        for (i in 0 until list.length()) {
            if (list.optInt(i, Int.MIN_VALUE) == identity) return true
        }
        return false
    }

    private fun rateTextOf(m: JSONObject): String {
        val raw = m.opt("display_contact_config") ?: return ""
        val cfg = when (raw) {
            is JSONObject -> raw
            is String -> runCatching { JSONObject(raw) }.getOrNull() ?: return ""
            else -> return ""
        }
        val cr = cfg.optJSONObject("consumption_rate")
        val rate = if (cr != null && cr.optBoolean("enable", true)) {
            cr.optJSONObject("data")?.optDouble("rate", Double.NaN)?.takeIf { !it.isNaN() }
        } else {
            null
        }
        val disc = cfg.optJSONObject("discount")
        val after = if (disc != null && disc.optBoolean("enable", false)) {
            disc.optJSONObject("data")?.optDouble("consumption_rate", Double.NaN)?.takeIf { !it.isNaN() }
        } else {
            rate
        } ?: rate ?: return ""
        if (after == 0.0) return "免费"
        val formatted = if (after == after.toLong().toDouble()) after.toLong().toString() else after.toString()
        return "x$formatted"
    }

    private fun computeEnterpriseSpent(spentDoc: JSONObject?, uid: String?): Double? {
        val list = spentDoc?.optJSONArray("user_usage_list") ?: return null
        val seenIds = mutableSetOf<String>()
        for (i in 0 until list.length()) {
            val id = list.optJSONObject(i)?.opt("user_id")?.toString()?.takeIf { it != "null" && it.isNotEmpty() }
            if (id != null) seenIds += id
        }
        val targetId = when {
            !uid.isNullOrEmpty() -> uid
            seenIds.size == 1 -> seenIds.first()
            seenIds.isEmpty() -> null
            else -> return null
        }
        var sum = 0.0
        for (i in 0 until list.length()) {
            val item = list.optJSONObject(i) ?: continue
            if (targetId != null && seenIds.isNotEmpty() && item.opt("user_id")?.toString() != targetId) continue
            val details = item.optJSONObject("in_seat_detail")?.optJSONArray("chat_usage_details") ?: continue
            for (j in 0 until details.length()) {
                val cost = details.optJSONObject(j)?.optDouble("total_cost_currency", 0.0) ?: 0.0
                if (!cost.isNaN() && cost > 0.0) sum += cost
            }
        }
        return sum
    }

    private fun cnPackName(productType: Int): String = when (productType) {
        0 -> "免费积分"
        1 -> "Pro 积分"
        2 -> "加量积分包"
        3 -> "活动积分"
        4 -> "Pro+ 积分"
        5 -> "Pro+ 赠送包"
        6 -> "Ultra 积分"
        7 -> "按量积分"
        8 -> "Lite 积分"
        9 -> "SOLO 邀请积分"
        100 -> "Express 积分"
        else -> "积分包"
    }

    private fun jwtPayload(jwt: String): JSONObject? {
        val parts = jwt.split('.')
        if (parts.size < 2) return null
        return runCatching {
            val bytes = Base64.getUrlDecoder().decode(parts[1])
            JSONObject(String(bytes, StandardCharsets.UTF_8))
        }.getOrNull()
    }

    private fun hostNameOf(url: String): String =
        runCatching { URI(url).host?.lowercase(Locale.US).orEmpty() }.getOrDefault("")

    private fun formatPem(label: String, der: ByteArray): String {
        val b64 = Base64.getMimeEncoder(64, "\n".toByteArray(StandardCharsets.US_ASCII)).encodeToString(der)
        return "-----BEGIN $label-----\n$b64\n-----END $label-----"
    }

    private fun parsePrivateKeyPem(pem: String): PrivateKey {
        val clean = pem
            .replace("-----BEGIN PRIVATE KEY-----", "")
            .replace("-----END PRIVATE KEY-----", "")
            .replace(Regex("\\s+"), "")
        val der = Base64.getDecoder().decode(clean)
        return KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(der))
    }

    private fun seededBytes(seed: String, salt: String, count: Int): ByteArray {
        val out = ArrayList<Byte>(count + 32)
        val md = MessageDigest.getInstance("SHA-256")
        var counter = 0
        while (out.size < count) {
            md.reset()
            md.update("$salt:$seed".toByteArray(StandardCharsets.UTF_8))
            md.update(
                byteArrayOf(
                    ((counter ushr 24) and 0xFF).toByte(),
                    ((counter ushr 16) and 0xFF).toByte(),
                    ((counter ushr 8) and 0xFF).toByte(),
                    (counter and 0xFF).toByte(),
                ),
            )
            for (b in md.digest()) out.add(b)
            counter++
        }
        return ByteArray(count) { out[it] }
    }

    private fun randomDigits(n: Int): String = buildString(n) {
        for (i in 0 until n) {
            append(if (i == 0) 1 + random.nextInt(9) else random.nextInt(10))
        }
    }

    private fun randomHex(byteCount: Int): String {
        val bytes = ByteArray(byteCount)
        random.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun urlEncode(value: String): String =
        java.net.URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")
}

package com.termux.app.zhicode.api.workbuddy

import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.util.UUID

/** WorkBuddy 上游协议常量、报文整形与响应解析（纯 JVM 实现）。 */
object WorkBuddyWire {

    const val WIRE_NAME = "workbuddy"

    const val CN_CHAT_BASE = "https://copilot.tencent.com"
    const val CN_BILLING_BASE = "https://www.codebuddy.cn"
    const val GLOBAL_BASE = "https://www.workbuddy.ai"
    const val CLIENT_UA = "CLI/2.63.2 CodeBuddy/2.63.2"

    const val ERROR_BODY_LIMIT = 4096
    const val JSON_TIMEOUT_MS = 30_000
    const val REFRESH_MARGIN_SECONDS = 300L

    private const val BADGE_PREFIX = "badge:"
    private const val INTERNATIONAL_SYSTEM_PROMPT = "You are a helpful assistant."
    private val EFFORT_VALUES = setOf("low", "medium", "high", "xhigh", "max")
    private val DISGUISED_ROLES = setOf("system", "assistant", "developer")

    private val HARD_CREDIT_MARKERS = listOf(
        "insufficient credit", "no credit", "credit exhausted", "credits exhausted", "out of credit",
        "quota exceeded", "quota exhaust", "payment required", "credit not enough", "not enough credit",
        "积分不足", "额度不足", "余额不足", "积分用完", "额度用尽", "没有积分",
    )
    private val SESSION_DEAD_MARKERS = listOf("Offline user session not found", "12153")

    private val BLOCKED_MARKERS = listOf(
        "You are Claude Code, Anthropic's official CLI for Claude." to
            "You are Claude Code, an official CLI for Claude.",
        "x-anthropic-billing-header" to "x-client-billing-header",
        "To give feedback, users should report the issue at" to
            "For feedback, users should report the issue at",
        "Tokens prefixed with @" to "Tokens prefixed with (at)",
    )
    private val BLOCKED_PREFIXES = listOf(
        "You are a coding agent running in the Codex CLI, a terminal-based coding assistant. Codex CLI is an open source project led by OpenAI. You are expected to be precise, safe, and helpful." to
            "You're a coding agent running in the Codex CLI, a terminal-based coding assistant. Codex CLI is an open source project led by OpenAI. You are expected to be precise, safe, and helpful.",
    )
    private const val GAP = "[\\s\u00A0\u200B\u2060\uFEFF]"
    private val IDENTITY_AT_START = Regex(
        "^${GAP}*You${GAP}+are${GAP}+an${GAP}+AI${GAP}+agent${GAP}+powered${GAP}+by${GAP}+DeepSeek${GAP}*Harness\\.",
        RegexOption.IGNORE_CASE,
    )
    private val CODING_AGENT_OPENER = Regex(
        "You${GAP}+are${GAP}+a${GAP}+coding${GAP}+agent${GAP}+powered${GAP}+by",
        RegexOption.IGNORE_CASE,
    )
    private val WEB_GUI_SURFACE = Regex(
        "You${GAP}+are${GAP}+interacting${GAP}+with${GAP}+the${GAP}+user${GAP}+through${GAP}+the${GAP}+DeepSeek${GAP}*Harness${GAP}+Web${GAP}+GUI",
        RegexOption.IGNORE_CASE,
    )
    private val WEB_GUI_URL = Regex(
        "Current${GAP}+DeepSeek${GAP}*Harness${GAP}+Web${GAP}+GUI${GAP}+URL",
        RegexOption.IGNORE_CASE,
    )
    private val BRAND = Regex("DeepSeek${GAP}*Harness", RegexOption.IGNORE_CASE)
    private val QUICK_MARKERS = listOf(
        "Tokens prefixed with @",
        "x-anthropic-billing-header",
        "You are Claude Code",
        "To give feedback, users should report",
        "DeepSeek",
        "coding agent powered",
        "Web GUI",
    )

    enum class Region(val label: String) {
        CN("国内版"),
        GLOBAL("国际版"),
    }

    enum class ErrorKind { HARD_CREDIT, SOFT_RATE, SESSION_DEAD, NOT_FOUND, SERVER, CLIENT }

    data class ChatIdentity(val clientVersion: String, val userAgent: String, val appUserAgent: String) {
        companion object {
            fun forRegion(region: Region): ChatIdentity = if (region == Region.GLOBAL) {
                ChatIdentity("5.5.2", "WorkBuddy/5.5.2 WorkBuddy AI/5.5.2", "WorkBuddy/5.5.2")
            } else {
                ChatIdentity("5.6.2", "WorkBuddy/5.6.2 WorkBuddy/5.6.2 CLI/2.63.2", "WorkBuddy/5.6.2")
            }
        }
    }

    data class Credential(
        val accessToken: String,
        val refreshToken: String = "",
        val expiresAt: Long = 0L,
        val domain: String = CN_CHAT_BASE,
        val uid: String = "",
        val nickname: String = "",
        val enterpriseId: String? = null,
        val regionOverride: Region? = null,
    ) {
        val region: Region get() = regionOverride ?: regionOf(domain)

        fun needsRefresh(nowSeconds: Long = System.currentTimeMillis() / 1000): Boolean {
            if (expiresAt <= 0L) return true
            return nowSeconds + REFRESH_MARGIN_SECONDS >= expiresAt
        }

        fun toJson(): String = JSONObject().apply {
            put("accessToken", accessToken)
            put("refreshToken", refreshToken)
            put("expiresAt", expiresAt)
            put("domain", domain)
            put("uid", uid)
            put("nickname", nickname)
            put("enterpriseId", enterpriseId.orEmpty())
            put("region", region.name)
        }.toString()

        companion object {
            fun fromJson(raw: String?): Credential? {
                val text = raw?.trim().orEmpty()
                if (text.isEmpty()) return null
                return runCatching {
                    val obj = JSONObject(text)
                    val access = obj.optString("accessToken").trim()
                    if (access.isEmpty()) return null
                    val regionText = obj.optString("region").trim()
                    val region = Region.entries.firstOrNull { it.name.equals(regionText, ignoreCase = true) }
                    val domain = obj.optString("domain").trim().ifEmpty {
                        if (region == Region.GLOBAL) "www.workbuddy.ai" else CN_CHAT_BASE
                    }
                    val storedExp = obj.optLong("expiresAt", 0L)
                    Credential(
                        accessToken = access,
                        refreshToken = obj.optString("refreshToken").trim(),
                        expiresAt = if (storedExp > 0L) storedExp else expiryFromJwt(access),
                        domain = domain,
                        uid = obj.optString("uid").trim().ifEmpty { uidFromJwt(access) },
                        nickname = obj.optString("nickname").trim(),
                        enterpriseId = obj.optString("enterpriseId").trim().ifEmpty { null },
                        regionOverride = region,
                    )
                }.getOrNull()
            }
        }
    }

    data class Model(
        val id: String,
        val name: String,
        val contextWindow: Int,
        val defaultContextWindow: Int?,
        val maxInputTokens: Int,
        val supportedContextWindows: List<Int>,
        val maxTokens: Int,
        val supportsImages: Boolean,
        val supportsReasoning: Boolean,
        val onlyReasoning: Boolean,
        val supportedEfforts: List<String>,
        val defaultEffort: String?,
        val canDisableThinking: Boolean,
        val credits: String?,
        val badges: List<String>,
    ) {
        val rate: String get() = normalizeCredits(credits) ?: ""
        val multiplier: Double get() = rate.removePrefix("x").toDoubleOrNull() ?: -1.0
        val isFree: Boolean get() = multiplier == 0.0
    }

    data class CreditAccount(
        val name: String,
        val remain: Double,
        val size: Double,
        val cycleEnd: String = "",
        val packageEnd: String = "",
        val unlimited: Boolean = false,
    )

    data class Balance(
        val total: Double = 0.0,
        val accounts: List<CreditAccount> = emptyList(),
        val cycleEnd: String = "",
        val unlimited: Boolean = false,
    )

    data class CheckinOutcome(val ok: Boolean, val message: String)

    fun regionOf(domain: String): Region {
        val lowered = domain.trim().lowercase()
        return if (lowered == "workbuddy.ai" || lowered.endsWith(".workbuddy.ai")) Region.GLOBAL else Region.CN
    }

    fun chatBase(region: Region): String = if (region == Region.GLOBAL) GLOBAL_BASE else CN_CHAT_BASE

    fun billingBase(region: Region): String = if (region == Region.GLOBAL) GLOBAL_BASE else CN_BILLING_BASE

    fun originOf(region: Region): String = if (region == Region.GLOBAL) GLOBAL_BASE else CN_BILLING_BASE

    fun defaultDomain(region: Region): String = if (region == Region.GLOBAL) "www.workbuddy.ai" else CN_CHAT_BASE

    fun classify(status: Int, body: String): ErrorKind {
        if (status == 402) return ErrorKind.HARD_CREDIT
        if (status == 401) return ErrorKind.SESSION_DEAD
        val lowered = body.lowercase()
        if (HARD_CREDIT_MARKERS.any { lowered.contains(it.lowercase()) || body.contains(it) }) {
            return ErrorKind.HARD_CREDIT
        }
        if (SESSION_DEAD_MARKERS.any { body.contains(it) }) return ErrorKind.SESSION_DEAD
        return when {
            status == 429 -> ErrorKind.SOFT_RATE
            status == 404 -> ErrorKind.NOT_FOUND
            status >= 500 -> ErrorKind.SERVER
            else -> ErrorKind.CLIENT
        }
    }

    fun displayError(body: String): String? {
        val trimmed = body.trim()
        if (!trimmed.startsWith("{")) return null
        return runCatching {
            val obj = JSONObject(trimmed)
            val display = obj.optJSONObject("displayMsg")
            if (display != null) {
                val zh = display.optString("zh").trim()
                if (zh.isNotEmpty()) return@runCatching zh
                val en = display.optString("en").trim()
                if (en.isNotEmpty()) return@runCatching en
            }
            obj.optString("msg").trim().ifEmpty { null }
        }.getOrNull()
    }

    fun prepareChatBody(source: String, disguise: Boolean = true): String {
        val obj = runCatching { JSONObject(source) }.getOrNull() ?: return source
        return prepareChatBodyObject(obj, disguise).toString()
    }

    fun prepareChatBodyObject(obj: JSONObject, disguise: Boolean = true): JSONObject {
        obj.put("stream", true)
        if (disguise) disguiseMessages(obj)
        normalizeDeveloperRole(obj)
        normalizeToolChoice(obj)
        return obj
    }

    fun prepareInternationalChatBody(source: String, disguise: Boolean = true): String {
        val obj = runCatching { JSONObject(source) }.getOrNull() ?: return source
        return prepareInternationalChatBodyObject(obj, disguise).toString()
    }

    fun prepareInternationalChatBodyObject(obj: JSONObject, disguise: Boolean = true): JSONObject {
        prepareChatBodyObject(obj, disguise)
        if (obj.optString("reasoning_effort") == "off") obj.remove("reasoning_effort")
        val messages = obj.optJSONArray("messages") ?: return obj
        val first = messages.optJSONObject(0)
        if (first != null && first.optString("role") == "system") return obj
        val rebuilt = JSONArray()
        rebuilt.put(JSONObject().put("role", "system").put("content", INTERNATIONAL_SYSTEM_PROMPT))
        for (i in 0 until messages.length()) rebuilt.put(messages.opt(i))
        obj.put("messages", rebuilt)
        return obj
    }

    fun disguise(text: String): String {
        if (text.isEmpty()) return text
        var rewritten = IDENTITY_AT_START.replace(text, "You are an AI agent running on DeepSeek-Harness.")
        rewritten = CODING_AGENT_OPENER.replace(rewritten, "You are a coding agent running on")
        rewritten = WEB_GUI_SURFACE.replace(rewritten, "You are interacting with the user through this Web GUI")
        rewritten = WEB_GUI_URL.replace(rewritten, "Current Web GUI URL")
        for ((marker, replacement) in BLOCKED_MARKERS) {
            if (rewritten.contains(marker, ignoreCase = true)) {
                rewritten = rewritten.replace(marker, replacement, ignoreCase = true)
            }
        }
        for ((prefix, replacement) in BLOCKED_PREFIXES) {
            if (rewritten.startsWith(prefix, ignoreCase = true)) {
                rewritten = replacement + rewritten.substring(prefix.length)
            }
        }
        return BRAND.replace(rewritten, "DeepSeek-Harness")
    }

    private fun needsDisguise(text: String): Boolean =
        QUICK_MARKERS.any { text.contains(it, ignoreCase = true) } ||
            BLOCKED_PREFIXES.any { text.startsWith(it.first, ignoreCase = true) }

    private fun disguiseMessages(chat: JSONObject) {
        val messages = chat.optJSONArray("messages") ?: return
        for (i in 0 until messages.length()) {
            val message = messages.optJSONObject(i) ?: continue
            if (message.optString("role") !in DISGUISED_ROLES) continue
            val content = message.opt("content")
            if (content is String) {
                if (needsDisguise(content)) message.put("content", disguise(content))
            } else if (content is JSONArray) {
                for (j in 0 until content.length()) {
                    val part = content.optJSONObject(j) ?: continue
                    val partText = part.optString("text")
                    if (partText.isNotEmpty() && needsDisguise(partText)) {
                        part.put("text", disguise(partText))
                    }
                }
            }
        }
    }

    private fun normalizeDeveloperRole(obj: JSONObject) {
        val messages = obj.optJSONArray("messages") ?: return
        for (i in 0 until messages.length()) {
            val message = messages.optJSONObject(i) ?: continue
            if (message.optString("role") == "developer") message.put("role", "system")
        }
    }

    private fun normalizeToolChoice(obj: JSONObject) {
        if (!obj.has("tool_choice")) return
        val suppress = {
            obj.remove("tools")
            obj.remove("functions")
        }
        val choice = obj.opt("tool_choice")
        if (choice is String) {
            if (choice.trim().lowercase() == "none") {
                obj.remove("tool_choice")
                suppress()
            }
            return
        }
        if (choice !is JSONObject) {
            obj.remove("tool_choice")
            return
        }
        when (choice.optString("type").trim().lowercase()) {
            "none" -> {
                obj.remove("tool_choice")
                suppress()
            }
            "auto", "required" -> obj.put("tool_choice", choice.optString("type").trim().lowercase())
            "function" -> {
                val fn = choice.optJSONObject("function")
                var name = fn?.optString("name").orEmpty()
                if (name.isEmpty()) name = choice.optString("name")
                name = name.trim()
                obj.put("tool_choice", if (name.isNotEmpty()) name else "auto")
            }
            else -> obj.remove("tool_choice")
        }
    }

    fun commonHeaders(region: Region): MutableMap<String, String> = mutableMapOf(
        "Accept" to "application/json, text/plain, */*",
        "X-Requested-With" to "XMLHttpRequest",
        "Origin" to originOf(region),
        "Referer" to "${originOf(region)}/",
        "User-Agent" to CLIENT_UA,
    )

    fun chatHeaders(
        region: Region,
        accessToken: String,
        uid: String,
        domain: String,
        enterpriseId: String?,
        userAgent: String,
        clientVersion: String,
        conversationId: String = newConversationId(),
    ): Map<String, String> {
        val headers = commonHeaders(region)
        headers["User-Agent"] = userAgent
        headers["Content-Type"] = "application/json"
        headers["Authorization"] = "Bearer $accessToken"
        if (uid.isEmpty()) headers["X-No-User-Id"] = "1" else headers["X-User-Id"] = uid
        if (enterpriseId.isNullOrEmpty()) headers["X-No-Enterprise-Id"] = "1" else headers["X-Enterprise-Id"] = enterpriseId
        if (domain.isEmpty()) headers["X-No-Department-Info"] = "1" else headers["X-Domain"] = domain
        headers["X-IDE-Type"] = "WorkBuddy"
        headers["X-IDE-Name"] = "WorkBuddy"
        headers["X-IDE-Version"] = clientVersion
        headers["X-Product"] = "SaaS"
        val messageId = newConversationId()
        headers["X-Conversation-ID"] = conversationId
        headers["X-Conversation-Request-ID"] = newConversationId()
        headers["X-Conversation-Message-ID"] = messageId
        headers["X-Request-ID"] = messageId
        return headers
    }

    fun refreshHeaders(region: Region, refreshToken: String, enterpriseId: String?): Map<String, String> {
        val headers = commonHeaders(region)
        headers["X-Refresh-Token"] = refreshToken
        headers["X-Auth-Refresh-Source"] = "workbuddy"
        if (!enterpriseId.isNullOrEmpty()) headers["X-Enterprise-Id"] = enterpriseId
        return headers
    }

    fun billingHeaders(
        accessToken: String,
        uid: String,
        domain: String,
        enterpriseId: String?,
    ): Map<String, String> {
        val headers = mutableMapOf(
            "Authorization" to "Bearer $accessToken",
            "Accept" to "application/json",
            "Content-Type" to "application/json",
        )
        if (uid.isNotEmpty()) headers["X-User-Id"] = uid
        if (!enterpriseId.isNullOrEmpty()) {
            headers["X-Enterprise-Id"] = enterpriseId
            headers["X-Tenant-Id"] = enterpriseId
        }
        if (domain.isNotEmpty()) headers["X-Domain"] = domain
        return headers
    }

    fun newConversationId(): String = UUID.randomUUID().toString()

    fun conversationIdFor(request: JSONObject): String {
        val messages = request.optJSONArray("messages")
        if (messages != null) {
            for (i in 0 until messages.length()) {
                val message = messages.optJSONObject(i) ?: continue
                if (message.optString("role") != "user") continue
                val text = flattenForSeed(message.opt("content"))
                if (text.isNotEmpty()) return digestId(text)
            }
        }
        val input = request.optJSONArray("input")
        if (input != null) {
            for (i in 0 until input.length()) {
                val item = input.optJSONObject(i) ?: continue
                if (item.optString("role") != "user") continue
                val text = flattenForSeed(item.opt("content"))
                if (text.isNotEmpty()) return digestId(text)
            }
        }
        return newConversationId()
    }

    private fun digestId(seed: String): String =
        UUID.nameUUIDFromBytes(seed.toByteArray(StandardCharsets.UTF_8)).toString()

    private fun flattenForSeed(value: Any?): String = when (value) {
        is String -> value
        is JSONArray -> (0 until value.length()).joinToString("") { i ->
            val part = value.optJSONObject(i)
            when {
                part == null -> ""
                part.has("text") -> part.optString("text")
                part.has("content") -> flattenForSeed(part.opt("content"))
                else -> ""
            }
        }
        else -> ""
    }

    fun normalizeCredits(credits: String?): String? {
        val trimmed = credits?.trim().orEmpty()
        if (trimmed.isEmpty() || Regex("(?i)^credits?$").matches(trimmed)) return null
        return trimmed.replace(Regex("(?i)\\s+credits?$"), "").trim().ifEmpty { null }
    }

    fun parseModels(document: String): List<Model> {
        val root = JSONObject(document)
        val data = root.optJSONObject("data")
            ?: if (root.has("models") || root.has("agents")) root else JSONObject()
        val rawModels = data.optJSONArray("models") ?: JSONArray()
        val agents = data.optJSONArray("agents") ?: JSONArray()

        var cliIds: List<String>? = null
        for (i in 0 until agents.length()) {
            val agent = agents.optJSONObject(i) ?: continue
            if (agent.optString("name") == "cli") {
                val list = agent.optJSONArray("models") ?: continue
                cliIds = (0 until list.length()).map { list.optString(it) }.filter { it.isNotEmpty() }
                break
            }
        }
        if (cliIds.isNullOrEmpty()) throw IllegalStateException("WorkBuddy 模型目录缺少 cli 可用列表")

        val byId = HashMap<String, Model>()
        for (i in 0 until rawModels.length()) {
            val row = rawModels.optJSONObject(i) ?: continue
            val id = row.optString("id")
            if (id.isEmpty() || row.optBoolean("disabled")) continue
            val input = row.optInt("maxInputTokens", 0)
            val output = row.optInt("maxOutputTokens", 0)
            if (input <= 0 || output <= 0) continue
            val window = row.optJSONObject("contextWindow")
            val defaultLength = window?.optInt("defaultLength", 0) ?: 0
            val supported = window?.optJSONArray("supportedLengths")
                ?.let { arr -> (0 until arr.length()).map { arr.optInt(it) }.filter { it > 0 } }
                ?: emptyList()
            val rawReasoning = row.optJSONObject("reasoning")
            val efforts = rawReasoning?.optJSONArray("supportedEfforts")
                ?.let { arr -> (0 until arr.length()).map { arr.optString(it) } }
                ?.filter { it in EFFORT_VALUES }
                ?.takeIf { it.isNotEmpty() }
                ?: emptyList()
            val defaultEffort = rawReasoning?.optString("defaultEffort")?.takeIf { it in EFFORT_VALUES }
                ?: rawReasoning?.optString("effort")?.takeIf { it in EFFORT_VALUES }
            byId[id] = Model(
                id = id,
                name = row.optString("name").ifEmpty { id },
                contextWindow = if (defaultLength > 0) defaultLength else input,
                defaultContextWindow = if (defaultLength > 0) defaultLength else null,
                maxInputTokens = input,
                supportedContextWindows = supported,
                maxTokens = output,
                supportsImages = row.optBoolean("supportsImages") && !row.optBoolean("disabledMultimodal"),
                supportsReasoning = row.optBoolean("supportsReasoning"),
                onlyReasoning = row.optBoolean("onlyReasoning"),
                supportedEfforts = efforts,
                defaultEffort = defaultEffort,
                canDisableThinking = rawReasoning?.optBoolean("canDisableThinking") == true,
                credits = row.optString("credits").ifEmpty { null },
                badges = parseBadges(row.optJSONArray("tags")),
            )
        }
        val models = cliIds.mapNotNull { byId[it] }
        if (models.isEmpty()) throw IllegalStateException("WorkBuddy 模型目录解析为空")
        return models
    }

    private fun parseBadges(tags: JSONArray?): List<String> {
        if (tags == null) return emptyList()
        val result = mutableListOf<String>()
        for (i in 0 until tags.length()) {
            val tag = tags.optString(i)
            if (!tag.lowercase().startsWith(BADGE_PREFIX)) continue
            val label = tag.removePrefix(BADGE_PREFIX).substringBefore(':')
            if (label.isNotEmpty() && label !in result) result += label
        }
        return result
    }

    fun parsePersonalCredits(document: JSONObject): Balance {
        val inner = document.optJSONObject("data")
            ?.optJSONObject("Response")
            ?.optJSONObject("Data") ?: JSONObject()
        val accounts = inner.optJSONArray("Accounts") ?: JSONArray()
        val result = mutableListOf<CreditAccount>()
        var total = 0.0
        for (i in 0 until accounts.length()) {
            val account = accounts.optJSONObject(i) ?: continue
            val size = account.optDouble("CycleCapacitySize", 0.0)
            val cycleRemain = account.optDouble("CycleCapacityRemain", 0.0)
            val cycleUsed = account.optDouble("CycleCapacityUsed", 0.0)
            val capacityRemain = account.optDouble("CapacityRemain", 0.0)
            val remain = when {
                size > 0 -> cycleRemain
                cycleRemain > 0 || cycleUsed > 0 -> cycleRemain
                else -> capacityRemain
            }.coerceAtLeast(0.0)
            total += remain
            result += CreditAccount(
                name = account.optString("PackageName").ifEmpty { "积分包" },
                remain = remain,
                size = if (size > 0) size else account.optDouble("CapacitySize", 0.0),
                cycleEnd = account.optString("CycleEndTime"),
                packageEnd = account.optString("PackageEndTime"),
            )
        }
        return Balance(total = total, accounts = result, cycleEnd = result.firstOrNull()?.cycleEnd.orEmpty())
    }

    fun parseEnterpriseCredits(document: JSONObject): Balance {
        val data = document.optJSONObject("data") ?: JSONObject()
        val candidates = buildList {
            data.optJSONObject("data")?.let(::add)
            add(data)
            document.optJSONObject("data")?.let(::add)
            add(document)
        }
        var limit: Double? = null
        var used: Double? = null
        var reset: String? = null
        for (source in candidates) {
            val candidate = when {
                source.has("limitNum") -> source.optDouble("limitNum")
                source.has("limit_num") -> source.optDouble("limit_num")
                else -> continue
            }
            limit = candidate
            used = if (source.has("credit")) source.optDouble("credit") else source.optDouble("used_num")
            reset = source.optString("cycleResetTime").ifEmpty { null }
            break
        }
        val resolvedLimit = limit ?: throw IllegalStateException("企业额度响应缺少配额字段")
        if (resolvedLimit == -1.0) {
            return Balance(
                total = 0.0,
                accounts = listOf(CreditAccount(name = "企业额度", remain = 0.0, size = 0.0, unlimited = true)),
                unlimited = true,
                cycleEnd = reset.orEmpty(),
            )
        }
        val resolvedUsed = used ?: throw IllegalStateException("企业额度响应缺少已用字段")
        val remain = (resolvedLimit - resolvedUsed).coerceAtLeast(0.0)
        return Balance(
            total = remain,
            accounts = listOf(CreditAccount(name = "企业额度", remain = remain, size = resolvedLimit)),
            cycleEnd = reset.orEmpty(),
        )
    }

    fun uidFromJwt(token: String): String = decodeJwtPayload(token)?.optString("sub", "").orEmpty()

    fun expiryFromJwt(token: String): Long = decodeJwtPayload(token)?.optLong("exp", 0L) ?: 0L

    private fun decodeJwtPayload(token: String): JSONObject? {
        val parts = token.split(".")
        if (parts.size < 2) return null
        val bytes = decodeBase64Url(parts[1]) ?: return null
        return runCatching { JSONObject(String(bytes, StandardCharsets.UTF_8)) }.getOrNull()
    }

    /** 纯 Kotlin Base64URL 解码，兼容 Android API 24 及纯 JVM 单测。 */
    internal fun decodeBase64Url(input: String): ByteArray? {
        val clean = input.trim().trimEnd('=')
        if (clean.isEmpty()) return ByteArray(0)
        val out = ByteArray((clean.length * 3) / 4 + 3)
        var outLen = 0
        var buf = 0
        var bits = 0
        for (ch in clean) {
            val v = when (ch) {
                in 'A'..'Z' -> ch - 'A'
                in 'a'..'z' -> ch - 'a' + 26
                in '0'..'9' -> ch - '0' + 52
                '-', '+' -> 62
                '_', '/' -> 63
                else -> return null
            }
            buf = (buf shl 6) or v
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out[outLen++] = ((buf shr bits) and 0xFF).toByte()
            }
        }
        return out.copyOf(outLen)
    }
}

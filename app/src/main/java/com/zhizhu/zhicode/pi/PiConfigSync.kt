package com.zhizhu.zhicode.pi

import android.content.Context
import com.termux.app.zhicode.api.LocalBridgeCoordinator
import com.termux.app.zhicode.api.trae.TraeWire
import com.termux.app.zhicode.api.workbuddy.WorkBuddyWire
import com.termux.app.zhicode.api.zcode.ZcodeDeviceMid
import com.termux.app.zhicode.api.zcode.ZcodeWire
import com.termux.app.zhicode.core.PermissionModePolicy
import com.termux.app.zhicode.model.ApiProfile
import com.termux.app.zhicode.model.SessionConfig
import com.termux.app.zhicode.storage.ApiSettingsStore
import com.zhizhu.zhicode.ContainerPaths
import com.zhizhu.zhicode.trae.TraeBridgeRuntime
import com.zhizhu.zhicode.workbuddy.WorkBuddyBridgeRuntime
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.nio.charset.StandardCharsets

internal object PiBridgeRegistry {
    val coordinator = LocalBridgeCoordinator(
        listOf(
            WorkBuddyBridgeRuntime,
            TraeBridgeRuntime,
        ),
    )
}

/** 将 ZhiCode 多供应商配置与会话参数同步到 Debian 容器内的 Pi 原生配置文件。 */
internal object PiConfigSync {

    const val PROVIDER_ID = "zhicode"

    // Pi 要求自定义供应商必须有 baseUrl，未配置时用占位地址让进程能启动
    const val UNCONFIGURED_BASE_URL = "http://127.0.0.1:9/v1"

    data class PiProviderSnapshot(
        val profileId: String,
        val key: String,
        val name: String,
        val api: PiApiFormat,
        val baseUrl: String,
        val apiKey: String,
        val extraHeaders: String,
        val compatJson: String,
        val models: List<PiModelConfig>,
        val envVarName: String,
        val subscription: PiSubscription? = null,
    )

    internal data class SyncedConfig(
        val providerId: String,
        val modelId: String,
        val thinkingLevel: String,
        val appendSystemGuestPath: String,
        val sessionDirGuestPath: String,
        val compactionEnabled: Boolean,
        val compactionReserveTokens: Int,
        val modelsJsonHash: String,
        val pluginFingerprint: String = "",
        val subscriptionRevision: Long = 0L,
        val activeModelConfig: PiModelConfig?,
        val env: Map<String, String>,
    )

    internal val settingsFileLock = Any()

    @Volatile
    private var lastSyncedSettingsKey: String = ""
    @Volatile
    private var subagentWatchRun: String = ""

    internal fun mutateSettingsJson(settingsFile: File, mutator: (JSONObject) -> Unit): JSONObject =
        mutateSettingsJson(settingsFile, writeIf = { true }) { root ->
            mutator(root)
            root
        }

    internal fun <T> mutateSettingsJson(settingsFile: File, writeIf: (T) -> Boolean, mutator: (JSONObject) -> T): T =
        synchronized(settingsFileLock) {
            awaitProperLockReleased(settingsFile)
            val root = runCatching {
                if (settingsFile.exists()) JSONObject(settingsFile.readText(StandardCharsets.UTF_8)) else JSONObject()
            }.getOrElse { failure ->
                throw IOException("无法读取配置 ${settingsFile.name}，原文件已保留", failure)
            }
            val result = mutator(root)
            if (writeIf(result)) writeAtomic(settingsFile, root.toString(2) + "\n")
            result
        }

    internal fun readSettingsJson(settingsFile: File): JSONObject =
        synchronized(settingsFileLock) {
            runCatching {
                if (settingsFile.isFile) JSONObject(settingsFile.readText(StandardCharsets.UTF_8)) else JSONObject()
            }.getOrElse { JSONObject() }
        }

    internal fun writeTextAtomicLocked(target: File, content: String) {
        synchronized(settingsFileLock) {
            awaitProperLockReleased(target)
            writeAtomic(target, content)
        }
    }

    private fun awaitProperLockReleased(target: File) {
        val lockDir = File(target.parentFile, "${target.name}.lock")
        if (!lockDir.exists()) return
        val deadline = System.currentTimeMillis() + 600L
        while (lockDir.exists() && System.currentTimeMillis() < deadline) {
            runCatching { Thread.sleep(25L) }
        }
    }

    @Synchronized
    fun syncToContainer(context: Context, config: SessionConfig): SyncedConfig {
        PiBridgeFiles.ensureInstalled(context)

        val rootfs = ContainerPaths.rootfsDir()
        val piAgentDir = File(rootfs, "root/.pi/agent")
        val etcDir = File(rootfs, "etc/zhicode")
        piAgentDir.mkdirs()
        etcDir.mkdirs()
        cleanInaccessibleFiles(piAgentDir, "auth.json", "models-store.json")

        val (activeKey, snapshots) = collectProviderSnapshots(context, config)
        val subagentsEnabled = PiSubagentSettings.isEnabled(rootfs)
        val subagentActivation = if (subagentsEnabled) {
            runCatching { PiSubagentSettings.ensureToolActivation(piAgentDir) }.getOrDefault("")
        } else ""
        val (subagentProfile, subagentModel, subagentThinking) = if (subagentsEnabled) {
            PiSubagentSettings(context).read()
        } else {
            PiSubagentSettings.Selection()
        }
        val (subagentRoute, subagentError) = PiSubagentSettings.resolveRoute(subagentProfile, subagentModel, snapshots)
        val hasZcode = snapshots.any { it.api == PiApiFormat.ZCODE }
        val deviceMid = if (hasZcode || "zcode".equals(config.protocol, ignoreCase = true)) {
            runCatching { ZcodeDeviceMid.get() }.getOrDefault("")
        } else {
            ""
        }
        val activeFormat = resolveActiveApiFormat(config, activeKey, snapshots)
        val childProvider = snapshots.firstOrNull { it.profileId == subagentProfile }
        val childModel = childProvider?.models?.firstOrNull { it.id == subagentModel }
        val childThinking = subagentThinking?.takeIf { it in resolveMenuThinkingLevels(childModel) }
        val activeBridges = PiBridgeRegistry.coordinator.reconcile(context, setOfNotNull(activeFormat, childProvider?.api))
        val wbEndpoint = activeBridges[PiApiFormat.WORKBUDDY]
        val traeEndpoint = activeBridges[PiApiFormat.TRAE]
        val modelsJson = buildMultiProviderModelsJson(
            snapshots = snapshots,
            deviceMid = deviceMid,
            workBuddyBaseUrl = wbEndpoint?.let { ep -> { snap -> ep.baseUrlFor(snap.profileId) } },
            traeBaseUrl = traeEndpoint?.let { ep -> { snap -> ep.baseUrlFor(snap.profileId) } },
        )
        val modelsText = modelsJson.toString(2)
        writeAtomic(File(piAgentDir, "models.json"), modelsText)

        val settingsFile = File(piAgentDir, "settings.json")
        val compactionReserveTokens = computeCompactionReserveTokens(config)
        val settingsKey = "${config.autoCompact}:$compactionReserveTokens:${settingsFile.absolutePath}"
        if (!settingsFile.isFile || lastSyncedSettingsKey != settingsKey) {
            mutateSettingsJson(settingsFile) { existing ->
                val updated = buildSettingsJson(config, existing, compactionReserveTokens)
                val keys = updated.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    existing.put(k, updated.get(k))
                }
            }
            lastSyncedSettingsKey = settingsKey
        }

        val effectiveMode = PermissionModePolicy.effective(config.permissionMode, config.planWorkflowState)
        writeAtomic(File(etcDir, "runtime-state.json"), buildRuntimeStateJson(config, effectiveMode)
            .put("subagentsEnabled", subagentsEnabled)
            .put("subagentModel", subagentRoute)
            .put("subagentModelError", subagentError)
            .put("subagentThinking", childThinking?.id.orEmpty()).toString(2))

        val projectDir = File(config.projectDirectory)
        val appendSystem = buildAppendSystemPrompt(config, projectDir)
        writeAtomic(File(etcDir, "append-system.md"), appendSystem)

        val activeSnapshot = snapshots.firstOrNull { it.key == activeKey } ?: snapshots.firstOrNull()
        val activeModelId = config.model.trim().ifEmpty {
            activeSnapshot?.models?.firstOrNull()?.id.orEmpty()
        }
        val activeModelCfg = activeSnapshot?.models?.firstOrNull { it.id == activeModelId }
            ?: activeSnapshot?.models?.firstOrNull()

        val pluginFingerprint = runCatching {
            PiPluginStore.pluginStateFingerprint(rootfs, config.projectDirectory)
        }.getOrDefault("")

        return SyncedConfig(
            providerId = activeKey,
            modelId = activeModelId,
            thinkingLevel = mapEffortToThinkingLevel(config.effort),
            appendSystemGuestPath = "/etc/zhicode/append-system.md",
            sessionDirGuestPath = "/root/.pi/agent/sessions",
            compactionEnabled = config.autoCompact,
            compactionReserveTokens = compactionReserveTokens,
            modelsJsonHash = modelsText.hashCode().toString(),
            pluginFingerprint = "$pluginFingerprint:$subagentsEnabled:$subagentActivation:${subagentRoute.hashCode()}:${subagentError.hashCode()}",
            subscriptionRevision = PiSubscriptionRuntime.revision,
            activeModelConfig = activeModelCfg,
            env = buildProcessEnv(
                config = config,
                effectiveMode = effectiveMode,
                snapshots = snapshots,
                workBuddyBridgeSecret = wbEndpoint?.secret.orEmpty(),
                traeBridgeSecret = traeEndpoint?.secret.orEmpty(),
            ),
        )
    }

    /** 仅更新权限/Plan 运行时状态文件，避免触发完整容器同步与进程重启。 */
    fun syncRuntimeStateOnly(config: SessionConfig) {
        val etcDir = File(ContainerPaths.rootfsDir(), "etc/zhicode")
        etcDir.mkdirs()
        val effectiveMode = PermissionModePolicy.effective(config.permissionMode, config.planWorkflowState)
        val target = File(etcDir, "runtime-state.json")
        val state = runCatching { JSONObject(target.readText()) }.getOrDefault(JSONObject())
        val update = buildRuntimeStateJson(config, effectiveMode)
        update.keys().forEach { key -> state.put(key, update.get(key)) }
        writeAtomic(target, state.toString(2))
    }

    /** 通知桥接实时汇报哪个子 Agent 的会话内容，空串表示关闭。 */
    fun setSubagentWatchRun(runId: String) {
        subagentWatchRun = runId
        val etcDir = File(ContainerPaths.rootfsDir(), "etc/zhicode")
        etcDir.mkdirs()
        val target = File(etcDir, "runtime-state.json")
        val state = runCatching { JSONObject(target.readText()) }.getOrDefault(JSONObject())
        writeAtomic(target, state.put("subagentWatchRun", runId).toString(2))
    }

    private fun buildRuntimeStateJson(config: SessionConfig, effectiveMode: String): JSONObject {
        val prevMode = config.planWorkflowState?.previousPermissionMode
            ?.takeIf { it.isNotBlank() && it != PermissionModePolicy.PLAN }
            ?: PermissionModePolicy.normalize(config.permissionMode).let {
                if (it == PermissionModePolicy.PLAN) PermissionModePolicy.DEFAULT else it
            }
        return JSONObject()
            .put("permissionMode", effectiveMode)
            .put("previousPermissionMode", prevMode)
            .put("rootEnabled", config.rootExecutionEnabled)
            .put("shizukuEnabled", config.shizukuExecutionEnabled)
            .put("webSearchEnabled", config.webSearchEnabled)
            .put("subagentMaxConcurrent", config.maxConcurrentSubagents.coerceIn(1, 8))
            .put("subagentWatchRun", subagentWatchRun)
    }

    internal fun resolveActiveApiFormat(
        config: SessionConfig,
        activeKey: String,
        snapshots: List<PiProviderSnapshot>,
    ): PiApiFormat {
        val activeSnapshot = snapshots.firstOrNull { it.key == activeKey } ?: snapshots.firstOrNull()
        return activeSnapshot?.api ?: PiApiFormat.fromWire(config.protocol)
    }

    internal fun collectProviderSnapshots(
        context: Context,
        activeConfig: SessionConfig,
    ): Pair<String, List<PiProviderSnapshot>> {
        val store = runCatching { ApiSettingsStore(context) }.getOrNull()
        val profiles = runCatching { store?.getProfiles().orEmpty() }.getOrDefault(emptyList())
        if (profiles.isEmpty()) {
            val fallback = snapshotFromSessionConfig(activeConfig)
            return fallback.key to listOf(fallback)
        }

        val usedKeys = PiSubscription.entries.mapTo(HashSet()) { it.id }
        var activeKey = ""
        val snapshots = profiles.mapIndexed { index, profile ->
            val subscription = PiSubscription.byId(profile.piSubscription)
            val uniqueKey = subscription?.id ?: allocateUniqueKey(
                raw = profile.providerKey.ifBlank { profile.name },
                fallback = "provider-${index + 1}",
                used = usedKeys,
            )
            val isActive = profile.id == activeConfig.profileId ||
                (activeConfig.profileId.isBlank() && index == 0)
            if (isActive) activeKey = uniqueKey

            val format = PiApiFormat.fromWire(if (isActive && activeConfig.protocol.isNotBlank()) activeConfig.protocol else profile.protocol)
            val baseUrl = if (isActive && activeConfig.baseUrl.isNotBlank()) activeConfig.baseUrl else profile.baseUrl
            val extraHeaders = if (isActive) activeConfig.extraHeaders else profile.extraHeaders
            val key = if (isActive && !activeConfig.apiKey.isNullOrBlank()) {
                activeConfig.apiKey.trim()
            } else {
                runCatching { store?.apiKeyForProfile(profile).orEmpty() }.getOrDefault("")
            }
            val models = resolveModelsForProfile(profile, activeConfig.takeIf { isActive }, format)
            PiProviderSnapshot(
                profileId = profile.id,
                key = uniqueKey,
                name = profile.name,
                api = format,
                baseUrl = baseUrl,
                apiKey = key,
                extraHeaders = extraHeaders,
                compatJson = profile.compatJson.orEmpty(),
                models = models,
                envVarName = "ZHICODE_KEY_$index",
                subscription = subscription,
            )
        }
        val resolvedActiveKey = activeKey.ifEmpty { snapshots.first().key }
        return resolvedActiveKey to snapshots
    }

    private fun resolveModelsForProfile(
        profile: ApiProfile,
        activeConfig: SessionConfig?,
        format: PiApiFormat,
    ): List<PiModelConfig> {
        val decoded = PiModelConfig.decodeList(profile.modelsJson).toMutableList()
        if (format == PiApiFormat.KILO_FREE) return decoded
        val primaryId = (activeConfig?.model ?: profile.defaultModel).orEmpty().trim()
        if (decoded.isEmpty() && primaryId.isNotEmpty()) {
            val inferred = PiCatalogAndPresets.inferModelConfig(
                id = primaryId,
                displayName = primaryId,
                api = format,
                fallbackContextWindow = activeConfig?.contextWindowTokens ?: PiModelConfig.DEFAULT_CONTEXT_WINDOW,
            )
            decoded.add(
                inferred.copy(
                    supportsImage = activeConfig?.visionEnabled ?: inferred.supportsImage,
                    contextWindow = activeConfig?.contextWindowTokens?.takeIf { it >= PiModelConfig.MIN_CONTEXT_WINDOW }
                        ?: inferred.contextWindow,
                    maxTokens = activeConfig?.maxTokens?.takeIf { it >= PiModelConfig.MIN_MAX_TOKENS }
                        ?: inferred.maxTokens,
                ),
            )
        } else if (primaryId.isNotEmpty() && decoded.none { it.id == primaryId }) {
            decoded.add(0, PiCatalogAndPresets.inferModelConfig(primaryId, primaryId, format))
        }
        if (decoded.isEmpty()) {
            decoded.add(PiModelConfig(id = "default", name = "default"))
        }
        return decoded
    }

    private fun snapshotFromSessionConfig(config: SessionConfig): PiProviderSnapshot {
        val format = PiApiFormat.fromWire(config.protocol)
        val modelId = config.model.trim().ifEmpty { "default" }
        val inferred = PiCatalogAndPresets.inferModelConfig(
            id = modelId,
            displayName = modelId,
            api = format,
            fallbackContextWindow = config.contextWindowTokens,
        ).copy(
            supportsImage = config.visionEnabled,
            contextWindow = maxOf(PiModelConfig.MIN_CONTEXT_WINDOW, config.contextWindowTokens),
            maxTokens = maxOf(PiModelConfig.MIN_MAX_TOKENS, config.maxTokens),
        )
        return PiProviderSnapshot(
            profileId = config.profileId.orEmpty(),
            key = PROVIDER_ID,
            name = PROVIDER_ID,
            api = format,
            baseUrl = config.baseUrl.orEmpty(),
            apiKey = config.apiKey.orEmpty().trim(),
            extraHeaders = config.extraHeaders.orEmpty(),
            compatJson = "",
            models = if (format == PiApiFormat.KILO_FREE) emptyList() else listOf(inferred),
            envVarName = "ZHICODE_API_KEY",
        )
    }

    internal fun allocateUniqueKey(raw: String, fallback: String, used: MutableSet<String>): String {
        val base = sanitizePiProviderKey(raw, fallback)
        if (used.add(base)) return base
        var idx = 2
        while (true) {
            val candidate = "$base-$idx"
            if (used.add(candidate)) return candidate
            idx++
        }
    }

    internal fun computeCompactionReserveTokens(config: SessionConfig): Int {
        val window = maxOf(4096, config.contextWindowTokens)
        val ratio = config.autoCompactRatio.coerceIn(0.50, 1.0)
        val threshold = kotlin.math.floor(window * ratio).toInt().coerceAtLeast(1024)
        return (window - threshold).coerceAtLeast(0)
    }

    internal fun buildSettingsJson(
        config: SessionConfig,
        existing: JSONObject? = null,
        reserveTokens: Int = computeCompactionReserveTokens(config),
    ): JSONObject {
        val root = if (existing != null) JSONObject(existing.toString()) else JSONObject()
        val compaction = root.optJSONObject("compaction")?.let { JSONObject(it.toString()) } ?: JSONObject()
        compaction.put("enabled", config.autoCompact)
        compaction.put("reserveTokens", reserveTokens)
        root.put("compaction", compaction)
        if (!root.has("httpIdleTimeoutMs")) root.put("httpIdleTimeoutMs", 60_000)
        val retry = root.optJSONObject("retry") ?: JSONObject()
        if (!retry.has("maxRetries")) retry.put("maxRetries", 1)
        val providerRetry = retry.optJSONObject("provider") ?: JSONObject()
        if (!providerRetry.has("maxRetries")) providerRetry.put("maxRetries", 0)
        retry.put("provider", providerRetry)
        root.put("retry", retry)
        return root
    }

    internal fun buildProcessEnv(
        config: SessionConfig,
        effectiveMode: String,
        snapshots: List<PiProviderSnapshot> = emptyList(),
        workBuddyBridgeSecret: String = "",
        traeBridgeSecret: String = "",
    ): Map<String, String> {
        val activeApiKey = when {
            WorkBuddyWire.WIRE_NAME.equals(config.protocol, ignoreCase = true) -> workBuddyBridgeSecret
            TraeWire.WIRE_NAME.equals(config.protocol, ignoreCase = true) -> traeBridgeSecret
            KiloFreeCatalog.ID.equals(config.protocol, ignoreCase = true) -> ""
            else -> (config.apiKey ?: "").trim()
        }
        val env = linkedMapOf(
            "ZHICODE_API_KEY" to activeApiKey,
            "ZHICODE_PERMISSION_MODE" to effectiveMode,
            "ZHICODE_ROOT_ENABLED" to if (config.rootExecutionEnabled) "1" else "0",
            "ZHICODE_SHIZUKU_ENABLED" to if (config.shizukuExecutionEnabled) "1" else "0",
            "ZHICODE_WEB_SEARCH_ENABLED" to if (config.webSearchEnabled) "1" else "0",
        )
        for (snapshot in snapshots) {
            if (snapshot.subscription != null) continue
            val value = when (snapshot.api) {
                PiApiFormat.WORKBUDDY -> workBuddyBridgeSecret
                PiApiFormat.TRAE -> traeBridgeSecret
                PiApiFormat.KILO_FREE -> ""
                else -> snapshot.apiKey
            }
            if (snapshot.envVarName.isNotBlank() && value.isNotBlank()) {
                env[snapshot.envVarName] = value
            }
        }
        return env
    }

    /** 单供应商快捷构造（保留兼容既有单测）。 */
    internal fun buildModelsJson(config: SessionConfig, deviceMid: String = ""): JSONObject =
        buildMultiProviderModelsJson(listOf(snapshotFromSessionConfig(config)), deviceMid)

    /** 构建 Pi 原生多供应商 `models.json`。 */
    internal fun buildMultiProviderModelsJson(
        snapshots: List<PiProviderSnapshot>,
        deviceMid: String = "",
        workBuddyBaseUrl: ((PiProviderSnapshot) -> String)? = null,
        traeBaseUrl: ((PiProviderSnapshot) -> String)? = null,
    ): JSONObject {
        val providers = JSONObject()
        for (snapshot in snapshots) {
            if (snapshot.subscription != null || (snapshot.api == PiApiFormat.KILO_FREE && snapshot.models.isEmpty())) continue
            val resolvedBaseUrl = when (snapshot.api) {
                PiApiFormat.WORKBUDDY ->
                    workBuddyBaseUrl?.invoke(snapshot) ?: resolveProviderBaseUrl(snapshot.api.wire, snapshot.baseUrl)
                PiApiFormat.TRAE ->
                    traeBaseUrl?.invoke(snapshot) ?: resolveProviderBaseUrl(snapshot.api.wire, snapshot.baseUrl)
                PiApiFormat.KILO_FREE -> KiloFreeCatalog.BASE_URL
                else -> resolveProviderBaseUrl(snapshot.api.wire, snapshot.baseUrl)
            }
            val headers = JSONObject()
            if (snapshot.api == PiApiFormat.ZCODE) {
                val zHeaders = ZcodeWire.headers(
                    baseUrl = snapshot.baseUrl,
                    apiKey = "",
                    extraHeaders = snapshot.extraHeaders,
                    deviceMid = deviceMid.ifBlank { null },
                )
                val skip = setOf("content-type", "accept", "authorization", "anthropic-version")
                for ((k, v) in zHeaders) {
                    if (k.lowercase() !in skip && v.isNotBlank()) headers.put(k, v)
                }
            } else if (snapshot.api != PiApiFormat.KILO_FREE) {
                for ((k, v) in parseExtraHeaders(snapshot.extraHeaders)) {
                    headers.put(k, v)
                }
            }

            val compat = parseJsonObjectOrNull(snapshot.compatJson)?.let { JSONObject(it.toString()) } ?: JSONObject()
            if (snapshot.api == PiApiFormat.OPENAI_CODEX_RESPONSES) {
                compat.put("supportsMaxOutputTokens", false)
            }

            val cost = JSONObject()
                .put("input", 0)
                .put("output", 0)
                .put("cacheRead", 0)
                .put("cacheWrite", 0)

            val modelsArr = JSONArray()
            for (model in snapshot.models) {
                val entry = model.toStorageJson()
                entry.put("api", snapshot.api.piApi)
                entry.put("cost", JSONObject(cost.toString()))
                if (compat.length() > 0 && !entry.has("compat")) {
                    // compat 也可放 provider 级，不覆盖模型自带 compat
                }
                modelsArr.put(entry)
            }

            val provider = JSONObject()
                .put("name", snapshot.name)
                .put("baseUrl", resolvedBaseUrl.ifBlank { UNCONFIGURED_BASE_URL })
                .put("apiKey", if (snapshot.api == PiApiFormat.KILO_FREE) KiloFreeCatalog.PI_KEY_PLACEHOLDER else "\$${snapshot.envVarName}")
                .put("api", snapshot.api.piApi)
                .put("authHeader", snapshot.api == PiApiFormat.ZCODE || snapshot.api == PiApiFormat.KILO_FREE)
                .put("models", modelsArr)
            if (headers.length() > 0) provider.put("headers", headers)
            if (compat.length() > 0) provider.put("compat", compat)
            providers.put(snapshot.key, provider)
        }
        return JSONObject().put("providers", providers)
    }

    internal fun buildAppendSystemPrompt(config: SessionConfig, projectDir: File): String = buildString {
        appendLine("You are running inside ZhiCode on Android (Ubuntu 24.04 arm64 PRoot container).")
        appendLine("- Normal shell commands run in Ubuntu 24.04 userland (`bash`) sharing `/root` and the visible Terminal pane.")
        appendLine("- For native Android host commands via `/system/bin/sh` under app UID (no Root or Shizuku needed), call `AndroidShell` (privileged `pm`/`settings`/`input`/`screencap` still need Shizuku/Root).")
        appendLine("- For Android app and system intents, call `AndroidIntent` directly.")
        if (config.shizukuExecutionEnabled) {
            appendLine("- Shizuku is ENABLED. For Android shell commands, call the `Shizuku` tool directly.")
        } else {
            appendLine("- Shizuku is DISABLED.")
        }
        if (config.rootExecutionEnabled) {
            appendLine("- Agent Root is ENABLED. For explicitly requested Android root commands, call the `Root` tool directly.")
        } else {
            appendLine("- Agent Root is DISABLED.")
        }
        appendLine("- Other host tools: `Sandbox`, `Debug`, `ui_canvas`, `WebSearch`, `WebFetch`")
        if (!config.customSystemPrompt.isNullOrBlank()) {
            appendLine()
            appendLine("<custom_instructions>")
            appendLine(config.customSystemPrompt.trim())
            appendLine("</custom_instructions>")
        }
        if (!config.roleCard.isNullOrBlank()) {
            appendLine()
            appendLine("<role_card>")
            appendLine(config.roleCard.trim())
            appendLine("</role_card>")
        }
    }.trim() + "\n"

    internal fun mapProtocolToPiApi(protocol: String): String =
        PiApiFormat.fromWire(protocol).piApi

    internal fun mapEffortToThinkingLevel(effort: String?): String =
        PiThinkingLevel.fromId(effort).id

    internal fun resolveProviderBaseUrl(protocol: String, rawBaseUrl: String?): String {
        val stripped = stripTrailingSlashes(rawBaseUrl.orEmpty())
        if (stripped.isEmpty()) return ""
        return when (PiApiFormat.fromWire(protocol)) {
            PiApiFormat.ANTHROPIC_MESSAGES -> {
                var base = stripped
                if (base.endsWith("/messages", ignoreCase = true)) {
                    base = stripTrailingSlashes(base.dropLast("/messages".length))
                }
                if (base.endsWith("/v1", ignoreCase = true)) {
                    base = stripTrailingSlashes(base.dropLast("/v1".length))
                }
                base
            }
            PiApiFormat.ZCODE -> {
                var base = stripped
                if (base.endsWith("/anthropic/v1/messages", ignoreCase = true)) {
                    base = stripTrailingSlashes(base.dropLast("/v1/messages".length))
                } else if (!base.endsWith("/anthropic", ignoreCase = true)) {
                    base = "$base/anthropic"
                }
                base
            }
            PiApiFormat.OPENAI_CODEX_RESPONSES,
            PiApiFormat.GOOGLE_GENERATIVE_AI,
            PiApiFormat.GOOGLE_INTERACTIONS,
            PiApiFormat.BEDROCK_CONVERSE_STREAM,
            PiApiFormat.MISTRAL_CONVERSATIONS -> stripped
            PiApiFormat.OPENAI_COMPLETIONS,
            PiApiFormat.WORKBUDDY,
            PiApiFormat.KILO_FREE,
            PiApiFormat.TRAE -> {
                var base = stripped
                if (base.endsWith("/chat/completions", ignoreCase = true)) {
                    base = stripTrailingSlashes(base.dropLast("/chat/completions".length))
                }
                if (!hasVersionSuffix(base)) "$base/v1" else base
            }
            PiApiFormat.OPENAI_RESPONSES,
            PiApiFormat.DEBUG_SCRIPTED -> {
                var base = stripped
                if (base.endsWith("/responses", ignoreCase = true)) {
                    base = stripTrailingSlashes(base.dropLast("/responses".length))
                }
                if (!hasVersionSuffix(base)) "$base/v1" else base
            }
        }
    }

    /** 判断 URL 末尾是否已包含 `/v1`、`/v4` 等版本段（如智谱 `/api/paas/v4`）。 */
    private fun hasVersionSuffix(url: String): Boolean {
        val tail = url.substringAfterLast('/', "").lowercase()
        return tail.length >= 2 && tail[0] == 'v' && tail[1].isDigit()
    }

    private fun parseExtraHeaders(raw: String?): Map<String, String> {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return emptyMap()
        return runCatching {
            val obj = JSONObject(trimmed)
            val out = linkedMapOf<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val value = obj.opt(key)?.toString()?.trim().orEmpty()
                if (key.isNotBlank() && value.isNotEmpty()) out[key] = value
            }
            out
        }.getOrDefault(emptyMap())
    }

    private fun stripTrailingSlashes(s: String): String {
        var out = s.trim()
        while (out.endsWith("/")) out = out.dropLast(1)
        return out
    }

    internal fun cleanInaccessibleFiles(dir: File, vararg names: String) {
        for (name in names) {
            val file = File(dir, name)
            if (file.exists() && (!file.canRead() || !file.canWrite())) {
                file.delete()
            }
        }
    }

    private fun writeAtomic(target: File, content: String) {
        val bytes = content.toByteArray(StandardCharsets.UTF_8)
        if (target.isFile && target.canRead() && target.canWrite() && target.length() == bytes.size.toLong() &&
            runCatching { target.readBytes().contentEquals(bytes) }.getOrDefault(false)
        ) return
        target.parentFile?.mkdirs()
        if (target.exists() && !target.canWrite()) {
            target.delete()
        }
        val tmp = File(target.parentFile, ".${target.name}.tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(target)) {
            target.writeBytes(bytes)
            tmp.delete()
        }
    }
}

package com.zhizhu.zhicode.compose.engine

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.zhizhu.zhicode.compose.model.ChatImage
import com.zhizhu.zhicode.compose.model.ContextStats
import com.zhizhu.zhicode.compose.model.AgentTask
import com.zhizhu.zhicode.compose.model.SubagentActivity
import com.zhizhu.zhicode.compose.model.SubagentView
import com.zhizhu.zhicode.compose.model.EffortLevel
import com.zhizhu.zhicode.compose.model.McpServerStatus
import com.zhizhu.zhicode.compose.model.McpToolInfo
import com.zhizhu.zhicode.compose.model.PermissionMode
import com.zhizhu.zhicode.compose.model.SlashCommand
import com.zhizhu.zhicode.compose.model.TaskState
import com.termux.app.zhicode.core.ZhiCodeEngine
import org.json.JSONArray
import com.termux.app.zhicode.core.PermissionGate
import com.termux.app.zhicode.core.PermissionModePolicy
import com.termux.app.zhicode.core.PlanApprovalGate
import com.termux.app.zhicode.core.QuestionGate
import com.termux.app.zhicode.core.RiskClassifier
import com.termux.app.zhicode.tools.WebFetchTool
import com.termux.app.zhicode.tools.WebSearchTool
import com.termux.app.zhicode.model.PlanWorkflowState
import com.termux.app.zhicode.model.SessionConfig
import com.termux.app.zhicode.model.ToolCall
import com.termux.app.zhicode.model.ToolExecutionResult
import com.zhizhu.zhicode.compose.model.PlanApproval
import com.zhizhu.zhicode.compose.model.readChatImageBlocks
import com.termux.app.zhicode.storage.ApiSettingsStore
import com.termux.app.zhicode.storage.SessionStore
import com.termux.app.zhicode.tasks.TaskStore
import com.zhizhu.zhicode.pi.PiBridgeRegistry
import com.zhizhu.zhicode.pi.PiRpcBackend
import com.zhizhu.zhicode.pi.PiSessionHistory
import com.zhizhu.zhicode.pi.PiSlashCommandMeta
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import org.json.JSONObject
import java.util.LinkedHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** 界面侧覆盖项。 */
internal data class EngineOverrides(
    val permissionMode: String? = null,
    val effort: String? = null,
    val model: String? = null,
    val modelProfileId: String? = null,
    val contextWindow: Int? = null,
    val projectDirectory: String? = null,
    val visionEnabled: Boolean? = null,
    val customSystemPrompt: String? = null,
    /** 提示词槽位：空串 = 用默认（见 model/PromptSlots.kt）。*/
    val initPrompt: String? = null,
    val summaryPrompt: String? = null,
    val compactPromptHead: String? = null,
    /** 角色卡内容。引擎把它作为 &lt;role_card&gt; 块注入系统提示词（见 SystemPromptBuilder）。 */
    val roleCard: String? = null,
    val autoCompact: Boolean? = null,
    val autoCompactPercent: Int? = null,
    val webSearchEnabled: Boolean? = null,
    val webSearchProvider: String? = null,
    val webSearchMaxResults: Int? = null,
    val webTimeoutSec: Int? = null,
    /** 密钥制搜索服务（Tavily/Exa/Brave）的 Key；只在选中的服务需要时非空。 */
    val webSearchApiKey: String? = null,
    /** SearXNG 实例地址；只有 searxng 服务用到。 */
    val webSearchBaseUrl: String? = null,
    /** 当前生效搜索服务的每服务选项（JSON，如 depth/topic/language）。 */
    val webSearchServiceConfig: String? = null,
    val rootExecutionEnabled: Boolean? = null,
    /** Shizuku 工具开关。与 Root 独立：它的前提是「用过 adb 启动过 Shizuku」，不是「设备 root」。 */
    val shizukuExecutionEnabled: Boolean? = null,
    val forcedKeepAliveEnabled: Boolean? = null,
    val maxConcurrentSubagents: Int? = null,
) {
    fun forGlobalSettings(): EngineOverrides =
        if (modelProfileId == null) this
        else copy(model = null, modelProfileId = null, effort = null, contextWindow = null)
}

/** 一次计划审批请求在界面侧需要的全部内容。 */
data class EnginePlanApproval(
    val requestId: String,
    val title: String,
    val body: String,
    val revision: Int,
    val path: String,
    val permissionNote: String,
)

/** 引擎事件。 */
interface EngineEvents {
    fun onEngineSessionStarted(model: String)
    fun onEngineStepStart() {}
    fun onEngineAssistantStepStart() {}
    fun onEngineThinkingStart(contentIndex: Int) {}
    fun onEngineThinkingBlock(contentIndex: Int, delta: String) {
        onEngineThinking(delta)
    }
    fun onEngineThinkingEnd(contentIndex: Int, content: String, elapsedMs: Long, redacted: Boolean) {}
    fun onEngineTextStart(contentIndex: Int) {}
    fun onEngineTextBlock(contentIndex: Int, delta: String) {
        onEngineText(delta)
    }
    fun onEngineTextEnd(contentIndex: Int, content: String) {}
    fun onEngineToolPrepare(contentIndex: Int, toolId: String, toolName: String) {}
    fun onEngineToolPrepared(contentIndex: Int, id: String, name: String, input: JSONObject?) {}
    fun onEngineText(delta: String)
    fun onEngineThinking(delta: String)
    fun onEngineToolBatchStarted(toolIds: List<String>)
    fun onEngineToolUse(id: String, name: String, input: JSONObject?)
    fun onEngineToolProgress(id: String, chunk: String, stderr: Boolean, elapsedMs: Long)
    fun onEngineToolProgressSnapshot(
        id: String,
        snapshot: String,
        stderr: Boolean,
        elapsedMs: Long,
        replaceSnapshot: Boolean,
    ) {
        onEngineToolProgress(id, snapshot, stderr, elapsedMs)
    }
    fun onEngineToolResult(
        id: String,
        name: String,
        isError: Boolean,
        exitCode: Int,
        content: String,
        diff: String,
        addedLines: Int,
        deletedLines: Int,
        command: String,
        previews: List<ChatImage>,
        durationMs: Long = -1L,
    )
    fun onEngineToolBatchCompleted(toolIds: List<String>)
    fun onEnginePermissionRequest(requestId: String, tool: String, summary: String, highRisk: Boolean)
    fun onHostPermissionClosed(requestId: String)
    fun onEngineQuestionRequest(requestId: String, questionsJson: String)
    fun onEnginePlanApprovalRequest(request: EnginePlanApproval)
    fun onEnginePlanWorkflowSynced(state: PlanWorkflowState) {}
    fun onEngineTasksChanged(tasks: List<AgentTask>)
    fun onEngineSubagentUpdate(sessionId: String, activity: SubagentActivity) {}
    fun onEngineSubagentView(sessionId: String, view: SubagentView) {}
    fun onEngineProjectDirectoryChanged(directory: String)
    fun onEngineInterruptedBySteering()
    fun onEngineResponseRetry(status: String?)
    fun onEngineUsage(inputTokens: Long, outputTokens: Long)
    fun onEngineContextStats(stats: ContextStats) {}
    fun onEngineAutoCompactionCompleted(summary: String, tokensBefore: Int, tokensAfter: Int) {}
    fun onEngineStatus(status: String)
    fun onEngineTurnComplete(stopReason: String, elapsedMs: Long, inputTokens: Long, outputTokens: Long)
    fun onEngineError(message: String, error: Throwable?)
    fun onEnginePiCommandsChanged(commands: List<SlashCommand>) {}
}

/** 真实 ZhiCode 引擎的接线层。 */
internal class ZhiEngineController(
    context: Context,
    private val events: EngineEvents,
) : ZhiCodeEngine.Listener {

    private val appContext: Context = context.applicationContext
    private val main = Handler(Looper.getMainLooper())

    private enum class StreamDeltaKind { THINKING, TEXT }

    private data class StreamDeltaKey(
        val gen: Long,
        val step: Long,
        val kind: StreamDeltaKind,
        val contentIndex: Int,
    )

    private data class StreamDeltaChunk(
        val gen: Long,
        val step: Long,
        val kind: StreamDeltaKind,
        val contentIndex: Int,
        val text: StringBuilder,
    )

    /** 统一有序增量队列，避免 Thinking 与 Text 分锁竞争乱序。 */
    private val streamDeltaLock = Any()
    private val pendingStreamDeltas = ArrayList<StreamDeltaChunk>()
    private val seenStreamBlockKeys = HashSet<StreamDeltaKey>()
    private var streamFlushPosted = false
    private var currentStreamStep = 0L

    private val toolProgressLock = Any()
    private val pendingToolProgress = LinkedHashMap<String, ToolProgressBuffer>()
    private var toolProgressFlushPosted = false

    /** 回合代际。取消/重置后自增，用来静默丢弃在途的旧回调。 */
    @Volatile
    private var generation = 0L
    private val closed = AtomicBoolean(false)

    private var engine: ZhiCodeEngine? = null
    private var piBackend: PiRpcBackend? = null
    private var apiStore: ApiSettingsStore? = null

    private fun usePiBackend(config: SessionConfig? = sessionConfig): Boolean =
        !"debug-scripted".equals(config?.protocol, ignoreCase = true)

    private val piSink = object : PiRpcBackend.Sink {
        override fun onSubagentUpdate(sessionId: String, activity: SubagentActivity) {
            val gen = generation
            onMainForGeneration(gen) { events.onEngineSubagentUpdate(sessionId, activity) }
        }
        override fun onSubagentView(sessionId: String, view: SubagentView) {
            val gen = generation
            onMainForGeneration(gen) { events.onEngineSubagentView(sessionId, view) }
        }
        override fun onSessionStarted(model: String) {
            val gen = generation
            onMainForGeneration(gen) { events.onEngineSessionStarted(model) }
        }

        override fun onTurnStepStart() {
            val gen = generation
            advanceStreamStep(gen)
            onMainForGeneration(gen) {
                flushDeltasNow()
                events.onEngineStepStart()
            }
        }

        override fun onAssistantStepStart() {
            val gen = generation
            advanceStreamStep(gen)
            onMainForGeneration(gen) {
                flushDeltasNow()
                events.onEngineAssistantStepStart()
            }
        }

        override fun onThinkingStart(contentIndex: Int) {
            val gen = generation
            onMainForGeneration(gen) {
                flushDeltasNow()
                events.onEngineThinkingStart(contentIndex)
            }
        }

        override fun onThinkingBlockDelta(contentIndex: Int, delta: String) {
            if (delta.isNotEmpty()) queueStreamDelta(StreamDeltaKind.THINKING, contentIndex, delta)
        }

        override fun onThinkingEnd(contentIndex: Int, content: String, elapsedMs: Long, redacted: Boolean) {
            val gen = generation
            onMainForGeneration(gen) {
                flushDeltasNow()
                events.onEngineThinkingEnd(contentIndex, content, elapsedMs, redacted)
            }
        }

        override fun onTextStart(contentIndex: Int) {
            val gen = generation
            onMainForGeneration(gen) {
                flushDeltasNow()
                events.onEngineTextStart(contentIndex)
            }
        }

        override fun onTextBlockDelta(contentIndex: Int, delta: String) {
            if (delta.isNotEmpty()) queueStreamDelta(StreamDeltaKind.TEXT, contentIndex, delta)
        }

        override fun onTextEnd(contentIndex: Int, content: String) {
            val gen = generation
            onMainForGeneration(gen) {
                flushDeltasNow()
                events.onEngineTextEnd(contentIndex, content)
            }
        }

        override fun onTextDelta(delta: String) {
            if (delta.isNotEmpty()) queueStreamDelta(StreamDeltaKind.TEXT, -1, delta)
        }

        override fun onThinkingDelta(delta: String) {
            if (delta.isNotEmpty()) queueStreamDelta(StreamDeltaKind.THINKING, -1, delta)
        }

        override fun onToolCallPrepare(contentIndex: Int, toolId: String, toolName: String) {
            val gen = generation
            onMainForGeneration(gen) {
                flushDeltasNow()
                events.onEngineToolPrepare(contentIndex, toolId, toolName)
            }
        }

        override fun onToolCallPrepared(contentIndex: Int, call: ToolCall) {
            val gen = generation
            onMainForGeneration(gen) {
                flushDeltasNow()
                events.onEngineToolPrepared(contentIndex, call.id ?: "", call.name ?: "工具", call.input)
            }
        }

        override fun onToolBatchStarted(toolIds: List<String>) {
            if (toolIds.isEmpty()) return
            val gen = generation
            onMainForGeneration(gen) {
                flushDeltasNow()
                events.onEngineToolBatchStarted(toolIds)
            }
        }

        override fun onToolUse(call: ToolCall) {
            this@ZhiEngineController.onToolUse(call)
        }

        override fun onToolProgress(toolId: String, chunk: String, isError: Boolean, elapsedMs: Long) {
            onToolProgress(toolId, chunk, isError, elapsedMs, replaceSnapshot = false)
        }

        override fun onToolProgress(
            toolId: String,
            chunk: String,
            isError: Boolean,
            elapsedMs: Long,
            replaceSnapshot: Boolean,
        ) {
            if (chunk.isEmpty() && !replaceSnapshot) return
            enqueueToolProgress(toolId, chunk, isError, elapsedMs, replaceSnapshot)
        }

        override fun onToolResult(
            id: String,
            name: String,
            isError: Boolean,
            exitCode: Int,
            content: String,
            diff: String,
            addedLines: Int,
            deletedLines: Int,
            command: String,
            previews: List<ChatImage>,
            durationMs: Long,
        ) {
            val gen = generation
            onMainForGeneration(gen) {
                flushDeltasNow()
                clearToolProgress(id)
                events.onEngineToolResult(
                    id = id,
                    name = name,
                    isError = isError,
                    exitCode = exitCode,
                    content = content,
                    diff = diff,
                    addedLines = addedLines,
                    deletedLines = deletedLines,
                    command = command,
                    previews = previews,
                    durationMs = durationMs,
                )
            }
        }

        override fun onToolBatchCompleted(toolIds: List<String>) {
            if (toolIds.isEmpty()) return
            val gen = generation
            onMainForGeneration(gen) {
                flushToolProgressNow()
                events.onEngineToolBatchCompleted(toolIds)
            }
        }

        override fun onPermissionRequest(requestId: String, toolName: String, summary: String, highRisk: Boolean) {
            val gen = generation
            onMainForGeneration(gen) {
                if (requestId.startsWith("pi-host-") && piBackend?.isHostPermissionPending(requestId) != true) {
                    return@onMainForGeneration
                }
                flushDeltasNow()
                events.onEnginePermissionRequest(requestId, toolName, summary, highRisk)
            }
        }

        override fun onHostPermissionClosed(requestId: String) {
            onMain { events.onHostPermissionClosed(requestId) }
        }

        override fun onQuestionRequest(requestId: String, questionsJson: String) {
            val gen = generation
            onMainForGeneration(gen) {
                flushDeltasNow()
                events.onEngineQuestionRequest(requestId, questionsJson)
            }
        }

        override fun onPlanApprovalRequest(requestId: String, body: String, revision: Int, path: String) {
            val payload = EnginePlanApproval(
                requestId = requestId,
                title = "实现计划",
                body = body,
                revision = revision,
                path = path,
                permissionNote = "批准只确认计划；后续操作仍按你的权限模式",
            )
            val gen = generation
            onMainForGeneration(gen) {
                flushDeltasNow()
                events.onEnginePlanApprovalRequest(payload)
            }
        }

        override fun onPlanWorkflowSynced(state: PlanWorkflowState) {
            val gen = generation
            onMainForGeneration(gen) { events.onEnginePlanWorkflowSynced(state) }
        }

        override fun onAutoCompactionCompleted(summary: String, tokensBefore: Int, tokensAfter: Int) {
            val gen = generation
            onMainForGeneration(gen) {
                events.onEngineAutoCompactionCompleted(summary, tokensBefore, tokensAfter)
            }
        }

        override fun onResponseRetry(status: String) {
            this@ZhiEngineController.onResponseRetry(status)
        }


        override fun onUsage(inputTokens: Long, outputTokens: Long) {
            this@ZhiEngineController.onUsage(inputTokens, outputTokens)
        }

        override fun onContextStats(stats: ContextStats) {
            val gen = generation
            onMainForGeneration(gen) { events.onEngineContextStats(stats) }
        }

        override fun onStatus(status: String) {
            this@ZhiEngineController.onStatus(status)
        }

        override fun onTurnComplete(stopReason: String, elapsedMs: Long, inputTokens: Long, outputTokens: Long) {
            this@ZhiEngineController.onTurnComplete(stopReason, elapsedMs, inputTokens, outputTokens)
        }

        override fun onError(message: String, error: Throwable?) {
            this@ZhiEngineController.onError(message, error)
        }

        override fun onCommandsChanged(commands: List<PiSlashCommandMeta>) {
            val mapped = commands.map {
                val hint = it.description.ifBlank {
                    when (it.source) {
                        "prompt" -> "Pi 插件模板命令"
                        "skill" -> "Pi Skill 命令"
                        else -> "Pi 扩展命令"
                    }
                }
                SlashCommand("/${it.name}", hint)
            }
            val gen = generation
            onMainForGeneration(gen) { events.onEnginePiCommandsChanged(mapped) }
        }
    }

    @Synchronized
    private fun pi(): PiRpcBackend {
        check(!closed.get()) { "工作区已关闭" }
        piBackend?.let { return it }
        return PiRpcBackend(appContext, piSink).also { piBackend = it }
    }

    /** 最近一次实际生效的配置，供界面查询（只读）。 */
    @Volatile
    var sessionConfig: SessionConfig? = null
        private set
    private var lastConfiguredFingerprint: String? = null

    private val flushDeltas = Runnable { flushPendingDeltas() }
    private val flushToolProgress = Runnable { flushPendingToolProgress() }

    private data class ToolProgressBuffer(
        val id: String,
        var stderr: Boolean,
        val chunk: StringBuilder,
        var elapsedMs: Long,
        var replaceSnapshot: Boolean,
    )

    /** 引擎**生命周期**调用的串行后台线程。 */
    private val configLock = Any()
    private val engineOps = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "zhi-engine-ops").apply { isDaemon = true }
    }
    private val prewarmOps = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "zhi-engine-prewarm").apply { isDaemon = true }
    }


    /** 拿到引擎，需要时创建并配置。 */
    @Synchronized
    fun engine(): ZhiCodeEngine {
        check(!closed.get()) { "工作区已关闭" }
        engine?.let { return it }
        val created = ZhiCodeEngine(appContext, this)
        engine = created
        return created
    }

    /** 用「设置里读出来的配置」叠加界面侧的覆盖项，然后下发到引擎。 */
    fun configure(overrides: EngineOverrides): SessionConfig =
        configure(overrides, prepareForPrompt = false)

    fun configureAsync(overrides: EngineOverrides) {
        if (closed.get()) return
        engineOps.execute {
            if (!closed.get() && !isBusy()) {
                runCatching { configure(overrides, prepareForPrompt = false) }
            }
        }
    }

    private fun resolveConfig(store: ApiSettingsStore, base: SessionConfig, overrides: EngineOverrides): SessionConfig {
        val config = overrides.modelProfileId?.let { store.resolveProfile(it, base) ?: base.copy() } ?: base
        applyEngineOverrides(config, overrides)
        return config
    }

    private fun configure(overrides: EngineOverrides, prepareForPrompt: Boolean): SessionConfig =
        synchronized(configLock) {
            val store = apiStore ?: ApiSettingsStore(appContext).also { apiStore = it }
            val base = runCatching { store.load() }.getOrElse { SessionConfig() }
            val config = resolveConfig(store, base, overrides)
            val fingerprint = configurationFingerprint(config)
            val changed = fingerprint != lastConfiguredFingerprint
            sessionConfig = config
            if (usePiBackend(config)) {
                if (!prepareForPrompt) pi().configure(config)
            } else {
                piBackend?.cancelHostTools()
                PiBridgeRegistry.coordinator.reconcile(appContext, null)
                engine().configure(config)
            }
            if (changed) {
                lastConfiguredFingerprint = fingerprint
                if (config !== base) applyEngineOverrides(base, overrides.forGlobalSettings())
                runCatching { store.saveGlobalSettings(base, false) }
            }
            config
        }

    fun prewarm(overrides: EngineOverrides): Deferred<Result<Unit>> {
        val expected = generation
        val result = CompletableDeferred<Result<Unit>>()
        prewarmOps.execute {
            result.complete(runCatching {
                if (!closed.get() && generation == expected && !isBusy()) {
                    val store = ApiSettingsStore(appContext)
                    val config = resolveConfig(store, store.load(), overrides)
                    if (usePiBackend(config)) pi().prewarm(config)
                }
            })
        }
        return result
    }

    private fun configurationFingerprint(config: SessionConfig): String = listOf(
        config.profileId, config.profileRevision.toString(), config.credentialRevision.toString(),
        config.protocol, config.baseUrl, config.extraHeaders, config.model, config.effort,
        config.permissionMode, config.projectDirectory, config.customSystemPrompt,
        config.initPrompt, config.summaryPrompt, config.compactPromptHead,
        config.roleCard, config.toolMode, config.visionEnabled.toString(),
        config.autoCompact.toString(), config.autoCompactRatio.toString(), config.contextWindowTokens.toString(),
        config.webSearchEnabled.toString(), config.webSearchProvider,
        config.webSearchMaxResults.toString(), config.webTimeoutMs.toString(),
        config.rootExecutionEnabled.toString(),
        config.shizukuExecutionEnabled.toString(),
        config.forcedKeepAliveEnabled.toString(), config.maxConcurrentSubagents.toString(), config.workflowId,
    ).joinToString("\u0000")

    fun isBusy(): Boolean = if (usePiBackend()) piBackend?.isBusy() ?: false else engine?.isBusy ?: false

    /** 当前回合已经开始（用于区分「该排队」还是「该直接发」）。 */
    fun hasEngine(): Boolean = if (usePiBackend()) piBackend != null else engine != null

    /** 发送一轮请求。 */
    fun sendPrompt(prompt: String, extraContent: JSONArray?, overrides: EngineOverrides, chatItemId: String = "") {
        val genAtSubmit = ++generation
        clearStreamBuffers(resetStep = true)
        engineOps.execute {
            if (generation != genAtSubmit) return@execute
            runCatching {
                val config = configure(overrides, prepareForPrompt = true)
                if (generation != genAtSubmit) return@execute
                when {
                    usePiBackend(config) -> pi().sendPrompt(prompt, extraContent, config, chatItemId)
                    extraContent == null || extraContent.length() == 0 -> engine().sendPrompt(prompt)
                    else -> engine().sendPrompt(prompt, extraContent)
                }
            }.onFailure { failure ->
                onMainForGeneration(genAtSubmit) {
                    events.onEngineError(failure.message ?: "发送失败", failure)
                }
            }
        }
    }

    fun recordQuietMessage(
        prompt: String,
        images: JSONArray,
        overrides: EngineOverrides,
        chatItemId: String,
    ): Deferred<Result<String>> {
        val saved = CompletableDeferred<Result<String>>()
        engineOps.execute {
            saved.complete(runCatching {
                val config = configure(overrides, prepareForPrompt = true)
                check(usePiBackend(config)) { "当前调试引擎无法保存会话上下文" }
                pi().recordQuietMessage(prompt, images, config, chatItemId)
            })
        }
        return saved
    }

    /** 停止当前回合。 */
    fun cancel(waitForTurnEnd: Boolean = false) {
        piBackend?.cancelHostTools()
        generation++
        clearStreamBuffers(resetStep = true)
        val genAtSubmit = generation
        engineOps.execute {
            if (generation != genAtSubmit) return@execute
            runCatching { piBackend?.cancel(waitForTurnEnd) }
            runCatching { engine?.cancel() }
        }
    }

    fun resumeConversation(
        sessionId: String,
        overrides: EngineOverrides,
        preparedHistory: PiSessionHistory? = null,
    ): Deferred<Result<Unit>> {
        require(sessionId.isNotBlank()) { "会话标识为空" }
        piBackend?.cancelHostTools()
        generation++
        clearStreamBuffers(resetStep = true)
        val genAtSubmit = generation
        val future = CompletableDeferred<Result<Unit>>()
        engineOps.execute {
            if (generation != genAtSubmit) {
                future.complete(Result.success(Unit))
                return@execute
            }
            val result = runCatching {
                val config = configure(overrides, prepareForPrompt = true)
                if (usePiBackend(config)) pi().resumeConversation(sessionId, config, preparedHistory)
                else engine().resumeConversation(sessionId)
            }.onFailure { error ->
                onMainForGeneration(genAtSubmit) {
                    events.onEngineError("恢复会话失败：${error.message ?: error}", error)
                }
            }
            future.complete(result)
        }
        return future
    }

    fun saveSessionModel(sessionId: String, profileId: String, model: String, effort: String): Deferred<Result<Unit>> {
        val saved = CompletableDeferred<Result<Unit>>()
        engineOps.execute {
            saved.complete(runCatching {
                val config = checkNotNull(ApiSettingsStore(appContext).resolveProfile(profileId, null)) {
                    "模型供应商已移除"
                }
                config.model = model
                config.effort = effort
                if (engine?.sessionId == sessionId || !usePiBackend()) engine().saveSessionModel(sessionId, config)
                else pi().saveSessionModel(sessionId, config)
            })
        }
        return saved
    }

    fun forkBeforeMessage(
        sessionId: String,
        chatItemId: String,
        overrides: EngineOverrides,
    ): Deferred<Result<String>> {
        val fork = CompletableDeferred<Result<String>>()
        val expected = generation
        engineOps.execute {
            fork.complete(runCatching {
                check(generation == expected && sessionId() == sessionId && !isBusy()) { "原会话已切换" }
                val config = configure(overrides, prepareForPrompt = true)
                if (usePiBackend(config)) {
                    pi().forkBeforeMessage(sessionId, chatItemId, config)
                } else {
                    val anchor = SessionStore.findForkAnchor(sessionId, chatItemId)
                    val store = SessionStore.forkBefore(sessionId, anchor.sequence())
                    try {
                        engine().resumeConversation(store.sessionId)
                        store.sessionId
                    } catch (failure: Exception) {
                        SessionStore.deleteSession(store.sessionId)
                        throw failure
                    }
                }
            })
        }
        return fork
    }

    fun resetConversation() {
        piBackend?.cancelHostTools()
        generation++
        clearStreamBuffers(resetStep = true)
        engineOps.execute {
            runCatching { piBackend?.resetConversation() }
            runCatching { engine?.resetConversation() }
        }
    }

    fun shutdown() {
        if (!closed.compareAndSet(false, true)) return
        generation++
        clearStreamBuffers(resetStep = true)
        main.removeCallbacksAndMessages(null)
        piBackend?.cancelHostTools()
        engineOps.execute {
            synchronized(this) {
                runCatching { piBackend?.shutdown() }
                runCatching { PiBridgeRegistry.coordinator.stopAll() }
                runCatching { engine?.shutdown() }
                piBackend = null
                engine = null
            }
        }
        engineOps.shutdown()
        prewarmOps.shutdown()
    }


    fun respondPermission(requestId: String, allow: Boolean): Boolean =
        if (usePiBackend()) runCatching { piBackend?.respondPermission(requestId, allow) ?: false }.getOrDefault(false)
        else runCatching { engine?.respondPermission(requestId, allow) ?: false }.getOrDefault(false)

    fun respondQuestion(requestId: String, answers: JSONObject, cancelled: Boolean = false): Boolean =
        if (usePiBackend()) runCatching { piBackend?.respondQuestion(requestId, answers, cancelled) ?: false }.getOrDefault(false)
        else runCatching { engine?.respondQuestion(requestId, answers) ?: false }.getOrDefault(false)

    fun respondPlanApproval(requestId: String, decision: PlanApprovalGate.Decision, feedback: String): Boolean =
        if (usePiBackend()) runCatching { piBackend?.respondPlanApproval(requestId, decision, feedback) ?: false }.getOrDefault(false)
        else runCatching { engine?.respondPlanApproval(requestId, decision, feedback) ?: false }.getOrDefault(false)

    fun planWorkflowState(): PlanWorkflowState =
        if (usePiBackend()) piBackend?.planWorkflowState() ?: PlanWorkflowState.idle()
        else engine?.planWorkflowState ?: PlanWorkflowState.idle()

    /** `/plan`：进入只读计划模式。 */
    fun enterPlanModeFromUi(): ToolExecutionResult =
        if (usePiBackend()) pi().enterPlanModeFromUi() else engine().enterPlanModeFromUi()

    /** `/plan off`：退出计划模式并附带驳回理由。 */
    fun cancelPlanModeFromUi(feedback: String): ToolExecutionResult =
        if (usePiBackend()) pi().cancelPlanModeFromUi(feedback) else engine().cancelPlanModeFromUi(feedback)


    fun estimateContextTokens(): Int = runCatching {
        if (usePiBackend()) piBackend?.estimateContextTokens() ?: 0 else engine?.estimateContextTokens() ?: 0
    }.getOrDefault(0)

    fun contextStats(): ContextStats = runCatching {
        if (usePiBackend()) piBackend?.contextStats() ?: ContextStats() else ContextStats()
    }.getOrDefault(ContextStats())

    fun sessionHistory(sessionId: String): PiSessionHistory =
        runCatching { pi().sessionHistory(sessionId) }.getOrDefault(PiSessionHistory())

    /** 当前会话的标识（`sessions.db` 里的 id）。引擎尚未配置或还没写过内容时为 null。 */
    fun sessionId(): String? = runCatching {
        if (usePiBackend()) piBackend?.sessionId() else engine?.sessionId
    }.getOrNull()

    /** 内存里这份引擎历史的规模 —— **只给诊断日志用**。 */
    fun memoryFootprint(): Pair<Int, Long> = runCatching {
        if (usePiBackend()) return@runCatching 0 to -1L
        val current = engine ?: return@runCatching 0 to -1L
        current.messageCount() to current.historyChars()
    }.getOrDefault(0 to -1L)

    fun hasMeasuredContextUsage(): Boolean =
        runCatching {
            if (usePiBackend()) piBackend?.hasMeasuredContextUsage() ?: false
            else engine?.hasMeasuredContextUsage() ?: false
        }.getOrDefault(false)

    fun contextWindowTokens(): Int = sessionConfig?.contextWindowTokens ?: 0

    /** 引擎当前实际使用的模型名。 */
    fun configuredModel(): String = sessionConfig?.model.orEmpty().ifEmpty { "（引擎未配置）" }

    /** 引擎当前的系统提示词。 */
    fun configuredSystemPrompt(): String = sessionConfig?.customSystemPrompt.orEmpty()

    /** 引擎侧当前是否允许联网搜索。 */
    fun configuredWebSearchEnabled(): Boolean = sessionConfig?.webSearchEnabled == true

    /** 引擎当前的动态角色卡内容。 */
    fun configuredRoleCard(): String = sessionConfig?.roleCard.orEmpty()

    /** 手动触发一次上下文压缩（`/compact`）。 */
    fun compactContext(instructions: String): Result<String> = runCatching {
        check(!isBusy()) { "任务正在运行，完成后再压缩上下文" }
        if (usePiBackend()) {
            pi().compactContext(instructions.trim())
        } else {
            val engine = engine ?: error("引擎尚未初始化")
            engine.compactContext(instructions.trim())
        }
    }

    fun mcpStatus(projectPath: String = sessionConfig?.projectDirectory.orEmpty()): Result<List<McpServerStatus>> = runCatching {
        if (usePiBackend()) {
            pi().mcpStatusReport(projectPath).statuses
        } else {
            val engine = engine ?: error("引擎尚未初始化")
            parseMcpStatus(engine.mcpServers())
        }
    }

    fun mcpLogin(projectPath: String, serverName: String, scope: com.zhizhu.zhicode.compose.model.McpScope): Result<String> =
        com.zhizhu.zhicode.pi.PiMcpRuntime(appContext).login(projectPath, serverName, scope)

    fun mcpLogout(projectPath: String, serverName: String, scope: com.zhizhu.zhicode.compose.model.McpScope): Result<String> =
        com.zhizhu.zhicode.pi.PiMcpRuntime(appContext).logout(projectPath, serverName, scope)

    private fun parseMcpStatus(rows: JSONArray): List<McpServerStatus> = buildList {
        for (index in 0 until rows.length()) {
            val row = rows.optJSONObject(index) ?: continue
            val name = row.optString("server", "")
            if (name.isEmpty()) continue
            val ok = row.optBoolean("ok", false)
            add(
                McpServerStatus(
                    name = name,
                    connected = ok,
                    error = if (ok) "" else row.optString("error", "未知原因"),
                    tools = McpToolInfo.parse(row.optJSONArray("tools")),
                ),
            )
        }
    }

    /** 手动联网搜索（`/web 关键词`）。 */
    fun manualWebSearch(query: String): Result<String> = runCatching {
        val config = currentConfig()
        check(config.webSearchEnabled) { "联网搜索已关闭，可输入 /web on 开启" }
        val result = WebSearchTool().execute(config, JSONObject().put("query", query.trim()))
        if (result.isError) throw IllegalStateException(result.content)
        result.content
    }

    /** 手动读取网页（`/web fetch <url>`）。 */
    fun manualWebFetch(url: String): Result<String> = runCatching {
        val config = currentConfig()
        check(config.webSearchEnabled) { "联网搜索已关闭，可输入 /web on 开启" }
        val result = WebFetchTool().execute(config, JSONObject().put("url", url.trim()))
        if (result.isError) throw IllegalStateException(result.content)
        result.content
    }

    /** 取当前生效的会话配置。 */
    private fun currentConfig(): SessionConfig =
        sessionConfig ?: ApiSettingsStore(appContext).load()

    fun contextPercent(): Int = runCatching {
        if (usePiBackend()) piBackend?.contextPercent() ?: 0 else engine?.contextPercent() ?: 0
    }.getOrDefault(0)


    private fun clearStreamBuffers(resetStep: Boolean) {
        synchronized(streamDeltaLock) {
            pendingStreamDeltas.clear()
            streamFlushPosted = false
            if (resetStep) {
                currentStreamStep++
                seenStreamBlockKeys.clear()
            }
        }
        synchronized(toolProgressLock) {
            pendingToolProgress.clear()
            toolProgressFlushPosted = false
        }
        main.removeCallbacks(flushDeltas)
        main.removeCallbacks(flushToolProgress)
    }

    private fun advanceStreamStep(gen: Long) {
        synchronized(streamDeltaLock) {
            if (gen != generation) return
            currentStreamStep++
            seenStreamBlockKeys.clear()
        }
    }

    private fun queueStreamDelta(kind: StreamDeltaKind, contentIndex: Int, delta: String) {
        if (delta.isEmpty()) return
        val postAction: Long? = synchronized(streamDeltaLock) {
            val gen = currentGeneration()
            val step = currentStreamStep
            val key = StreamDeltaKey(gen, step, kind, contentIndex)
            val firstForBlock = seenStreamBlockKeys.add(key)
            val tail = pendingStreamDeltas.lastOrNull()
            if (tail != null && tail.gen == gen && tail.step == step && tail.kind == kind && tail.contentIndex == contentIndex) {
                tail.text.append(delta)
            } else {
                pendingStreamDeltas.add(
                    StreamDeltaChunk(gen, step, kind, contentIndex, StringBuilder(delta))
                )
            }
            when {
                !streamFlushPosted -> {
                    streamFlushPosted = true
                    if (firstForBlock) 0L else DELTA_MERGE_MS
                }
                firstForBlock -> -1L
                else -> null
            }
        }
        if (postAction == -1L) {
            main.removeCallbacks(flushDeltas)
            main.post(flushDeltas)
        } else if (postAction != null) {
            main.postDelayed(flushDeltas, postAction)
        }
    }

    /** 主线程：按严格顺序把待冲刷的思考/正文增量块交给界面。 */
    private fun flushPendingDeltas() {
        if (closed.get()) return
        val chunks: List<StreamDeltaChunk>
        synchronized(streamDeltaLock) {
            if (pendingStreamDeltas.isEmpty()) {
                streamFlushPosted = false
                return
            }
            chunks = ArrayList(pendingStreamDeltas)
            pendingStreamDeltas.clear()
            streamFlushPosted = false
        }
        val gen = generation
        for (chunk in chunks) {
            if (chunk.gen != gen) continue
            val text = chunk.text.toString()
            if (text.isEmpty()) continue
            when (chunk.kind) {
                StreamDeltaKind.THINKING -> {
                    if (chunk.contentIndex >= 0) events.onEngineThinkingBlock(chunk.contentIndex, text)
                    else events.onEngineThinking(text)
                }
                StreamDeltaKind.TEXT -> {
                    if (chunk.contentIndex >= 0) events.onEngineTextBlock(chunk.contentIndex, text)
                    else events.onEngineText(text)
                }
            }
        }
    }

    /** 立即冲刷当前排队的流式增量，保证块切换与工具事件先后有序。 */
    private fun flushDeltasNow() {
        main.removeCallbacks(flushDeltas)
        flushPendingDeltas()
    }

    private fun enqueueToolProgress(
        toolId: String,
        chunk: String,
        isError: Boolean,
        elapsedMs: Long,
        replaceSnapshot: Boolean,
    ) {
        synchronized(toolProgressLock) {
            val existing = pendingToolProgress[toolId]
            if (replaceSnapshot) {
                if (existing == null) {
                    pendingToolProgress[toolId] = ToolProgressBuffer(toolId, isError, StringBuilder(chunk), elapsedMs, true)
                } else {
                    existing.stderr = isError
                    existing.chunk.setLength(0)
                    existing.chunk.append(chunk)
                    existing.elapsedMs = maxOf(existing.elapsedMs, elapsedMs)
                    existing.replaceSnapshot = true
                }
            } else if (existing == null || existing.stderr != isError || existing.replaceSnapshot) {
                pendingToolProgress[toolId] = ToolProgressBuffer(toolId, isError, StringBuilder(chunk), elapsedMs, false)
            } else {
                existing.chunk.append(chunk)
                existing.elapsedMs = maxOf(existing.elapsedMs, elapsedMs)
            }
            if (toolProgressFlushPosted) return
            toolProgressFlushPosted = true
        }
        main.postDelayed(flushToolProgress, TOOL_PROGRESS_MERGE_MS)
    }

    private fun clearToolProgress(toolId: String) {
        synchronized(toolProgressLock) {
            pendingToolProgress.remove(toolId)
        }
    }

    private fun flushToolProgressNow() {
        main.removeCallbacks(flushToolProgress)
        flushPendingToolProgress()
    }

    private fun currentGeneration(): Long = generation

    private fun onMain(action: () -> Unit) {
        if (closed.get()) return
        if (Looper.myLooper() == Looper.getMainLooper()) action()
        else main.post { if (!closed.get()) action() }
    }

    /** 投递到主线程并校验代际；代际不符则静默丢弃（同原版 `postRuntimeUi`）。 */
    private fun onMainForGeneration(gen: Long, action: () -> Unit) {
        main.post {
            if (closed.get() || gen != generation) return@post
            action()
        }
    }


    override fun onSessionStarted(config: SessionConfig) {
        val gen = generation
        onMainForGeneration(gen) {
            events.onEngineSessionStarted(config.model ?: "")
        }
    }

    override fun onTextDelta(text: String) {
        if (text.isNullOrEmpty()) return
        queueStreamDelta(StreamDeltaKind.TEXT, -1, text)
    }

    override fun onThinkingDelta(thinking: String) {
        if (thinking.isNullOrEmpty()) return
        queueStreamDelta(StreamDeltaKind.THINKING, -1, thinking)
    }

    override fun onToolBatchStarted(batch: ZhiCodeEngine.ToolBatch?) {
        val ids = batch?.toolCalls?.filterNotNull()?.map { it.id ?: "" } ?: return
        if (ids.isEmpty()) return
        val gen = generation
        onMainForGeneration(gen) {
            flushDeltasNow()
            events.onEngineToolBatchStarted(ids)
        }
    }

    override fun onToolBatchCompleted(batch: ZhiCodeEngine.ToolBatch?) {
        val ids = batch?.toolCalls?.filterNotNull()?.map { it.id ?: "" } ?: return
        if (ids.isEmpty()) return
        val gen = generation
        onMainForGeneration(gen) {
            flushToolProgressNow()
            events.onEngineToolBatchCompleted(ids)
        }
    }

    override fun onToolUse(call: ToolCall?) {
        if (call == null) return
        val gen = generation
        onMainForGeneration(gen) {
            flushDeltasNow()
            events.onEngineToolUse(call.id ?: "", call.name ?: "工具", call.input)
        }
    }

    override fun onToolProgress(call: ToolCall?, chunk: String?, stderr: Boolean, elapsedMs: Long) {
        val id = call?.id ?: return
        if (chunk.isNullOrEmpty()) return
        enqueueToolProgress(id, chunk, stderr, elapsedMs, replaceSnapshot = false)
    }

    private fun flushPendingToolProgress() {
        if (closed.get()) return
        val rows: List<ToolProgressBuffer>
        synchronized(toolProgressLock) {
            rows = pendingToolProgress.values.toList()
            pendingToolProgress.clear()
            toolProgressFlushPosted = false
        }
        if (rows.isEmpty()) return
        rows.forEach { row ->
            events.onEngineToolProgressSnapshot(
                id = row.id,
                snapshot = row.chunk.toString(),
                stderr = row.stderr,
                elapsedMs = row.elapsedMs,
                replaceSnapshot = row.replaceSnapshot,
            )
        }
    }

    override fun onToolResult(call: ToolCall?, result: ToolExecutionResult?) {
        if (call == null || result == null) return
        val gen = generation
        onMainForGeneration(gen) {
            flushDeltasNow()
            clearToolProgress(call.id ?: "")
            events.onEngineToolResult(
                id = call.id ?: "",
                name = call.name ?: "工具",
                isError = result.isError,
                exitCode = result.exitCode,
                content = result.content ?: "",
                diff = result.diff ?: "",
                addedLines = result.addedLines,
                deletedLines = result.deletedLines,
                command = call.input?.optString("command", "") ?: "",
                // 解析与解码是**分开**的：这里只把 base64 字符串搬进 UI 模型
                previews = result.additionalContent()?.let { readChatImageBlocks(it) } ?: emptyList(),
            )
        }
    }

    override fun onPermissionRequest(request: PermissionGate.PermissionRequest?) {
        if (request == null) return
        val gen = generation
        val call = request.call
        val name = call?.name ?: "工具"
        // 「高风险」按**命令内容**判，不按工具种类判。
        val highRisk = runCatching { RiskClassifier.isHighRisk(name, call?.input) }
            .getOrDefault(false)
        val summary = ToolText.summary(name, call?.input) ?: ""
        onMainForGeneration(gen) {
            flushDeltasNow()
            events.onEnginePermissionRequest(request.requestId, name, summary, highRisk)
        }
    }

    override fun onQuestionRequest(request: QuestionGate.QuestionRequest?) {
        if (request == null) return
        val gen = generation
        val json = request.questions?.toString() ?: "[]"
        onMainForGeneration(gen) {
            flushDeltasNow()
            events.onEngineQuestionRequest(request.requestId, json)
        }
    }

    override fun onPlanStateChanged(state: PlanWorkflowState?) {
        if (state == null) return
        val gen = generation
        onMainForGeneration(gen) { events.onEnginePlanWorkflowSynced(state) }
    }

    override fun onPlanApprovalRequest(request: PlanApprovalGate.ApprovalRequest?) {
        if (request == null) return
        val plan = request.plan
        val payload = EnginePlanApproval(
            requestId = request.requestId,
            title = "实现计划",
            body = plan.planText ?: "",
            revision = plan.revision.toInt(),
            path = plan.planFile ?: "",
            permissionNote = "批准只确认计划；后续操作仍按你的权限模式",
        )
        val gen = generation
        onMainForGeneration(gen) {
            flushDeltasNow()
            events.onEnginePlanApprovalRequest(payload)
        }
    }

    override fun onTasksChanged(snapshot: TaskStore.Snapshot?) {
        if (snapshot == null) return
        val tasks = snapshot.tasks.mapNotNull { toAgentTask(it) }
        val gen = generation
        onMainForGeneration(gen) { events.onEngineTasksChanged(tasks) }
    }

    override fun onProjectDirectoryChanged(projectDirectory: String?) {
        if (projectDirectory.isNullOrBlank()) return
        val gen = generation
        onMainForGeneration(gen) { events.onEngineProjectDirectoryChanged(projectDirectory) }
    }

    override fun onResponseInterruptedBySteering() {
        val gen = generation
        onMainForGeneration(gen) {
            flushDeltasNow()
            events.onEngineInterruptedBySteering()
        }
    }

    override fun onResponseRetry() = onResponseRetry(null)

    private fun onResponseRetry(status: String?) {
        val gen = generation
        onMainForGeneration(gen) {
            clearStreamBuffers(resetStep = true)
            events.onEngineResponseRetry(status)
        }
    }

    override fun onUsage(inputTokens: Long, outputTokens: Long) {
        val gen = generation
        onMainForGeneration(gen) { events.onEngineUsage(inputTokens, outputTokens) }
    }

    override fun onStatus(status: String?) {
        val gen = generation
        onMainForGeneration(gen) { events.onEngineStatus(status ?: "") }
    }

    override fun onTurnComplete(stopReason: String?) = onTurnComplete(stopReason, -1L, 0L, 0L)

    override fun onTurnComplete(stopReason: String?, elapsedMs: Long, inputTokens: Long, outputTokens: Long) {
        val gen = generation
        onMainForGeneration(gen) {
            flushDeltasNow()
            flushToolProgressNow()
            events.onEngineTurnComplete(stopReason ?: "end_turn", elapsedMs, inputTokens, outputTokens)
        }
    }

    override fun onError(message: String?, error: Throwable?) {
        val gen = generation
        onMainForGeneration(gen) {
            flushDeltasNow()
            flushToolProgressNow()
            events.onEngineError(message ?: error?.message ?: "未知错误", error)
        }
    }

    // ------------------------------------------------------------------

    /** TaskStore 的任务 JSON → 界面条目。键名见 [TaskStore] 的写入处。 */
    private fun toAgentTask(json: JSONObject): AgentTask? {
        val subject = json.optString("subject", "")
        if (subject.isBlank()) return null
        val detail = json.optString("description", "")
        val activeForm = json.optString("activeForm", "")
        val state = when (json.optString("status", "pending")) {
            "completed" -> TaskState.DONE
            "in_progress" -> TaskState.RUNNING
            else -> TaskState.PENDING
        }
        return AgentTask(
            title = subject,
            detail = if (state == TaskState.RUNNING && activeForm.isNotBlank()) activeForm else detail,
            state = state,
        )
    }

    private companion object {
        const val DELTA_MERGE_MS = 16L
        const val TOOL_PROGRESS_MERGE_MS = 48L
    }
}


internal fun PermissionMode.toEngineMode(): String = when (this) {
    PermissionMode.ASK -> PermissionModePolicy.DEFAULT
    PermissionMode.PLAN -> PermissionModePolicy.PLAN
    PermissionMode.BYPASS -> PermissionModePolicy.BYPASS
}

internal fun EffortLevel.toEngineEffort(): String = wire

internal fun engineEffortToUi(effort: String?): EffortLevel {
    val key = effort?.trim()?.lowercase().orEmpty()
    if (key == "none") return EffortLevel.OFF
    return EffortLevel.entries.firstOrNull { it.wire == key } ?: EffortLevel.HIGH
}

/** 引擎权限模式 → 界面枚举（历史 acceptEdits/auto/dontAsk 统一安全归回 ASK）。 */
internal fun engineModeToUi(mode: String?): PermissionMode = when (PermissionModePolicy.normalize(mode)) {
    PermissionModePolicy.PLAN -> PermissionMode.PLAN
    PermissionModePolicy.BYPASS -> PermissionMode.BYPASS
    else -> PermissionMode.ASK
}

/** 界面用的审批模型（供 `PlanApprovalOverlay` 直接渲染）。 */
internal fun EnginePlanApproval.toUiPlanApproval(): PlanApproval = PlanApproval(
    id = requestId,
    title = title,
    body = body,
    revision = revision,
    path = path,
    permissionNote = permissionNote,
)

internal fun applyEngineOverrides(config: SessionConfig, o: EngineOverrides) {
    o.permissionMode?.let { config.permissionMode = PermissionModePolicy.normalize(it) }
    o.effort?.let { if (it.isNotBlank()) config.effort = it }
    o.model?.let { if (it.isNotBlank()) config.model = it }
    o.contextWindow?.let { if (it > 0) config.contextWindowTokens = it }
    o.projectDirectory?.let { if (it.isNotBlank()) config.projectDirectory = it }
    o.visionEnabled?.let { config.visionEnabled = it }
    o.customSystemPrompt?.let { config.customSystemPrompt = it }
    // 空串也要写：用户点「恢复默认」之后，引擎侧不该继续用旧的自定义文案。
    o.initPrompt?.let { config.initPrompt = it }
    o.summaryPrompt?.let { config.summaryPrompt = it }
    o.compactPromptHead?.let { config.compactPromptHead = it }
    o.autoCompact?.let { config.autoCompact = it }
    // 界面用的是百分比整数，引擎用的是倍率；在这里换算，别把两种口径泄进引擎。
    o.autoCompactPercent?.let { config.autoCompactRatio = (it.coerceIn(50, 100)) / 100.0 }
    o.webSearchEnabled?.let { config.webSearchEnabled = it }
    o.webSearchProvider?.let { if (it.isNotBlank()) config.webSearchProvider = it }
    o.webSearchMaxResults?.let { if (it > 0) config.webSearchMaxResults = it }
    o.webTimeoutSec?.let { if (it > 0) config.webTimeoutMs = it * 1000 }
    o.webSearchApiKey?.let { if (it.isNotBlank()) config.webSearchApiKey = it }
    o.webSearchBaseUrl?.let { config.webSearchBaseUrl = it }
    // 空串也要写：用户在设置里清掉地址/选项之后，引擎侧不该继续用旧值。
    o.webSearchServiceConfig?.let { config.webSearchServiceConfig = it }
    o.rootExecutionEnabled?.let { config.rootExecutionEnabled = it }
    o.shizukuExecutionEnabled?.let { config.shizukuExecutionEnabled = it }
    o.forcedKeepAliveEnabled?.let { config.forcedKeepAliveEnabled = it }
    o.maxConcurrentSubagents?.let { config.maxConcurrentSubagents = it.coerceIn(1, 8) }
    o.roleCard?.let { config.roleCard = it }
}

internal fun readEngineSettings(store: ApiSettingsStore): EngineOverrides? =
    runCatching { store.load() }.getOrNull()?.let { config ->
        EngineOverrides(
            permissionMode = PermissionModePolicy.normalize(config.permissionMode),
            effort = config.effort,
            contextWindow = config.contextWindowTokens,
            projectDirectory = config.projectDirectory,
            customSystemPrompt = config.customSystemPrompt,
            initPrompt = config.initPrompt,
            summaryPrompt = config.summaryPrompt,
            compactPromptHead = config.compactPromptHead,
            visionEnabled = config.visionEnabled,
            autoCompact = config.autoCompact,
            autoCompactPercent = kotlin.math.round(config.autoCompactRatio * 100.0).toInt().coerceIn(50, 100),
            webSearchEnabled = config.webSearchEnabled,
            webSearchProvider = config.webSearchProvider,
            webSearchMaxResults = config.webSearchMaxResults,
            webTimeoutSec = config.webTimeoutMs / 1000,
            webSearchApiKey = config.webSearchApiKey,
            webSearchBaseUrl = config.webSearchBaseUrl,
            webSearchServiceConfig = config.webSearchServiceConfig,
            rootExecutionEnabled = config.rootExecutionEnabled,
            shizukuExecutionEnabled = config.shizukuExecutionEnabled,
            forcedKeepAliveEnabled = config.forcedKeepAliveEnabled,
            maxConcurrentSubagents = config.maxConcurrentSubagents.coerceIn(1, 8),
        )
    }

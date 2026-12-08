package com.zhizhu.zhicode.pi

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.termux.app.zhicode.core.PermissionModePolicy
import com.termux.app.zhicode.core.PlanApprovalGate
import com.termux.app.zhicode.model.PlanWorkflowState
import com.termux.app.zhicode.model.SessionConfig
import com.termux.app.zhicode.model.ToolCall
import com.termux.app.zhicode.model.ToolExecutionResult
import com.termux.app.zhicode.storage.SessionStore
import com.zhizhu.zhicode.ContainerPaths
import com.zhizhu.zhicode.ProotCommand
import com.zhizhu.zhicode.bridge.AndroidHostBridge
import com.zhizhu.zhicode.compose.BuildConfig
import com.zhizhu.zhicode.compose.engine.ToolText
import com.zhizhu.zhicode.compose.model.ChatImage
import com.zhizhu.zhicode.compose.model.SubagentActivity
import com.zhizhu.zhicode.compose.model.SubagentView
import com.zhizhu.zhicode.compose.model.ContextStats
import com.zhizhu.zhicode.compose.model.countDiffLines
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

internal data class PiSlashCommandMeta(
    val name: String,
    val description: String = "",
    val source: String = "",
)

/** 通过 PRoot 启动与驱动 Pi coding agent (`pi --mode rpc`)，并把流式事件、工具卡片与权限确认适配给界面。 */
internal data class PiSessionHistory(
    val contextTokens: Int = 0,
    val providerId: String = "",
    val modelId: String = "",
    val thinkingLevel: String = "",
    val sessionFile: String = "",
    val statsSeed: PiSessionStatsSeed = PiSessionStatsSeed(),
) {
    val contextStats: ContextStats
        get() = statsSeed.toContextStats()

    fun withTtft(sumMs: Long, count: Int): PiSessionHistory = copy(
        statsSeed = statsSeed.copy(
            ttftSumMs = sumMs.coerceAtLeast(0L),
            ttftCount = count.coerceAtLeast(0),
        ),
    )
}

internal class PiRpcBackend(
    context: Context,
    private val sink: Sink,
) {
    interface Sink {
        fun onSessionStarted(model: String)
        fun onTurnStepStart() {}
        fun onAssistantStepStart() {}
        fun onThinkingStart(contentIndex: Int) {}
        fun onThinkingDelta(delta: String)
        fun onThinkingBlockDelta(contentIndex: Int, delta: String) { onThinkingDelta(delta) }
        fun onThinkingEnd(contentIndex: Int, content: String, elapsedMs: Long, redacted: Boolean) {}
        fun onTextStart(contentIndex: Int) {}
        fun onTextDelta(delta: String)
        fun onTextBlockDelta(contentIndex: Int, delta: String) { onTextDelta(delta) }
        fun onTextEnd(contentIndex: Int, content: String) {}
        fun onToolCallPrepare(contentIndex: Int, toolId: String, toolName: String) {}
        fun onToolCallPrepared(contentIndex: Int, call: ToolCall) {}
        fun onToolBatchStarted(toolIds: List<String>) {}
        fun onToolUse(call: ToolCall)
        fun onToolProgress(toolId: String, chunk: String, isError: Boolean, elapsedMs: Long)
        fun onToolProgress(toolId: String, chunk: String, isError: Boolean, elapsedMs: Long, replaceSnapshot: Boolean) {
            onToolProgress(toolId, chunk, isError, elapsedMs)
        }
        fun onToolResult(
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
        fun onToolBatchCompleted(toolIds: List<String>) {}
        fun onPermissionRequest(requestId: String, toolName: String, summary: String, highRisk: Boolean)
        fun onHostPermissionClosed(requestId: String)
        fun onQuestionRequest(requestId: String, questionsJson: String) {}
        fun onPlanApprovalRequest(requestId: String, body: String, revision: Int, path: String) {}
        fun onPlanWorkflowSynced(state: PlanWorkflowState) {}
        fun onAutoCompactionCompleted(summary: String, tokensBefore: Int, tokensAfter: Int) {}
        fun onResponseRetry(status: String)
        fun onUsage(inputTokens: Long, outputTokens: Long)
        fun onContextStats(stats: ContextStats) {}
        fun onStatus(status: String)
        fun onTurnComplete(stopReason: String, elapsedMs: Long = -1L, inputTokens: Long = 0L, outputTokens: Long = 0L)
        fun onError(message: String, error: Throwable?)
        fun onCommandsChanged(commands: List<PiSlashCommandMeta>) {}
        fun onSubagentUpdate(sessionId: String, activity: SubagentActivity) {}
        fun onSubagentView(sessionId: String, view: SubagentView) {}
    }

    private val appContext = context.applicationContext
    private val hostBridge by lazy { AndroidHostBridge(appContext) }
    private val hostToolCalls = PiHostToolCalls()
    private var hostTurn = 0L
    private val cmdSeq = AtomicLong(0L)
    private val busyFlag = AtomicBoolean(false)
    private val shutdownFlag = AtomicBoolean(false)

    private val ioExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "pi-rpc-io").apply { isDaemon = true }
    }
    private val storeWriteExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "pi-store-io").apply { isDaemon = true }
    }
    private val hostToolExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "pi-host-tool").apply { isDaemon = true }
    }

    private val pendingRpcResponses = PiRpcResponses()
    private val pendingUiInputs = ConcurrentHashMap<String, Process>()
    private data class CachedHistory(val size: Long, val modifiedAt: Long, val history: PiSessionHistory)
    private val historyCache = object : LinkedHashMap<String, CachedHistory>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedHistory>): Boolean = size > 8
    }
    private val rpcTimeouts = Handler(Looper.getMainLooper())
    private val activeTools = ConcurrentHashMap<String, ToolCall>()
    private val subagentOwners = ConcurrentHashMap<String, Pair<SessionStore, SubagentActivity>>()
    private val earlySubagentUpdates = ConcurrentHashMap<String, SubagentActivity>()
    private val subagentPersistedAt = ConcurrentHashMap<String, Long>()
    private val activeToolStartMs = ConcurrentHashMap<String, Long>()
    private val thinkingStartMsByIndex = ConcurrentHashMap<Int, Long>()
    private val finishedThinkingElapsedByIndex = ConcurrentHashMap<Int, Long>()
    private val streamedIndicesInStep = HashSet<Int>()
    private val stderrTail = ArrayDeque<String>(STDERR_TAIL_LIMIT)

    private val processLock = Any()
    private val stdinLock = Any()

    @Volatile
    private var process: Process? = null

    @Volatile
    private var stdinStream: OutputStream? = null

    @Volatile
    private var currentConfig: SessionConfig = SessionConfig()

    @Volatile
    private var activeProcessEnvKey: String = ""

    @Volatile
    private var activeProviderKey: String = PiConfigSync.PROVIDER_ID

    @Volatile
    private var activeModelId: String = ""

    @Volatile
    private var appliedProviderKey: String = ""

    @Volatile
    private var appliedModelId: String = ""

    @Volatile
    private var appliedThinkingLevel: String = ""

    @Volatile
    private var needsRestartForEnvChange: Boolean = false

    @Volatile
    private var sessionStore: SessionStore? = null

    @Volatile
    // Pi 进程启动时用 --session 直接打开的会话，只在紧随其后的恢复里抵一次 switch_session。
    private var launchedSessionFile: String = ""
    private var piSessionFile: String = ""

    @Volatile
    private var lastMeasuredContextTokens: Long = -1L

    private val modelOutcome = PiModelOutcome()

    @Volatile
    private var turnStartedAtElapsedMs: Long = 0L
    private var turnInputTokens = 0L
    private var turnOutputTokens = 0L

    @Volatile
    private var lastAssistantDurationMs: Long = -1L

    private val statsAccumulator = PiContextStatsAccumulator()

    @Volatile
    private var lastStatsEmitElapsedMs: Long = 0L

    fun isBusy(): Boolean = busyFlag.get()

    fun isProcessAlive(): Boolean = process?.isAlive == true

    fun sessionId(): String? = sessionStore?.sessionId

    fun hasMeasuredContextUsage(): Boolean = lastMeasuredContextTokens > 0L

    fun estimateContextTokens(): Int = if (lastMeasuredContextTokens > 0L) lastMeasuredContextTokens.toInt() else 0

    fun contextStats(): ContextStats = statsAccumulator.snapshot()

    fun sessionHistory(sessionId: String): PiSessionHistory {
        val base = selectStoredSessionHistory(SessionStore.loadPiSessionFiles(sessionId))
        val ttft = SessionStore.loadTurnTtftStats(sessionId)
        return base.withTtft(sumMs = ttft[0], count = ttft[1].toInt())
    }

    fun contextPercent(): Int {
        val window = maxOf(1, currentConfig.contextWindowTokens)
        val used = estimateContextTokens()
        return if (used <= 0) 0 else ((used * 100L) / window).toInt().coerceIn(0, 100)
    }

    fun planWorkflowState(): PlanWorkflowState = currentConfig.planWorkflowState

    private fun updateCurrentConfig(config: SessionConfig): SessionConfig {
        val prev = currentConfig
        val next = config.copy()
        next.permissionMode = PermissionModePolicy.normalize(next.permissionMode)
        val prevPlan = prev.planWorkflowState
        if (prevPlan != null && (prevPlan.isPlanning || prevPlan.isAwaitingApproval)) {
            next.planWorkflowState = prevPlan.copy()
        }
        currentConfig = next
        return next
    }

    fun configure(config: SessionConfig) {
        val prev = currentConfig
        val next = updateCurrentConfig(config)
        val synced = PiConfigSync.syncToContainer(appContext, next)
        val envKey = processRestartKey(next, synced)
        val alive = process?.isAlive == true
        val providerOrModelChanged = synced.providerId != activeProviderKey || synced.modelId != activeModelId
        activeProviderKey = synced.providerId
        activeModelId = synced.modelId
        if (alive && envKey != activeProcessEnvKey) {
            if (!busyFlag.get()) {
                needsRestartForEnvChange = false
                ioExecutor.execute { stopProcessQuietly() }
            } else {
                needsRestartForEnvChange = true
            }
            return
        }
        if (alive) {
            ioExecutor.execute {
                if (process?.isAlive == true && !busyFlag.get() && (needsRestartForEnvChange || activeProcessEnvKey != envKey)) {
                    stopProcessQuietly()
                    return@execute
                }
                if (synced.modelId.isNotEmpty() && (appliedProviderKey != synced.providerId || appliedModelId != synced.modelId || providerOrModelChanged || prev.model != next.model)) {
                    val ok = runCatching {
                        applyModelAndThinkingLocked(synced.providerId, synced.modelId, synced.thinkingLevel, throwOnFailure = false)
                    }.getOrDefault(false)
                    if (!ok && !busyFlag.get()) {
                        stopProcessQuietly()
                        return@execute
                    }
                } else if (appliedThinkingLevel != synced.thinkingLevel || prev.effort != next.effort) {
                    runCatching {
                        val thinkResp = sendCommandBlocking(
                            JSONObject()
                                .put("type", "set_thinking_level")
                                .put("level", synced.thinkingLevel),
                            CMD_TIMEOUT_MS,
                        )
                        if (thinkResp.optBoolean("success", false)) {
                            appliedThinkingLevel = synced.thinkingLevel
                        }
                    }
                }
                if (prev.autoCompact != next.autoCompact) {
                    runCatching {
                        sendCommandAsync(
                            JSONObject()
                                .put("type", "set_auto_compaction")
                                .put("enabled", next.autoCompact),
                        )
                    }
                }
            }
        }
    }

    fun sendPrompt(prompt: String, extraContent: JSONArray?, turnConfig: SessionConfig, chatItemId: String = "") {
        val config = updateCurrentConfig(turnConfig)
        val images = extractPromptImages(extraContent, config.visionEnabled)
        if (prompt.isBlank() && images.isEmpty()) {
            sink.onError("请输入消息或附加图片", null)
            return
        }
        if (config.model.isBlank()) {
            sink.onError("请先在设置中配置模型名称", null)
            return
        }
        if (config.baseUrl.isBlank()) {
            sink.onError("请先在设置中配置 API 地址", null)
            return
        }

        modelOutcome.reset()
        lastAssistantDurationMs = -1L
        turnInputTokens = 0L
        turnOutputTokens = 0L
        turnStartedAtElapsedMs = android.os.SystemClock.elapsedRealtime()
        clearPendingAssistant()
        val turn = synchronized(hostToolCalls) { ++hostTurn }
        busyFlag.set(true)
        sink.onSessionStarted(config.model)

        ioExecutor.execute {
            try {
                if (synchronized(hostToolCalls) { hostTurn != turn }) return@execute
                awaitStoreWrites()
                val store = ensureSessionStore(config)
                val input = PiTurnInput.prepare(prompt, extraContent, store.loadQuietMessages(), config.visionEnabled)
                if (!input.includesQuietContext) persistOnStore { s -> recordUserMessage(s, prompt, images, chatItemId) }
                val synced = PiConfigSync.syncToContainer(appContext, config)
                activeProviderKey = synced.providerId
                activeModelId = synced.modelId
                val cancelledProcess = hostToolCalls.cancelledProcess
                if (process?.isAlive == true && (process === cancelledProcess || needsRestartForEnvChange ||
                        activeProcessEnvKey != processRestartKey(config, synced))
                ) {
                    stopProcessQuietly()
                }
                ensureProcessStarted(config = config, prepared = synced)
                if (appliedProviderKey != synced.providerId || appliedModelId != synced.modelId || appliedThinkingLevel != synced.thinkingLevel) {
                    val ok = runCatching {
                        applyModelAndThinkingLocked(synced.providerId, synced.modelId, synced.thinkingLevel, throwOnFailure = false)
                    }.getOrDefault(false)
                    if (!ok) {
                        stopProcessQuietly()
                        ensureProcessStarted(config = config, prepared = synced)
                        applyModelAndThinkingLocked(synced.providerId, synced.modelId, synced.thinkingLevel, throwOnFailure = true)
                    }
                }

                synchronized(hostToolCalls) {
                    if (hostTurn != turn) return@execute
                    hostToolCalls.beginTurn()
                }
                val resp = sendCommandBlocking(input.toCommand(), CMD_TIMEOUT_MS) { reply ->
                    if (input.includesQuietContext && reply.optBoolean("success") &&
                        reply.optJSONObject("data")?.optString("disposition") == "started"
                    ) {
                        persistOnStore { s -> recordUserMessage(s, prompt, images, chatItemId, SessionStore.QUIET_CONTEXT_TURN) }
                    }
                }
                if (!resp.optBoolean("success", false)) {
                    hostToolCalls.endTurn()
                    busyFlag.set(false)
                    sink.onError(resp.optString("error", "Pi 未接受请求"), null)
                    return@execute
                }
                val disposition = resp.optJSONObject("data")?.optString("disposition", "") ?: ""
                if (disposition == "handled") {
                    hostToolCalls.endTurn()
                    busyFlag.set(false)
                    sink.onTurnComplete("end_turn")
                }
            } catch (t: Throwable) {
                hostToolCalls.endTurn()
                busyFlag.set(false)
                sink.onError("启动或调用 Pi 失败：${t.message ?: t.javaClass.simpleName}", t)
            }
        }
    }

    fun recordQuietMessage(prompt: String, images: JSONArray, config: SessionConfig, chatItemId: String): String =
        ioExecutor.submit<String> {
            val store = ensureSessionStore(config)
            val content = JSONArray().put(JSONObject().put("type", "text").put("text", prompt))
            for (index in 0 until images.length()) content.put(images.getJSONObject(index))
            store.appendQuietMessage(content, chatItemId)
            store.sessionId
        }.get()

    fun cancel(waitForTurnEnd: Boolean = false) {
        cancelHostTools()
        cancelPendingUiInputs()
        val awaitingSettlement = waitForTurnEnd && synchronized(hostToolCalls) {
            process?.isAlive == true && hostToolCalls.cancelledProcess === process
        }
        if (!awaitingSettlement) {
            turnStartedAtElapsedMs = 0L
            lastAssistantDurationMs = -1L
            busyFlag.set(false)
        }
        activeToolStartMs.clear()
        thinkingStartMsByIndex.clear()
        finishedThinkingElapsedByIndex.clear()
        statsAccumulator.onCancel()
        sink.onContextStats(statsAccumulator.snapshot())
        if (process?.isAlive != true) return
        ioExecutor.execute {
            if (process?.isAlive != true) return@execute
            runCatching {
                sendCommandAsync(JSONObject().put("type", "clear_queue"))
                sendCommandAsync(JSONObject().put("type", "abort"))
            }
        }
    }

    fun resetConversation() {
        cancelHostTools()
        cancelPendingUiInputs()
        busyFlag.set(false)
        ioExecutor.submit {
            if (process?.isAlive == true) {
                runCatching { sendCommandBlocking(JSONObject().put("type", "clear_queue"), CMD_TIMEOUT_MS) }
                runCatching { sendCommandBlocking(JSONObject().put("type", "abort"), CMD_TIMEOUT_MS) }
                val reset = runCatching {
                    sendCommandBlocking(JSONObject().put("type", "new_session"), CMD_TIMEOUT_MS)
                        .optBoolean("success", false)
                }.getOrDefault(false)
                if (!reset) stopProcessQuietly()
            }
            awaitStoreWrites()
            sessionStore?.flush()
            sessionStore = null
            piSessionFile = ""
            lastMeasuredContextTokens = -1L
            lastStatsEmitElapsedMs = 0L
            statsAccumulator.reset()
            sink.onContextStats(statsAccumulator.snapshot())
            activeTools.clear()
            thinkingStartMsByIndex.clear()
            finishedThinkingElapsedByIndex.clear()
            clearPendingAssistant()
        }.get()
    }

    fun saveSessionModel(sessionId: String, config: SessionConfig) {
        ioExecutor.submit {
            val store = sessionStore?.takeIf { it.sessionId == sessionId } ?: SessionStore.resume(sessionId)
            store.appendProfileBinding(config)
            check(store.flush()) { "会话模型配置写入失败" }
        }.get()
    }

    fun forkBeforeMessage(sessionId: String, chatItemId: String, config: SessionConfig): String =
        ioExecutor.submit<String> {
            awaitStoreWrites()
            val original = checkNotNull(sessionStore?.takeIf { it.sessionId == sessionId }) { "原会话已切换" }
            check(!isBusy() && original.flush()) { "原会话尚未保存" }
            val anchor = SessionStore.findForkAnchor(sessionId, chatItemId)
            val synced = PiConfigSync.syncToContainer(appContext, config)
            ensureProcessStarted(config = config, prepared = synced)
            val messages = sendCommandBlocking(JSONObject().put("type", "get_fork_messages"), CMD_TIMEOUT_MS)
                .optJSONObject("data")?.optJSONArray("messages") ?: error("Pi 无法读取历史消息")
            val entryId = findPiForkEntry(messages, anchor.prompts(), anchor.promptIndex())
                ?: error("本地记录与 Pi 历史无法对应，请重新打开会话后再试")
            val fork = SessionStore.forkBefore(sessionId, anchor.sequence())
            try {
                val reply = sendCommandBlocking(
                    JSONObject().put("type", "fork").put("entryId", entryId), CMD_TIMEOUT_MS,
                )
                check(reply.optBoolean("success", false) && reply.optJSONObject("data")?.optBoolean("cancelled") == false) {
                    reply.optString("error", "Pi 未能创建分支")
                }
                val state = sendCommandBlocking(JSONObject().put("type", "get_state"), CMD_TIMEOUT_MS)
                val file = state.optJSONObject("data")?.optString("sessionFile").orEmpty()
                check(file.isNotBlank() && file != piSessionFile) { "Pi 未返回独立的分支文件" }
                applyModelAndThinkingLocked(synced.providerId, synced.modelId, synced.thinkingLevel)
                fork.appendProfileBinding(config)
                fork.appendEvent("pi_session", JSONObject().put("session_file", file))
                check(fork.flush()) { "分支会话保存失败" }
                sessionStore = fork
                piSessionFile = file
                val hostForkFile = File(ContainerPaths.guestToHost(file).absolutePath)
                val forkHistory = readCachedSessionHistory(hostForkFile)
                val forkTtft = SessionStore.loadTurnTtftStats(fork.sessionId)
                statsAccumulator.loadSeed(
                    forkHistory.statsSeed.copy(ttftSumMs = forkTtft[0], ttftCount = forkTtft[1].toInt()),
                )
                lastMeasuredContextTokens = if (forkHistory.contextTokens > 0) forkHistory.contextTokens.toLong() else -1L
                sink.onContextStats(statsAccumulator.snapshot())
                fork.sessionId
            } catch (failure: Exception) {
                runCatching { stopProcessQuietly() }
                SessionStore.deleteSession(fork.sessionId)
                throw failure
            }
        }.get()

    fun resumeConversation(sessionId: String, restoredConfig: SessionConfig, preparedHistory: PiSessionHistory? = null) {
        cancel()
        awaitStoreWrites()
        sessionStore?.flush()
        sessionStore = SessionStore.resume(sessionId)
        val history = preparedHistory ?: sessionHistory(sessionId)
        val targetFile = history.sessionFile
        piSessionFile = targetFile
        val hostFile = if (targetFile.isNotEmpty()) File(ContainerPaths.guestToHost(targetFile).absolutePath) else null
        val fileEstimated = history.contextTokens
        lastMeasuredContextTokens = if (fileEstimated > 0) fileEstimated.toLong() else -1L
        statsAccumulator.loadSeed(history.statsSeed)
        lastStatsEmitElapsedMs = 0L
        sink.onContextStats(statsAccumulator.snapshot())
        val config = updateCurrentConfig(restoredConfig)
        val synced = PiConfigSync.syncToContainer(appContext, config)
        if (process?.isAlive == true && (needsRestartForEnvChange || activeProcessEnvKey != processRestartKey(config, synced))) {
            stopProcessQuietly()
        }
        if (hostFile != null && hostFile.isFile) {
            ensureProcessStarted(launchSessionFile = targetFile, recordInitialSessionFile = false, config = config, prepared = synced)
            if (launchedSessionFile == targetFile) {
                launchedSessionFile = ""
            } else {
                val resp = sendCommandBlocking(
                    JSONObject().put("type", "switch_session").put("sessionPath", targetFile),
                    CMD_TIMEOUT_MS,
                )
                if (!resp.optBoolean("success", false)) {
                    throw IllegalStateException(resp.optString("error", "恢复 Pi 会话失败"))
                }
            }
            piSessionFile = targetFile
            applyModelAndThinkingLocked(synced.providerId, synced.modelId, synced.thinkingLevel, throwOnFailure = true)
            val statsResp = runCatching {
                sendCommandBlocking(JSONObject().put("type", "get_session_stats"), CMD_TIMEOUT_MS)
            }.getOrNull()
            val contextUsage = statsResp?.optJSONObject("data")?.optJSONObject("contextUsage")
            if (contextUsage != null && !contextUsage.isNull("tokens")) {
                val statsTokens = contextUsage.optLong("tokens", -1L)
                if (statsTokens > 0L) {
                    lastMeasuredContextTokens = statsTokens
                }
            }
        } else if (process?.isAlive == true) {
            runCatching { sendCommandBlocking(JSONObject().put("type", "new_session"), CMD_TIMEOUT_MS) }
            runCatching { applyModelAndThinkingLocked(synced.providerId, synced.modelId, synced.thinkingLevel, throwOnFailure = false) }
        }
    }

    private fun applyModelAndThinkingLocked(
        providerId: String,
        modelId: String,
        thinkingLevel: String,
        throwOnFailure: Boolean = true,
    ): Boolean {
        if (modelId.isNotEmpty()) {
            val modelResp = sendCommandBlocking(
                JSONObject()
                    .put("type", "set_model")
                    .put("provider", providerId)
                    .put("modelId", modelId),
                CMD_TIMEOUT_MS,
            )
            if (!modelResp.optBoolean("success", false)) {
                val err = modelResp.optString("error", "未知错误")
                if (throwOnFailure) {
                    throw IllegalStateException("切换模型失败（$providerId/$modelId）：$err")
                }
                return false
            }
            appliedProviderKey = providerId
            appliedModelId = modelId
        }
        if (thinkingLevel.isNotEmpty()) {
            val thinkResp = sendCommandBlocking(
                JSONObject()
                    .put("type", "set_thinking_level")
                    .put("level", thinkingLevel),
                CMD_TIMEOUT_MS,
            )
            if (thinkResp.optBoolean("success", false)) {
                appliedThinkingLevel = thinkingLevel
            }
        }
        return true
    }

    fun respondPermission(requestId: String, allow: Boolean): Boolean {
        if (requestId.startsWith("pi-host-")) return hostToolCalls.respond(requestId, allow)
        if (requestId.isBlank() || process?.isAlive != true) return false
        ioExecutor.execute {
            runCatching {
                sendRawJson(
                    JSONObject()
                        .put("type", "extension_ui_response")
                        .put("id", requestId)
                        .put("confirmed", allow),
                )
            }
        }
        return true
    }

    fun respondQuestion(requestId: String, answers: JSONObject, cancelled: Boolean = false): Boolean {
        val source = pendingUiInputs.remove(requestId) ?: return false
        if (process !== source || process?.isAlive != true) return false
        ioExecutor.execute {
            runCatching {
                val reply = JSONObject().put("type", "extension_ui_response").put("id", requestId)
                if (cancelled) {
                    reply.put("cancelled", true)
                } else {
                    reply.put("value", JSONObject().put("answers", answers).toString())
                }
                sendRawJson(reply)
            }
        }
        return true
    }

    fun respondPlanApproval(requestId: String, decision: PlanApprovalGate.Decision, feedback: String): Boolean {
        val source = pendingUiInputs.remove(requestId) ?: return false
        if (process !== source || process?.isAlive != true) return false
        val decisionWire = when (decision) {
            PlanApprovalGate.Decision.APPROVE -> "approve"
            PlanApprovalGate.Decision.KEEP_PLANNING -> "keep_planning"
            PlanApprovalGate.Decision.CANCEL -> "cancel"
        }
        ioExecutor.execute {
            runCatching {
                val payload = JSONObject()
                    .put("decision", decisionWire)
                    .put("feedback", feedback)
                sendRawJson(
                    JSONObject()
                        .put("type", "extension_ui_response")
                        .put("id", requestId)
                        .put("value", payload.toString()),
                )
            }
        }
        return true
    }

    private fun cancelPendingUiInputs() {
        if (pendingUiInputs.isEmpty()) return
        val ids = pendingUiInputs.keys.toList()
        pendingUiInputs.clear()
        if (process?.isAlive != true) return
        ioExecutor.execute {
            for (id in ids) {
                runCatching {
                    sendRawJson(JSONObject().put("type", "extension_ui_response").put("id", id).put("cancelled", true))
                }
            }
        }
    }

    fun isHostPermissionPending(requestId: String): Boolean = hostToolCalls.isAwaitingApproval(requestId)

    fun cancelHostTools() {
        synchronized(hostToolCalls) {
            ++hostTurn
            hostToolCalls.cancelTurn(process)
        }
    }

    fun compactContext(instructions: String): String {
        check(!isBusy()) { "任务正在运行，完成后再压缩上下文" }
        ensureProcessStarted()
        val cmd = JSONObject().put("type", "compact")
        if (instructions.isNotBlank()) cmd.put("customInstructions", instructions)
        val resp = sendCommandBlocking(cmd, COMPACT_TIMEOUT_MS)
        if (!resp.optBoolean("success", false)) {
            throw IllegalStateException(resp.optString("error", "上下文压缩失败"))
        }
        val data = resp.optJSONObject("data") ?: JSONObject()
        val summary = data.optString("summary", "已完成上下文压缩")
        val after = data.optInt("estimatedTokensAfter", -1)
        val before = data.optInt("tokensBefore", -1)
        if (after > 0) lastMeasuredContextTokens = after.toLong()
        persistOnStore { store ->
            store.appendCompaction(summary, 0, 0, before, after, "manual", currentConfig.model)
            store.flush()
        }
        syncCompositionAfterCompaction(summary)
        sink.onContextStats(statsAccumulator.snapshot())
        return summary
    }

    fun mcpStatusReport(projectPath: String = currentConfig.projectDirectory): PiMcpRuntime.ListReport =
        PiMcpRuntime(appContext).listServers(projectPath)

    fun enterPlanModeFromUi(): ToolExecutionResult {
        val next = currentConfig.copy()
        val state = next.planWorkflowState ?: PlanWorkflowState.idle()
        if (!state.isPlanning && !state.isAwaitingApproval) {
            next.permissionModeBeforePlan = PermissionModePolicy.normalize(next.permissionMode)
            next.planWorkflowState = PlanWorkflowState.planning(next.permissionModeBeforePlan)
            currentConfig = next
            runCatching { PiConfigSync.syncRuntimeStateOnly(next) }
            sink.onPlanWorkflowSynced(next.planWorkflowState)
        }
        return ToolExecutionResult.ok("已进入只读计划模式")
    }

    fun cancelPlanModeFromUi(feedback: String): ToolExecutionResult {
        val next = currentConfig.copy()
        val state = next.planWorkflowState
        if (state != null) {
            next.permissionMode = PermissionModePolicy.normalize(
                state.previousPermissionMode ?: next.permissionModeBeforePlan,
            )
            if (state.isActive) {
                next.planWorkflowState = state.cancelled(feedback)
            }
            currentConfig = next
            runCatching { PiConfigSync.syncRuntimeStateOnly(next) }
            next.planWorkflowState?.let { sink.onPlanWorkflowSynced(it) }
        }
        val reason = feedback.trim()
        return ToolExecutionResult.ok(if (reason.isEmpty()) "已退出计划模式" else "已退出计划模式：$reason")
    }

    fun shutdown() {
        shutdownFlag.set(true)
        cancelHostTools()
        cancelPendingUiInputs()
        stopProcessQuietly()
        PiBridgeRegistry.coordinator.stopAll()
        awaitStoreWrites()
        runCatching { sessionStore?.flush() }
        storeWriteExecutor.shutdownNow()
        ioExecutor.shutdownNow()
        hostToolExecutor.shutdownNow()
    }

    fun prewarm(config: SessionConfig) {
        if (shutdownFlag.get() || busyFlag.get() || isProcessAlive()) return
        ioExecutor.submit {
            if (shutdownFlag.get() || busyFlag.get() || isProcessAlive()) return@submit
            try {
                ensureProcessStarted(
                    recordInitialSessionFile = piSessionFile.isNotBlank(),
                    config = config,
                )
            } catch (error: Exception) {
                stopProcessQuietly()
                throw error
            }
        }.get()
    }

    // ------------------------------------------------------------------ 进程管理与协议解析

    private fun ensureProcessStarted(
        launchSessionFile: String = "",
        recordInitialSessionFile: Boolean = true,
        config: SessionConfig = currentConfig,
        prepared: PiConfigSync.SyncedConfig? = null,
    ) {
        synchronized(processLock) {
            check(!shutdownFlag.get()) { "Pi 已关闭" }
            val current = process
            if (current != null && current.isAlive) return

            val synced = prepared ?: PiConfigSync.syncToContainer(appContext, config)

            val proot = ProotCommand.prootBinary(appContext)
            val loader = ProotCommand.loaderBinary(appContext)
            val rootfs = ContainerPaths.rootfsDir()
            if (!(proot.isFile && loader.isFile && File(rootfs, "bin/bash").exists())) {
                throw IllegalStateException("Ubuntu 24.04 运行时尚未初始化，请先完成云端下载与安装")
            }

            val guestCwd = ContainerPaths.hostToGuest(config.projectDirectory)
            // --session 打不开目标会话（比如会话记录的工作目录已不存在）时，退回空会话启动再切换。
            val sessionFile = runCatching { startPiProcess(config, synced, guestCwd, launchSessionFile) }.getOrElse { error ->
                if (launchSessionFile.isEmpty()) throw error
                startPiProcess(config, synced, guestCwd, "")
            }
            launchedSessionFile = launchSessionFile.takeIf { it == sessionFile }.orEmpty()
            if (recordInitialSessionFile) {
                val existing = resolveSessionHistoryForRestart()
                val existingFile = existing.sessionFile
                if (existingFile.isNotEmpty()) {
                    val switchResp = sendCommandBlocking(
                        JSONObject().put("type", "switch_session").put("sessionPath", existingFile),
                        CMD_TIMEOUT_MS,
                    )
                    if (!switchResp.optBoolean("success", false)) {
                        stopProcessQuietly()
                        throw IllegalStateException(switchResp.optString("error", "恢复 Pi 会话上下文失败"))
                    }
                    piSessionFile = existingFile
                    // switch_session 会恢复历史文件中的 model_change，必须在恢复后重新强制切到当前选中模型。
                    applyModelAndThinkingLocked(synced.providerId, synced.modelId, synced.thinkingLevel, throwOnFailure = true)
                    val estimated = existing.contextTokens
                    if (estimated > 0 && lastMeasuredContextTokens <= 0L) {
                        lastMeasuredContextTokens = estimated.toLong()
                    }
                    if (!statsAccumulator.hasSessionActivity()) {
                        val ttft = sessionStore?.sessionId?.let(SessionStore::loadTurnTtftStats)
                        val seed = if (ttft != null) {
                            existing.statsSeed.copy(ttftSumMs = ttft[0], ttftCount = ttft[1].toInt())
                        } else {
                            existing.statsSeed
                        }
                        statsAccumulator.loadSeed(seed)
                        sink.onContextStats(statsAccumulator.snapshot())
                    }
                } else if (sessionFile.isNotEmpty()) {
                    recordPiSessionFile(sessionFile, sessionStore)
                }
            }
        }
        refreshCommandsAsync()
    }

    /** 启动 Pi 进程并等 get_state，返回 Pi 当前打开的会话文件。 */
    private fun startPiProcess(
        config: SessionConfig,
        synced: PiConfigSync.SyncedConfig,
        guestCwd: String,
        launchSessionFile: String,
    ): String {
        val command = buildList {
            addAll(listOf("pi", "--mode", "rpc", "--session-dir", synced.sessionDirGuestPath))
            if (launchSessionFile.isNotEmpty()) addAll(listOf("--session", launchSessionFile))
            addAll(
                listOf(
                    "-e", PiBridgeFiles.bridgeExtensionGuestPath(),
                    "--provider", synced.providerId,
                    "--model", synced.modelId.ifEmpty { "default" },
                    "--thinking", synced.thinkingLevel,
                    "--append-system-prompt", synced.appendSystemGuestPath,
                ),
            )
        }
        val args = ProotCommand.buildArgs(appContext, guestCwd, command, synced.env, false)
        val pb = ProcessBuilder(args)
        pb.directory(ContainerPaths.rootfsDir())
        ProotCommand.applyHostEnv(appContext, pb.environment())

        synchronized(stderrTail) { stderrTail.clear() }
        if (BuildConfig.DEBUG) Log.d("ZhiRuntime", "Pi PRoot starting")
        val started = pb.start()
        process = started
        stdinStream = started.outputStream
        activeProcessEnvKey = processRestartKey(currentConfig, synced)
        needsRestartForEnvChange = false
        activeProviderKey = synced.providerId
        activeModelId = synced.modelId
        appliedProviderKey = synced.providerId
        appliedModelId = synced.modelId
        appliedThinkingLevel = synced.thinkingLevel

        startStdoutThread(started)
        startStderrThread(started)

        val stateResp = try {
            sendCommandBlocking(JSONObject().put("type", "get_state"), STARTUP_TIMEOUT_MS).also {
                check(it.optBoolean("success", false)) { it.optString("error", "Pi 初始化失败") }
            }
        } catch (error: Exception) {
            stopProcessQuietly()
            throw error
        }
        if (BuildConfig.DEBUG) Log.d("ZhiRuntime", "Pi PRoot ready")
        return stateResp.optJSONObject("data")?.optString("sessionFile", "") ?: ""
    }

    private fun refreshCommandsAsync() {
        runCatching {
            sendCommandAsync(JSONObject().put("type", "get_commands")).thenAccept { resp ->
                if (!resp.optBoolean("success", false)) return@thenAccept
                val arr = resp.optJSONObject("data")?.optJSONArray("commands") ?: return@thenAccept
                val list = buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val name = obj.optString("name", "").trim()
                        val source = obj.optString("source", "").trim()
                        if (name.isNotEmpty() && (source == "extension" || source == "prompt" || source == "skill")) {
                            add(
                                PiSlashCommandMeta(
                                    name = name,
                                    description = obj.optString("description", "").trim(),
                                    source = source,
                                ),
                            )
                        }
                    }
                }
                sink.onCommandsChanged(list)
            }
        }
    }

    private fun disconnectSubagents() {
        subagentOwners.values.toList().forEach { (_, activity) ->
            handleSubagentUpdate(if (activity.running) activity.copy(status = "unknown") else activity)
        }
        subagentOwners.clear()
        subagentPersistedAt.clear()
        earlySubagentUpdates.clear()
    }

    private fun stopProcessQuietly() {
        cancelPendingUiInputs()
        synchronized(processLock) {
            val running = process
            process = null
            clearHostProcess(running)
            val out = stdinStream
            stdinStream = null
            activeProcessEnvKey = ""
            appliedProviderKey = ""
            appliedModelId = ""
            appliedThinkingLevel = ""
            needsRestartForEnvChange = false
            runCatching { out?.close() }
            if (running != null && running.isAlive) {
                running.destroy()
                if (!running.waitFor(1500, TimeUnit.MILLISECONDS)) {
                    running.destroyForcibly()
                }
            }
            val err = IllegalStateException("Pi 进程已关闭")
            pendingRpcResponses.failAll(err)
        }
        disconnectSubagents()
    }

    private fun startStdoutThread(proc: Process) {
        Thread({
            try {
                readStrictJsonLines(proc.inputStream) { line ->
                    if (process === proc) handleProtocolLine(line, proc)
                }
            } catch (_: Throwable) {
                // 进程退出或流关闭
            } finally {
                onProcessExited(proc)
            }
        }, "pi-rpc-stdout").apply {
            isDaemon = true
            start()
        }
    }

    private fun startStderrThread(proc: Process) {
        Thread({
            try {
                readStrictJsonLines(proc.errorStream) { line ->
                    synchronized(stderrTail) {
                        if (stderrTail.size >= STDERR_TAIL_LIMIT) stderrTail.removeFirst()
                        stderrTail.addLast(line)
                    }
                }
            } catch (_: Throwable) {
                // ignore
            }
        }, "pi-rpc-stderr").apply {
            isDaemon = true
            start()
        }
    }

    private fun onProcessExited(exited: Process) {
        if (process !== exited) return
        // 清理需要 processLock，先让等待中的请求失败
        val wasBusy = busyFlag.getAndSet(false)
        val tail = synchronized(stderrTail) { stderrTail.joinToString("\n") }
        val err = IllegalStateException(
            if (tail.isNotBlank()) "Pi 进程已退出：\n$tail" else "Pi 进程意外退出",
        )
        pendingRpcResponses.failAll(err)
        synchronized(processLock) {
            if (process !== exited) return
            process = null
            clearHostProcess(exited)
            val out = stdinStream
            stdinStream = null
            activeProcessEnvKey = ""
            appliedProviderKey = ""
            appliedModelId = ""
            appliedThinkingLevel = ""
            needsRestartForEnvChange = false
            runCatching { out?.close() }
        }
        disconnectSubagents()
        if (wasBusy && !shutdownFlag.get()) {
            sink.onError(err.message ?: "Pi 进程意外退出", err)
        }
    }

    private fun clearHostProcess(exited: Process?) {
        synchronized(hostToolCalls) {
            hostToolCalls.settleTurn(exited)
        }
    }

    private fun sendCommandAsync(
        command: JSONObject,
        timeoutMs: Long = CMD_TIMEOUT_MS,
        onResponse: ((JSONObject) -> Unit)? = null,
    ): CompletableFuture<JSONObject> {
        val id = "rpc-${cmdSeq.incrementAndGet()}"
        val payload = JSONObject(command.toString()).put("id", id)
        val future = pendingRpcResponses.register(id)
        val timeout = Runnable {
            future.completeExceptionally(TimeoutException("Pi 请求超时：${command.optString("type")}"))
        }
        rpcTimeouts.postDelayed(timeout, timeoutMs)
        future.whenComplete { _, _ -> rpcTimeouts.removeCallbacks(timeout) }
        val reply = if (onResponse == null) future else future.thenApply { response ->
            onResponse(response)
            response
        }.also { processed ->
            processed.whenComplete { _, _ -> if (processed.isCancelled) future.cancel(false) }
        }
        try {
            sendRawJson(payload)
        } catch (t: Throwable) {
            future.completeExceptionally(t)
        }
        return reply
    }

    private fun sendCommandBlocking(
        command: JSONObject,
        timeoutMs: Long,
        onResponse: ((JSONObject) -> Unit)? = null,
    ): JSONObject {
        return pendingRpcResponses.await(sendCommandAsync(command, timeoutMs, onResponse), timeoutMs)
    }

    private fun sendRawJson(obj: JSONObject) {
        val line = (obj.toString() + "\n").toByteArray(StandardCharsets.UTF_8)
        synchronized(stdinLock) {
            val out = stdinStream ?: throw IllegalStateException("Pi stdin 未就绪")
            out.write(line)
            out.flush()
        }
    }

    private fun handleProtocolLine(line: String, source: Process) {
        if (line.isBlank()) return
        val event = runCatching { JSONObject(line) }.getOrNull() ?: return
        val type = event.optString("type", "")
        if (type == "response") {
            val id = event.optString("id", "")
            if (id.isNotEmpty()) {
                pendingRpcResponses.complete(id, event)
            }
            return
        }

        when (type) {
            "turn_start" -> {
                statsAccumulator.onTurnStart()
                sink.onTurnStepStart()
            }
            "message_start" -> {
                val msg = event.optJSONObject("message")
                if (msg != null) {
                    statsAccumulator.onMessageStart(msg)
                    if (msg.optString("role", "") == "assistant") {
                        streamedIndicesInStep.clear()
                        thinkingStartMsByIndex.clear()
                        finishedThinkingElapsedByIndex.clear()
                        sink.onAssistantStepStart()
                    }
                }
            }
            "message_update" -> handleMessageUpdate(event)
            "message_end" -> handleMessageEnd(event)
            "tool_execution_start" -> handleToolStart(event)
            "tool_execution_update" -> handleToolUpdate(event)
            "tool_execution_end" -> handleToolEnd(event)
            "extension_ui_request" -> handleExtensionUiRequest(event, source)
            "extension_error" -> {
                val errMsg = event.optString("error", "").ifBlank { event.optString("message", "") }
                if (errMsg.isNotBlank()) sink.onStatus("Pi 扩展提示：$errMsg")
            }
            "auto_retry_start" -> {
                statsAccumulator.onAutoRetryStart()
                val attempt = event.optInt("attempt", 1)
                val maxAttempts = event.optInt("maxAttempts", 0)
                sink.onResponseRetry(modelOutcome.retryStarted(attempt, maxAttempts, event.optString("errorMessage", "")))
            }
            "auto_retry_end" -> {
                val finalErr = event.optString("finalError", "").ifBlank { event.optString("error", "") }
                modelOutcome.retryEnded(event.optBoolean("success", false), finalErr)
            }
            "compaction_start" -> sink.onStatus("正在压缩上下文…")
            "compaction_end" -> {
                sink.onStatus("")
                val aborted = event.optBoolean("aborted", false)
                val reason = event.optString("reason", "")
                val result = event.optJSONObject("result")
                val after = result?.optInt("estimatedTokensAfter", -1) ?: -1
                val before = result?.optInt("tokensBefore", -1) ?: -1
                if (after > 0) lastMeasuredContextTokens = after.toLong()
                if (!aborted && result != null) {
                    val summary = result.optString("summary", "")
                    storeWriteExecutor.execute {
                        if (reason != "manual") {
                            sessionStore?.appendCompaction(summary, 0, 0, before, after, reason.ifBlank { "threshold" }, currentConfig.model)
                        }
                        syncCompositionAfterCompaction(summary)
                        sink.onContextStats(statsAccumulator.snapshot())
                    }
                    if (reason != "manual") {
                        sink.onAutoCompactionCompleted(summary, before, after)
                    }
                } else if (!aborted) {
                    val err = event.optString("errorMessage", "").trim()
                    if (err.isNotEmpty()) sink.onStatus("上下文压缩未完成：$err")
                }
            }
            "agent_settled" -> handleAgentSettled(event, source)
        }
    }

    private fun handleMessageUpdate(event: JSONObject) {
        val usage = event.optJSONObject("usage")
        if (usage != null) {
            val totalInput = usage.optLong("input", 0L) +
                usage.optLong("cacheRead", 0L) +
                usage.optLong("cacheWrite", 0L)
            val output = usage.optLong("output", 0L)
            val totalTokens = resolveContextUsageTokens(usage, totalInput, output)
            if (totalTokens > 0L) {
                lastMeasuredContextTokens = maxOf(lastMeasuredContextTokens, totalTokens)
                sink.onUsage(totalInput, output)
            }
        }
        val ttftCaptured = statsAccumulator.onMessageUpdate(event)
        val now = android.os.SystemClock.elapsedRealtime()
        if (ttftCaptured || (now - lastStatsEmitElapsedMs >= STREAM_STATS_EMIT_INTERVAL_MS && statsAccumulator.hasStreamingChars())) {
            lastStatsEmitElapsedMs = now
            sink.onContextStats(statsAccumulator.snapshot())
        }
        val nested = event.optJSONObject("assistantMessageEvent") ?: return
        val contentIndex = nested.optInt("contentIndex", 0)
        when (nested.optString("type", "")) {
            "thinking_start" -> {
                sink.onThinkingStart(contentIndex)
            }
            "thinking_delta" -> {
                val delta = nested.optString("delta", "")
                if (delta.isNotEmpty()) {
                    streamedIndicesInStep.add(contentIndex)
                    thinkingStartMsByIndex.putIfAbsent(contentIndex, android.os.SystemClock.elapsedRealtime())
                    sink.onThinkingBlockDelta(contentIndex, delta)
                }
            }
            "thinking_end" -> {
                val started = thinkingStartMsByIndex.remove(contentIndex)
                val elapsedMs = if (started != null && started > 0L) {
                    maxOf(1L, android.os.SystemClock.elapsedRealtime() - started)
                } else {
                    -1L
                }
                if (elapsedMs > 0L) finishedThinkingElapsedByIndex[contentIndex] = elapsedMs
                val content = nested.optString("content", nested.optString("thinking", ""))
                sink.onThinkingEnd(contentIndex, content, elapsedMs, redacted = false)
            }
            "text_start" -> {
                sink.onTextStart(contentIndex)
            }
            "text_delta" -> {
                val delta = nested.optString("delta", "")
                if (delta.isNotEmpty()) {
                    streamedIndicesInStep.add(contentIndex)
                    sink.onTextBlockDelta(contentIndex, delta)
                }
            }
            "text_end" -> {
                sink.onTextEnd(contentIndex, nested.optString("content", ""))
            }
            "toolcall_start" -> {
                val id = nested.optString("id", "")
                val toolName = nested.optString("toolName", "")
                if (id.isNotEmpty() || toolName.isNotEmpty()) {
                    streamedIndicesInStep.add(contentIndex)
                    sink.onToolCallPrepare(contentIndex, id, toolName)
                }
            }
            "toolcall_end" -> {
                val tc = nested.optJSONObject("toolCall")
                if (tc != null) {
                    val args = tc.optJSONObject("arguments") ?: JSONObject()
                    sink.onToolCallPrepared(
                        contentIndex,
                        ToolCall(tc.optString("id", ""), tc.optString("name", "tool"), args),
                    )
                }
            }
        }
    }

    private fun handleMessageEnd(event: JSONObject) {
        val message = event.optJSONObject("message") ?: return
        val recordedTtft = statsAccumulator.onMessageEnd(message)
        if (recordedTtft != null && recordedTtft >= 0L) {
            persistOnStore { s -> s.appendEvent("turn_ttft", JSONObject().put("ttft_ms", recordedTtft)) }
        }
        lastStatsEmitElapsedMs = android.os.SystemClock.elapsedRealtime()
        sink.onContextStats(statsAccumulator.snapshot())
        if (message.optString("role", "") != "assistant") return
        val stopReason = message.optString("stopReason", "")
        modelOutcome.assistantEnded(stopReason, message.optString("errorMessage", ""))
        if (stopReason == "error") return

        val usage = message.optJSONObject("usage")
        if (usage != null) {
            val totalInput = usage.optLong("input", 0L) +
                usage.optLong("cacheRead", 0L) +
                usage.optLong("cacheWrite", 0L)
            val output = usage.optLong("output", 0L)
            turnInputTokens += totalInput.coerceAtLeast(0L)
            turnOutputTokens += output.coerceAtLeast(0L)
            val totalTokens = resolveContextUsageTokens(usage, totalInput, output)
            if (totalTokens > 0L) {
                lastMeasuredContextTokens = totalTokens
                sink.onUsage(totalInput, output)
            }
        }

        val duration = message.optLong("durationMs", -1L)
        if (duration > 0L) lastAssistantDurationMs = duration

        val content = message.optJSONArray("content")
        if (content != null) {
            val blocksJson = JSONArray()
            for (i in 0 until content.length()) {
                val block = content.optJSONObject(i) ?: continue
                when (block.optString("type", "")) {
                    "thinking" -> {
                        val text = block.optString("thinking", "")
                        val redacted = text.isEmpty() && (
                            block.optBoolean("redacted", false) ||
                                block.optString("thinkingSignature", "").isNotEmpty() ||
                                block.optString("signature", "").isNotEmpty()
                            )
                        val elapsed = finishedThinkingElapsedByIndex.remove(i)
                            ?: thinkingStartMsByIndex.remove(i)?.let { maxOf(1L, android.os.SystemClock.elapsedRealtime() - it) }
                            ?: -1L
                        if (i !in streamedIndicesInStep && (text.isNotEmpty() || redacted)) {
                            sink.onThinkingStart(i)
                            if (text.isNotEmpty()) sink.onThinkingBlockDelta(i, text)
                            sink.onThinkingEnd(i, text, elapsed, redacted)
                        } else if (text.isNotEmpty() || redacted) {
                            sink.onThinkingEnd(i, text, elapsed, redacted)
                        }
                        if (text.isNotEmpty() || redacted) {
                            blocksJson.put(
                                JSONObject()
                                    .put("type", "thinking")
                                    .put("thinking", text)
                                    .apply {
                                        if (elapsed > 0L) put("elapsed_ms", elapsed)
                                        if (redacted) put("redacted", true)
                                    },
                            )
                        }
                    }
                    "text" -> {
                        val text = block.optString("text", "")
                        if (text.isNotEmpty()) {
                            sink.onTextEnd(i, text)
                            blocksJson.put(JSONObject().put("type", "text").put("text", text))
                        }
                    }
                    "toolCall" -> {
                        val toolId = block.optString("id", "")
                        val toolName = block.optString("name", "")
                        val args = block.optJSONObject("arguments") ?: JSONObject()
                        blocksJson.put(
                            JSONObject()
                                .put("type", "tool_use")
                                .put("id", toolId)
                                .put("name", toolName)
                                .put("input", args),
                        )
                    }
                }
            }
            if (blocksJson.length() > 0) {
                persistOnStore { s -> s.appendMessage("assistant", blocksJson) }
            }
        }
    }

    private fun handleToolStart(event: JSONObject) {
        val id = event.optString("toolCallId", "")
        val rawName = event.optString("toolName", "tool")
        val args = event.optJSONObject("args") ?: JSONObject()
        val call = ToolCall(id, rawName, args)
        activeTools[id] = call
        if (rawName in AndroidHostBridge.allowedTools) hostToolCalls.register(call)
        if (id.isNotEmpty()) activeToolStartMs[id] = android.os.SystemClock.elapsedRealtime()
        sink.onToolUse(call)
        if (rawName == "subagent" && id.isNotBlank() && args.optString("agent").isNotBlank()) {
            val activity = SubagentActivity(SubagentActivity.cardId(id), id, args.optString("agent").take(120), args.optString("task").take(4_096))
            sessionStore?.let { owner ->
                subagentOwners[activity.runId] = owner to activity
                handleSubagentUpdate(earlySubagentUpdates.remove(activity.runId) ?: activity)
            }
        }
    }

    private fun handleToolUpdate(event: JSONObject) {
        val id = event.optString("toolCallId", "")
        val partial = event.optJSONObject("partialResult") ?: return
        if (activeTools[id]?.name == "subagent") {
            val active = subagentOwners[SubagentActivity.cardId(id)]?.second
            val progress = partial.optJSONObject("details")?.optJSONArray("progress")?.optJSONObject(0)
            if (active != null && progress != null) handleSubagentUpdate(active.copy(
                model = progress.optString("model").ifBlank { active.model },
                progress = progress.optString("progressText").ifBlank { progress.optString("currentTool") }.take(4096),
                output = progress.optJSONArray("recentOutput")?.let { lines ->
                    (0 until lines.length()).joinToString("\n") { lines.optString(it) }.takeLast(16_384)
                }.orEmpty(),
                elapsedMs = progress.optLong("durationMs"),
            ))
        }
        val text = extractContentText(partial.optJSONArray("content"))
        if (text.isNotEmpty()) {
            val elapsedMs = activeToolStartMs[id]?.let { maxOf(0L, android.os.SystemClock.elapsedRealtime() - it) } ?: 0L
            sink.onToolProgress(id, text, false, elapsedMs, replaceSnapshot = true)
        }
    }

    private fun handleToolEnd(event: JSONObject) {
        val id = event.optString("toolCallId", "")
        val rawName = event.optString("toolName", "tool")
        val call = activeTools.remove(id) ?: ToolCall(id, rawName, JSONObject())
        if (rawName in AndroidHostBridge.allowedTools) hostToolCalls.finish(id)
        val startedAt = activeToolStartMs.remove(id)
        val eventDurationMs = event.optLong("durationMs", -1L)
        val durationMs = when {
            eventDurationMs > 0L -> eventDurationMs
            startedAt != null && startedAt > 0L -> maxOf(1L, android.os.SystemClock.elapsedRealtime() - startedAt)
            else -> -1L
        }
        val isError = event.optBoolean("isError", false)
        val resultObj = event.optJSONObject("result") ?: JSONObject()
        val contentArr = resultObj.optJSONArray("content")
        val (text, exitCode) = extractToolResultOutput(resultObj, isError)
        val previews = extractContentImages(contentArr)
        val details = resultObj.optJSONObject("details")
        val diff = details?.optString("diff", "").orEmpty()
        val (added, deleted) = countDiffLines(
            diff.ifBlank { if (!isError && ToolText.isFileDiff(call.name ?: rawName, text)) text else "" },
        )
        val command = call.input?.optString("command", "").orEmpty()

        sink.onToolResult(id, call.name ?: rawName, isError, exitCode, text, diff, added, deleted, command, previews, durationMs)
        persistOnStore { s -> recordToolResult(s, call, isError, exitCode, durationMs, text, diff, added, deleted) }
        if (rawName == "subagent" && (isError || details?.optString("asyncId").isNullOrBlank())) {
            val result = details?.optJSONArray("results")?.optJSONObject(0)
            val active = subagentOwners[SubagentActivity.cardId(id)]?.second ?: return
            val status = when {
                result?.optBoolean("stopped") == true || details?.optBoolean("stopped") == true -> "cancelled"
                isError || (result?.optInt("exitCode", 0) ?: 0) != 0 -> "failed"
                else -> "completed"
            }
            handleSubagentUpdate(active.copy(status = status, output = text.takeLast(32_768),
                model = result?.optString("model").orEmpty().ifBlank { active.model }, elapsedMs = durationMs.coerceAtLeast(0)))
        }
    }

    private fun handleSubagentUpdate(activity: SubagentActivity) {
        val owner = subagentOwners[activity.runId]
        if (owner == null) {
            if (earlySubagentUpdates.size < 64) earlySubagentUpdates[activity.runId] = activity
            return
        }
        val next = activity.copy(toolCallId = owner.second.toolCallId)
        subagentOwners[activity.runId] = owner.first to next
        val now = android.os.SystemClock.elapsedRealtime()
        val persistedAt = subagentPersistedAt[next.runId]
        if (!next.running || persistedAt == null || now - persistedAt >= 5_000L) {
            subagentPersistedAt[next.runId] = now
            storeWriteExecutor.execute { runCatching { owner.first.appendEvent("subagent_activity", next.toJson()) } }
        }
        if (owner.first.sessionId == sessionStore?.sessionId) sink.onSubagentUpdate(owner.first.sessionId, next)
        if (!next.running && next.status != "paused") {
            subagentOwners.remove(activity.runId)
            subagentPersistedAt.remove(activity.runId)
        }
    }

    private fun handleExtensionUiRequest(event: JSONObject, source: Process) {
        val reqId = event.optString("id", "")
        val method = event.optString("method", "")
        val title = event.optString("title", "")
        when {
            method == "setStatus" && event.optString("statusKey") == "zhicode_subagent" && source === process -> {
                val activity = runCatching { SubagentActivity.fromJson(JSONObject(event.optString("statusText"))) }.getOrNull()
                if (activity != null) handleSubagentUpdate(activity)
            }
            method == "setStatus" && event.optString("statusKey") == "zhicode_subagent_view" && source === process -> {
                val view = runCatching { SubagentView.fromJson(JSONObject(event.optString("statusText"))) }.getOrNull()
                if (view != null) sink.onSubagentView(subagentOwners[view.runId]?.first?.sessionId ?: sessionStore?.sessionId ?: return, view)
            }
            method == "input" && title == "zhicode_host_tool" && reqId.isNotEmpty() -> {
                handleHostToolRequest(source, reqId, event.optString("placeholder"))
            }
            method == "input" && title == "zhicode_question" && reqId.isNotEmpty() -> {
                val payload = runCatching { JSONObject(event.optString("placeholder")) }.getOrNull()
                val questions = payload?.optJSONArray("questions")?.toString() ?: "[]"
                pendingUiInputs[reqId] = source
                sink.onQuestionRequest(reqId, questions)
            }
            method == "input" && title == "zhicode_plan_approval" && reqId.isNotEmpty() -> {
                val payload = runCatching { JSONObject(event.optString("placeholder")) }.getOrNull()
                val body = payload?.optString("plan", "").orEmpty()
                val revision = payload?.optInt("revision", 1) ?: 1
                val path = payload?.optString("path", "").orEmpty()
                pendingUiInputs[reqId] = source
                sink.onPlanApprovalRequest(reqId, body, revision, path)
            }
            method == "setStatus" && event.optString("statusKey") == "zhicode_plan" -> {
                handleSyncedPlanStatus(event.optString("statusText"))
            }
            method == "confirm" && reqId.isNotEmpty() -> {
                val message = event.optString("message", "")
                val (toolName, highRisk) = parseExtensionConfirmTitle(title)
                sink.onPermissionRequest(reqId, toolName, message, highRisk)
            }
            method == "notify" -> {
                val message = event.optString("message", "").trim()
                if (message.isNotEmpty()) sink.onStatus(message)
            }
            (method == "select" || method == "input" || method == "editor") && reqId.isNotEmpty() -> {
                ioExecutor.execute {
                    runCatching {
                        sendRawJson(JSONObject().put("type", "extension_ui_response").put("id", reqId).put("cancelled", true))
                    }
                }
            }
        }
    }

    private fun handleSyncedPlanStatus(raw: String) {
        val payload = runCatching { JSONObject(raw) }.getOrNull() ?: return
        val status = payload.optString("status", "")
        val revision = payload.optInt("revision", 0)
        val planFile = payload.optString("planFile", "")
        val permissionMode = payload.optString("permissionMode", "")
        val previousPermissionMode = payload.optString("previousPermissionMode", "")
        val planText = payload.optString("planText", "")

        val next = currentConfig.copy()
        if (permissionMode.isNotBlank()) {
            next.permissionMode = PermissionModePolicy.normalize(permissionMode)
        }
        val basePlan = next.planWorkflowState ?: PlanWorkflowState.idle()
        val prevSafe = previousPermissionMode.ifBlank { basePlan.previousPermissionMode ?: next.permissionModeBeforePlan }
        val nextPlan = when (status) {
            "planning" -> PlanWorkflowState.restore(
                PlanWorkflowState.PLANNING,
                next.workflowId,
                maxOf(1L, revision.toLong()),
                prevSafe,
                "",
                planFile,
                planText,
                "",
                System.currentTimeMillis(),
            )
            "awaiting_approval" -> PlanWorkflowState.restore(
                PlanWorkflowState.AWAITING_APPROVAL,
                next.workflowId,
                maxOf(1L, revision.toLong()),
                prevSafe,
                "",
                planFile,
                planText,
                "",
                System.currentTimeMillis(),
            )
            "executing" -> PlanWorkflowState.restore(
                PlanWorkflowState.EXECUTING,
                next.workflowId,
                maxOf(1L, revision.toLong()),
                prevSafe,
                next.permissionMode,
                planFile,
                planText,
                "",
                System.currentTimeMillis(),
            )
            "cancelled" -> PlanWorkflowState.restore(
                PlanWorkflowState.CANCELLED,
                next.workflowId,
                revision.toLong(),
                prevSafe,
                "",
                planFile,
                planText,
                "",
                System.currentTimeMillis(),
            )
            else -> basePlan
        }
        next.planWorkflowState = nextPlan
        currentConfig = next
        sink.onPlanWorkflowSynced(nextPlan)
    }

    private fun handleHostToolRequest(source: Process, rpcId: String, payload: String) {
        val args = if (payload.length <= 4 * 1024 * 1024) runCatching { JSONObject(payload) }.getOrNull() else null
        val tool = args?.optString("tool").orEmpty()
        val input = args?.optJSONObject("input")
        val request = if (input != null && tool in AndroidHostBridge.allowedTools && process === source) {
            hostToolCalls.claim(args.optString("toolCallId"), tool)
        } else null
        if (request == null || input == null) {
            ioExecutor.execute {
                sendHostToolResult(source, rpcId, AndroidHostBridge.error("无效或已处理的宿主工具调用"))
            }
            return
        }
        request.submit(hostToolExecutor) {
            val result = try {
                hostBridge.invoke(
                    tool, input, { currentConfig },
                    confirm = { summary, highRisk ->
                        try {
                            request.awaitApproval { id -> sink.onPermissionRequest(id, tool, summary, highRisk) }
                        } finally {
                            sink.onHostPermissionClosed(request.permissionId)
                        }
                    },
                    beginExecution = { process === source && request.beginExecution() },
                )
            } catch (_: InterruptedException) {
                return@submit
            } catch (e: Exception) {
                AndroidHostBridge.error(e.message ?: e.javaClass.simpleName)
            }
            if (request.isActive()) sendHostToolResult(source, rpcId, result)
        }
    }

    private fun sendHostToolResult(source: Process, rpcId: String, result: JSONObject) {
        synchronized(processLock) {
            if (process !== source) return
            runCatching {
                sendRawJson(JSONObject().put("type", "extension_ui_response").put("id", rpcId)
                    .put("value", result.toString()))
            }
        }
    }

    private fun handleAgentSettled(event: JSONObject, source: Process) {
        val aborted = event.optBoolean("aborted", false)
        val failure = modelOutcome.settled(aborted)
        hostToolCalls.settleTurn(source)
        cancelPendingUiInputs()
        val elapsed = when {
            turnStartedAtElapsedMs > 0L -> maxOf(1L, android.os.SystemClock.elapsedRealtime() - turnStartedAtElapsedMs)
            lastAssistantDurationMs > 0L -> lastAssistantDurationMs
            else -> -1L
        }
        turnStartedAtElapsedMs = 0L
        lastAssistantDurationMs = -1L
        val inputTokens = turnInputTokens
        val outputTokens = turnOutputTokens
        turnInputTokens = 0L
        turnOutputTokens = 0L
        persistOnStore { store ->
            store.appendTurnElapsed(elapsed, inputTokens, outputTokens)
            store.flush()
        }
        busyFlag.set(false)
        runCatching {
            sendCommandAsync(JSONObject().put("type", "get_state")).thenAccept { resp ->
                val sf = resp.optJSONObject("data")?.optString("sessionFile", "") ?: ""
                if (sf.isNotEmpty()) persistOnStore { store -> recordPiSessionFile(sf, store) }
            }
        }
        if (failure != null) {
            sink.onError(failure, null)
        } else {
            sink.onTurnComplete(if (aborted) "aborted" else "end_turn", elapsed, inputTokens, outputTokens)
        }
    }

    // ------------------------------------------------------------------ 会话存储桥接

    private fun persistOnStore(action: (SessionStore) -> Unit) {
        val store = sessionStore ?: return
        storeWriteExecutor.execute {
            runCatching { action(store) }
        }
    }

    private fun awaitStoreWrites() {
        runCatching { storeWriteExecutor.submit { }.get() }
    }

    private fun ensureSessionStore(config: SessionConfig): SessionStore {
        sessionStore?.let { return it }
        statsAccumulator.reset()
        lastStatsEmitElapsedMs = 0L
        val created = SessionStore(config.projectDirectory)
        created.appendProfileBinding(config)
        sessionStore = created
        return created
    }

    private fun syncCompositionAfterCompaction(fallbackSummary: String = "") {
        val targetFile = piSessionFile
        val hostFile = if (targetFile.isNotEmpty()) File(ContainerPaths.guestToHost(targetFile).absolutePath) else null
        if (hostFile != null && hostFile.isFile) {
            synchronized(historyCache) { historyCache.remove(hostFile.absolutePath) }
            val seed = readCachedSessionHistory(hostFile).statsSeed
            statsAccumulator.replaceActiveComposition(
                thinkingChars = seed.activeThinkingChars,
                textChars = seed.activeTextChars,
                toolChars = seed.activeToolChars,
            )
        } else if (fallbackSummary.isNotBlank()) {
            statsAccumulator.replaceActiveComposition(0L, fallbackSummary.length.toLong(), 0L)
        }
    }

    private fun recordUserMessage(
        store: SessionStore,
        prompt: String,
        images: List<ChatImage>,
        chatItemId: String,
        turnId: String = "",
    ) {
        val content = JSONArray()
        if (prompt.isNotEmpty()) {
            content.put(JSONObject().put("type", "text").put("text", prompt))
        }
        for (img in images) {
            content.put(
                JSONObject()
                    .put("type", "image")
                    .put("source", JSONObject().put("type", "base64").put("media_type", img.mimeType).put("data", img.data)),
            )
        }
        store.appendMessage("user", content, chatItemId, turnId, "human")
    }

    private fun clearPendingAssistant() {
        thinkingStartMsByIndex.clear()
        finishedThinkingElapsedByIndex.clear()
        streamedIndicesInStep.clear()
    }

    private fun recordToolResult(
        store: SessionStore,
        call: ToolCall,
        isError: Boolean,
        exitCode: Int,
        durationMs: Long,
        content: String,
        diff: String,
        addedLines: Int,
        deletedLines: Int,
    ) {
        // 先落盘 tool_diff，保证按 seq 顺序回放时在 tool_result 之前可用。
        if (diff.isNotEmpty() || addedLines > 0 || deletedLines > 0) {
            store.appendEvent(
                "tool_diff",
                JSONObject()
                    .put("tool_use_id", call.id ?: "")
                    .put("additions", addedLines)
                    .put("deletions", deletedLines)
                    .put("diff", diff),
            )
        }
        val block = JSONObject()
            .put("type", "tool_result")
            .put("tool_use_id", call.id ?: "")
            .put("content", content)
            .put("is_error", isError)
            .put("exit_code", exitCode)
            .apply { if (durationMs > 0L) put("duration_ms", durationMs) }
        store.appendMessage("user", JSONArray().put(block))
    }

    private fun resolveSessionHistoryForRestart(): PiSessionHistory {
        val sid = sessionStore?.sessionId.orEmpty()
        val candidates = if (sid.isNotEmpty()) SessionStore.loadPiSessionFiles(sid) else mutableListOf()
        if (piSessionFile.isNotBlank() && piSessionFile !in candidates) {
            candidates.add(piSessionFile)
        }
        return selectStoredSessionHistory(candidates)
    }

    private fun recordPiSessionFile(sessionFile: String, targetStore: SessionStore? = sessionStore) {
        if (sessionFile.isBlank() || sessionFile == piSessionFile) return
        val store = targetStore ?: return
        if (store !== sessionStore) return
        piSessionFile = sessionFile
        store.appendEvent("pi_session", JSONObject().put("session_file", sessionFile))
        store.flush()
    }

    private fun selectStoredSessionHistory(candidates: List<String>): PiSessionHistory =
        selectLatestSessionHistory(candidates, ::readCachedSessionHistory, ContainerPaths::guestToHost)

    private fun readCachedSessionHistory(file: File): PiSessionHistory {
        val size = file.length()
        val modifiedAt = file.lastModified()
        synchronized(historyCache) {
            historyCache[file.absolutePath]?.let {
                if (it.size == size && it.modifiedAt == modifiedAt) return it.history
            }
        }
        val history = readSessionHistory(file)
        if (size == file.length() && modifiedAt == file.lastModified()) {
            synchronized(historyCache) { historyCache[file.absolutePath] = CachedHistory(size, modifiedAt, history) }
        }
        return history
    }

    private fun processRestartKey(config: SessionConfig, synced: PiConfigSync.SyncedConfig): String {
        val multiKeys = synced.env.entries
            .filter { it.key.startsWith("ZHICODE_KEY_") }
            .sortedBy { it.key }
        val envPairs = if (multiKeys.isNotEmpty()) {
            multiKeys.joinToString("\u0001") { "${it.key}=${it.value}" }
        } else {
            "ZHICODE_API_KEY=${synced.env["ZHICODE_API_KEY"].orEmpty()}"
        }
        return listOf(
            config.projectDirectory,
            config.customSystemPrompt,
            config.roleCard,
            config.rootExecutionEnabled.toString(),
            config.shizukuExecutionEnabled.toString(),
            config.webSearchEnabled.toString(),
            synced.compactionEnabled.toString(),
            synced.compactionReserveTokens.toString(),
            synced.modelsJsonHash,
            synced.pluginFingerprint,
            synced.subscriptionRevision.toString(),
            envPairs,
        ).joinToString("\u0000")
    }

    companion object {
        private const val STARTUP_TIMEOUT_MS = 30_000L
        private const val CMD_TIMEOUT_MS = 15_000L
        private const val COMPACT_TIMEOUT_MS = 120_000L
        private const val STDERR_TAIL_LIMIT = 40
        private const val STREAM_STATS_EMIT_INTERVAL_MS = 1_000L

        internal fun resolveContextUsageTokens(usage: JSONObject, totalInput: Long, output: Long): Long {
            val total = usage.optLong("totalTokens", 0L)
            return if (total > 0L) total else (totalInput + output)
        }

        /** 从候选 Pi 会话路径中优先选取最新且磁盘存在有效对话的文件，跳过未落盘的空白临时会话。 */
        internal fun selectLatestSessionHistory(
            candidates: List<String>,
            readHistory: (File) -> PiSessionHistory = ::readSessionHistory,
            hostResolver: (String) -> File,
        ): PiSessionHistory {
            var existingFallback: PiSessionHistory? = null
            for (i in candidates.lastIndex downTo 0) {
                val path = candidates[i]
                val file = hostResolver(path)
                if (!file.isFile || file.length() <= 0L) continue
                val history = readHistory(file).copy(sessionFile = path)
                if (history.contextTokens > 0) return history
                if (existingFallback == null) existingFallback = history
            }
            return existingFallback ?: PiSessionHistory()
        }

        /** 从 Pi 会话 `.jsonl` 解析当前分支最新有效上下文 token 占用，无须启动子进程。 */
        internal fun readSessionHistory(file: File): PiSessionHistory {
            if (!file.isFile) return PiSessionHistory()
            val entries = ArrayList<JSONObject>()
            val byId = HashMap<String, JSONObject>()
            runCatching {
                file.bufferedReader(StandardCharsets.UTF_8).useLines { lines ->
                    lines.forEach { raw ->
                        val line = raw.trim()
                        if (line.isEmpty()) return@forEach
                        val obj = runCatching { JSONObject(line) }.getOrNull() ?: return@forEach
                        entries.add(obj)
                        val id = obj.optString("id", "")
                        if (id.isNotEmpty()) byId[id] = obj
                    }
                }
            }
            if (entries.isEmpty()) return PiSessionHistory()

            val branch = extractActiveBranch(entries, byId)
            var lastCompactionSummaryTokens = 0L
            var hasCompactionAfterUsage = false
            var lastUsageTokens = -1L
            var trailingTokens = 0L
            var fallbackTokens = 0L
            var thinkingLevel = ""
            var history = PiSessionHistory()
            var cacheReadTokens = 0L
            var totalInputWithCacheTokens = 0L
            var speedOutputTokens = 0L
            var speedDurationMs = 0L

            for (entry in branch) {
                when (entry.optString("type", "")) {
                    "thinking_level_change" -> thinkingLevel = entry.optString("thinkingLevel", "")
                    "compaction" -> {
                        lastUsageTokens = -1L
                        trailingTokens = 0L
                        hasCompactionAfterUsage = true
                        val summary = entry.optString("summary", "")
                        lastCompactionSummaryTokens = roughCharsToTokens(summary.length.toLong())
                        fallbackTokens = lastCompactionSummaryTokens
                    }
                    "message" -> {
                        val msg = entry.optJSONObject("message") ?: continue
                        val role = msg.optString("role", "")
                        val msgTokens = estimateJsonMessageTokens(msg)
                        if (role == "assistant") {
                            val stopReason = msg.optString("stopReason", "")
                            val modelId = msg.optString("model", "")
                            if (modelId.isNotBlank() && stopReason != "aborted" && stopReason != "error") {
                                history = PiSessionHistory(
                                    providerId = msg.optString("provider", ""),
                                    modelId = modelId,
                                    thinkingLevel = thinkingLevel,
                                )
                            }
                            val usage = msg.optJSONObject("usage")
                            if (stopReason != "aborted" && stopReason != "error" && usage != null) {
                                val input = usage.optLong("input", 0L).coerceAtLeast(0L)
                                val cacheRead = usage.optLong("cacheRead", 0L).coerceAtLeast(0L)
                                val cacheWrite = usage.optLong("cacheWrite", 0L).coerceAtLeast(0L)
                                val output = usage.optLong("output", 0L).coerceAtLeast(0L)
                                val totalInput = input + cacheRead + cacheWrite
                                if (totalInput > 0L) {
                                    cacheReadTokens += cacheRead
                                    totalInputWithCacheTokens += totalInput
                                }
                                val duration = msg.optLong("durationMs", -1L)
                                if (duration > 0L && output > 0L) {
                                    speedOutputTokens += output
                                    speedDurationMs += duration
                                }
                                val total = resolveContextUsageTokens(usage, totalInput, output)
                                if (total > 0L) {
                                    lastUsageTokens = total
                                    trailingTokens = 0L
                                    hasCompactionAfterUsage = false
                                    continue
                                }
                            }
                        }
                        if (role != "system") {
                            trailingTokens += msgTokens
                            fallbackTokens += msgTokens
                        } else if (lastUsageTokens <= 0L && !hasCompactionAfterUsage) {
                            fallbackTokens += msgTokens
                        }
                    }
                }
            }

            val total = if (lastUsageTokens > 0L) lastUsageTokens + trailingTokens else fallbackTokens
            val composition = collectActiveContextComposition(branch)
            val statsSeed = PiSessionStatsSeed(
                cacheReadTokens = cacheReadTokens,
                totalInputWithCacheTokens = totalInputWithCacheTokens,
                speedOutputTokens = speedOutputTokens,
                speedDurationMs = speedDurationMs,
                activeThinkingChars = composition.thinkingChars,
                activeTextChars = composition.textChars,
                activeToolChars = composition.toolChars,
            )
            return history.copy(
                contextTokens = total.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
                statsSeed = statsSeed,
            )
        }

        private fun extractActiveBranch(
            entries: List<JSONObject>,
            byId: Map<String, JSONObject>,
        ): List<JSONObject> {
            val last = entries.lastOrNull() ?: return emptyList()
            val leafId = last.optString("id", "")
            if (leafId.isEmpty() || !last.has("parentId")) return entries
            val reversed = ArrayList<JSONObject>()
            val visited = HashSet<String>()
            var current: JSONObject? = last
            while (current != null) {
                val id = current.optString("id", "")
                if (id.isNotEmpty() && !visited.add(id)) break
                reversed.add(current)
                val parentId = if (current.isNull("parentId")) "" else current.optString("parentId", "")
                current = if (parentId.isEmpty()) null else byId[parentId]
            }
            reversed.reverse()
            return reversed
        }

        private fun estimateJsonMessageTokens(message: JSONObject): Long {
            val chars = when (message.optString("role", "")) {
                "system" -> {
                    var sum = estimateContentChars(message.opt("content"))
                    val sections = message.optJSONObject("sections")
                    if (sections != null) {
                        val keys = sections.keys()
                        while (keys.hasNext()) {
                            sum += sections.optString(keys.next(), "").length
                        }
                    }
                    sum
                }
                else -> measureMessageCategoryChars(message).totalChars
            }
            return roughCharsToTokens(chars)
        }

        /** 严格按 0x0A (`\n`) 拆行读取 JSONL，绝不用 `BufferedReader.readLine()`（会错误切割字符串内的 `U+2028`/`U+2029`）。 */
        internal fun readStrictJsonLines(input: InputStream, onLine: (String) -> Unit) {
            val lineBuf = ByteArrayOutputStream(1024)
            val chunk = ByteArray(8192)
            while (true) {
                val n = input.read(chunk)
                if (n < 0) break
                for (i in 0 until n) {
                    val b = chunk[i].toInt() and 0xFF
                    if (b == 0x0A) {
                        val bytes = lineBuf.toByteArray()
                        val len = if (bytes.isNotEmpty() && bytes[bytes.size - 1] == 0x0D.toByte()) {
                            bytes.size - 1
                        } else {
                            bytes.size
                        }
                        if (len > 0) {
                            onLine(String(bytes, 0, len, StandardCharsets.UTF_8))
                        }
                        lineBuf.reset()
                    } else {
                        lineBuf.write(b)
                    }
                }
            }
            if (lineBuf.size() > 0) {
                val bytes = lineBuf.toByteArray()
                val len = if (bytes.isNotEmpty() && bytes[bytes.size - 1] == 0x0D.toByte()) {
                    bytes.size - 1
                } else {
                    bytes.size
                }
                if (len > 0) {
                    onLine(String(bytes, 0, len, StandardCharsets.UTF_8))
                }
            }
        }

        internal fun parseExtensionConfirmTitle(title: String): Pair<String, Boolean> {
            if (!title.startsWith("zhi-perm:")) return (title.ifBlank { "Tool" }) to false
            val parts = title.split(':')
            val name = parts.getOrNull(1)?.takeIf { it.isNotBlank() } ?: "Tool"
            val highRisk = parts.getOrNull(2) == "1"
            return name to highRisk
        }

        internal fun extractContentText(content: JSONArray?): String {
            if (content == null || content.length() == 0) return ""
            return buildString {
                for (i in 0 until content.length()) {
                    val item = content.optJSONObject(i) ?: continue
                    if (item.optString("type", "") == "text") {
                        val text = item.optString("text", "")
                        if (text.isNotEmpty()) {
                            if (isNotEmpty()) append('\n')
                            append(text)
                        }
                    }
                }
            }
        }

        internal fun extractToolResultOutput(result: JSONObject, isError: Boolean): Pair<String, Int> {
            val structured = result.optJSONObject("structuredContent")?.takeIf { it.has("exit_code") }
            val defaultExitCode = if (isError) 1 else 0
            val shellExitCode = structured?.optInt("exit_code", defaultExitCode) ?: defaultExitCode
            val exitCode = result.optJSONObject("details")?.optInt("exitCode", shellExitCode) ?: shellExitCode
            val content = extractContentText(result.optJSONArray("content"))
            val shellOutput = structured?.optString("output", "")
            val output = when {
                shellOutput == null -> content
                content.isEmpty() -> shellOutput
                !isError && content == "(no output)" && shellOutput.isEmpty() -> ""
                else -> content
            }
            return output to exitCode
        }

        internal fun extractContentImages(content: JSONArray?): List<ChatImage> {
            if (content == null || content.length() == 0) return emptyList()
            val out = mutableListOf<ChatImage>()
            for (i in 0 until content.length()) {
                val item = content.optJSONObject(i) ?: continue
                if (item.optString("type", "") != "image") continue
                val data = item.optString("data", "")
                val mime = item.optString("mimeType", "image/png")
                if (data.isNotEmpty()) out.add(ChatImage(data = data, mimeType = mime, name = "image.png"))
            }
            return out
        }

        internal fun extractPromptImages(extraContent: JSONArray?, visionEnabled: Boolean): List<ChatImage> {
            if (!visionEnabled || extraContent == null || extraContent.length() == 0) return emptyList()
            val out = mutableListOf<ChatImage>()
            for (i in 0 until extraContent.length()) {
                val block = extraContent.optJSONObject(i) ?: continue
                if (block.optString("type", "") != "image") continue
                val src = block.optJSONObject("source") ?: continue
                val data = src.optString("data", "")
                val mime = src.optString("media_type", "image/png")
                val name = block.optString("name", "image.png")
                if (data.isNotEmpty()) out.add(ChatImage(data = data, mimeType = mime, name = name))
            }
            return out
        }

    }
}

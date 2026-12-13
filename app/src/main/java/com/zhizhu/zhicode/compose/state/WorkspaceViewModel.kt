package com.zhizhu.zhicode.compose.state

import android.net.Uri
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.zhizhu.zhicode.compose.data.ApiConfigStore
import com.zhizhu.zhicode.background.AgentActivityOutcome
import com.zhizhu.zhicode.background.AgentLiveActivity
import com.zhizhu.zhicode.background.KeepAliveService
import com.zhizhu.zhicode.ContainerPaths
import com.zhizhu.zhicode.compose.data.AttachmentReader
import com.zhizhu.zhicode.compose.data.Clipboard
import com.zhizhu.zhicode.compose.data.DebugApiProfile
import com.zhizhu.zhicode.compose.data.FileBrowser
import com.zhizhu.zhicode.compose.data.McpStore
import com.zhizhu.zhicode.compose.data.MockWorkspaceRepository
import com.zhizhu.zhicode.compose.data.ModelCatalogStore
import com.zhizhu.zhicode.compose.data.OobeStore
import com.zhizhu.zhicode.compose.runtime.OobePermissions
import com.zhizhu.zhicode.compose.runtime.AgentExecutionPermissions
import com.zhizhu.zhicode.compose.runtime.OobeStep
import com.zhizhu.zhicode.compose.runtime.oobeNextEnabled
import com.zhizhu.zhicode.compose.runtime.StartupPhase
import com.zhizhu.zhicode.compose.data.SessionReader
import com.zhizhu.zhicode.compose.data.ThemeStore
import com.zhizhu.zhicode.compose.data.RoleCardStore
import com.zhizhu.zhicode.compose.data.MemoryStore
import com.zhizhu.zhicode.compose.data.SkillImport
import com.zhizhu.zhicode.compose.data.SkillStore
import com.zhizhu.zhicode.compose.data.UpdateChecker
import com.zhizhu.zhicode.compose.data.UpdateStateStore
import com.zhizhu.zhicode.compose.data.VersionCompare
import com.zhizhu.zhicode.compose.data.WorkspacePaths
import com.zhizhu.zhicode.compose.data.WorkspaceRepository
import com.zhizhu.zhicode.compose.data.WorkspaceStore
import com.zhizhu.zhicode.compose.data.canonicalWorkspacePath
import com.zhizhu.zhicode.compose.engine.EngineEvents
import com.zhizhu.zhicode.compose.engine.EngineOverrides
import com.zhizhu.zhicode.compose.engine.EnginePlanApproval
import com.zhizhu.zhicode.compose.engine.ZhiEngineController
import com.zhizhu.zhicode.compose.engine.ToolText
// Shizuku 状态查询：斜杠命令与设置页都要报「授权到了哪一步」，
// 两处读的必须是同一个来源（Shizuku 服务的 Binder），否则显示会互相矛盾。
import com.zhizhu.zhicode.shizuku.ShizukuBridge
import com.zhizhu.zhicode.compose.engine.applyEngineOverrides
import com.zhizhu.zhicode.compose.engine.engineEffortToUi
import com.zhizhu.zhicode.compose.engine.engineModeToUi
import com.zhizhu.zhicode.compose.engine.readEngineSettings
import com.zhizhu.zhicode.compose.engine.toEngineEffort
import com.zhizhu.zhicode.compose.engine.toEngineMode
import com.zhizhu.zhicode.compose.engine.toUiPlanApproval
import com.zhizhu.zhicode.compose.runtime.EnvDoctor
import com.termux.shared.termux.TermuxConstants
import com.zhizhu.zhicode.RuntimeInstaller
import com.zhizhu.zhicode.UbuntuMirrorSource
import com.zhizhu.zhicode.TermuxTerminalPane
import com.zhizhu.zhicode.compose.model.ActionBusy
import com.zhizhu.zhicode.compose.model.AgentTask
import com.zhizhu.zhicode.compose.model.SubagentActivity
import com.zhizhu.zhicode.compose.model.SubagentView
import com.zhizhu.zhicode.compose.model.AttachBrowserState
import com.zhizhu.zhicode.compose.model.ApiConfigState
import com.zhizhu.zhicode.compose.model.ApiProfile
import com.zhizhu.zhicode.compose.model.ApiProfileDraft
import com.zhizhu.zhicode.compose.model.ApiProtocol
import com.zhizhu.zhicode.compose.model.Attachment
import com.zhizhu.zhicode.compose.model.ChatAttachment
import com.zhizhu.zhicode.compose.model.ChatBlock
import com.zhizhu.zhicode.compose.model.ChatImage
import com.zhizhu.zhicode.compose.model.ChatItem
import com.zhizhu.zhicode.compose.model.ContextStats
import com.zhizhu.zhicode.compose.model.ChatKind
import com.zhizhu.zhicode.compose.model.ChatNavigation
import com.zhizhu.zhicode.compose.model.clearSessionInteractions
import com.zhizhu.zhicode.compose.model.revealAgentConversation
import com.zhizhu.zhicode.compose.model.ChoiceIntent
import com.zhizhu.zhicode.compose.model.ChoiceOption
import com.zhizhu.zhicode.compose.model.ChoicePickerState
import com.zhizhu.zhicode.compose.model.CopySheetState
import com.zhizhu.zhicode.compose.model.TurnChangesSheetState
import com.zhizhu.zhicode.compose.model.needsFullToolDiff
import com.zhizhu.zhicode.compose.model.summarizeTurnChanges
import com.zhizhu.zhicode.compose.model.ExtensionSummary
import com.zhizhu.zhicode.compose.model.EffortLevel
import com.zhizhu.zhicode.compose.model.FileDeletePrompt
import com.termux.app.zhicode.api.trae.TraeAuthServer
import com.termux.app.zhicode.api.trae.TraeWire
import com.termux.app.zhicode.api.workbuddy.WorkBuddyAuthClient
import com.termux.app.zhicode.api.workbuddy.WorkBuddyWire
import com.zhizhu.zhicode.compose.model.TraeAccountUiState
import com.zhizhu.zhicode.compose.model.TraeLoginState
import com.zhizhu.zhicode.compose.model.WorkBuddyAccountUiState
import com.zhizhu.zhicode.compose.model.WorkBuddyLoginState
import com.zhizhu.zhicode.trae.TraeAccountManager
import com.zhizhu.zhicode.workbuddy.WorkBuddyAccountManager
import com.zhizhu.zhicode.pi.KiloFreeCatalog
import com.zhizhu.zhicode.pi.PiCatalogAndPresets
import com.zhizhu.zhicode.pi.PiConfigSync
import com.zhizhu.zhicode.pi.PiMarketClient
import com.zhizhu.zhicode.pi.PiModelConfig
import com.zhizhu.zhicode.pi.PiPluginRuntime
import com.zhizhu.zhicode.pi.PiPluginStore
import com.zhizhu.zhicode.pi.PiProviderPreset
import com.zhizhu.zhicode.pi.PiSubscription
import com.zhizhu.zhicode.pi.PiSubscriptionLogin
import com.zhizhu.zhicode.pi.PiSubscriptionRuntime
import com.zhizhu.zhicode.pi.PiThinkingLevel
import com.zhizhu.zhicode.pi.clampThinkingLevel
import com.zhizhu.zhicode.pi.resolveSupportedThinkingLevels
import com.zhizhu.zhicode.compose.model.FileEntry
import com.zhizhu.zhicode.compose.model.FileNameForm
import com.zhizhu.zhicode.compose.model.FileRoot
import com.zhizhu.zhicode.compose.model.FileListOptions
import com.zhizhu.zhicode.compose.model.FileSortKey
import com.zhizhu.zhicode.compose.model.LiveOutput
import com.zhizhu.zhicode.compose.model.McpConfigState
import com.zhizhu.zhicode.compose.model.McpExposure
import com.zhizhu.zhicode.compose.model.McpScope
import com.zhizhu.zhicode.compose.model.ModelOption
import com.zhizhu.zhicode.compose.model.ModelThinkingPickerState
import com.zhizhu.zhicode.compose.model.McpServer
import com.zhizhu.zhicode.compose.model.McpServerDraft
import com.zhizhu.zhicode.compose.model.McpServerStatus
import com.zhizhu.zhicode.compose.model.McpType
import com.zhizhu.zhicode.compose.model.MemoryEditor
import com.zhizhu.zhicode.compose.model.MemoryFile
import com.zhizhu.zhicode.compose.model.MemoryScope
import com.zhizhu.zhicode.compose.model.MemoryState
import com.zhizhu.zhicode.compose.model.ModelProfileTab
import com.zhizhu.zhicode.compose.model.ModelPickerState
import com.zhizhu.zhicode.compose.model.PermissionMode
import com.zhizhu.zhicode.compose.model.PermissionRequest
import com.zhizhu.zhicode.compose.model.PiGitInstallPrompt
import com.zhizhu.zhicode.compose.model.PiGitPendingAction
import com.zhizhu.zhicode.compose.model.PiMarketCategory
import com.zhizhu.zhicode.compose.model.PiMarketEntry
import com.zhizhu.zhicode.compose.model.PiMarketState
import com.zhizhu.zhicode.compose.model.PiPluginEntry
import com.zhizhu.zhicode.compose.model.PiPluginInstallDraft
import com.zhizhu.zhicode.compose.model.PiPluginResourceType
import com.zhizhu.zhicode.compose.model.PiPluginScope
import com.zhizhu.zhicode.compose.model.PiPluginsState
import com.zhizhu.zhicode.compose.model.PiStandaloneExtension
import com.zhizhu.zhicode.compose.model.key
import com.zhizhu.zhicode.compose.model.PromptSlot
import com.zhizhu.zhicode.compose.model.PlanApproval
import com.zhizhu.zhicode.compose.model.RiskLevel
import com.zhizhu.zhicode.compose.model.RoleCard
import com.zhizhu.zhicode.compose.model.RoleCardEditor
import com.zhizhu.zhicode.compose.model.RoleCardsState
import com.zhizhu.zhicode.compose.model.SLASH_COMMANDS
import com.zhizhu.zhicode.compose.model.SessionSummary
import com.zhizhu.zhicode.compose.model.SidebarOrderBy
import com.zhizhu.zhicode.compose.model.WorkspaceEntry
import com.zhizhu.zhicode.compose.model.SettingsCategory
import com.zhizhu.zhicode.compose.model.DEFAULT_MAX_CONCURRENT_SUBAGENTS
import com.zhizhu.zhicode.compose.model.SkillCreateDraft
import com.zhizhu.zhicode.compose.model.SkillDetail
import com.zhizhu.zhicode.compose.model.SkillEditTarget
import com.zhizhu.zhicode.compose.model.SkillEntry
import com.zhizhu.zhicode.compose.model.SkillFileDraft
import com.zhizhu.zhicode.compose.model.SkillScope
import com.zhizhu.zhicode.compose.model.SkillUrlDraft
import com.zhizhu.zhicode.compose.model.SkillsState
import com.zhizhu.zhicode.compose.data.SearchServiceStore
import com.zhizhu.zhicode.compose.model.SearchFieldName
import com.zhizhu.zhicode.compose.model.SearchService
import com.zhizhu.zhicode.compose.model.SearchServiceDraft
import com.zhizhu.zhicode.compose.model.SearchServicesState
import com.zhizhu.zhicode.compose.model.applyResult
import com.zhizhu.zhicode.compose.model.FileFormat
import com.zhizhu.zhicode.compose.model.SettingsDraft
import com.zhizhu.zhicode.compose.model.SlashCommand
import com.zhizhu.zhicode.compose.model.ThemeMode
import com.zhizhu.zhicode.compose.model.ToolActivity
import com.zhizhu.zhicode.compose.model.ToolActions
import com.zhizhu.zhicode.compose.model.ToolKind
import com.zhizhu.zhicode.compose.model.keepCompletedModelSteps
import com.zhizhu.zhicode.compose.model.waitingForModel
import com.zhizhu.zhicode.compose.model.WorkspaceTab
import com.zhizhu.zhicode.compose.model.WorkspaceUiState
import com.zhizhu.zhicode.compose.model.UpdatePhase
import com.zhizhu.zhicode.compose.model.UpdateReleaseInfo
import com.zhizhu.zhicode.compose.model.WebSearchProvider
import com.zhizhu.zhicode.compose.model.closeUnfinishedTools
import com.zhizhu.zhicode.compose.model.closeWithoutResult
import com.zhizhu.zhicode.compose.theme.ZhiThemeMode
import com.zhizhu.zhicode.compose.ui.debug.ZhiFrameTrace
import com.zhizhu.zhicode.sandbox.SandboxDashboardActivity
import com.termux.app.zhicode.core.FileOps
import com.termux.app.zhicode.core.PlanApprovalGate
import com.termux.app.zhicode.core.StorageLinks
import com.termux.app.zhicode.model.PlanWorkflowState
import com.termux.app.zhicode.storage.ApiSettingsStore
import com.termux.app.zhicode.storage.SessionStore
import com.termux.app.zhicode.storage.ZhiMemory
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.async
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 主界面状态机。 */
class WorkspaceViewModel(
    application: Application,
    private val repo: WorkspaceRepository = MockWorkspaceRepository(),
) : AndroidViewModel(application), EngineEvents {

    /** 内置 Termux 环境安装器（第一次使用前会解压 32MB 的 bootstrap）。 */
    private val installer = RuntimeInstaller(application)

    private val workspaceStore = WorkspaceStore(application)

    /** 真实 ZhiCode 引擎。懒创建，第一次发消息时才初始化。 */
    private val engine = ZhiEngineController(application, this)
    private val agentLiveActivity = AgentLiveActivity(application, ::stop)
    private var initialSessionJob: Job? = null

    private val piPluginRuntime by lazy { PiPluginRuntime(application) }
    private var piExtensionCommands: List<SlashCommand> = emptyList()

    /** 上次自动维护的墙上时间（毫秒）；只在打开侧栏时检查，避免把维护挂到热路径。 */
    private var lastStorageMaintenanceAt = 0L
    private val storageMaintenanceIntervalMs = 24L * 60L * 60L * 1000L

    /** 停止看门狗；每次按停止重建，收到引擎的回合结束确认时取消。 */
    private var stopWatchdog: Job? = null

    /** 这一轮已经按了几次停止。 */
    private var stopAttempts = 0

    /** 低频维护：打开侧栏时最多每天跑一次，重活始终在 IO 线程。 */
    private fun maybeRunStorageMaintenance() {
        val now = System.currentTimeMillis()
        if (now - lastStorageMaintenanceAt < storageMaintenanceIntervalMs) return
        lastStorageMaintenanceAt = now
        viewModelScope.launch(Dispatchers.IO) {
            SessionReader.maintain()
        }
    }


    /** 当前正在流式输出的助手气泡 id。为 null 表示还没有任何 delta。 */
    private var streamingAssistantId: String? = null

    /** 当前步骤的 Pi contentIndex 到块 id 的映射。 */
    private val blockIndexToId = mutableMapOf<Int, String>()
    private val thinkingStartedAtMs = mutableMapOf<Int, Long>()
    private var responseStepBlockCount = 0

    /** 旧核心批工具分组 id。 */
    private var currentGroupId: String? = null

    /** 工具 id 到所属对话条目定位。 */
    private data class LiveTool(val itemId: String, val name: String, val command: String)

    private val liveTools = mutableMapOf<String, LiveTool>()

    /** 工具实时输出缓冲。 */
    private val progressBuffers = mutableMapOf<String, LiveOutput.Buffer>()

    private fun clearTurnStreamingState() {
        streamingAssistantId = null
        blockIndexToId.clear()
        thinkingStartedAtMs.clear()
        responseStepBlockCount = 0
        currentGroupId = null
        liveTools.clear()
        progressBuffers.clear()
    }

    /** 正在等待用户回执的权限请求 id。 */
    private var pendingPermissionId: String? = null

    /** 当前这一轮属于哪个会话（`activeSessionId` 的快照）。 */
    private var turnSessionId: String? = null
    /** 这一轮的起点（`elapsedRealtime`）。0 = 当前没有进行中的回合。 */
    private var turnStartedAtElapsedMs: Long = 0L

    /** 最近一次打开会话的序号，丢弃过时切换结果。 */
    @Volatile
    private var openSessionSeq: Long = 0L
    private var restoringSession: Boolean
        get() = _state.value.restoringSession
        set(value) { _state.update { it.copy(restoringSession = value, sessionRestoreFailed = false) } }

    /** 正在进行的「提问」流程。 */
    private class PendingQuestions(
        val requestId: String,
        val questions: JSONArray,
        var index: Int = 0,
        val answers: JSONObject = JSONObject(),
    )

    private var pendingQuestions: PendingQuestions? = null




    /** 会话操作的目标。 */
    private var pendingSessionAction: SessionSummary? = null

    /** 待执行（去抖中）的设置落盘。 */
    private var settingsPersistJob: Job? = null
    private var agentRootCheck: Job? = null
    private val shizukuBinderDead = Shizuku.OnBinderDeadListener {
        viewModelScope.launch { refreshAgentShizukuPermission() }
    }
    private var pendingMessageAction: ChatItem? = null


    private var modelCatalogJob: Job? = null

    private var sessionModelSave: Job? = null
    private var fileReloadJob: Job? = null

    /** 会话级角色卡覆盖。 */
    private var roleCardOverride: String? = null


    private val _state = MutableStateFlow(
        WorkspaceUiState(
            // 默认项目路径是 $HOME（Termux 约定），不再是开发本应用时用的那个路径。
            // 它由装环境时的 RuntimeInstaller 一并建好，见 [ensureWorkspace]。
            projectName = WorkspacePaths.nameOf(WorkspacePaths.defaultProject()),
            projectPath = WorkspacePaths.defaultProject(),
            // 会话列表 / 对话历史 / 任务清单都来自存储，这里先给空值
            sessions = emptyList(),
            activeSessionId = "",
            transcript = emptyList(),
            subagents = emptyMap(),
            tasks = emptyList(),
            contextTokens = 0,
            contextWindow = 200_000,
            deviceStatus = clockLabel(),
            terminalLines = repo.terminalBanner(WorkspacePaths.defaultProject()),
            // 文件面板走真实文件系统。只列**一层**（不递归）：内置 Termux 环境装好后
            // home 下可能有几千个文件，递归会拖慢启动。
            filePath = WorkspacePaths.defaultProject(),
            fileEntries = emptyList(),
            busySessionIds = emptySet(),
            composerBusy = false,
            workingStatus = null,
            sidebarOpen = false,
            themeMode = ZhiThemeMode.stored(application),
            runtimeReady = false,
            ubuntuMirrorId = "",
        )
    )

    val state: StateFlow<WorkspaceUiState> = _state.asStateFlow()
    private val attachmentDrafts = ComposerAttachmentDrafts()
    private fun currentAttachmentDraft() = attachmentDrafts.forSession(_state.value.activeSessionId)

    internal val composerTextState = com.zhizhu.zhicode.compose.ui.core.ComposerTextState()
    private val _startup = MutableStateFlow(StartupPhase.Loading)
    internal val startup = _startup.asStateFlow()

    /** 页面动作的在飞登记表（见 [ActionBusy]）。 */
    private val actions = ActionBusy()

    /** 跑一个**有互斥语义**的页面动作。 */
    private fun runBusy(key: String, block: suspend () -> Unit) {
        if (!actions.acquire(key)) {
            if (com.zhizhu.zhicode.compose.BuildConfig.DEBUG) {
                // 调试构建里留一行：双击被吞掉是**设计**，不是"点了没反应"。
                android.util.Log.d("ZhiCodeBusy", "skip re-entrant action: $key")
            }
            return
        }
        _state.update { it.copy(inFlight = actions.snapshot()) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                block()
            } finally {
                actions.release(key)
                _state.update { it.copy(inFlight = actions.snapshot()) }
            }
        }
    }

    init {
        runCatching { Shizuku.addBinderDeadListener(shizukuBinderDead) }
        initSessionState()
        viewModelScope.launch(Dispatchers.IO) {
            state.map { it.subagentOpenRun.orEmpty() }.distinctUntilChanged().collect { PiConfigSync.setSubagentWatchRun(it) }
        }
        viewModelScope.launch {
            state.map { Triple(it.activeSessionId, it.composerTextEpoch, it.composerText) }
                .distinctUntilChanged().collect { (session, epoch, text) ->
                    composerTextState.synchronize(session, epoch, text)
                }
        }
    }

    // ------------------------------------------------------------ 终端保活

    private var terminalPane: TermuxTerminalPane? = null

    /** 取（或首次创建）终端面板实例。同一进程内只会有一个。 */
    fun terminalPane(context: Context): TermuxTerminalPane =
        terminalPane ?: TermuxTerminalPane(context, installer).also { terminalPane = it }

    /** 关掉终端里的所有会话并丢弃实例。 */
    fun releaseTerminalPane() {
        val pane = terminalPane ?: return
        terminalPane = null
        // closeAll() 会 finish 每个 session，并释放 WakeLock —— 属于 View 操作，回主线程做。
        if (Looper.myLooper() == Looper.getMainLooper()) {
            pane.closeAll()
        } else {
            Handler(Looper.getMainLooper()).post { pane.closeAll() }
        }
    }

    override fun onCleared() {
        agentLiveActivity.dispose()
        runCatching { Shizuku.removeBinderDeadListener(shizukuBinderDead) }
        engine.shutdown()
        releaseTerminalPane()
        super.onCleared()
    }

    private fun autoInstallRuntimeIfStale(): Job {
        // IO 线程：读 marker、比对 sha256、写日志都是磁盘操作
        return viewModelScope.launch(Dispatchers.IO) {
            if (!installer.isInstalled()) return@launch
            val installed = runCatching { installer.installedVersion() }.getOrNull()
            val bundled = runCatching { installer.bundledVersion() }.getOrNull() ?: "?"
            val upToDate = runCatching { installer.isUpToDate() }.getOrElse { error ->
                appendRuntimeLog("检查版本时抛异常：${error.javaClass.simpleName}: ${error.message}")
                false
            }
            appendRuntimeLog(
                "启动检查：已装=${installed ?: "(无)"} 内置=$bundled 一致=$upToDate"
            )
            if (upToDate) return@launch

            val reason = "正在离线更新内置 Node.js 与 Pi…"
            var claimed = false
            _state.update { s ->
                if (s.runtimeInstalling) {
                    s
                } else {
                    claimed = true
                    s.copy(
                        runtimeInstalling = true,
                        runtimeProgress = 0,
                        runtimeMessage = reason,
                    )
                }
            }
            if (!claimed) return@launch
            appendRuntimeLog("开始离线更新 Node.js/Pi")
            withContext(Dispatchers.Main) { releaseTerminalPane() }
            val err = runCatching {
                installer.upgradeNodePiIfInstalled { msg, pct ->
                    _state.update { it.copy(runtimeMessage = msg, runtimeProgress = pct) }
                }
            }.exceptionOrNull()
            val reportText = buildEnvironmentReport()
            _state.update {
                it.copy(
                    runtimeInstalling = false,
                    runtimeProgress = if (err == null) 100 else 0,
                    runtimeMessage = if (err == null) "Ubuntu 24.04 + Node.js + Pi 已就绪" else "更新失败：${err.message ?: err.javaClass.simpleName}",
                    runtimeReady = installer.isInstalled(),
                    environmentReport = reportText,
                )
            }
        }
    }

    /** 把一行诊断写进 `$HOME/.zhicode/runtime.log`。 */
    private fun appendRuntimeLog(line: String) {
        runCatching {
            val dir = TermuxConstants.dataDir()
            dir.mkdirs()
            val file = File(dir, "runtime.log")
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            val kept = if (file.isFile) {
                file.readLines().takeLast(RUNTIME_LOG_MAX_LINES - 1)
            } else {
                emptyList()
            }
            file.writeText((kept + "$stamp  $line").joinToString("\n") + "\n")
        }
    }

    /** 首次载入：列出磁盘上的真实会话，有历史就把最近一条打开。 */
    private fun initSessionState() {
        initialSessionJob = viewModelScope.launch(Dispatchers.IO) {
            finishRuntimeStartup(StartupPhase.Loading, StartupPhase.Ready, StartupPhase.Failed) {
                initializeSessionState()
            }
        }
    }

    private suspend fun initializeSessionState() {
        val recoveryError = runCatching { installer.recoverInterruptedInstall() }.exceptionOrNull()
        val installed = installer.isInstalled()
        val mirrorId = installer.savedMirrorOrNull()?.id ?: ""
        _state.update { it.copy(runtimeReady = installed, ubuntuMirrorId = mirrorId) }
        val oobeNeeded = OobeStore.isRequired(getApplication()) || !installed
        val showOobe = oobeNeeded || recoveryError != null
        val runtimeUpdate = if (showOobe) {
            val permissions = OobePermissions.inspect(getApplication())
            _state.update {
                it.copy(
                    oobeOpen = true,
                    oobeStep = OobeStep.PERMISSIONS,
                    oobePermissions = permissions,
                    agreementAccepted = com.zhizhu.zhicode.compose.data.AgreementStore.accepted(getApplication()),
                    runtimeMessage = recoveryError?.message.orEmpty(),
                )
            }
            _startup.compareAndSet(StartupPhase.Loading, StartupPhase.Idle)
            null
        } else autoInstallRuntimeIfStale()
        if (recoveryError != null) return
        restoreUiSettings()
        restoreRuntimeChoices()
        // 顶栏的模型名/密钥状态要反映**真实生效**的配置，
        // 否则用户会看到一个跟实际请求无关的模型名。
        syncActiveProfile()
        syncRoleCardFromStore()
        // 共享存储的授权状态要**实测**：文件面板切到「共享存储」时，
        // 没授权只会看到"0 项"，而原因（没给「所有文件访问权限」）必须说出来。
        refreshSharedStoragePermission()
        /* `~/storage` 的六个链接**在每次启动的路径上**补一次。 */
        if (runCatching { installer.isInstalled() }.getOrDefault(false)) {
            installer.setupStorageLinks()
        }
        val workspaces = workspaceStore.loadWorkspaces(WorkspacePaths.defaultProject())
        val orderBy = workspaceStore.loadOrderBy()
        val sessions = SessionReader.listAll()
        val latest = sessions.firstOrNull()
        val targetProject = latest?.projectPath?.takeIf { it.isNotBlank() && File(it).isDirectory }
            ?: workspaceStore.loadLastActivePath(WorkspacePaths.defaultProject())
        _state.update {
            it.copy(
                workspaces = workspaces,
                sidebarOrderBy = orderBy,
                sessions = sessions,
                projectPath = targetProject,
                projectName = WorkspacePaths.nameOf(targetProject),
                filePath = targetProject,
            )
        }
        ensureWorkspace()
        runtimeUpdate?.join()
        if (latest != null) {
            withContext(Dispatchers.Main.immediate) { restoreSession(latest) }
        }
        if (!showOobe) prewarmRuntime()
    }

    private suspend fun prewarmRuntime() {
        val snapshot = state.first { !it.runtimeInstalling && !it.restoringSession }
        check(installer.isUpToDate()) { "运行环境未就绪" }
        engine.prewarm(engineOverrides(snapshot)).await().getOrThrow()
    }

    private suspend fun finishRuntimeStartup(
        loading: StartupPhase,
        ready: StartupPhase,
        failed: StartupPhase,
        prepare: suspend () -> Unit,
    ) {
        try {
            prepare()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            appendRuntimeLog("启动运行环境失败：${error.cause?.message ?: error.message}")
            // 揭幕可能已经开始（会话先上屏），这时失败只能作为消息提示。
            if (!_startup.compareAndSet(loading, failed)) {
                _state.update { it.copy(message = "启动运行环境失败：${error.message}", messageIsError = true) }
            }
            return
        }
        _startup.compareAndSet(loading, ready)
    }

    internal fun dismissStartupAnimation(phase: StartupPhase) {
        _startup.compareAndSet(phase, StartupPhase.Idle)
    }

    private suspend fun restoreUiSettings() = withContext(Dispatchers.IO) {
        val stored = runCatching {
            ApiSettingsStore.getThemeMode(getApplication(), ThemeMode.SYSTEM.name.lowercase())
        }.getOrDefault(ThemeMode.SYSTEM.name.lowercase())
        val theme = ThemeMode.entries.firstOrNull { it.name.equals(stored, ignoreCase = true) }
            ?: ThemeMode.SYSTEM
        // 上一次「检查更新」的结论。
        val restoredUpdate = UpdateStateStore.read(getApplication())
        val keys = WebSearchProvider.entries
            .filter { it.needsKey }
            .associateWith { provider ->
                runCatching {
                    ApiSettingsStore.getWebSearchKey(getApplication(), provider.name.lowercase())
                }.getOrDefault("")
            }
            .filterValues { it.isNotBlank() }
        val maxConcurrentSubagents = runCatching {
            ApiSettingsStore(getApplication()).load().maxConcurrentSubagents
        }.getOrDefault(DEFAULT_MAX_CONCURRENT_SUBAGENTS)
        _state.update {
            it.copy(
                themeMode = theme,
                // 整份主题设置也在这里读回来：预设 / Monet / 显示开关与深浅住在同一个存储里，
                // 分两次读会出现「深浅换了、预设没换」的中间态。
                themeSettings = runCatching { ThemeStore.read(getApplication()) }
                    .getOrDefault(it.themeSettings)
                    .let { stored -> stored.copy(mode = theme) },
                // 只在真的读到过结论时才覆盖默认的 `Idle`。读不到就保持
                // 「还没查过」，让 `openAbout` / `openUpdate` 去查一次。
                update = restoredUpdate ?: it.update,
                settings = it.settings.copy(
                    webSearchKeys = keys,
                    terminalCharMode = runCatching {
                        ApiSettingsStore.getTerminalCharMode(getApplication())
                    }.getOrDefault(false),
                    maxConcurrentSubagents = maxConcurrentSubagents,
                ),
                settingsDraft = it.settingsDraft?.copy(
                    themeMode = theme,
                    maxConcurrentSubagents = maxConcurrentSubagents,
                    webSearchKeys = keys,
                    terminalCharMode = runCatching {
                        ApiSettingsStore.getTerminalCharMode(getApplication())
                    }.getOrDefault(false),
                ),
            )
        }
    }

    /** 确保当前项目目录存在。 */
    private fun ensureWorkspace() {
        val path = _state.value.projectPath
        // 目录已存在：只需按真实文件系统算出列表与说明。
        if (WorkspacePaths.exists(path)) {
            reloadFiles()
            return
        }
        // 目录不存在，且运行环境还没装（home 目录都还没出现）
        if (!installer.isInstalled()) {
            _state.update {
                it.copy(
                    fileEntries = emptyList(),
                    fileNote = "工作区还不存在：$path\n初始化内置 Ubuntu 环境后会自动建立。",
                )
            }
            return
        }
        WorkspacePaths.ensure(path)
        reloadFiles()
    }

    /** 刷新文件面板当前目录的列表，并同步 [WorkspaceUiState.fileNote]。 */
    private fun reloadFiles() {
        val path = _state.value.filePath
        val options = _state.value.fileListOptions
        val loaded = FileBrowser.children(path)
        val entries = loaded
            .asSequence()
            .filter { options.query.isBlank() || it.name.contains(options.query.trim(), ignoreCase = true) }
            .sortedWith(fileComparator(options))
            .toList()
        val dir = java.io.File(path)
        val note = when {
            entries.isNotEmpty() -> ""
            !dir.isDirectory -> if (dir.exists()) "不是目录：$path" else "目录不存在：$path"
            // 目录存在但一个子项都没列出来 —— 区分「真的是空目录」和「没权限列」。
            dir.list() == null -> "无法读取（权限不足）：$path"
            else -> ""
        }
        _state.update { state ->
            // 目录读取本身可能无法被底层 API 中断；旧 Job 即使被取消，
            // 也不能在新路径或新搜索词之后把旧结果写回来。
            if (state.filePath != path || state.fileListOptions != options) state
            else state.copy(fileEntries = entries, fileNote = note)
        }
    }

    private var idCounter = 0L

    private fun nextId(prefix: String): String = "$prefix-${++idCounter}"

    // ---------- 输入器 ----------

    // ---------- 任务清单 ----------

    /** 点悬浮任务卡：打开任务详情窗口，查看**全部**任务（卡片只显示当前窗口）。 */
    fun openTaskList() = _state.update { it.copy(taskListOpen = true) }

    fun closeTaskList() = _state.update { it.copy(taskListOpen = false) }

    /** 输入框里出现/消失 `@` 文件引用查询时由界面调用。 */
    fun onFileQueryChanged(query: String?) {
        if (query == null) {
            _state.update {
                if (it.fileQuery == null) it
                else it.copy(fileQuery = null, fileQueryMatches = emptyList())
            }
            return
        }
        val needle = query.lowercase(Locale.US)
        val matches = _state.value.fileEntries
            .asSequence()
            .filter { it.name.isNotBlank() }
            .filter { needle.isEmpty() || it.name.lowercase(Locale.US).contains(needle) }
            // 目录排在前面：引用一个目录比引用某个具体文件更常见（"看看这个目录"）。
            .sortedWith(compareByDescending<com.zhizhu.zhicode.compose.model.FileEntry> { it.directory })
            .map { it.name + if (it.directory) "/" else "" }
            .take(8)
            .toList()
        _state.update {
            if (it.fileQuery == query && it.fileQueryMatches == matches) it
            else it.copy(fileQuery = query, fileQueryMatches = matches)
        }
    }

    fun onSlashQueryChanged(query: String?) {
        _state.update {
            if (it.slashQuery == query) it
            else it.copy(
                slashQuery = query,
                slashMatches = if (query == null) emptyList() else slashMatchesFor(query),
            )
        }
    }

    /** 外部动作往输入框里写字（编辑后发送、恢复草稿、引用、命令补全…）。 */
    fun requestComposerText(text: String) {
        _state.update {
            it.copy(composerText = text, composerTextEpoch = it.composerTextEpoch + 1)
        }
    }

    private fun slashMatchesFor(query: String): List<SlashCommand> {
        val normalized = query.lowercase(Locale.US)
        val builtInNames = SLASH_COMMANDS.map { it.name.lowercase(Locale.US) }.toHashSet()
        val combined = SLASH_COMMANDS + piExtensionCommands.filter { it.name.lowercase(Locale.US) !in builtInNames }
        return combined.filter { it.name.startsWith(normalized) }
    }

    fun pickSlashCommand(command: SlashCommand) {
        _state.update {
            it.copy(composerText = command.name + " ", composerTextEpoch = it.composerTextEpoch + 1, slashQuery = null, slashMatches = emptyList())
        }
    }

    fun dismissSlashPalette() {
        _state.update { it.copy(slashQuery = null, slashMatches = emptyList()) }
    }

    /** 附件载荷。 */
    private class AttachmentPayload(val bytes: ByteArray?, val mimeType: String, val image: ChatImage?)

    private val attachmentPayloads = mutableMapOf<String, AttachmentPayload>()
    private val composerQueue = ComposerQueue()
    private var activeComposerMessage: ComposerQueue.Message? = null

    /** 取某个待发附件的图片（给输入器的缩略图用）。 */
    fun currentAttachmentImage(id: String): ChatImage? = attachmentPayloads[id]?.image

    /** 附加一张图片（来自系统选择器）。 */
    fun attachImage(uri: android.net.Uri) = attachImages(listOf(uri))

    internal fun attachmentPickerTarget() = currentAttachmentDraft()

    private var cameraAttachmentDraft: ComposerAttachmentDrafts.Draft? = null

    internal fun beginCameraAttachment(): String = _state.value.activeSessionId.also { sessionId ->
        cameraAttachmentDraft = attachmentDrafts.forSession(sessionId)
    }

    internal fun finishCameraAttachment(file: File, uri: Uri?, sessionId: String) {
        val draft = cameraAttachmentDraft
        cameraAttachmentDraft = null
        if (uri == null) {
            file.delete()
            return
        }
        attachImages(listOf(uri), draft ?: attachmentDrafts.forSession(sessionId), temporaryPhoto = file)
    }

    internal fun attachImages(
        uris: List<Uri>,
        draft: ComposerAttachmentDrafts.Draft = currentAttachmentDraft(),
        temporaryPhoto: File? = null,
    ) {
        if (uris.isEmpty() || draft.discarded) {
            temporaryPhoto?.delete()
            return
        }
        val loadJob = viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                uris.map { uri -> AttachmentReader.readImage(getApplication(), uri) }
            }
            if (draft.discarded) return@launch
            val failures = loaded.filter { it.isFailure }
            val added = loaded.mapNotNull { it.getOrNull() }
            if (added.isNotEmpty()) {
                val newAttachments = added.map { image ->
                    val id = nextId("att")
                    // base64 在这里编一次，缩略图 / 气泡 / 引擎请求三处复用同一份。
                    attachmentPayloads[id] = AttachmentPayload(
                        bytes = image.bytes,
                        mimeType = image.mimeType,
                        image = ChatImage(
                            data = android.util.Base64.encodeToString(image.bytes, android.util.Base64.NO_WRAP),
                            mimeType = image.mimeType,
                            name = image.name,
                        ),
                    )
                    Attachment(
                        id = id,
                        label = image.name,
                        // 「PNG · 2.4 MB」两个信息都来自真实读数，不是写死的文案。
                        detail = "${image.formatLabel} · ${image.sizeLabel}",
                        isImage = true,
                    )
                }
                draft.attachments += newAttachments
                if (draft !== currentAttachmentDraft()) return@launch
                _state.update { s ->
                    s.copy(
                        attachments = draft.attachments,
                        message = when {
                            failures.isEmpty() && added.size == 1 -> "已添加图片：${added[0].name}"
                            failures.isEmpty() -> "已添加 ${added.size} 张图片"
                            // 有失败时提示必须偏错误色：否则"已添加 4 张"配一个中性色，
                            // 用户根本不会注意到自己选的第 5 张没进来。
                            else -> "已添加 ${added.size} 张，${failures.size} 张失败：" +
                                (failures[0].exceptionOrNull()?.message ?: "未知原因")
                        },
                        messageIsError = failures.isNotEmpty(),
                    )
                }
            } else {
                if (draft !== currentAttachmentDraft()) return@launch
                val reason = failures[0].exceptionOrNull()?.message ?: "未知原因"
                _state.update {
                    it.copy(
                        message = if (failures.size == 1) "图片读取失败：$reason"
                        else "${failures.size} 张图片都读取失败：$reason",
                        messageIsError = true,
                    )
                }
            }
        }
        if (temporaryPhoto != null) loadJob.invokeOnCompletion { temporaryPhoto.delete() }
    }

    /** 把待发图片编成引擎要的内容块。 */
    private fun buildImageBlocks(): JSONArray {
        val blocks = JSONArray()
        _state.value.attachments.filter { it.isImage }.forEach { attachment ->
            val payload = attachmentPayloads[attachment.id] ?: return@forEach
            val encoded = payload.image?.data ?: return@forEach
            if (encoded.isEmpty()) return@forEach
            runCatching {
                blocks.put(
                    JSONObject()
                        .put("type", "image")
                        .put(
                            "source",
                            JSONObject()
                                .put("type", "base64")
                                .put("media_type", payload.mimeType)
                                .put("data", encoded),
                        )
                        .put("name", attachment.label),
                )
            }
        }
        return blocks
    }

    /** 把待发图片编成**界面模型**（挂到用户气泡上）。 */
    private fun currentImages(): List<ChatImage> = _state.value.attachments
        .filter { it.isImage }
        .mapNotNull { currentAttachmentImage(it.id) }

    private fun currentFiles(): List<ChatAttachment> = _state.value.attachments
        .filter { !it.isImage }
        .map { ChatAttachment(id = it.id, label = it.label, detail = it.sizeLabel) }

    /** 清空附件：界面条目与载荷必须一起走，否则载荷留在 map 里没人回收。 */
    private fun clearAttachments() {
        val draft = currentAttachmentDraft()
        draft.attachments.forEach { attachmentPayloads.remove(it.id) }
        draft.attachments = emptyList()
        _state.update { it.copy(attachments = emptyList()) }
    }

    // ---------- Skill ----------

    /** 导入 SKILL.md 的体积上限。 */
    private val SKILL_IMPORT_LIMIT_BYTES = 256 * 1024

    fun openSkills() {
        hideSidebarForNavigation()
        ZhiFrameTrace.begin("page:skills")
        _state.update {
            it.copy(
                skills = SkillsState(skills = emptyList(), loading = true),
                settingsOpen = true,
                settingsDraft = it.settingsDraft ?: SettingsDraft.from(it),
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            val path = _state.value.projectPath
            val snap = runCatching { SkillStore.readSnapshot(path) }.getOrNull()
            _state.update { s ->
                val current = s.skills ?: return@update s
                s.copy(
                    skills = current.copy(
                        skills = snap?.skills.orEmpty(),
                        projectTrusted = snap?.projectTrusted ?: true,
                        projectHasPiSkills = snap?.projectHasPiSkills ?: false,
                        legacySkills = snap?.legacySkills.orEmpty(),
                        loading = false,
                    ),
                )
            }
        }
    }

    fun closeSkills() {
        _state.update { it.copy(skills = null) }
        refreshExtensions()
    }

    /** 列表页的筛选词。 */
    fun setSkillQuery(query: String) = _state.update {
        it.copy(skills = it.skills?.copy(query = query))
    }

    /** 打开技能详情。 */
    fun openSkillDetail(entry: SkillEntry) {
        _state.update {
            it.copy(
                skills = it.skills?.copy(
                    createForm = null,
                    editing = null,
                    fileDraft = null,
                    urlDraft = null,
                    detail = SkillDetail(
                        entry = entry,
                        tree = SkillStore.listTree(entry.dirPath),
                    ),
                ),
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            val body = SkillStore.read(entry.dirPath).getOrDefault("")
            _state.update { state ->
                val current = state.skills?.detail ?: return@update state
                if (current.entry.dirPath != entry.dirPath) return@update state
                state.copy(
                    skills = state.skills.copy(
                        detail = current.copy(
                            body = body,
                            tree = SkillStore.listTree(entry.dirPath),
                        ),
                    ),
                )
            }
        }
    }

    fun closeSkillDetail() = _state.update {
        it.copy(skills = it.skills?.copy(detail = null))
    }

    /** 打开「新建文件」对话框。 */
    fun newSkillFile() = _state.update {
        it.copy(skills = it.skills?.copy(fileDraft = SkillFileDraft()))
    }

    fun updateSkillFileDraft(transform: (SkillFileDraft) -> SkillFileDraft) = _state.update {
        val skills = it.skills ?: return@update it
        val draft = skills.fileDraft ?: return@update it
        it.copy(skills = skills.copy(fileDraft = transform(draft)))
    }

    fun cancelSkillFileDraft() = _state.update {
        it.copy(skills = it.skills?.copy(fileDraft = null))
    }

    /** 在技能目录里新建一个附加文件。 */
    fun saveSkillFile() {
        val skills = _state.value.skills ?: return
        val draft = skills.fileDraft ?: return
        val detail = skills.detail ?: return
        val name = draft.fileName.trim()
        if (!draft.saveable) return
        viewModelScope.launch(Dispatchers.IO) {
            if (SkillStore.fileExists(detail.entry.dirPath, name)) {
                _state.update { it.copy(message = "文件 $name 已存在", messageIsError = true) }
                return@launch
            }
            val result = SkillStore.writeFile(
                detail.entry.dirPath, detail.entry.name, name, draft.content,
            )
            _state.update { state ->
                if (result.isFailure) {
                    state.copy(
                        message = "新建失败：${result.exceptionOrNull()?.message ?: "未知原因"}",
                        messageIsError = true,
                        skills = state.skills?.copy(fileDraft = null),
                    )
                } else {
                    state.copy(
                        message = "已创建 $name",
                        skills = state.skills?.copy(
                            fileDraft = null,
                            detail = state.skills.detail?.copy(
                                tree = SkillStore.listTree(detail.entry.dirPath),
                            ),
                        ),
                    )
                }
            }
        }
    }

    /** 删除技能目录里的一个附加文件。 */
    fun deleteSkillFile(relativePath: String) {
        val detail = _state.value.skills?.detail ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val result = SkillStore.deleteFile(detail.entry.dirPath, relativePath)
            _state.update { state ->
                state.copy(
                    skills = state.skills?.copy(
                        detail = state.skills.detail?.copy(
                            tree = SkillStore.listTree(detail.entry.dirPath),
                        ),
                    ),
                    message = if (result.isSuccess) "已删除 $relativePath"
                    else "删除失败：${result.exceptionOrNull()?.message ?: "未知原因"}",
                    messageIsError = result.isFailure,
                )
            }
        }
    }

    fun newSkill() {
        _state.update {
            it.copy(
                skills = it.skills?.copy(
                    createForm = SkillCreateDraft(content = "", name = "", description = ""),
                    detail = null,
                    editing = null,
                ),
            )
        }
    }

    fun updateSkillCreateDraft(transform: (SkillCreateDraft) -> SkillCreateDraft) = _state.update {
        val skills = it.skills ?: return@update it
        val form = skills.createForm ?: return@update it
        val next = transform(form)
        it.copy(
            skills = skills.copy(
                createForm = next.copy(
                    name = SkillStore.nameFromContent(next.content).orEmpty(),
                    description = SkillStore.descriptionFromContent(next.content).orEmpty(),
                ),
            ),
        )
    }

    fun cancelSkillCreate() = _state.update {
        it.copy(skills = it.skills?.copy(createForm = null))
    }

    fun createSkill() = runBusy("skills.create") {
        val s = _state.value
        val form = s.skills?.createForm ?: return@runBusy
        if (!form.saveable) return@runBusy
        val name = form.name.trim()
        val result = SkillStore.create(s.projectPath, form.scope, name, form.content)
        result.fold(
            onSuccess = { created ->
                val snap = SkillStore.readSnapshot(_state.value.projectPath)
                _state.update { state ->
                    val entry = snap.skills
                        .firstOrNull { it.name == name && it.scope == form.scope }
                        ?: SkillEntry(
                            name = name,
                            scope = form.scope,
                            path = SkillStore.fileOf(state.projectPath, form.scope, name).absolutePath,
                            summary = form.description.ifBlank { "未写 description" },
                            sizeLabel = "",
                        )
                    state.copy(
                        skills = SkillsState(
                            skills = snap.skills,
                            projectTrusted = snap.projectTrusted,
                            projectHasPiSkills = snap.projectHasPiSkills,
                            legacySkills = snap.legacySkills,
                            detail = SkillDetail(
                                entry = entry,
                                tree = SkillStore.listTree(entry.dirPath),
                                body = form.content,
                            ),
                        ),
                        message = if (created) "已创建技能 $name" else "技能 $name 已存在，已为你打开",
                    )
                }
                if (created) notifyPiPluginsChanged()
            },
            onFailure = { error ->
                _state.update { it.copy(message = "创建失败：${error.message ?: "未知原因"}", messageIsError = true) }
            },
        )
    }

    /** 从本机文件导入一份 SKILL.md。 */
    fun importSkillFromUri(uri: Uri) {
        viewModelScope.launch {
            val result = runCatching {
                val resolver = getApplication<Application>().contentResolver
                resolver.openInputStream(uri)?.use { input ->
                    val buffer = ByteArray(SKILL_IMPORT_LIMIT_BYTES + 1)
                    var read = 0
                    while (read < buffer.size) {
                        val step = input.read(buffer, read, buffer.size - read)
                        if (step <= 0) break
                        read += step
                    }
                    if (read > SKILL_IMPORT_LIMIT_BYTES) {
                        throw IllegalStateException("文件太大（上限 ${SKILL_IMPORT_LIMIT_BYTES / 1024} KB）")
                    }
                    String(buffer, 0, read, Charsets.UTF_8)
                } ?: throw IllegalStateException("读不到这个文件")
            }
            result.fold(
                onSuccess = { text ->
                    val name = SkillStore.nameFromContent(text).orEmpty()
                    val desc = SkillStore.descriptionFromContent(text).orEmpty()
                    _state.update {
                        it.copy(
                            skills = it.skills?.copy(
                                detail = null,
                                editing = null,
                                urlDraft = null,
                                createForm = SkillCreateDraft(content = text, name = name, description = desc),
                            ),
                            message = when {
                                name.isBlank() -> "已读取文件，但 frontmatter 里没有 name 字段"
                                desc.isBlank() -> "已读取文件，但缺少 description 字段（请补充后再保存）"
                                else -> "已读取文件，确认后点「保存」"
                            },
                        )
                    }
                },
                onFailure = { error ->
                    _state.update {
                        it.copy(message = "读取失败：${error.message ?: "未知原因"}", messageIsError = true)
                    }
                },
            )
        }
    }

    /** 打开「从 URL 导入」对话框。 */
    fun newSkillUrl() = _state.update {
        it.copy(skills = it.skills?.copy(urlDraft = SkillUrlDraft(), editing = null, createForm = null))
    }

    fun updateSkillUrlDraft(transform: (SkillUrlDraft) -> SkillUrlDraft) = _state.update {
        val skills = it.skills ?: return@update it
        val draft = skills.urlDraft ?: return@update it
        it.copy(skills = skills.copy(urlDraft = transform(draft)))
    }

    fun cancelSkillUrl() = _state.update {
        it.copy(skills = it.skills?.copy(urlDraft = null))
    }

    /** 从 URL 导入。 */
    fun importSkillFromUrl() {
        val s = _state.value
        val draft = s.skills?.urlDraft ?: return
        if (!draft.ready) return
        _state.update { it.copy(skills = it.skills?.copy(urlDraft = draft.copy(loading = true))) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { SkillImport.download(draft.url) }
            result.fold(
                onSuccess = { bytes ->
                    when {
                        SkillImport.looksLikeZip(bytes) -> {
                            val parsed = runCatching { SkillImport.skillsFromZip(bytes) }
                            parsed.fold(
                                onSuccess = { imported -> createImportedSkills(imported, draft.scope) },
                                onFailure = { error -> failSkillUrl(error) },
                            )
                        }

                        SkillImport.looksLikeText(bytes) -> {
                            val text = bytes.toString(Charsets.UTF_8)
                            val name = SkillStore.nameFromContent(text).orEmpty()
                            val desc = SkillStore.descriptionFromContent(text).orEmpty()
                            _state.update { state ->
                                state.copy(
                                    skills = state.skills?.copy(
                                        urlDraft = null,
                                        createForm = SkillCreateDraft(
                                            content = text,
                                            scope = draft.scope,
                                            name = name,
                                            description = desc,
                                        ),
                                    ),
                                    message = when {
                                        name.isBlank() -> "已下载，但 frontmatter 里没有 name 字段"
                                        desc.isBlank() -> "已下载，但缺少 description 字段（请补充后再保存）"
                                        else -> "已下载，确认后点「保存」"
                                    },
                                )
                            }
                        }

                        else -> _state.update { state ->
                            state.copy(
                                skills = state.skills?.copy(urlDraft = draft.copy(loading = false)),
                                message = "这个地址既不是文本也不是 zip 压缩包",
                                messageIsError = true,
                            )
                        }
                    }
                },
                onFailure = { error -> failSkillUrl(error) },
            )
        }
    }

    private fun failSkillUrl(error: Throwable) = _state.update {
        it.copy(
            skills = it.skills?.copy(urlDraft = it.skills.urlDraft?.copy(loading = false)),
            message = "导入失败：${error.message ?: "未知原因"}",
            messageIsError = true,
        )
    }

    /** 把 zip 里解出来的技能逐个落盘。 */
    private fun createImportedSkills(imported: List<SkillImport.ImportedSkill>, scope: SkillScope) {
        val path = _state.value.projectPath
        var created = 0
        val skipped = mutableListOf<String>()
        val failed = mutableListOf<String>()
        imported.distinctBy { it.name }.forEach { skill ->
            SkillStore.create(path, scope, skill.name, skill.content).fold(
                onSuccess = { isNew -> if (isNew) created++ else skipped += skill.name },
                onFailure = { failed += skill.name },
            )
        }
        val snap = SkillStore.readSnapshot(path)
        _state.update { state ->
            state.copy(
                skills = state.skills?.copy(
                    urlDraft = null,
                    skills = snap.skills,
                    projectTrusted = snap.projectTrusted,
                    projectHasPiSkills = snap.projectHasPiSkills,
                    legacySkills = snap.legacySkills,
                ),
                message = buildString {
                    append("已导入 $created 个技能")
                    if (skipped.isNotEmpty()) append("，${skipped.size} 个已存在（未覆盖）")
                    if (failed.isNotEmpty()) append("，${failed.size} 个不符合 Pi 规范未导入：${failed.joinToString("、")}")
                },
                messageIsError = failed.isNotEmpty() && created == 0,
            )
        }
        if (created > 0) viewModelScope.launch(Dispatchers.IO) { notifyPiPluginsChanged() }
    }

    /** 打开某个技能文件的编辑器（对话框）。 */
    fun editSkill(entry: SkillEntry, relativePath: String = "SKILL.md") {
        viewModelScope.launch(Dispatchers.IO) {
            val body = SkillStore.readFile(entry.dirPath, relativePath).getOrElse { error ->
                _state.update { it.copy(message = "打开失败：${error.message ?: "未知原因"}", messageIsError = true) }
                return@launch
            }
            _state.update {
                it.copy(
                    skills = it.skills?.copy(
                        createForm = null,
                        urlDraft = null,
                        detail = it.skills.detail ?: SkillDetail(
                            entry = entry,
                            tree = SkillStore.listTree(entry.dirPath),
                        ),
                        editing = SkillEditTarget(
                            name = entry.name,
                            scope = entry.scope,
                            dirPath = entry.dirPath,
                            relativePath = relativePath,
                            body = body,
                            nameError = nameErrorFor(relativePath, entry.name, body),
                        ),
                    ),
                )
            }
        }
    }

    /** 只有 `SKILL.md` 有元数据校验约束；附加文件与目录名无关。 */
    private fun nameErrorFor(relativePath: String, skillName: String, body: String): String? =
        if (relativePath == "SKILL.md") SkillStore.nameConflict(skillName, body) else null

    fun updateSkillBody(body: String) = _state.update {
        val skills = it.skills ?: return@update it
        val editing = skills.editing ?: return@update it
        it.copy(
            skills = skills.copy(
                editing = editing.copy(
                    body = body,
                    nameError = nameErrorFor(editing.relativePath, editing.name, body),
                ),
            ),
        )
    }

    fun cancelSkillEdit() = _state.update {
        it.copy(skills = it.skills?.copy(editing = null))
    }

    fun saveSkill() = runBusy("skills.save") {
        val editing = _state.value.skills?.editing ?: return@runBusy
        if (!editing.saveable) return@runBusy
        val result = SkillStore.writeFile(
            editing.dirPath, editing.name, editing.relativePath, editing.body,
        )
        val snap = SkillStore.readSnapshot(_state.value.projectPath)
        _state.update { state ->
            val detail = state.skills?.detail
            val updatedEntry = detail?.let { d ->
                snap.skills.firstOrNull { it.dirPath == d.entry.dirPath } ?: d.entry
            }
            state.copy(
                skills = state.skills?.copy(
                    skills = snap.skills,
                    editing = if (result.isSuccess) null else editing,
                    detail = detail?.copy(
                        entry = updatedEntry ?: detail.entry,
                        tree = SkillStore.listTree(editing.dirPath),
                        body = if (result.isSuccess && editing.relativePath == "SKILL.md") editing.body else detail.body,
                    ),
                ),
                message = if (result.isSuccess) "${editing.relativePath} 已保存"
                else "保存失败：${result.exceptionOrNull()?.message ?: "未知原因"}",
                messageIsError = result.isFailure,
            )
        }
        if (result.isSuccess) notifyPiPluginsChanged()
    }

    fun toggleSkillEnabled(entry: SkillEntry) = runBusy("skills.toggle") {
        val path = _state.value.projectPath
        val nextEnabled = !entry.enabled
        val result = SkillStore.setSkillEnabled(path, entry, nextEnabled)
        val snap = SkillStore.readSnapshot(path)
        _state.update { state ->
            val currentDetail = state.skills?.detail
            val updatedDetailEntry = currentDetail?.let { d ->
                snap.skills.firstOrNull { it.dirPath == d.entry.dirPath }
            }
            state.copy(
                skills = state.skills?.copy(
                    skills = snap.skills,
                    projectTrusted = snap.projectTrusted,
                    projectHasPiSkills = snap.projectHasPiSkills,
                    legacySkills = snap.legacySkills,
                    detail = if (currentDetail != null && updatedDetailEntry != null) {
                        currentDetail.copy(entry = updatedDetailEntry)
                    } else {
                        currentDetail
                    },
                ),
                message = when {
                    result.isFailure -> "切换失败：${result.exceptionOrNull()?.message ?: "未知原因"}"
                    nextEnabled -> "已启用技能：${entry.name}"
                    else -> "已停用技能：${entry.name}"
                },
                messageIsError = result.isFailure,
            )
        }
        if (result.isSuccess) notifyPiPluginsChanged()
    }

    fun trustProjectForSkills() {
        val path = _state.value.projectPath
        if (path.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val rootfs = com.zhizhu.zhicode.ContainerPaths.rootfsDir()
            val guest = com.zhizhu.zhicode.ContainerPaths.hostToGuest(path)
            PiPluginStore.setProjectTrusted(rootfs, guest, true)
            val snap = SkillStore.readSnapshot(path)
            _state.update { s ->
                s.copy(
                    skills = s.skills?.copy(
                        skills = snap.skills,
                        projectTrusted = snap.projectTrusted,
                        projectHasPiSkills = snap.projectHasPiSkills,
                        legacySkills = snap.legacySkills,
                    ),
                    message = "已信任当前项目目录，项目级 Skill 与 MCP 将随会话加载",
                    messageIsError = false,
                )
            }
            notifyPiPluginsChanged()
        }
    }

    fun migrateLegacySkills() = runBusy("skills.migrate") {
        val path = _state.value.projectPath
        val result = SkillStore.migrateLegacy(path)
        val snap = SkillStore.readSnapshot(path)
        _state.update { state ->
            state.copy(
                skills = state.skills?.copy(
                    skills = snap.skills,
                    projectTrusted = snap.projectTrusted,
                    projectHasPiSkills = snap.projectHasPiSkills,
                    legacySkills = snap.legacySkills,
                ),
                message = result.fold(
                    onSuccess = { count -> "已迁移 $count 个技能到 Pi 目录" },
                    onFailure = { err -> "迁移失败：${err.message ?: "未知原因"}" },
                ),
                messageIsError = result.isFailure,
            )
        }
        if (result.getOrDefault(0) > 0) notifyPiPluginsChanged()
    }

    fun deleteSkill(entry: SkillEntry) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = SkillStore.delete(entry.dirPath)
            val snap = SkillStore.readSnapshot(_state.value.projectPath)
            _state.update {
                it.copy(
                    skills = SkillsState(
                        skills = snap.skills,
                        query = it.skills?.query.orEmpty(),
                        projectTrusted = snap.projectTrusted,
                        projectHasPiSkills = snap.projectHasPiSkills,
                        legacySkills = snap.legacySkills,
                    ),
                    message = if (result.isSuccess) "已删除技能 ${entry.name}"
                    else "删除失败：${result.exceptionOrNull()?.message ?: "未知原因"}",
                    messageIsError = result.isFailure,
                )
            }
            if (result.isSuccess) notifyPiPluginsChanged()
        }
    }

    /** 在对话中使用 Pi 原生 `/skill:<name>` 命令。 */
    fun attachSkill(entry: SkillEntry) {
        if (!entry.enabled) {
            _state.update { it.copy(message = "技能「${entry.name}」当前已停用，请先启用", messageIsError = true) }
            return
        }
        val cmdText = "/skill:${entry.name} "
        _state.update {
            it.copy(
                skills = null,
                settingsOpen = false,
                composerText = cmdText,
                composerTextEpoch = it.composerTextEpoch + 1,
                slashQuery = null,
                message = "已填入 $cmdText，补充需求后发送",
                messageIsError = false,
            )
        }
    }

    // ---------- 角色卡 ----------

    /** 打开角色卡管理器。 */
    fun openRoleCards() {
        // 见 hideSidebarForNavigation：侧栏里点进来的行必须先收起侧栏。
        hideSidebarForNavigation()
        ZhiFrameTrace.begin("page:roleCards")
        // 同 openSkills：侧栏入口也要把设置主页垫在底下，保证返回层级完整。
        // 先同步推页、数据后读，理由见 openApiConfig。
        _state.update {
            it.copy(
                roleCards = RoleCardsState(cards = emptyList(), activeId = "", loading = true),
                settingsOpen = true,
                settingsDraft = it.settingsDraft ?: SettingsDraft.from(it),
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            val context = getApplication<android.app.Application>()
            val cards = runCatching { RoleCardStore.list(context) }.getOrDefault(emptyList())
            val activeId = runCatching { RoleCardStore.activeId(context) }.getOrDefault("")
            _state.update { s ->
                val current = s.roleCards ?: return@update s
                s.copy(
                    roleCards = current.copy(cards = cards, activeId = activeId, loading = false),
                )
            }
        }
    }

    fun closeRoleCards() {
        _state.update { it.copy(roleCards = null) }
        refreshExtensions()
    }

    fun newRoleCard() = _state.update {
        it.copy(roleCards = it.roleCards?.copy(editor = RoleCardEditor()))
    }

    fun editRoleCard(card: RoleCard) = _state.update {
        it.copy(
            roleCards = it.roleCards?.copy(
                editor = RoleCardEditor(id = card.id, name = card.name, content = card.content),
            ),
        )
    }

    fun updateRoleCardDraft(transform: (RoleCardEditor) -> RoleCardEditor) = _state.update {
        val state = it.roleCards ?: return@update it
        val editor = state.editor ?: return@update it
        it.copy(roleCards = state.copy(editor = transform(editor)))
    }

    fun cancelRoleCardEditor() = _state.update {
        it.copy(roleCards = it.roleCards?.copy(editor = null))
    }

    /** 保存角色卡并**立即启用**。 */
    fun saveRoleCard() = runBusy("roleCards.save") {
        val editor = _state.value.roleCards?.editor ?: return@runBusy
        if (!editor.saveable) return@runBusy
        val context = getApplication<android.app.Application>()
        val result = RoleCardStore.upsert(
            context,
            RoleCard(id = editor.id, name = editor.name.trim(), content = editor.content),
        )
        result.fold(
            onSuccess = { saved ->
                roleCardOverride = saved.content
                refreshRoleCards(message = "角色卡「${saved.name}」已保存并启用")
                runCatching { engine.configure(engineOverrides()) }
            },
            onFailure = { error ->
                _state.update { it.copy(message = "保存失败：${error.message ?: "未知原因"}", messageIsError = true) }
            },
        )
    }

    /** 启用一张已存在的卡。 */
    fun selectRoleCard(card: RoleCard) = runBusy("roleCards.select") {
        val context = getApplication<android.app.Application>()
        val result = RoleCardStore.save(context, RoleCardStore.list(context), card.id)
        if (result.isFailure) {
            _state.update { it.copy(message = "启用失败：${result.exceptionOrNull()?.message ?: "未知原因"}", messageIsError = true) }
            return@runBusy
        }
        roleCardOverride = card.content
        refreshRoleCards(message = "已启用角色卡：${card.name}")
        runCatching { engine.configure(engineOverrides()) }
    }

    fun disableRoleCard() = runBusy("roleCards.disable") {
        val context = getApplication<android.app.Application>()
        val result = RoleCardStore.save(context, RoleCardStore.list(context), "")
        if (result.isFailure) {
            _state.update { it.copy(message = "停用失败：${result.exceptionOrNull()?.message ?: "未知原因"}", messageIsError = true) }
            return@runBusy
        }
        // 覆盖值置成空串（而不是 null）：null 表示"不覆盖"，那会退回配置里的旧值，
        // 于是"停用"看起来没生效——角色卡还挂在系统提示词里。
        roleCardOverride = ""
        refreshRoleCards(message = "角色卡已停用")
        runCatching { engine.configure(engineOverrides()) }
    }

    fun deleteRoleCard(card: RoleCard) {
        val context = getApplication<android.app.Application>()
        val wasActive = _state.value.roleCards?.activeId == card.id
        val result = RoleCardStore.delete(context, card.id)
        if (result.isFailure) {
            _state.update { it.copy(message = "删除失败：${result.exceptionOrNull()?.message ?: "未知原因"}", messageIsError = true) }
            return
        }
        if (wasActive) {
            roleCardOverride = ""
            runCatching { engine.configure(engineOverrides()) }
        }
        refreshRoleCards(message = "已删除角色卡：${card.name}")
    }

    private fun refreshRoleCards(message: String) {
        val context = getApplication<android.app.Application>()
        _state.update {
            it.copy(
                roleCards = RoleCardsState(
                    cards = RoleCardStore.list(context),
                    activeId = RoleCardStore.activeId(context),
                ),
                message = message,
            )
        }
    }

    /** 把磁盘上启用中的角色卡内容读进会话覆盖值。 */
    private fun syncRoleCardFromStore() {
        val content = runCatching { RoleCardStore.activeContent(getApplication()) }.getOrDefault("")
        // 空串表示"确实没有启用的卡"，也要覆盖掉配置里的旧值，所以这里不能判空就跳过。
        roleCardOverride = content
    }

    // ---------- 指令文件（AGENTS.md） ----------

    fun openMemory() {
        hideSidebarForNavigation()
        ZhiFrameTrace.begin("page:memory")
        _state.update {
            it.copy(
                memory = MemoryState(files = emptyList(), loading = true),
                settingsOpen = true,
                settingsDraft = it.settingsDraft ?: SettingsDraft.from(it),
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            val path = _state.value.projectPath
            val files = runCatching { MemoryStore.list(path) }.getOrDefault(emptyList())
            val contextFiles = runCatching { MemoryStore.discoverContextFiles(path) }.getOrDefault(emptyList())
            _state.update { s ->
                val current = s.memory ?: return@update s
                s.copy(memory = current.copy(files = files, contextFiles = contextFiles, loading = false))
            }
        }
    }

    fun closeMemory() = _state.update { it.copy(memory = null) }

    fun openSandbox() {
        hideSidebarForNavigation()
        val context: android.content.Context = getApplication()
        runCatching {
            context.startActivity(
                SandboxDashboardActivity.intent(context)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure { error ->
            _state.update {
                it.copy(
                    message = "打不开沙箱：${error.message ?: error.javaClass.simpleName}",
                    messageIsError = true,
                )
            }
        }
    }


    /** 打开某个记忆文件编辑。文件不存在时给一份空编辑器（即"新建"）。 */
    fun editMemory(file: MemoryFile) {
        val path = _state.value.projectPath
        val body = MemoryStore.read(path, file.scope).getOrElse { error ->
            _state.update { it.copy(message = "打开失败：${error.message ?: "未知原因"}", messageIsError = true) }
            return
        }
        _state.update {
            it.copy(
                memory = it.memory?.copy(
                    editing = MemoryEditor(scope = file.scope, path = file.path, body = body, exists = file.exists),
                ),
            )
        }
    }

    fun updateMemoryBody(body: String) = _state.update {
        val memory = it.memory ?: return@update it
        val editing = memory.editing ?: return@update it
        it.copy(memory = memory.copy(editing = editing.copy(body = body)))
    }

    fun cancelMemoryEdit() = _state.update {
        it.copy(memory = it.memory?.copy(editing = null))
    }

    fun saveMemory() = runBusy("memory.save") {
        val state = _state.value
        val editing = state.memory?.editing ?: return@runBusy
        val result = MemoryStore.save(state.projectPath, editing.scope, editing.body)
        _state.update {
            it.copy(
                memory = MemoryState(
                    files = MemoryStore.list(it.projectPath),
                    contextFiles = MemoryStore.discoverContextFiles(it.projectPath),
                ),
                message = if (result.isSuccess) "${editing.scope.label} 已保存"
                else "保存失败：${result.exceptionOrNull()?.message ?: "未知原因"}",
                messageIsError = result.isFailure,
            )
        }
        if (result.isSuccess) notifyPiPluginsChanged()
    }

    fun migrateLegacyMemory(file: MemoryFile) = runBusy("memory.migrate") {
        val path = _state.value.projectPath
        val result = MemoryStore.migrateLegacy(path, file.scope)
        _state.update {
            it.copy(
                memory = MemoryState(
                    files = MemoryStore.list(it.projectPath),
                    contextFiles = MemoryStore.discoverContextFiles(it.projectPath),
                ),
                message = if (result.isSuccess) "已迁移到 ${file.scope.label}"
                else "迁移失败：${result.exceptionOrNull()?.message ?: "未知原因"}",
                messageIsError = result.isFailure,
            )
        }
        if (result.isSuccess) notifyPiPluginsChanged()
    }

    /** `/init`：让 Agent 直接创建或完善项目 AGENTS.md。 */
    fun runInitFromUi() = runInitPrompt()

    private fun runInitPrompt() {
        if (showSessionSendBlock()) return
        if (engine.isBusy() || _state.value.composerBusy) {
            appendInfo("初始化项目说明", "ZhiCode 正在执行任务，请先等待或停止当前任务。")
            return
        }
        runCatching { engine.cancelPlanModeFromUi("/init 使用快速直接模式") }

        val item = ChatItem(id = newUserMessageId(), kind = ChatKind.USER, title = "你", body = "/init")
        clearTurnStreamingState()
        _state.update {
            it.copy(
                transcript = it.transcript + item,
                composerBusy = true,
                modelWaitLabel = null,
                busySessionIds = it.busySessionIds + it.activeSessionId,
            ).waitingForModel().copy(workingStatus = "正在整理项目说明…")
        }
        startTurn(PromptSlot.INIT.resolve(_state.value.settings.initPrompt), chatItemId = item.id)
    }

    /** 写入一个提示词槽位（空串 = 恢复默认）。 */
    fun setPromptSlot(slot: PromptSlot, value: String) {
        val draft = _state.value.settingsDraft ?: SettingsDraft.from(_state.value)
        val updated = when (slot) {
            PromptSlot.INIT -> draft.copy(initPrompt = value)
            PromptSlot.COMPACT_SYSTEM -> draft.copy(summaryPrompt = value)
            PromptSlot.COMPACT_HEAD -> draft.copy(compactPromptHead = value)
        }
        applySettingsDraft(updated)
    }

    /** 编辑页里「恢复默认」：把该槽位清成空串。 */
    fun resetPromptSlot(slot: PromptSlot) = setPromptSlot(slot, "")

    /** 打开「提示词」整页。 */
    fun openPrompts() {
        _state.update { it.copy(settingsOpen = true, sidebarOpen = false, promptsOpen = true) }
    }

    fun closePrompts() {
        _state.update { it.copy(promptsOpen = false) }
    }

    /** 打开主题设置整页（设置 hub 里那一行现在只做入口）。 */
    fun openThemePage() {
        _state.update { it.copy(settingsOpen = true, sidebarOpen = false, themePageOpen = true) }
    }

    fun closeThemePage() {
        // 关页时兑现主题设置的落盘：滑杆拖动会连续改状态但不写盘
        // （见 updateThemeSettings 的说明），这里补那一次。
        persistThemeSettings()
        _state.update { it.copy(themePageOpen = false) }
    }

    /** 打开「聊天显示」页（自定义字体 + 正文字号）。同样走设置栈，返回回到设置 hub。 */
    fun openChatDisplay() {
        _state.update { it.copy(settingsOpen = true, sidebarOpen = false, chatDisplayOpen = true) }
    }

    fun closeChatDisplay() {
        // 与主题页同理：字号滑杆连续改状态，关页时才落盘。
        persistThemeSettings()
        _state.update { it.copy(chatDisplayOpen = false) }
    }

    fun closeSubagentSettings() {
        _state.update { it.copy(subagentSettingsOpen = false) }
    }

    fun openSubagent(runId: String) {
        if (state.value.subagents[runId]?.running != true) return
        _state.update { it.copy(subagentOpenRun = runId, subagentView = null) }
    }

    fun closeSubagentSession() {
        _state.update { it.copy(subagentOpenRun = null, subagentView = null) }
    }

    /** 打开「关于」。 */
    fun openAbout() {
        _state.update { it.copy(aboutOpen = true, sidebarOpen = false) }
        // 关于页要决定「有新版本 x.y.z」那一行显不显示，而这只有在真的查过之后才知道。
        checkForUpdatesIfStale()
    }
    /** 关闭所有设置二级页，供双栏切换分类时使用。 */
    fun dismissSettingsSubPages() {
        _state.update {
            it.copy(
                apiConfig = null,
                mcpConfig = null,
                piPlugins = null,
                searchServices = null,
                skills = null,
                roleCards = null,
                memory = null,
                themePageOpen = false,
                chatDisplayOpen = false,
                subagentSettingsOpen = false,
                promptsOpen = false,
                aboutOpen = false,
                licensesOpen = false,
                developersOpen = false,
                privacyOpen = false,
                updatePageOpen = false,
            )
        }
    }

    fun closeAbout() {
        // 从关于页返回时把许可页、隐私页、更新页也收掉：它们是一条链
        // （关于 → 许可 / 隐私 / 更新），只关上面那层的话，返回一次会看到下层还在。
        _state.update {
            it.copy(
                aboutOpen = false,
                licensesOpen = false,
                developersOpen = false,
                privacyOpen = false,
                updatePageOpen = false,
            )
        }
    }

    // ---------- 检查更新 ----------

    /** 打开「检查更新」页。 */
    fun openUpdate() {
        _state.update { it.copy(updatePageOpen = true) }
        // 进页面时自动查一次（若还没查过）。这样"打开就该看到状态"，
        // 而不是让用户先点一下「检查更新」才有东西看。
        checkForUpdatesIfStale()
    }

    fun closeUpdate() {
        _state.update { it.copy(updatePageOpen = false) }
    }

    fun checkForUpdates(force: Boolean = true) {
        runBusy(ACTION_CHECK_UPDATE) {
            val current = _state.value.update
            val version = com.zhizhu.zhicode.compose.BuildConfig.VERSION_CODE
            if (!force && UpdateStateStore.isFresh(current.checkedAt, version, version, System.currentTimeMillis())) return@runBusy
            if (current.phase == UpdatePhase.Checking || current.phase == UpdatePhase.Downloading) return@runBusy

            _state.update {
                it.copy(update = it.update.copy(phase = UpdatePhase.Checking, error = null))
            }
            checkUpdateCancellation = UpdateChecker.Cancellation { false }
            val outcome = runCatching {
                UpdateChecker.fetch(checkUpdateCancellation ?: UpdateChecker.Cancellation { false })
            }
            checkUpdateCancellation = null
            val checkedAt = System.currentTimeMillis()

            _state.update { s ->
                val root = outcome.getOrNull()
                when {
                    outcome.isFailure -> s.copy(
                        update = s.update.copy(
                            phase = UpdatePhase.Failed,
                            error = outcome.exceptionOrNull()?.message ?: "检查更新失败",
                            checkedAt = 0L,
                        ),
                    )
                    // 仓库还没有发布过 Release。**不是错误**，也不能说成"已是最新"：
                    // 那样上游发布之后这句话仍然成立，用户会以为检查坏了。
                    root.isNullOrEmpty() -> s.copy(
                        update = s.update.copy(
                            phase = UpdatePhase.NoReleases,
                            release = null,
                            error = null,
                            checkedAt = checkedAt,
                        ),
                    )
                    else -> {
                        val newest = pickNewest(root)
                        val info = newest?.let(::toReleaseInfo)
                        // tag 可能是 `v0.3.0`，`VersionCompare` 自己会去掉 `v` 前缀。
                        val hasNewer = newest != null && VersionCompare.isNewer(
                            newest.tag,
                            com.zhizhu.zhicode.compose.BuildConfig.VERSION_NAME,
                        )
                        s.copy(
                            update = s.update.copy(
                                phase = if (hasNewer) UpdatePhase.Available else UpdatePhase.UpToDate,
                                release = info.takeIf { hasNewer },
                                error = null,
                                checkedAt = checkedAt,
                                downloadPercent = 0,
                                downloadedBytes = 0L,
                                totalBytes = 0L,
                            ),
                        )
                    }
                }
            }
            // 结论落盘。
            UpdateStateStore.write(getApplication(), _state.value.update)
        }
    }

    private fun checkForUpdatesIfStale() = checkForUpdates(force = false)

    private fun pickNewest(releases: List<UpdateChecker.Release>): UpdateChecker.Release? =
        releases.filter { !it.prerelease }.maxWithOrNull { a, b ->
            if (VersionCompare.isNewer(a.tag, b.tag)) 1 else -1
        } ?: releases.firstOrNull()

    private fun toReleaseInfo(release: UpdateChecker.Release) = UpdateReleaseInfo(
        tag = release.tag,
        name = release.name,
        publishedAt = release.publishedAt,
        body = release.body,
        prerelease = release.prerelease,
        pageUrl = release.pageUrl,
        apkUrl = release.apkUrl,
        apkName = release.apkName,
        apkSize = release.apkSize,
    )

    /** 下载安装包。 */
    fun downloadUpdate() {
        runBusy(ACTION_DOWNLOAD_UPDATE) {
            val release = _state.value.update.release ?: return@runBusy
            val url = release.apkUrl ?: return@runBusy
            val target = updateApkFile(release)

            // 同一个 tag、体积又对得上，就不重复下 —— 用户点了取消再点下载、
            // 或者退出重进，都不该把同一份几百 MB 的文件重下一遍。
            if (target.isFile && release.apkSize > 0 && target.length() == release.apkSize) {
                _state.update {
                    it.copy(
                        update = it.update.copy(
                            phase = UpdatePhase.Available,
                            downloadPercent = 100,
                            downloadedBytes = target.length(),
                            totalBytes = target.length(),
                            error = null,
                        ),
                    )
                }
                return@runBusy
            }

            _state.update {
                it.copy(
                    update = it.update.copy(
                        phase = UpdatePhase.Downloading,
                        downloadPercent = 0,
                        downloadedBytes = 0L,
                        totalBytes = release.apkSize,
                        error = null,
                    ),
                )
            }

            downloadUpdateCancellation = UpdateChecker.Cancellation { downloadCancelled }
            val outcome = runCatching {
                UpdateChecker.downloadApk(
                    url = url,
                    target = target,
                    onProgress = { done, total ->
                        _state.update { s ->
                            val percent = if (total > 0) ((done * 100) / total).toInt() else 0
                            s.copy(
                                update = s.update.copy(
                                    downloadedBytes = done,
                                    totalBytes = total,
                                    downloadPercent = percent.coerceIn(0, 100),
                                ),
                            )
                        }
                    },
                    cancellation = downloadUpdateCancellation
                        ?: UpdateChecker.Cancellation { false },
                )
            }
            downloadUpdateCancellation = null
            downloadCancelled = false

            _state.update { s ->
                if (outcome.isSuccess) {
                    s.copy(
                        update = s.update.copy(
                            phase = UpdatePhase.Available,
                            downloadPercent = 100,
                            downloadedBytes = target.length(),
                            totalBytes = target.length(),
                            error = null,
                        ),
                        // 不再自己弹安装器：交给页面在用户按下「安装」时调
                        // `installDownloadedUpdate()`。下载完就跳系统安装器太突然。
                        message = "安装包已下载",
                    )
                } else {
                    s.copy(
                        update = s.update.copy(
                            phase = UpdatePhase.Available,
                            error = outcome.exceptionOrNull()?.message ?: "下载失败",
                        ),
                    )
                }
            }
        }
    }

    /** 取消正在进行的下载（或检查）。 */
    fun cancelUpdateDownload() {
        downloadCancelled = true
        checkUpdateCancellation = null
        downloadUpdateCancellation = null
    }

    /** 把已下载的安装包交给系统安装器。 */
    fun installDownloadedUpdate() {
        val release = _state.value.update.release ?: return
        val apk = updateApkFile(release)
        if (!apk.isFile) {
            _state.update { it.copy(message = "安装包不存在，请重新下载", messageIsError = true) }
            return
        }
        val result = runCatching {
            com.termux.app.zhicode.tools.AndroidIntentBridge(getApplication())
                .installApkFile(apk)
        }
        val failure = result.exceptionOrNull()?.message
        val toolError = result.getOrNull()?.takeIf { it.isError }?.content
        val error = failure ?: toolError
        if (error != null) {
            _state.update { it.copy(message = "无法启动安装：$error", messageIsError = true) }
        }
    }

    /** 安装包在缓存里的落点。 */
    private fun updateApkFile(release: UpdateReleaseInfo): File {
        val safeTag = release.tag.replace(Regex("[^A-Za-z0-9._-]"), "_").take(64)
        val dir = File(getApplication<android.app.Application>().cacheDir, "update")
        val name = release.apkName
            ?.substringAfterLast('/')
            ?.replace(Regex("[^A-Za-z0-9._-]"), "_")
            ?.takeIf { it.endsWith(".apk", ignoreCase = true) }
            ?: "zhicode-$safeTag.apk"
        return File(dir, "${safeTag}-$name")
    }

    /** 检查更新的在飞登记键。与下载分开：两者可以同时登记，互不吞掉。 */
    private val ACTION_CHECK_UPDATE = "update.check"
    private val ACTION_DOWNLOAD_UPDATE = "update.download"

    /** 非空表示有一次检查请求在飞（取消时置空，但仍要保留一个可查询的取消源）。 */
    @Volatile
    private var checkUpdateCancellation: UpdateChecker.Cancellation? = null

    /** 非空表示有一次下载在飞。 */
    @Volatile
    private var downloadUpdateCancellation: UpdateChecker.Cancellation? = null

    /** 用户是否按下了「取消下载」。重置时机见 [downloadUpdate] 的收尾。 */
    @Volatile
    private var downloadCancelled = false

    fun openLicenses() {
        _state.update { it.copy(licensesOpen = true) }
    }

    fun closeLicenses() {
        _state.update { it.copy(licensesOpen = false) }
    }

    fun openDevelopers() = _state.update { it.copy(developersOpen = true) }

    fun closeDevelopers() = _state.update { it.copy(developersOpen = false) }

    fun openPrivacy() {
        _state.update { it.copy(privacyOpen = true) }
    }

    fun closePrivacy() {
        _state.update { it.copy(privacyOpen = false) }
    }

    fun removeAttachment(id: String) {
        attachmentPayloads.remove(id)
        val draft = currentAttachmentDraft()
        draft.attachments = draft.attachments.filterNot { it.id == id }
        _state.update { it.copy(attachments = draft.attachments) }
    }

    // ---------- 发送 / 停止 ----------

    /** 从输入框的**当前文字**发送。 */
    fun sendFromComposerText(textState: com.zhizhu.zhicode.compose.ui.core.ComposerTextState) {
        if (showSessionSendBlock()) return
        val text = textState.text()
        if (text.isBlank()) return
        requestComposerText(text)
        // 界面侧可以先清空：`send()` 读的是状态层刚写进去的值。
        // 清空同时让斜杠面板收起（下一行）。
        textState.clear()
        _state.update { it.copy(slashQuery = null, slashMatches = emptyList()) }
        send()
    }

    fun removeQueuedPrompt(chatItemId: String) {
        if (composerQueue.remove(chatItemId) == null) return
        _state.update { s ->
            val remaining = composerQueue.preview()
            s.copy(
                pendingInputs = remaining,
                workingStatus = if (remaining.isEmpty()) null else queuedStatus(remaining.size),
                message = "已取消这条排队消息",
            )
        }
        sendNextQueuedIfIdle()
    }

    fun editQueuedPrompt(chatItemId: String) {
        composerQueue.beginEdit(chatItemId)
        _state.update { it.copy(pendingInputs = composerQueue.preview()) }
    }

    fun finishQueuedEdit(chatItemId: String, text: String?) {
        composerQueue.finishEdit(chatItemId, text)
        _state.update { it.copy(pendingInputs = composerQueue.preview()) }
        sendNextQueuedIfIdle()
    }

    fun sendQueuedNow(chatItemId: String) {
        if (showSessionSendBlock() || !composerQueue.requestSendNow(chatItemId)) return
        if (_state.value.stopping) return
        if (engine.isBusy() || _state.value.composerBusy) {
            stopCurrentTurn(keepQueue = true)
        } else {
            sendNextQueued()
        }
    }

    private fun sendNextQueuedIfIdle() {
        val state = _state.value
        if (!state.composerBusy && !state.stopping && !engine.isBusy()) sendNextQueued()
    }

    private fun sendNextQueued(): Boolean {
        if (_state.value.sessionSendBlockReason != null) return false
        val next = composerQueue.takeNext() ?: return false
        dispatchComposerMessage(next)
        return true
    }

    private fun restoreQueuedDrafts(messages: List<ComposerQueue.Message>) {
        if (messages.isEmpty()) return
        for (message in messages) {
            for ((id, image) in message.draftImages) {
                attachmentPayloads[id] = AttachmentPayload(bytes = null, mimeType = image.mimeType, image = image)
            }
        }
        val attachments = messages.flatMap { it.draftAttachments }
        val draft = currentAttachmentDraft()
        draft.attachments = (attachments + draft.attachments).distinctBy { it.id }
        _state.update { it.copy(attachments = draft.attachments) }
    }

    fun send() = sendInternal(waitForReply = true)

    fun sendWithoutReply() = sendInternal(waitForReply = false)

    /** 长按发送键的入口：从界面持有的文字发送，**不**触发模型。 */
    fun sendWithoutReplyFromComposerText(
        textState: com.zhizhu.zhicode.compose.ui.core.ComposerTextState,
    ) {
        if (showSessionSendBlock()) return
        if (showQuietEditBlock()) return
        val text = textState.text()
        if (text.isBlank()) return
        requestComposerText(text)
        textState.clear()
        _state.update { it.copy(slashQuery = null, slashMatches = emptyList()) }
        sendWithoutReply()
    }

    private fun sendInternal(waitForReply: Boolean) {
        if (showSessionSendBlock()) return
        if (!waitForReply && showQuietEditBlock()) return
        val text = _state.value.composerText.trim()
        if (text.isEmpty()) return
        if (waitForReply && text.startsWith("/")) {
            _state.update { it.copy(composerText = "", composerTextEpoch = it.composerTextEpoch + 1, slashQuery = null, slashMatches = emptyList()) }
            runSlashCommand(text)
            return
        }
        enqueueOrDispatchText(text, waitForReply)
    }

    private fun enqueueOrDispatchText(text: String, waitForReply: Boolean) {
        // 编辑态：改写原消息并从这里重新生成，而不是在末尾追加。
        val editingId = _state.value.editingMessageId
        if (editingId != null) {
            editAndResend(editingId, text)
            return
        }
        val userItem = ChatItem(
            id = newUserMessageId(),
            kind = ChatKind.USER,
            title = "你",
            body = text,
            images = currentImages(),
            attachments = currentFiles(),
            quietContext = !waitForReply,
        )
        val draftAttachments = _state.value.attachments
        val draftImages = draftAttachments.mapNotNull { attachment ->
            currentAttachmentImage(attachment.id)?.let { attachment.id to it }
        }.toMap()
        val message = ComposerQueue.Message(
            userItem, buildPromptWithTextAttachments(text, draftAttachments), buildImageBlocks(), draftAttachments, draftImages,
        )
        clearAttachments()
        val state = _state.value
        if (waitForReply && (engine.isBusy() || state.composerBusy || state.stopping || composerQueue.isNotEmpty)) {
            composerQueue.add(message)
            _state.update { s ->
                val queue = composerQueue.preview()
                s.copy(
                    composerText = "",
                    composerTextEpoch = s.composerTextEpoch + 1,
                    slashQuery = null,
                    slashMatches = emptyList(),
                    pendingInputs = queue,
                    workingStatus = queuedStatus(queue.size),
                )
            }
            sendNextQueuedIfIdle()
            return
        }
        _state.update {
            it.copy(composerText = "", composerTextEpoch = it.composerTextEpoch + 1, slashQuery = null, slashMatches = emptyList())
        }
        if (waitForReply) dispatchComposerMessage(message) else saveQuietMessage(message)
    }

    private fun showQuietEditBlock(): Boolean {
        if (_state.value.editingMessageId == null) return false
        _state.update { it.copy(message = "编辑历史消息时，请点按发送") }
        return true
    }

    private fun saveQuietMessage(message: ComposerQueue.Message) {
        val seq = openSessionSeq
        _state.update {
            it.copy(transcript = it.transcript + message.item, scrollToBottomToken = it.scrollToBottomToken + 1)
        }
        val saved = runCatching {
            engine.recordQuietMessage(message.prompt, message.images, engineOverrides(), message.item.id)
        }
        viewModelScope.launch {
            val result = saved.fold(onSuccess = { it.await() }, onFailure = { Result.failure(it) })
            if (seq != openSessionSeq) {
                if (result.isSuccess) refreshSessions()
                return@launch
            }
            result.onSuccess { sessionId ->
                syncActiveSessionFromDisk(sessionId)
            }.onFailure { error ->
                restoreQueuedDrafts(listOf(message))
                _state.update {
                    it.copy(
                        transcript = it.transcript.filterNot { item -> item.id == message.item.id },
                        composerText = listOf(message.item.body, it.composerText).filter(String::isNotBlank).joinToString("\n\n"),
                        composerTextEpoch = it.composerTextEpoch + 1,
                        message = ToolText.friendlyError(error.cause?.message ?: error.message, error),
                        messageIsError = true,
                    )
                }
            }
        }
    }

    private fun showSessionSendBlock(): Boolean {
        val state = _state.value
        val reason = state.sessionSendBlockReason ?: return false
        _state.update { it.copy(message = reason, messageIsError = state.sessionRestoreFailed) }
        return true
    }

    private fun dispatchComposerMessage(message: ComposerQueue.Message) {
        activeComposerMessage = message
        val promptEstimate = maxOf(1, (message.prompt.length + 3) / 4)
        clearTurnStreamingState()
        _state.update {
            it.copy(
                pendingInputs = composerQueue.preview(),
                transcript = it.transcript + message.item.copy(sentPrompt = message.prompt),
                contextTokens = it.contextTokens + promptEstimate,
                composerBusy = true,
                modelWaitLabel = null,
                busySessionIds = it.busySessionIds + it.activeSessionId,
                // 发送即恢复吸底：用户可能正在翻历史，气泡不能落在屏幕外。
                scrollToBottomToken = it.scrollToBottomToken + 1,
            ).waitingForModel()
        }
        startTurn(message.prompt, message.images, message.item.id)
    }

    private fun resendMessage(item: ChatItem) {
        if (showSessionSendBlock()) return
        if (engine.isBusy() || _state.value.composerBusy || _state.value.stopping || composerQueue.isNotEmpty) {
            showMessage("当前回合结束后再重发")
            return
        }
        val seq = openSessionSeq
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { replayMessage(item, newUserMessageId(), SessionReader::imageData) }
            }
            if (seq != openSessionSeq || showSessionSendBlock()) return@launch
            if (engine.isBusy() || _state.value.composerBusy || _state.value.stopping || composerQueue.isNotEmpty) {
                showMessage("当前回合结束后再重发")
                return@launch
            }
            result.fold(::dispatchComposerMessage) { failure ->
                showMessage(failure.message ?: "无法重发这条消息", isError = true)
            }
        }
    }

    private fun newUserMessageId(): String = "u-${java.util.UUID.randomUUID()}"

    /** 从历史消息前创建分支并重新生成。 */
    private fun editAndResend(messageId: String, text: String) {
        val snapshot = _state.value
        val previous = snapshot.transcript.firstOrNull { it.id == messageId && it.kind == ChatKind.USER }
        if (previous == null) {
            _state.update { it.copy(editingMessageId = null, message = "找不到要编辑的消息") }
            return
        }
        if (engine.isBusy() || snapshot.composerBusy) {
            _state.update { it.copy(message = "正在生成，等这一轮结束再改", messageIsError = true) }
            return
        }
        val original = snapshot.activeSessionId.ifEmpty { engine.sessionId().orEmpty() }
        val edited = ChatItem(
            id = newUserMessageId(),
            kind = ChatKind.USER,
            title = "你",
            body = text,
            images = currentImages(),
            attachments = currentFiles(),
        )
        val prompt = buildPromptWithTextAttachments(text, snapshot.attachments)
        val imageBlocks = buildImageBlocks()
        val seq = openSessionSeq
        restoringSession = true
        _state.update { it.copy(workingStatus = "正在创建会话分支…") }
        viewModelScope.launch {
            val originalImages = withContext(Dispatchers.IO) {
                previous.images.map { image ->
                    val data = image.data.ifEmpty { image.origin?.let(SessionReader::imageData).orEmpty() }
                    image.copy(data = data, origin = null)
                }
            }
            if (seq != openSessionSeq) return@launch
            if (originalImages.any { it.data.isEmpty() }) {
                restoringSession = false
                _state.update { it.copy(workingStatus = null, message = "无法读取原消息的图片", messageIsError = true) }
                return@launch
            }
            originalImages.forEach { image ->
                imageBlocks.put(
                    JSONObject().put("type", "image").put(
                        "source",
                        JSONObject().put("type", "base64").put("data", image.data).put("media_type", image.mimeType),
                    ).put("name", image.name),
                )
            }
            val message = ComposerQueue.Message(edited.copy(images = edited.images + originalImages), prompt, imageBlocks)
            val result = engine.forkBeforeMessage(original, messageId, engineOverrides()).await()
            if (seq != openSessionSeq) return@launch
            val forkId = result.getOrElse { failure ->
                restoringSession = false
                _state.update {
                    it.copy(workingStatus = null, message = failure.cause?.message ?: failure.message, messageIsError = true)
                }
                return@launch
            }
            val page = withContext(Dispatchers.IO) { runCatching { SessionReader.openPage(forkId) }.getOrNull() }
            if (seq != openSessionSeq) return@launch
            restoringSession = false
            clearAttachments()
            composerQueue.clear()
            _state.update {
                it.copy(
                    activeSessionId = forkId,
                    attachments = attachmentDrafts.forSession(forkId).attachments,
                    composerText = "",
                    composerTextEpoch = it.composerTextEpoch + 1,
                    editingMessageId = null,
                    slashQuery = null,
                    slashMatches = emptyList(),
                    transcript = page?.items.orEmpty(),
                    subagents = page?.subagents.orEmpty(),
                    transcriptHasOlder = page?.hasMore == true,
                    transcriptOldestSeq = page?.oldestSeq ?: -1L,
                    transcriptHasNewer = false,
                    transcriptLoadingOlder = false,
                    transcriptPrependRevision = 0,
                    transcriptJumpRevision = 0,
                    contextTokens = engine.estimateContextTokens(),
                    contextStats = engine.contextStats(),
                    tasks = page?.tasks.orEmpty(),
                )
            }
            refreshSessions()
            dispatchComposerMessage(message)
        }
    }

    /** 退出编辑态；已写进输入框的草稿保留。 */
    fun cancelEditMessage() {
        _state.update { it.copy(editingMessageId = null) }
    }

    /** 把一条提示词交给真实引擎。 */
    private fun startTurn(prompt: String, extraContent: JSONArray? = null, chatItemId: String = "") {
        // 记下这一轮属于哪个会话。
        // （普通消息与 /init 都走它），只需维护一处；错误迟到时靠它判断该不该落地。
        turnSessionId = _state.value.activeSessionId
        // 这一轮的起点，用于在回合结束时算出耗时（见 onEngineTurnComplete）。
        turnStartedAtElapsedMs = android.os.SystemClock.elapsedRealtime()
        agentLiveActivity.begin(_state.value.activeSessionId)
        runCatching { engine.sendPrompt(prompt, extraContent, engineOverrides(), chatItemId) }.onFailure { error ->
            finishTurnWithError(ToolText.friendlyError(error.message, error))
        }
    }

    /** 把当前界面状态翻译成引擎覆盖项。 */
    private fun engineOverrides(s: WorkspaceUiState = _state.value): EngineOverrides {
        // 搜索后端：**有生效的服务就用它**，否则回落到免费后端（auto）。
        val activeService = runCatching { SearchServiceStore.active(getApplication()) }.getOrNull()
        val serviceKey = activeService?.let {
            runCatching { ApiSettingsStore.getSearchServiceKey(getApplication(), it.id) }.getOrDefault("")
        }.orEmpty()
        val legacyKey = s.settings.webSearchKeys[s.settings.webSearchProvider] ?: ""
        return EngineOverrides(
            permissionMode = s.permissionMode.toEngineMode(),
            effort = s.effort.toEngineEffort(),
            contextWindow = s.contextWindow,
            projectDirectory = s.projectPath,
            customSystemPrompt = s.settings.customSystemPrompt,
            initPrompt = s.settings.initPrompt,
            summaryPrompt = s.settings.summaryPrompt,
            compactPromptHead = s.settings.compactPromptHead,
            visionEnabled = s.settings.visionEnabled,
            autoCompact = s.settings.autoCompact,
            autoCompactPercent = s.settings.autoCompactPercent,
            webSearchEnabled = s.settings.webSearchEnabled,
            // 服务类型的小写名就是引擎侧的 provider（见 WebSearchTool.providerName）。
            webSearchProvider = activeService?.type?.name?.lowercase()
                ?: when (s.settings.webSearchProvider) {
                    WebSearchProvider.AUTO -> "auto"
                    WebSearchProvider.DUCKDUCKGO -> "duckduckgo"
                    WebSearchProvider.BING -> "bing"
                    WebSearchProvider.TAVILY -> "tavily"
                    WebSearchProvider.EXA -> "exa"
                    WebSearchProvider.BRAVE -> "brave"
                    WebSearchProvider.SEARXNG -> "searxng"
                },
            webSearchMaxResults = s.settings.webSearchMaxResults,
            webTimeoutSec = s.settings.webSearchTimeoutSec,
            // 密钥取**生效服务**的那一份；没有服务时回落到老配置的单键。
            webSearchApiKey = if (activeService != null) serviceKey else legacyKey,
            webSearchBaseUrl = activeService?.config?.get(SearchFieldName.BASE_URL)
                ?: s.settings.webSearchSearxngUrl,
            webSearchServiceConfig = activeService?.config?.let { config ->
                runCatching { org.json.JSONObject(config.toMap()).toString() }.getOrDefault("")
            } ?: "",
            rootExecutionEnabled = s.settings.rootExecutionEnabled,
            shizukuExecutionEnabled = s.settings.shizukuExecutionEnabled,
            forcedKeepAliveEnabled = s.settings.forcedKeepAliveEnabled,
            maxConcurrentSubagents = s.settings.maxConcurrentSubagents,
            model = configuredModelIdOrNull(s.modelLabel)?.takeIf { s.modelProfileId != null },
            modelProfileId = s.modelProfileId,
            roleCard = roleCardOverride,
        )
    }

    fun stop() = stopCurrentTurn(keepQueue = false)

    private fun stopCurrentTurn(keepQueue: Boolean) {
        val snapshot = _state.value
        // 什么都没跑时不进停止流程：否则会点亮一个"正在停止…"，
        // 三秒后再由看门狗自己收掉 —— 无中生有的一句状态。
        if (!snapshot.composerBusy && !snapshot.stopping
            && snapshot.workingStatus == null && !engine.isBusy()) {
            return
        }
        val attempt = stopAttempts + 1
        stopAttempts = attempt
        val firstAttempt = attempt == 1
        agentLiveActivity.stopping()
        val queued = if (keepQueue) emptyList() else composerQueue.takeAll()
        restoreQueuedDrafts(queued)

        // 引擎的 cancel() 会一并取消权限/提问/计划三个门控，
        // 所以这里不需要再单独回执一次权限，只要把界面状态收干净。
        engine.cancel(waitForTurnEnd = true)
        if (firstAttempt) {
            pendingPermissionId = null
            progressBuffers.clear()
            liveTools.clear()
            currentGroupId = null
            clearStepBlockTracking()
        }
        _state.update {
            // 停止时把还在排队的预输入**还原回输入框**（拼成多行逐条显示）
            val restored = (queued.map { q -> q.item.body } + it.composerText)
                .filter { text -> text.isNotBlank() }.joinToString("\n")
            it.copy(
                stopping = true,
                // 保持忙碌态：真实状态就是"命令可能还在跑"。
                composerBusy = true,
                workingStatus = if (firstAttempt) {
                    "正在停止当前任务…"
                } else {
                    "正在停止当前任务…（第 $attempt 次）"
                },
                permissionRequest = null,
                composerText = restored,
                composerTextEpoch = if (queued.isEmpty()) it.composerTextEpoch else it.composerTextEpoch + 1,
                pendingInputs = composerQueue.preview(),
                message = when {
                    keepQueue -> "正在打断当前回复"
                    queued.isNotEmpty() -> "正在停止当前任务，${queued.size} 条预输入已放回输入框"
                    firstAttempt -> "正在停止当前任务"
                    else -> "已再次发送停止指令"
                },
            )
        }
        armStopWatchdog()
    }

    /** 停止看门狗：等待引擎的收尾确认，并且**不把界面锁死**。 */
    private fun armStopWatchdog() {
        stopWatchdog?.cancel()
        stopWatchdog = viewModelScope.launch {
            delay(STOP_CONFIRM_MS)
            if (!isStopping()) return@launch
            if (!engine.isBusy()) {
                clearStopState("已停止当前任务")
                return@launch
            }
            _state.update {
                if (!it.stopping) it
                else it.copy(
                    workingStatus = "停止指令已发送，正在等待命令退出…",
                    message = "命令没有立刻退出，可再点一次停止键重发中断",
                )
            }
            delay(STOP_UNLOCK_MS)
            if (!isStopping()) return@launch
            if (!engine.isBusy()) {
                clearStopState("已停止当前任务")
                return@launch
            }
            // 见 KDoc 第 2 档：解锁输入，保留停止键。
            _state.update {
                if (!it.stopping) it
                else it.copy(
                    composerBusy = false,
                    workingStatus = null,
                    busySessionIds = it.busySessionIds - it.activeSessionId,
                    message = "停止指令已发送，但命令仍在运行；可再次点击停止键重发中断",
                    messageIsError = true,
                )
            }
        }
    }

    private fun isStopping(): Boolean = stopAttempts > 0 && _state.value.stopping

    /** 收掉停止流程的簿记（看门狗 + 计数）；不动界面状态本身。 */
    private fun resetStopTracking() {
        stopWatchdog?.cancel()
        stopWatchdog = null
        stopAttempts = 0
    }

    /** 停止流程结束（引擎确认收尾、或者看门狗判定它已经不忙了）。 */
    private fun clearStopState(message: String? = null) {
        agentLiveActivity.finish(AgentActivityOutcome.STOPPED, engine.sessionId())
        finalizeStreaming(keepIfEmpty = false)
        resetStopTracking()
        _state.update {
            if (!it.stopping) it
            else it.copy(
                stopping = false,
                composerBusy = false,
                workingStatus = null,
                modelWaitLabel = null,
                busySessionIds = it.busySessionIds - it.activeSessionId,
                message = message ?: it.message,
                messageIsError = if (message == null) it.messageIsError else false,
            )
        }
        sendNextQueued()
    }

    // ==================================================================

    override fun onEngineSessionStarted(model: String) {
        agentLiveActivity.setSessionId(engine.sessionId())
        if (turnStartedAtElapsedMs <= 0L) {
            turnStartedAtElapsedMs = SystemClock.elapsedRealtime()
        }
        clearTurnStreamingState()
        // 新回合开跑，上一轮的停止流程自动作废：看门狗若还挂着，
        // 它几秒后会去问"停了没有"，而那时候已经在跑新任务了。
        resetStopTracking()
        _state.update {
            it.copy(
                stopping = false,
                composerBusy = true,
                busySessionIds = it.busySessionIds + it.activeSessionId,
            ).waitingForModel()
        }
    }

    /** 取当前流式气泡的 id；没有就建一个。 */
    private fun ensureStreamingAssistant(): String {
        streamingAssistantId?.let { return it }
        val id = nextId("a")
        streamingAssistantId = id
        _state.update { s ->
            s.copy(
                transcript = s.transcript + ChatItem(
                    id = id,
                    kind = ChatKind.ASSISTANT,
                    title = "ZhiCode",
                    body = "",
                    streaming = true,
                ),
            )
        }
        return id
    }

    private fun updateTranscriptItem(
        itemId: String,
        workingStatus: String? = null,
        bumpRevision: Boolean = false,
        modelResponded: Boolean = false,
        transform: (ChatItem) -> ChatItem,
    ) {
        _state.update { s ->
            val idx = s.transcript.indexOfLast { it.id == itemId }
            if (idx < 0) return@update s
            val updated = s.transcript.toMutableList()
            updated[idx] = transform(updated[idx])
            s.copy(
                transcript = updated,
                workingStatus = workingStatus ?: s.workingStatus,
                modelWaitLabel = if (modelResponded) null else s.modelWaitLabel,
                transcriptRevision = if (bumpRevision) s.transcriptRevision + 1 else s.transcriptRevision,
            )
        }
    }

    private fun updateToolInItem(
        item: ChatItem,
        toolId: String,
        transform: (ToolActivity) -> ToolActivity,
    ): ChatItem = when (item.kind) {
        ChatKind.TOOL_GROUP -> item.copy(
            tools = item.tools.map { if (it.id == toolId) transform(it) else it },
        )
        ChatKind.ASSISTANT -> item.copy(
            blocks = item.blocks.map { block ->
                if (block is ChatBlock.Tool && block.id == toolId) {
                    block.copy(activity = transform(block.activity))
                } else block
            },
        )
        else -> item
    }

    private fun settleStreamingBlocks(
        item: ChatItem,
        nowMs: Long = SystemClock.elapsedRealtime(),
        preserveThinkingId: String? = null,
    ): ChatItem {
        if (item.blocks.isEmpty()) return item
        var changed = false
        val settled = item.blocks.map { block ->
            when (block) {
                is ChatBlock.Thinking -> when {
                    block.id == preserveThinkingId -> block
                    !block.streaming -> block
                    else -> {
                        changed = true
                        val elapsed = if (block.elapsedMs > 0L) block.elapsedMs
                        else block.startedAtMs.takeIf { it > 0L }?.let { maxOf(0L, nowMs - it) } ?: -1L
                        block.copy(streaming = false, elapsedMs = elapsed)
                    }
                }
                is ChatBlock.Text -> if (!block.streaming) block else {
                    changed = true
                    block.copy(streaming = false)
                }
                is ChatBlock.Tool -> block
            }
        }
        return if (changed) item.copy(blocks = settled) else item
    }

    private fun findItemAndTool(toolId: String): Pair<ChatItem, ToolActivity>? {
        val transcript = _state.value.transcript
        for (i in transcript.lastIndex downTo 0) {
            val item = transcript[i]
            val found = item.findTool(toolId)
            if (found != null) return item to found
        }
        return null
    }

    private fun sealStreamingAssistant() {
        val id = streamingAssistantId ?: return
        clearStepBlockTracking()
        streamingAssistantId = null
        _state.update { s ->
            s.copy(
                transcript = s.transcript.mapNotNull { item ->
                    if (item.id != id) item
                    else {
                        val settled = settleStreamingBlocks(item)
                        if (settled.blocks.isEmpty() && settled.body.isBlank() && settled.thinking.isBlank()) null
                        else settled.copy(streaming = false)
                    }
                },
            )
        }
    }

    private fun clearStepBlockTracking() {
        blockIndexToId.clear()
        thinkingStartedAtMs.clear()
    }

    override fun onEngineStepStart() {
        clearStepBlockTracking()
        _state.update { if (it.composerBusy && !it.stopping) it.waitingForModel() else it }
    }

    override fun onEngineAssistantStepStart() {
        agentLiveActivity.nextStep()
        responseStepBlockCount = _state.value.transcript.lastOrNull { it.id == streamingAssistantId }?.blocks?.size ?: 0
        clearStepBlockTracking()
    }

    override fun onEngineThinkingStart(contentIndex: Int) {
        agentLiveActivity.thinking(contentIndex)
    }

    override fun onEngineThinkingBlock(contentIndex: Int, delta: String) {
        if (delta.isEmpty()) return
        appendThinkingDelta(contentIndex, delta)
    }

    override fun onEngineThinkingEnd(contentIndex: Int, content: String, elapsedMs: Long, redacted: Boolean) {
        agentLiveActivity.endThinking(contentIndex, redacted)
        val hasContent = redacted || content.isNotEmpty()
        val assistantId = streamingAssistantId ?: if (hasContent) ensureStreamingAssistant() else return
        val blockId = blockIndexToId.getOrPut(contentIndex) { "$assistantId-${nextId("tb")}" }
        val now = SystemClock.elapsedRealtime()
        val startedAt = thinkingStartedAtMs.remove(contentIndex) ?: 0L
        val finalElapsed = when {
            elapsedMs > 0L -> elapsedMs
            startedAt > 0L -> maxOf(0L, now - startedAt)
            else -> -1L
        }
        val status = if (hasContent && _state.value.modelWaitLabel != null) "思考过程" else null
        updateTranscriptItem(assistantId, workingStatus = status, bumpRevision = true, modelResponded = hasContent) { item ->
            val idx = item.blocks.indexOfFirst { it.id == blockId }
            val nextBlocks = if (idx >= 0) {
                item.blocks.toMutableList().also { list ->
                    val prev = list[idx] as? ChatBlock.Thinking
                    if (prev != null) {
                        val finalText = content.takeIf { it.length >= prev.text.length && it.isNotEmpty() } ?: prev.text
                        list[idx] = prev.copy(
                            text = finalText.takeLast(THINKING_LIMIT),
                            streaming = false,
                            elapsedMs = maxOf(prev.elapsedMs, finalElapsed),
                            redacted = redacted || prev.redacted,
                        )
                    }
                }
            } else if (redacted || content.isNotBlank()) {
                item.blocks + ChatBlock.Thinking(
                    id = blockId,
                    text = content.takeLast(THINKING_LIMIT),
                    streaming = false,
                    elapsedMs = finalElapsed,
                    redacted = redacted,
                )
            } else item.blocks
            item.copy(
                blocks = nextBlocks,
                thinking = (content.ifBlank { item.thinking }).takeLast(THINKING_LIMIT),
            )
        }
    }

    override fun onEngineTextStart(contentIndex: Int) {
        agentLiveActivity.answering()
    }

    override fun onEngineTextBlock(contentIndex: Int, delta: String) {
        if (delta.isEmpty()) return
        appendTextDelta(contentIndex, delta)
    }

    override fun onEngineTextEnd(contentIndex: Int, content: String) {
        if (content.isNotEmpty() && contentIndex !in blockIndexToId) appendTextDelta(contentIndex, content)
        val assistantId = streamingAssistantId ?: return
        val blockId = blockIndexToId[contentIndex] ?: return
        updateTranscriptItem(assistantId) { item ->
            val idx = item.blocks.indexOfFirst { it.id == blockId }
            if (idx < 0) item else {
                val updated = item.blocks.toMutableList()
                val prev = updated[idx] as? ChatBlock.Text
                if (prev != null) {
                    val finalText = content.takeIf { it.length > prev.text.length } ?: prev.text
                    updated[idx] = prev.copy(text = finalText, streaming = false)
                }
                item.copy(blocks = updated)
            }
        }
    }

    override fun onEngineToolPrepare(contentIndex: Int, toolId: String, toolName: String) {
        if (ToolText.isWorkflowTool(toolName)) {
            streamingAssistantId?.let { assistantId ->
                updateTranscriptItem(assistantId, workingStatus = "正在执行 $toolName…", modelResponded = true) { item ->
                    settleStreamingBlocks(item)
                }
            } ?: _state.update { it.copy(workingStatus = "正在执行 $toolName…", modelWaitLabel = null) }
            return
        }
        val assistantId = ensureStreamingAssistant()
        val id = toolId.ifBlank { blockIndexToId.getOrPut(contentIndex) { nextId("t") } }
        blockIndexToId[contentIndex] = id
        val now = SystemClock.elapsedRealtime()
        val placeholder = ToolActivity(
            id = id,
            toolName = toolName,
            displayName = ToolText.userFacingName(toolName),
            kind = ToolText.kindOf(toolName),
            startedAtMs = now,
            streamingArgs = true,
        )
        updateTranscriptItem(assistantId, workingStatus = "正在准备 $toolName…", modelResponded = true) { item ->
            val settled = settleStreamingBlocks(item, now)
            if (settled.blocks.any { it.id == id }) settled
            else settled.copy(blocks = settled.blocks + ChatBlock.Tool(id = id, activity = placeholder))
        }
    }

    override fun onEngineToolPrepared(contentIndex: Int, id: String, name: String, input: JSONObject?) {
        val previousPlaceholderId = blockIndexToId[contentIndex]
        if (ToolText.isWorkflowTool(name)) {
            if (previousPlaceholderId != null) {
                streamingAssistantId?.let { assistantId ->
                    updateTranscriptItem(assistantId) { item ->
                        settleStreamingBlocks(item).let { settled ->
                            settled.copy(blocks = settled.blocks.filterNot { it.id == previousPlaceholderId || it.id == id })
                        }
                    }
                }
            }
            _state.update { it.copy(workingStatus = "正在执行 $name…", modelWaitLabel = null) }
            return
        }
        upsertPiToolBlock(id, name, input, placeholderId = previousPlaceholderId, stillPreparing = false)
    }

    override fun onEngineText(delta: String) {
        if (delta.isEmpty()) return
        appendTextDelta(-1, delta)
    }

    override fun onEngineThinking(delta: String) {
        if (delta.isEmpty()) return
        appendThinkingDelta(-1, delta)
    }

    private fun appendThinkingDelta(contentIndex: Int, delta: String) {
        agentLiveActivity.appendThinking(contentIndex, delta)
        val id = ensureStreamingAssistant()
        val now = SystemClock.elapsedRealtime()
        if (contentIndex >= 0 && !thinkingStartedAtMs.containsKey(contentIndex)) {
            thinkingStartedAtMs[contentIndex] = now
        }
        val mappedId = if (contentIndex >= 0) blockIndexToId.getOrPut(contentIndex) { "$id-${nextId("tb")}" } else null
        updateTranscriptItem(id, workingStatus = "正在思考…", modelResponded = true) { item ->
            val targetIdx = when {
                mappedId != null -> item.blocks.indexOfFirst { it.id == mappedId }
                else -> {
                    val lastIdx = item.blocks.lastIndex
                    if (lastIdx >= 0 && item.blocks[lastIdx] is ChatBlock.Thinking && (item.blocks[lastIdx] as ChatBlock.Thinking).streaming) lastIdx else -1
                }
            }
            val nextBlocks = if (targetIdx >= 0) {
                item.blocks.toMutableList().also { list ->
                    val prev = list[targetIdx] as ChatBlock.Thinking
                    list[targetIdx] = prev.copy(
                        text = (prev.text + delta).takeLast(THINKING_LIMIT),
                        streaming = true,
                        startedAtMs = if (prev.startedAtMs > 0L) prev.startedAtMs else now,
                    )
                }
            } else {
                val base = settleStreamingBlocks(item, now).blocks
                base + ChatBlock.Thinking(
                    id = mappedId ?: "$id-${nextId("tb")}",
                    text = delta.takeLast(THINKING_LIMIT),
                    streaming = true,
                    startedAtMs = now,
                )
            }
            item.copy(
                blocks = nextBlocks,
                thinking = (item.thinking + delta).takeLast(THINKING_LIMIT),
            )
        }
    }

    private fun appendTextDelta(contentIndex: Int, delta: String) {
        agentLiveActivity.answering()
        val id = ensureStreamingAssistant()
        val mappedId = if (contentIndex >= 0) blockIndexToId.getOrPut(contentIndex) { "$id-${nextId("tx")}" } else null
        updateTranscriptItem(id, workingStatus = "正在回复…", modelResponded = true) { item ->
            val targetIdx = when {
                mappedId != null -> item.blocks.indexOfFirst { it.id == mappedId }
                else -> {
                    val lastIdx = item.blocks.lastIndex
                    if (lastIdx >= 0 && item.blocks[lastIdx] is ChatBlock.Text) lastIdx else -1
                }
            }
            val nextBlocks = if (targetIdx >= 0) {
                item.blocks.toMutableList().also { list ->
                    val prev = list[targetIdx] as ChatBlock.Text
                    list[targetIdx] = prev.copy(text = prev.text + delta, streaming = true)
                }
            } else {
                val base = settleStreamingBlocks(item).blocks
                base + ChatBlock.Text(
                    id = mappedId ?: "$id-${nextId("tx")}",
                    text = delta,
                    streaming = true,
                )
            }
            item.copy(
                blocks = nextBlocks,
                body = item.body + delta,
            )
        }
    }

    override fun onEngineToolBatchStarted(toolIds: List<String>) {
        sealStreamingAssistant()
        val groupId = nextId("g")
        currentGroupId = groupId
        _state.update { s ->
            s.copy(
                transcript = s.transcript + ChatItem(
                    id = groupId,
                    kind = ChatKind.TOOL_GROUP,
                    tools = emptyList(),
                ),
            )
        }
    }

    override fun onEngineToolUse(id: String, name: String, input: JSONObject?) {
        agentLiveActivity.startTool(id, ToolText.userFacingName(name).take(40))
        if (ToolText.isWorkflowTool(name)) {
            _state.update { it.copy(workingStatus = "正在执行 $name…", modelWaitLabel = null) }
            return
        }
        val groupId = currentGroupId
        if (groupId != null) {
            appendToolToLegacyGroup(groupId, id, name, input)
            return
        }
        upsertPiToolBlock(id, name, input, placeholderId = null, stillPreparing = false)
    }

    private fun buildToolActivity(id: String, name: String, input: JSONObject?, streamingArgs: Boolean = false): ToolActivity {
        val (added, deleted) = ToolText.delta(name, input)
        return ToolActivity(
            id = id,
            toolName = name,
            displayName = ToolText.userFacingName(name),
            summary = ToolText.summary(name, input) ?: "",
            additions = added,
            deletions = deleted,
            kind = ToolText.kindOf(name),
            startedAtMs = SystemClock.elapsedRealtime(),
            command = input?.optString("command", "") ?: "",
            hint = ToolText.activityHint(name, input),
            readRequests = ToolText.readRequestCount(name, input),
            streamingArgs = streamingArgs,
        )
    }

    private fun upsertPiToolBlock(
        id: String,
        name: String,
        input: JSONObject?,
        placeholderId: String?,
        stillPreparing: Boolean,
    ) {
        val assistantId = ensureStreamingAssistant()
        val activity = buildToolActivity(id, name, input, streamingArgs = stillPreparing)
        liveTools[id] = LiveTool(assistantId, name, activity.command)
        updateTranscriptItem(assistantId, workingStatus = "正在执行 $name…", modelResponded = true) { item ->
            val settled = settleStreamingBlocks(item)
            val idx = settled.blocks.indexOfFirst {
                it is ChatBlock.Tool && (it.id == id || (placeholderId != null && it.id == placeholderId))
            }
            val nextBlocks = if (idx >= 0) {
                settled.blocks.toMutableList().also { list ->
                    val old = (list[idx] as ChatBlock.Tool).activity
                    list[idx] = ChatBlock.Tool(
                        id = id,
                        activity = activity.copy(
                            startedAtMs = old.startedAtMs.takeIf { it > 0L } ?: activity.startedAtMs,
                            output = old.output,
                            expanded = old.expanded,
                        ),
                    )
                }
            } else {
                settled.blocks + ChatBlock.Tool(id = id, activity = activity)
            }
            settled.copy(blocks = nextBlocks)
        }
    }

    private fun appendToolToLegacyGroup(groupId: String, id: String, name: String, input: JSONObject?) {
        val activity = buildToolActivity(id, name, input)
        liveTools[id] = LiveTool(groupId, name, activity.command)
        _state.update { s ->
            val list = if (s.transcript.any { it.id == groupId }) s.transcript
            else s.transcript + ChatItem(id = groupId, kind = ChatKind.TOOL_GROUP)
            s.copy(
                transcript = list.map { item ->
                    if (item.id != groupId) item else item.copy(tools = item.tools + activity)
                },
                workingStatus = "正在执行 $name…",
                modelWaitLabel = null,
            )
        }
    }

    override fun onEngineToolProgress(id: String, chunk: String, stderr: Boolean, elapsedMs: Long) {
        onEngineToolProgressSnapshot(id, chunk, stderr, elapsedMs, replaceSnapshot = false)
    }

    override fun onEngineToolProgressSnapshot(
        id: String,
        snapshot: String,
        stderr: Boolean,
        elapsedMs: Long,
        replaceSnapshot: Boolean,
    ) {
        val live = liveTools[id] ?: return
        val buffer = if (replaceSnapshot) {
            LiveOutput.replace(snapshot, stderr = stderr, keep = LIVE_OUTPUT_LIMIT)
        } else {
            LiveOutput.append(
                previous = progressBuffers[id] ?: LiveOutput.Buffer(),
                chunk = snapshot,
                stderr = stderr,
                keep = LIVE_OUTPUT_LIMIT,
            )
        }
        progressBuffers[id] = buffer
        val text = buffer.text
        updateTranscriptItem(live.itemId) { item ->
            updateToolInItem(item, id) { tool ->
                if (tool.completed) tool else tool.copy(
                    output = text,
                    stdoutChars = buffer.stdoutChars,
                    stderrChars = buffer.stderrChars,
                    elapsedMs = maxOf(tool.elapsedMs, elapsedMs),
                    streamingArgs = false,
                )
            }
        }
    }

    override fun onEngineToolResult(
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
        agentLiveActivity.finishTool(id, isError)
        val live = liveTools.remove(id)
        progressBuffers.remove(id)
        val targetItemId = live?.itemId ?: findItemAndTool(id)?.first?.id
        var changedSummary = ""

        if (targetItemId != null) {
            updateTranscriptItem(targetItemId, workingStatus = "正在继续处理…") { item ->
                updateToolInItem(item, id) { tool ->
                    changedSummary = tool.summary.trim()
                    val computedElapsed = when {
                        durationMs > 0L -> durationMs
                        tool.startedAtMs > 0L -> maxOf(0L, SystemClock.elapsedRealtime() - tool.startedAtMs)
                        else -> 0L
                    }
                    val shortDiff = diff.isNotBlank() &&
                        !isError &&
                        ToolText.kindOf(name) == ToolKind.EDIT &&
                        diff.count { it == '\n' } <= 20
                    tool.copy(
                        completed = true,
                        failed = isError,
                        exitCode = exitCode,
                        output = content,
                        diff = diff,
                        previews = previews,
                        elapsedMs = maxOf(tool.elapsedMs, computedElapsed),
                        additions = addedLines.coerceAtLeast(0),
                        deletions = deletedLines.coerceAtLeast(0),
                        streamingArgs = false,
                        expanded = tool.expanded || shortDiff || (isError && ToolText.isPackageManagerTool(command)),
                    )
                }
            }
        }
        val changedFile = if (diff.isNotBlank() || addedLines > 0 || deletedLines > 0) {
            changedSummary.substringAfterLast(' ').ifBlank { null }
        } else null
        if (changedFile != null) {
            _state.update { s ->
                val index = s.transcript.indexOfLast { it.kind == ChatKind.ASSISTANT }
                if (index < 0) s
                else s.copy(
                    transcript = s.transcript.toMutableList().also { list ->
                        val item = list[index]
                        if (changedFile !in item.editedFiles) {
                            list[index] = item.copy(editedFiles = (item.editedFiles + changedFile).distinct())
                        }
                    },
                    transcriptRevision = s.transcriptRevision + 1,
                )
            }
        }
    }

    override fun onEngineToolBatchCompleted(toolIds: List<String>) {
        if (toolIds.isEmpty()) return
        val groupId = currentGroupId
        if (groupId != null) {
            _state.update { s ->
                s.copy(
                    transcript = s.transcript.map { item ->
                        if (item.id != groupId) item
                        else {
                            val touched = item.tools.any { it.id in toolIds }
                            if (!touched) item
                            else item.copy(
                                groupCompleted = true,
                                tools = item.tools.map { tool ->
                                    if (tool.id in toolIds) tool.closeWithoutResult("工具在返回结果前结束。") else tool
                                },
                            )
                        }
                    },
                )
            }
            currentGroupId = null
        }
    }

    override fun onEnginePermissionRequest(requestId: String, tool: String, summary: String, highRisk: Boolean) {
        agentLiveActivity.waitFor(requestId)
        pendingPermissionId = requestId
        _state.update {
            it.copy(
                permissionRequest = PermissionRequest(
                    id = requestId,
                    tool = tool,
                    subtitle = subtitleFor(tool),
                    detail = summary,
                    riskLevel = if (highRisk) RiskLevel.HIGH else RiskLevel.NORMAL,
                ),
            )
        }
    }

    override fun onHostPermissionClosed(requestId: String) {
        if (pendingPermissionId != requestId) return
        agentLiveActivity.resumeFrom(requestId)
        pendingPermissionId = null
        _state.update { it.copy(permissionRequest = null) }
    }

    override fun onEngineQuestionRequest(requestId: String, questionsJson: String) {
        val questions = runCatching { JSONArray(questionsJson) }.getOrDefault(JSONArray())
        if (questions.length() == 0) {
            engine.respondQuestion(requestId, JSONObject())
            return
        }
        pendingQuestions = PendingQuestions(requestId = requestId, questions = questions)
        agentLiveActivity.waitFor(requestId)
        showQuestionStep()
    }

    /** 展示提问流程的第 [step] 步。 */
    private fun showQuestionStep() {
        val flow = pendingQuestions ?: return
        val question = flow.questions.optJSONObject(flow.index)
        if (question == null) {
            advanceQuestion(JSONObject())
            return
        }
        val options = question.optJSONArray("options")
        val choices = buildList {
            if (options != null) {
                for (i in 0 until options.length()) {
                    val option = options.optJSONObject(i) ?: continue
                    add(ChoiceOption(label = option.optString("label", ""), detail = option.optString("description", "")))
                }
            }
        }
        val isLast = flow.index >= flow.questions.length() - 1
        _state.update {
            it.copy(
                choicePicker = ChoicePickerState(
                    title = question.optString("header", "问题"),
                    intent = ChoiceIntent.QUESTION,
                    prompt = question.optString("question", "ZhiCode 应该怎么做？"),
                    options = choices,
                    allowFreeForm = true,
                    freeFormHint = "其他回答…",
                    multiSelect = question.optBoolean("multiSelect", false),
                    submitLabel = if (isLast) "提交" else "下一步",
                    questionStepIndex = flow.index,
                    questionTotalSteps = flow.questions.length(),
                ),
            )
        }
    }

    /** 记录这一步的答案并前进；已是最后一步则回执引擎。 */
    private fun advanceQuestion(answer: Any?) {
        val flow = pendingQuestions ?: return
        val question = flow.questions.optJSONObject(flow.index)
        val key = question?.optString("question", "") ?: ""
        if (key.isNotEmpty() && answer != null) {
            runCatching { flow.answers.put(key, answer) }
        }
        val next = flow.index + 1
        if (next >= flow.questions.length()) {
            pendingQuestions = null
            agentLiveActivity.resumeFrom(flow.requestId)
            _state.update { it.copy(choicePicker = null) }
            engine.respondQuestion(flow.requestId, flow.answers)
            return
        }
        flow.index = next
        showQuestionStep()
    }

    /** Dock 提问卡片一站式提交当前步：自由输入优先，其次所选选项。 */
    fun submitQuestionDockAnswer(selectedIndices: List<Int>, freeFormText: String) {
        val picker = _state.value.choicePicker ?: return
        if (picker.intent != ChoiceIntent.QUESTION) return
        val trimmed = freeFormText.trim()
        val answer: Any? = when {
            trimmed.isNotEmpty() -> trimmed
            else -> {
                val labels = selectedIndices.mapNotNull { picker.options.getOrNull(it)?.label }
                when {
                    labels.isEmpty() -> null
                    picker.multiSelect -> JSONArray(labels)
                    else -> labels.first()
                }
            }
        }
        advanceQuestion(answer)
    }

    /** 取消整个提问流程：回执取消标志或空答案。 */
    private fun cancelQuestions() {
        val flow = pendingQuestions ?: return
        pendingQuestions = null
        agentLiveActivity.resumeFrom(flow.requestId)
        _state.update { it.copy(choicePicker = null) }
        engine.respondQuestion(flow.requestId, JSONObject(), cancelled = true)
        appendInfo("已跳过提问", "ZhiCode 的提问被跳过，它会按「未选择」继续。")
    }

    override fun onEnginePlanApprovalRequest(request: EnginePlanApproval) {
        agentLiveActivity.waitFor(request.requestId)
        _state.update { it.copy(planApproval = request.toUiPlanApproval()) }
    }

    override fun onEnginePlanWorkflowSynced(state: PlanWorkflowState) {
        _state.update { s ->
            val targetMode = when (state.status) {
                PlanWorkflowState.Status.PLANNING,
                PlanWorkflowState.Status.AWAITING_APPROVAL -> PermissionMode.PLAN
                else -> if (s.permissionMode == PermissionMode.PLAN) {
                    engineModeToUi(state.approvedPermissionMode.ifBlank { state.previousPermissionMode })
                } else s.permissionMode
            }
            if (targetMode == s.permissionMode) s else s.copy(permissionMode = targetMode)
        }
    }

    override fun onEngineAutoCompactionCompleted(summary: String, tokensBefore: Int, tokensAfter: Int) {
        val detail = buildString {
            if (tokensBefore > 0 && tokensAfter > 0) {
                append("自动压缩了较早上下文（")
                append(formatTokens(tokensBefore))
                append(" → ")
                append(formatTokens(tokensAfter))
                append("）。")
            } else {
                append("自动压缩了较早上下文。")
            }
            if (summary.isNotBlank()) {
                append('\n')
                append(summary.take(COMPACT_SUMMARY_LIMIT))
                if (summary.length > COMPACT_SUMMARY_LIMIT) append("…")
            }
        }
        appendInfo("上下文自动压缩", detail)
    }

    override fun onEngineTasksChanged(tasks: List<AgentTask>) {
        _state.update { it.copy(tasks = tasks) }
    }

    override fun onEngineSubagentUpdate(sessionId: String, activity: SubagentActivity) {
        val current = _state.value
        if (current.transcriptLoading || sessionId != current.activeSessionId.ifEmpty { engine.sessionId() }) return
        val entry = activity.forMonitor()
        _state.update { state ->
            if (state.subagents[entry.runId] == entry) state
            else state.copy(subagents = state.subagents + (entry.runId to entry))
        }
        val (item, _) = findItemAndTool(activity.toolCallId) ?: return
        updateTranscriptItem(item.id, bumpRevision = true) { row ->
            updateToolInItem(row, activity.toolCallId) { it.copy(subagent = activity) }
        }
    }

    override fun onEngineSubagentView(sessionId: String, view: SubagentView) {
        val current = _state.value
        if (view.runId != current.subagentOpenRun || sessionId != current.activeSessionId.ifEmpty { engine.sessionId() }) return
        _state.update { it.copy(subagentView = view) }
    }

    override fun onEngineProjectDirectoryChanged(directory: String) {
        _state.update {
            it.copy(
                projectPath = directory,
                projectName = directory.trimEnd('/').substringAfterLast('/').ifEmpty { directory },
                filePath = directory,
            )
        }
    }

    override fun onEngineResponseRetry(status: String?) {
        if (!_state.value.composerBusy || _state.value.stopping) return
        agentLiveActivity.nextStep()
        clearStepBlockTracking()
        val assistantId = streamingAssistantId
        if (status != null && assistantId != null && responseStepBlockCount > 0) {
            updateTranscriptItem(assistantId) { it.keepCompletedModelSteps(responseStepBlockCount) }
        } else {
            discardStreamingAssistant()
        }
        liveTools.clear()
        progressBuffers.clear()
        _state.update { it.waitingForModel(status ?: "连接中断，正在重试模型请求…") }
    }

    override fun onEngineInterruptedBySteering() {
        agentLiveActivity.nextStep()
        clearStepBlockTracking()
        discardStreamingAssistant()
        responseStepBlockCount = 0
        _state.update { it.copy(composerBusy = true).waitingForModel("旧响应已打断，正在按最新纠正重新规划…") }
    }

    override fun onEngineUsage(inputTokens: Long, outputTokens: Long) {
        val used = maxOf(0L, inputTokens) + maxOf(0L, outputTokens)
        _state.update { s ->
            // 有效窗口下限 16000：配置里若是 0/异常值，也不能让上下文条除出 Inf。
            val window = maxOf(16_000, engine.contextWindowTokens().takeIf { it > 0 } ?: s.contextWindow)
            val shown = if (used > 0) used.toInt() else engine.estimateContextTokens()
            s.copy(contextTokens = shown, contextWindow = window)
        }
    }

    override fun onEngineContextStats(stats: ContextStats) {
        _state.update { it.copy(contextStats = stats) }
    }

    override fun onEnginePiCommandsChanged(commands: List<SlashCommand>) {
        piExtensionCommands = commands
        val q = _state.value.slashQuery
        if (q != null) {
            _state.update { it.copy(slashMatches = slashMatchesFor(q)) }
        }
    }

    override fun onEngineStatus(status: String) {
        val text = status.takeIf { it.isNotBlank() }?.let { ToolText.displayStatus(it, "thinking", true) }
        _state.update { it.copy(workingStatus = text ?: it.modelWaitLabel) }
        if (text != null) appendProcessStep(text)
    }

    override fun onEngineTurnComplete(stopReason: String, elapsedMs: Long, inputTokens: Long, outputTokens: Long) {
        activeComposerMessage = null
        val stopped = _state.value.stopping || stopReason.equals("cancelled", ignoreCase = true) ||
            stopReason.equals("aborted", ignoreCase = true)
        finalizeStreaming(keepIfEmpty = false)
        // 停止流程到此为止：引擎已经把这一轮收干净了（见 stop() 的说明）。
        // 这里取消看门狗，所以"等一下就好"那条兜底路径不会再多说一句话。
        resetStopTracking()
        val cancelled = "cancelled".equals(stopReason, ignoreCase = true)
        // 这一轮的耗时：只在**确有起点**时算，否则不写（保持 -1 = 未知）。
        val elapsed = elapsedMs.takeIf { it > 0L }
            ?: turnStartedAtElapsedMs.takeIf { it > 0L }?.let { android.os.SystemClock.elapsedRealtime() - it }
            ?: -1L
        turnStartedAtElapsedMs = 0L
        _state.update { s ->
            val turnEndIndex = if (elapsed > 0L || inputTokens > 0L || outputTokens > 0L) {
                s.transcript.indexOfLast { it.kind == ChatKind.ASSISTANT || it.kind == ChatKind.USER }
                    .takeIf { s.transcript.getOrNull(it)?.kind == ChatKind.ASSISTANT } ?: -1
            } else -1
            s.copy(
                // 只有"我们确实在等停止"且引擎报的是取消，才可以说已停止。
                // 正常跑完的回合也走这个回调，那时候说"已停止"就是假话。
                stopping = false,
                composerBusy = false,
                workingStatus = null,
                modelWaitLabel = null,
                busySessionIds = s.busySessionIds - s.activeSessionId,
                contextTokens = engine.estimateContextTokens().takeIf { it > 0 } ?: s.contextTokens,
                contextStats = engine.contextStats(),
                sessions = s.sessions.map { session ->
                    if (session.id == s.activeSessionId) session.copy(busy = false, updatedAtLabel = "刚刚") else session
                },
                message = if (cancelled && s.stopping) "已停止当前任务" else s.message,
                messageIsError = if (cancelled && s.stopping) false else s.messageIsError,
                transcript = if (turnEndIndex >= 0) {
                    s.transcript.toMutableList().also { list ->
                        list[turnEndIndex] = list[turnEndIndex].copy(
                            elapsedMs = elapsed,
                            turnInputTokens = inputTokens,
                            turnOutputTokens = outputTokens,
                        )
                    }
                } else {
                    s.transcript
                },
                transcriptRevision = if (turnEndIndex >= 0) s.transcriptRevision + 1 else s.transcriptRevision,
            )
        }
        // 第一轮结束后会话才真正落库（引擎在 sendPrompt 里创建 SessionStore），
        // 所以这里必须重读列表，否则新会话在侧栏里不存在。
        syncActiveSessionFromDisk()
        if (!sendNextQueued()) agentLiveActivity.finish(
            if (stopped) AgentActivityOutcome.STOPPED else AgentActivityOutcome.COMPLETED,
            engine.sessionId(),
        )
    }

    /** 回合结束后把当前会话对齐到库里状态。 */
    private fun syncActiveSessionFromDisk(settledSessionId: String = engine.sessionId().orEmpty()) {
        val seq = openSessionSeq
        viewModelScope.launch {
            val sessions = withContext(Dispatchers.IO) { SessionReader.listAll() }
            val adoptSession = seq == openSessionSeq && !restoringSession &&
                _state.value.activeSessionId.isEmpty() && settledSessionId.isNotEmpty()
            if (adoptSession) {
                composerTextState.adoptSession(settledSessionId)
                attachmentDrafts.adopt(settledSessionId)
            }
            _state.update { s ->
                s.copy(sessions = sessions, activeSessionId = if (adoptSession) settledSessionId else s.activeSessionId)
            }
            if (adoptSession) {
                if (turnSessionId == "") turnSessionId = settledSessionId
                val current = _state.value
                val profileId = current.modelProfileId
                val modelId = configuredModelIdOrNull(current.modelLabel)
                if (profileId != null && modelId != null) {
                    persistSessionModel(settledSessionId, profileId, modelId, current.effort)
                }
            }
        }
    }

    override fun onEngineError(message: String, error: Throwable?) {
        finishTurnWithError(ToolText.friendlyError(message, error))
    }

    // ---------- 引擎事件用到的内部工具 ----------

    private fun finishTurnWithError(text: String) {
        val owner = turnSessionId
        turnSessionId = null
        turnStartedAtElapsedMs = 0L
        if (owner != null && owner != _state.value.activeSessionId) return
        agentLiveActivity.finish(AgentActivityOutcome.FAILED, engine.sessionId())
        val errorId = nextId("e")
        activeComposerMessage?.let { composerQueue.rememberFailure(errorId, it, _state.value.transcript) }
        activeComposerMessage = null

        finalizeStreaming(keepIfEmpty = false)
        // 以错误收尾也算"停止流程结束了"：不取消看门狗的话，它几秒后还会
        // 去问一个已经结束的回合，顺手把提示语改掉。
        resetStopTracking()
        _state.update { s ->
            s.copy(
                transcript = s.transcript + ChatItem(
                    id = errorId,
                    kind = ChatKind.ERROR,
                    title = "错误",
                    body = text,
                ),
                stopping = false,
                composerBusy = false,
                workingStatus = null,
                modelWaitLabel = null,
                permissionRequest = null,
                busySessionIds = s.busySessionIds - s.activeSessionId,
            )
        }
        pendingPermissionId = null
        syncActiveSessionFromDisk()
        sendNextQueuedIfIdle()
    }

    /** 结束流式状态。[keepIfEmpty] 为 false 时，空白气泡会被丢弃（原版 discardEmptyStreamingMessage）。 */
    private fun finalizeStreaming(keepIfEmpty: Boolean) {
        val id = streamingAssistantId
        val pendingItems = liveTools.values.map { it.itemId }.toSet() + listOfNotNull(id, currentGroupId)
        clearStepBlockTracking()
        streamingAssistantId = null
        val now = SystemClock.elapsedRealtime()
        _state.update { s ->
            val lastPromptIndex = s.transcript.indexOfLast { it.kind == ChatKind.USER && !it.quietContext }
            s.copy(
                transcript = s.transcript.mapIndexedNotNull { index, item ->
                    val closed = if (item.id in pendingItems || (s.stopping && index > lastPromptIndex)) {
                        item.closeUnfinishedTools("工具在返回结果前结束。")
                    } else item
                    if (item.id != id) closed
                    else {
                        val settled = settleStreamingBlocks(closed, now)
                        if (!keepIfEmpty && settled.blocks.isEmpty() && settled.body.isBlank() && settled.thinking.isBlank()) null
                        else settled.copy(streaming = false)
                    }
                },
            )
        }
    }

    /** 整条丢弃当前流式气泡（重试 / 被纠偏打断时用）。 */
    private fun discardStreamingAssistant() {
        val id = streamingAssistantId ?: return
        clearStepBlockTracking()
        streamingAssistantId = null
        _state.update { s -> s.copy(transcript = s.transcript.filterNot { it.id == id }) }
    }

    /** 给当前助手气泡记一条过程步骤（最多 12 条，相邻重复去重，与原版一致）。 */
    private fun appendProcessStep(step: String) {
        val id = streamingAssistantId ?: return
        _state.update { s ->
            s.copy(
                transcript = s.transcript.map { item ->
                    if (item.id != id) item
                    else {
                        val merged = if (item.processSteps.lastOrNull() == step) item.processSteps
                        else (item.processSteps + step).takeLast(PROCESS_STEP_LIMIT)
                        item.copy(processSteps = merged)
                    }
                },
            )
        }
    }

    private fun queuedStatus(count: Int): String =
        if (count <= 1) "已预输入，等待当前回复完成…" else "已预输入 $count 条，等待当前回复完成…"

    /** 回执一次权限请求。 */
    fun resolvePermission(requestId: String, allow: Boolean, alwaysAllow: Boolean) {
        if (pendingPermissionId != requestId) return
        agentLiveActivity.resumeFrom(requestId)
        pendingPermissionId = null
        val accepted = engine.respondPermission(requestId, allow)
        if (!accepted && requestId.startsWith("pi-host-")) {
            _state.update { it.copy(permissionRequest = null) }
            return
        }
        _state.update {
            it.copy(
                permissionRequest = null,
                permissionMode = if (alwaysAllow) PermissionMode.BYPASS else it.permissionMode,
                message = if (alwaysAllow) {
                    if (allow) "已允许本次调用，并切换为全部放行" else "已拒绝本次调用，并切换为全部放行"
                } else {
                    if (allow) "已允许本次调用" else "已拒绝本次调用"
                },
            )
        }
        if (alwaysAllow) {
            runCatching { engine.configure(engineOverrides()) }
            persistRuntimeChoice(mode = PermissionMode.BYPASS)
        }
    }

    private fun subtitleFor(tool: String): String = when (tool) {
        "Root" -> "高风险：ZhiCode 请求以 Android uid 0 执行系统命令"
        "Shizuku" -> "ZhiCode 请求以 shell 身份（uid 2000）执行 Android 系统命令"
        "AndroidShell" -> "ZhiCode 请求在 Android 宿主通过 /system/bin/sh 以应用身份执行命令"
        "Bash" -> "ZhiCode 请求在本地 Termux 环境中执行以下命令"
        "AndroidIntent" -> "ZhiCode 请求通过 Android 应用进程打开手机 App、网页或系统页面"
        "Write", "Edit", "MultiEdit" -> "ZhiCode 请求修改项目中的文件"
        "Delete" -> "ZhiCode 请求删除项目中的文件或目录"
        else -> "ZhiCode 请求调用工具 $tool"
    }

    // ---------- 斜杠命令 ----------

    private fun runSlashCommand(raw: String) {
        val command = raw.substringBefore(' ').lowercase(Locale.US)
        val arg = raw.substringAfter(' ', "").trim()
        when (command) {
            "/clear", "/new" -> newSession()
            "/terminal" -> selectTab(WorkspaceTab.TERMINAL)
            "/files" -> selectTab(WorkspaceTab.FILES)
            "/plan" -> enterPlanMode(arg)
            "/permissions" -> showPermissionPicker()
            "/effort" -> showEffortPicker()
            "/model" -> showModelPicker()
            "/cancel" -> stop()
            "/config" -> openSettings()
            // `/mcp` 与 IQ Code 0.30.4 的 `handleMcpSlash` 同一套子命令
            "/mcp" -> handleMcpSlash(arg)
            "/copy" -> copyLatestAssistantReply()
            "/compact" -> compactContext(arg)

            // 环境类：都落到真实的 Termux 环境弹窗上（含安装/修复入口），
            // 不再是把命令当普通消息发出去换一句假回复。
            "/doctor", "/runtime" -> openEnvironment()
            "/repair" -> {
                openEnvironment()
                repairRuntime()
            }

            "/tasks" -> openTaskList()
            // 带参数 = 直接附加那个技能（见 handleSkillsSlash）。
            "/skills" -> handleSkillsSlash(arg)
            "/plugins" -> openPiPlugins()
            "/agents" -> openRoleCards()
            "/memory" -> openMemory()
            "/init" -> runInitPrompt()

            // 沙箱是**跨进程**的：引擎在 :zhisandbox，界面必须交给系统启动。
            // 以前这条命令没有路由，会掉进下面的"指令尚未移植"兜底卡片。
            "/sandbox" -> openSandbox()

            "/web" -> handleWebSlash(arg)
            "/shizuku" -> handleShizukuSlash(arg)
            // 这两个原先都**没有路由**，会掉进下面的"指令尚未移植"兜底卡片
            "/keepalive" -> handleKeepAliveSlash(arg)
            "/root" -> handleRootSlash(arg)

            "/context" -> {
                if (arg.isEmpty()) {
                    showContextInfo()
                } else {
                    val tokens = parseTokenCount(arg)
                    if (tokens == null) {
                        _state.update { it.copy(message = "请输入 128k、200k、1m、1.5m 这类格式", messageIsError = true) }
                    } else {
                        _state.update { it.copy(contextWindow = tokens, message = "上下文窗口已设置为 ${formatTokens(tokens)}") }
                    }
                }
            }

            "/resume" -> {
                openSidebar()
                _state.update { it.copy(message = "在侧栏选择要恢复的会话") }
            }

            "/usage", "/stats", "/status" -> showContextInfo()
            "/help" -> appendInfo(
                "全部指令",
                SLASH_COMMANDS.joinToString("\n") { "` ${it.name} ` — ${it.hint}" },
            )

            else -> {
                if (command.startsWith("/skill:") || piExtensionCommands.any { it.name.equals(command, ignoreCase = true) }) {
                    enqueueOrDispatchText(raw.trim(), waitForReply = true)
                    return
                }
                appendInfo(
                    "指令尚未移植",
                    buildString {
                        append("`").append(command).append("` 在当前 Compose 版本里还没有对应实现，")
                        append("本机也没有执行任何操作。\n\n")
                        append("可用的相关指令：\n")
                        append("` /doctor ` `/runtime` `/repair` — 内置 Ubuntu 容器环境\n")
                        append("` /compact ` — 真正调用模型压缩上下文\n")
                        append("` /context ` — 查看或设置上下文窗口\n")
                        append("` /copy ` — 复制最近一条回复\n")
                        append("` /tasks ` — 查看 Agent 任务列表\n")
                        append("` /resume ` — 从侧栏恢复历史会话\n")
                        append("` /mcp ` — MCP 服务器配置\n")
                        append("` /plugins ` — 管理 Pi 插件包\n")
                        append("` /model ` — 切换模型")
                    },
                )
            }
        }
    }

    /** 重新估算上下文用量。 */
    private fun syncContextUsage() {
        _state.update { s ->
            val window = maxOf(16_000, engine.contextWindowTokens().takeIf { it > 0 } ?: s.contextWindow)
            s.copy(
                contextTokens = engine.estimateContextTokens(),
                contextWindow = window,
                contextStats = engine.contextStats(),
            )
        }
    }

    /** `/context 1m` 这类参数。 */
    private fun parseTokenCount(raw: String): Int? {
        var s = raw.trim().lowercase(Locale.US).replace(",", "").replace("_", "")
        if (s.isEmpty()) return null
        var multiplier = 1.0
        when {
            s.endsWith("k") -> { multiplier = 1_000.0; s = s.dropLast(1) }
            s.endsWith("m") -> { multiplier = 1_000_000.0; s = s.dropLast(1) }
        }
        val value = s.toDoubleOrNull()?.times(multiplier) ?: return null
        if (!value.isFinite() || value < 16_000.0 || value > 2_000_000.0) return null
        return value.toInt()
    }

    /** 删除一条历史消息 —— 先二次确认。 */
    private fun confirmDeleteTranscriptMessage(item: ChatItem) {
        _state.update {
            it.copy(
                choicePicker = ChoicePickerState(
                    title = "删除这条消息",
                    intent = ChoiceIntent.MESSAGE_DELETE_CONFIRM,
                    // 锚在那条消息旁边：用户能看清自己要删的是哪一条。
                    anchorId = item.id,
                    prompt = "删除后这条消息的内容会从会话记录里移除，且无法撤销。",
                    options = listOf(ChoiceOption("确认删除")),
                    submitLabel = "删除",
                    cancelLabel = "取消",
                ),
            )
        }
    }

    private fun deleteTranscriptMessage(item: ChatItem,
    ) {
        val sessionId = _state.value.activeSessionId
        if (sessionId.isEmpty()) return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                SessionReader.deleteMessage(sessionId, item.id)
            }
            result.onSuccess {
                _state.update { s ->
                    s.copy(
                        transcript = s.transcript.filterNot { it.id == item.id },
                        // 就地修改：条数与首尾 id 可能都不变，只有内容少了。
                        // 不加这一项，下面的指纹会认为"什么都没变"，界面不更新。
                        transcriptRevision = s.transcriptRevision + 1,
                        message = "已删除这条消息",
                    )
                }
                // 让引擎的内存历史与库对齐。失败不致命：下一轮 sendPrompt 用的是
                // 界面这一份 transcript，只是模型可能多看见一条已删的消息。
                if (_state.value.activeSessionId == sessionId && !restoringSession) {
                    runCatching { engine.resumeConversation(sessionId, engineOverrides()).await() }
                }
            }.onFailure { error ->
                _state.update {
                    it.copy(
                        message = "删除失败：" + (error.message ?: "未知原因"),
                        messageIsError = true,
                    )
                }
            }
        }
    }

    /** 界面层发生、但需要显示成"应用提示条"的错误。 */
    fun showMessage(text: String, isError: Boolean = false) {
        _state.update { it.copy(message = text, messageIsError = isError) }
    }

    private fun retryLastUserPrompt(from: ChatItem?) {
        val saved = composerQueue.failedMessage(from?.id)
        if (saved != null) {
            if (showSessionSendBlock()) return
            if (_state.value.composerBusy || engine.isBusy()) {
                _state.update { it.copy(message = "当前回合结束后再重试") }
                return
            }
            dispatchComposerMessage(saved.copy(item = saved.item.copy(id = newUserMessageId())))
            return
        }
        // 定位逻辑在纯逻辑层（`ChatNavigation.previousUserPrompt`，有单测）：
        // 这里只负责把对话流翻译成它需要的最小输入。
        val transcript = _state.value.transcript
        val previous = ChatNavigation.previousUserPrompt(
            entries = transcript.map { item ->
                ChatNavigation.Entry(
                    id = item.id,
                    isUser = item.kind == ChatKind.USER && !item.quietContext,
                    body = item.body,
                )
            },
            anchorId = from?.id,
        )
        if (previous == null) {
            _state.update { it.copy(message = "这条消息之前没有可重试的问题", messageIsError = true) }
            return
        }
        _state.update { it.copy(composerText = previous, composerTextEpoch = it.composerTextEpoch + 1) }
        send()
    }

    /** `/web`：联网搜索。 */
    private fun handleWebSlash(arg: String) {
        when {
            arg.isEmpty() -> {
                openSettings()
                _state.update { it.copy(settingsDraft = it.settingsDraft?.copy(category = SettingsCategory.NETWORK)) }
            }
            arg.equals("on", ignoreCase = true) || arg == "开启" -> setWebSearch(true)
            arg.equals("off", ignoreCase = true) || arg == "关闭" -> setWebSearch(false)
            arg.startsWith("fetch ", ignoreCase = true) -> {
                val url = arg.substring(6).trim()
                if (url.isEmpty()) appendInfo("网页读取", "用法：`/web fetch https://example.com`")
                else runWebAction("网页读取", url) { engine.manualWebFetch(url) }
            }
            else -> runWebAction("联网搜索", arg) { engine.manualWebSearch(arg) }
        }
    }

    private fun setWebSearch(enabled: Boolean) {
        _state.update { s ->
            s.copy(
                settings = s.settings.copy(webSearchEnabled = enabled),
                settingsDraft = s.settingsDraft?.copy(webSearchEnabled = enabled),
                message = if (enabled) "联网搜索已开启" else "联网搜索已关闭",
            )
        }
        // 立刻下发：这一步容易漏，漏了就会"开关看起来变了，但下一轮请求还用旧值"。
        runCatching { engine.configure(engineOverrides()) }
    }

    private fun handleShizukuSlash(arg: String) {
        when {
            arg.isEmpty() -> {
                openSettings()
                _state.update { it.copy(settingsDraft = it.settingsDraft?.copy(category = SettingsCategory.AGENT_SECURITY)) }
            }
            arg.equals("on", ignoreCase = true) || arg.equals("enable", ignoreCase = true) ->
                setAgentShizukuExecution(true)
            arg.equals("off", ignoreCase = true) || arg.equals("disable", ignoreCase = true) ->
                setAgentShizukuExecution(false)
            else -> {
                refreshAgentShizukuPermission()
                val state = ShizukuBridge.state(getApplication())
                val enabled = _state.value.settings.shizukuExecutionEnabled
                _state.update {
                    it.copy(
                        message = "Shizuku ${ShizukuBridge.stateLabel(getApplication())}"
                            + if (enabled) "；Agent 可用" else "；Agent 不可用（/shizuku on 开启）",
                        messageIsError = enabled && state != ShizukuBridge.GRANTED,
                    )
                }
            }
        }
    }

    fun setAgentShizukuExecution(enabled: Boolean) {
        val denial = if (enabled) AgentExecutionPermissions.shizukuDenial(ShizukuBridge.state(getApplication())) else null
        val allowed = enabled && denial == null
        applyAgentExecutionSettings(shizuku = allowed)
        val message = denial ?: if (allowed) "Agent Shizuku 已开启" else "Agent Shizuku 已关闭"
        _state.update { it.copy(message = message, messageIsError = denial != null) }
    }

    fun refreshAgentShizukuPermission() {
        if (_state.value.settings.shizukuExecutionEnabled && ShizukuBridge.state(getApplication()) != ShizukuBridge.GRANTED) {
            applyAgentExecutionSettings(shizuku = false)
        }
    }

    /** 执行一次手动联网动作，并把文本结果落成一张助手卡片。 */
    private fun runWebAction(title: String, subject: String, action: suspend () -> Result<String>) {
        val cardId = nextId("web")
        _state.update {
            it.copy(
                transcript = it.transcript + ChatItem(
                    id = cardId,
                    kind = ChatKind.ASSISTANT,
                    title = title,
                    body = "正在处理：`$subject` …",
                ),
            )
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { action() }
            _state.update { s ->
                val body = result.getOrElse { error -> (error.message ?: "未知原因") }
                s.copy(
                    transcript = s.transcript.map { item ->
                        if (item.id != cardId) item else item.copy(body = body, streaming = false)
                    },
                )
            }
        }
    }

    /** `/context`（无参数）与 `/usage`、`/stats`、`/status` 共用。 */    private fun showContextInfo() {
        val s = _state.value
        val measured = engine.hasMeasuredContextUsage()
        appendInfo(
            "会话状态",
            buildString {
                append("模型：").append(s.modelLabel).append('\n')
                append("API 配置：").append(s.profileName)
                append(if (s.apiKeyConfigured) "（已配置密钥）" else "（未配置密钥）").append('\n')
                // 只显示项目名：完整路径在沙箱里是 /data/user/0/<宿主>/blackbox/...
                // 内部虚拟化路径，又长又吓人且用户无法据此操作（与附加选择器读不到目录时的空态同理）。
                append("项目：").append(s.projectPath.trimEnd('/').substringAfterLast('/')).append('\n')
                append("上下文：").append(formatTokens(s.contextTokens))
                append(" / ").append(formatTokens(s.contextWindow))
                append(if (measured) "（API 实测用量）" else "（本地估算，尚未产生 API 用量）").append('\n')
                append("权限：").append(s.permissionMode.label).append('\n')
                append("推理强度：").append(s.effort.label).append('\n')
                append("运行环境：").append(if (s.runtimeReady) "已就绪" else "未初始化")
            },
        )
    }

    private fun compactContext(instructions: String) {
        if (engine.isBusy()) {
            appendInfo("上下文压缩", "任务正在运行，完成后再压缩上下文。")
            return
        }
        // 用中性的进行时措辞：此时还不知道引擎会不会真的调模型。
        appendInfo("上下文压缩", "正在整理上下文…")
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { engine.compactContext(instructions) }
            result.fold(
                onSuccess = { summary ->
                    syncContextUsage()
                    val usage = "现在上下文：${formatTokens(_state.value.contextTokens)} / ${formatTokens(_state.value.contextWindow)}"
                    if (summary.startsWith(ENGINE_NOTHING_TO_COMPACT)) {
                        appendInfo(
                            "无需压缩",
                            "引擎判断当前没有可压缩的历史，因此**没有**调用模型。\n$usage",
                        )
                        return@fold
                    }
                    appendInfo(
                        "上下文压缩完成",
                        buildString {
                            append("已用模型生成语义摘要，后续请求改用摘要后的上下文。\n")
                            append(usage).append('\n')
                            if (summary.isNotBlank()) {
                                append("\n摘要要点：\n").append(summary.take(COMPACT_SUMMARY_LIMIT))
                                if (summary.length > COMPACT_SUMMARY_LIMIT) append("…")
                            }
                        },
                    )
                },
                onFailure = { error -> appendInfo("上下文压缩失败", error.message ?: "未知原因") },
            )
        }
    }

    /** `/plan` 进入计划模式。 */
    private fun enterPlanMode(arg: String) {
        if (arg == "off" || arg == "exit") {
            _state.value.planApproval?.let { agentLiveActivity.resumeFrom(it.id) }
            runCatching { engine.cancelPlanModeFromUi("") }
            _state.update { it.copy(planApproval = null, message = "已退出计划模式") }
            return
        }
        if (engine.isBusy()) {
            _state.update { it.copy(message = "当前回合还在进行，等它结束后再进入计划模式") }
            return
        }
        val result = runCatching { engine.enterPlanModeFromUi() }
        val entered = result.getOrNull()?.isError == false
        if (!entered) {
            // 计划模式进不去时必须说出来。默默什么都不做的话，用户会以为
            // 自己已经在只读模式里了 —— 而实际上下一条消息会照常执行。
            finishTurnWithError("进入计划模式失败：" + (result.exceptionOrNull()?.message ?: "引擎拒绝了该请求"))
            return
        }
        _state.update { it.copy(permissionMode = PermissionMode.PLAN, message = "已进入计划模式（只读）") }
        // 带了目标就当成一条普通提示词发出去：计划模式下引擎只会产出计划，不会执行。
        // 「问目标」这一步由引擎自己用「选择」窗口发起（等提问门控接线后生效）。
        if (arg.isNotEmpty()) {
            _state.update { it.copy(composerText = arg, composerTextEpoch = it.composerTextEpoch + 1) }
            send()
        }
    }

    /** 批准 / 退回计划。 */
    fun resolvePlan(approved: Boolean) {
        val plan = _state.value.planApproval ?: return
        agentLiveActivity.resumeFrom(plan.id)
        engine.respondPlanApproval(
            plan.id,
            if (approved) PlanApprovalGate.Decision.APPROVE else PlanApprovalGate.Decision.KEEP_PLANNING,
            "",
        )
        appendInfo(
            if (approved) "计划已批准" else "计划已退回",
            if (approved) "开始执行：${plan.title}" else "等待修改后的计划。",
        )
        _state.update { it.copy(planApproval = null) }
    }


    /** 「继续规划」并带上用户填写的反馈。 */
    fun resolvePlanWithFeedback(feedback: String) {
        val plan = _state.value.planApproval ?: return
        agentLiveActivity.resumeFrom(plan.id)
        val trimmed = feedback.trim()
        // 空反馈等价于"退回"：把 KEEP_PLANNING 与空 feedback 一起发过去，
        // 引擎会重新进入规划并等待下一版计划。
        engine.respondPlanApproval(plan.id, PlanApprovalGate.Decision.KEEP_PLANNING, trimmed)
        appendInfo(
            if (trimmed.isEmpty()) "计划已退回" else "已提交反馈",
            if (trimmed.isEmpty()) "等待修改后的计划。" else trimmed,
        )
        _state.update { it.copy(planApproval = null) }
    }

    // ---------- API 配置 ----------

    /** 打开 API 配置（列表页）。 */
    fun openApiConfig() {
        // 见 hideSidebarForNavigation：侧栏里点进来的行必须先收起侧栏。
        hideSidebarForNavigation()
        ZhiFrameTrace.begin("page:api")
        _state.update {
            it.copy(
                apiConfig = ApiConfigState(
                    profiles = emptyList(),
                    activeId = "",
                    loading = true,
                    freeModelsBusy = freeModelsJob?.isActive == true,
                    autoCompact = it.settings.autoCompact,
                    autoCompactPercent = it.settings.autoCompactPercent,
                    customSystemPrompt = it.settings.customSystemPrompt,
                ),
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            val loaded = runCatching { ApiConfigStore.read(getApplication()) }.getOrNull()
            _state.update { s ->
                val current = s.apiConfig ?: return@update s
                s.copy(
                    apiConfig = loaded?.copy(
                        autoCompact = s.settings.autoCompact,
                        autoCompactPercent = s.settings.autoCompactPercent,
                        customSystemPrompt = s.settings.customSystemPrompt,
                        freeModelsBusy = current.freeModelsBusy,
                    ) ?: current.copy(loading = false),
                )
            }
            if (loaded != null) {
                syncActiveProfile()
                syncRoleCardFromStore()
            }
        }
    }

    private var subscriptionJob: Job? = null
    private var freeModelsJob: Job? = null
    private var subscriptionRun = 0L
    @Volatile private var subscriptionInput: OutputStream? = null
    private var workBuddyLoginJob: Job? = null
    private var workBuddyLoginRun = 0L
    private var traeLoginJob: Job? = null
    private var traeLoginRun = 0L
    @Volatile private var traeAuthServer: TraeAuthServer? = null

    fun closeApiConfig() {
        cancelPiSubscriptionLogin()
        cancelWorkBuddyLogin()
        cancelTraeLogin()
        _state.update { it.copy(apiConfig = null) }
    }

    /** 启用、刷新或关闭 Kilo 公共免费模型。 */
    fun updateFreeModels(enabled: Boolean) {
        if (freeModelsJob?.isActive == true) return
        _state.update { it.copy(apiConfig = it.apiConfig?.copy(freeModelsBusy = true)) }
        freeModelsJob = viewModelScope.launch(Dispatchers.IO) {
            val app = getApplication<Application>()
            val result = runCatching {
                if (enabled) {
                    val models = KiloFreeCatalog.fetch()
                    check(models.isNotEmpty()) { "Kilo 暂无可用的免费模型" }
                    ApiConfigStore.saveKiloFree(app, models)
                } else {
                    ApiConfigStore.delete(app, KiloFreeCatalog.ID).getOrThrow()
                }
            }
            val stored = ApiConfigStore.read(app)
            _state.update { s ->
                s.copy(
                    apiConfig = s.apiConfig?.copy(
                        profiles = stored.profiles,
                        activeId = stored.activeId,
                        freeModelsBusy = false,
                    ),
                    message = result.fold(
                        onSuccess = { if (enabled) "免费模型已就绪" else "免费模型已关闭" },
                        onFailure = { "免费模型设置失败：${it.message ?: "未知原因"}" },
                    ),
                    messageIsError = result.isFailure,
                )
            }
            if (result.isSuccess) {
                syncActiveProfile()
                refreshModelPickerProfiles()
            }
        }
    }

    fun startPiSubscriptionLogin(provider: PiSubscription) {
        cancelPiSubscriptionLogin()
        val run = subscriptionRun
        _state.update { it.copy(apiConfig = it.apiConfig?.copy(subscriptionLogin = PiSubscriptionLogin(provider))) }
        subscriptionJob = viewModelScope.launch {
            try {
                val catalog = PiSubscriptionRuntime.login(
                    context = getApplication(),
                    provider = provider,
                    onInput = { subscriptionInput = it },
                    onEvent = { event ->
                        viewModelScope.launch progress@{
                            if (run != subscriptionRun) return@progress
                            val previous = _state.value.apiConfig?.subscriptionLogin ?: return@progress
                            _state.update { it.copy(apiConfig = it.apiConfig?.copy(subscriptionLogin = event)) }
                            if (event.url.isNotBlank() && previous.url != event.url) openPiSubscriptionBrowser()
                        }
                    },
                )
                withContext(Dispatchers.IO) { ApiConfigStore.saveSubscription(getApplication(), provider, catalog) }
                refreshSubscriptionProfiles(provider.title + " 已登录")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _state.update { s ->
                    val login = s.apiConfig?.subscriptionLogin ?: return@update s
                    s.copy(apiConfig = s.apiConfig.copy(subscriptionLogin = login.copy(
                        error = error.message ?: "登录失败，请重试",
                        url = "",
                        deviceCode = "",
                        needsCode = false,
                    )))
                }
            } finally {
                if (run == subscriptionRun) subscriptionInput = null
            }
        }
    }

    fun cancelPiSubscriptionLogin() {
        subscriptionRun++
        subscriptionJob?.cancel()
        subscriptionJob = null
        runCatching { subscriptionInput?.close() }
        subscriptionInput = null
        _state.update { it.copy(apiConfig = it.apiConfig?.copy(subscriptionLogin = null)) }
    }

    fun openPiSubscriptionBrowser() {
        val login = _state.value.apiConfig?.subscriptionLogin ?: return
        openExternalBrowser(login.url, "设备授权码", login.deviceCode)
    }

    fun openWorkBuddyRealmPicker(reloginProfileId: String? = null) {
        cancelPiSubscriptionLogin()
        cancelWorkBuddyLogin()
        cancelTraeLogin()
        _state.update {
            it.copy(
                apiConfig = it.apiConfig?.copy(
                    workBuddyLogin = WorkBuddyLoginState(
                        pickingRealm = true,
                        reloginProfileId = reloginProfileId,
                    ),
                ),
            )
        }
    }

    fun startWorkBuddyLogin(region: WorkBuddyWire.Region, reloginProfileId: String? = null) {
        val targetReloginId = reloginProfileId ?: _state.value.apiConfig?.workBuddyLogin?.reloginProfileId
        cancelPiSubscriptionLogin()
        cancelTraeLogin()
        workBuddyLoginRun++
        val run = workBuddyLoginRun
        workBuddyLoginJob?.cancel()
        _state.update {
            it.copy(
                apiConfig = it.apiConfig?.copy(
                    workBuddyLogin = WorkBuddyLoginState(
                        pickingRealm = false,
                        region = region,
                        reloginProfileId = targetReloginId,
                    ),
                ),
            )
        }
        workBuddyLoginJob = viewModelScope.launch {
            try {
                val session = withContext(Dispatchers.IO) { WorkBuddyAuthClient.start(region) }
                if (run != workBuddyLoginRun) return@launch
                _state.update { s ->
                    val current = s.apiConfig?.workBuddyLogin ?: return@update s
                    s.copy(apiConfig = s.apiConfig.copy(workBuddyLogin = current.copy(url = session.authUrl)))
                }
                openExternalBrowser(session.authUrl)
                val credential = pollWorkBuddyCredential(session, run)
                if (run != workBuddyLoginRun) return@launch
                val saved = withContext(Dispatchers.IO) {
                    val savedProfile = WorkBuddyAccountManager.saveLoggedInAccount(
                        context = getApplication(),
                        region = region,
                        credential = credential,
                        reloginProfileId = targetReloginId,
                    )
                    if (_state.value.apiConfig?.standalone == true) {
                        ApiConfigStore.select(getApplication(), savedProfile.id)
                    }
                    savedProfile
                }
                val loaded = withContext(Dispatchers.IO) { ApiConfigStore.read(getApplication()) }
                val uiProfile = loaded.profiles.firstOrNull { it.id == saved.id }
                val accountState = WorkBuddyAccountUiState(
                    profileId = saved.id,
                    region = region,
                    nickname = credential.nickname,
                    uid = credential.uid,
                    balanceLoading = true,
                )
                _state.update { s ->
                    val current = s.apiConfig
                    val nextForm = if (targetReloginId != null && current?.form != null) {
                        current.form
                    } else {
                        uiProfile?.let { ApiProfileDraft.from(it) } ?: current?.form
                    }
                    s.copy(
                        apiConfig = current?.copy(
                            profiles = loaded.profiles,
                            activeId = loaded.activeId,
                            form = nextForm,
                            workBuddyLogin = null,
                            workBuddyAccount = accountState,
                        ),
                        message = "WorkBuddy（${region.label}）已登录",
                        messageIsError = false,
                    )
                }
                syncActiveProfile()
                refreshModelPickerProfiles()
                refreshWorkBuddyBalance(saved.id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (run != workBuddyLoginRun) return@launch
                _state.update { s ->
                    val current = s.apiConfig?.workBuddyLogin ?: return@update s
                    s.copy(
                        apiConfig = s.apiConfig.copy(
                            workBuddyLogin = current.copy(
                                error = error.message ?: "WorkBuddy 登录失败，请重试",
                                url = "",
                            ),
                        ),
                    )
                }
            }
        }
    }

    private suspend fun pollWorkBuddyCredential(
        session: WorkBuddyAuthClient.Session,
        run: Long,
    ): WorkBuddyWire.Credential {
        val deadline = System.currentTimeMillis() + 300_000L
        while (run == workBuddyLoginRun && System.currentTimeMillis() < deadline) {
            when (val result = withContext(Dispatchers.IO) {
                runCatching { WorkBuddyAuthClient.poll(session.state, session.region) }.getOrNull()
            }) {
                is WorkBuddyAuthClient.Poll.Done -> return result.credential
                is WorkBuddyAuthClient.Poll.Failed -> error("登录失败：${result.message}")
                else -> kotlinx.coroutines.delay(2_000L)
            }
        }
        error("WorkBuddy 授权超时，请重试")
    }

    fun cancelWorkBuddyLogin() {
        workBuddyLoginRun++
        workBuddyLoginJob?.cancel()
        workBuddyLoginJob = null
        _state.update { it.copy(apiConfig = it.apiConfig?.copy(workBuddyLogin = null)) }
    }

    fun openWorkBuddyBrowser() {
        val url = _state.value.apiConfig?.workBuddyLogin?.url.orEmpty()
        openExternalBrowser(url)
    }

    fun refreshWorkBuddyBalance(profileId: String) {
        if (profileId.isBlank()) return
        _state.update { s ->
            val current = s.apiConfig?.workBuddyAccount?.takeIf { it.profileId == profileId }
                ?: return@update s
            s.copy(
                apiConfig = s.apiConfig.copy(
                    workBuddyAccount = current.copy(balanceLoading = true, balanceError = null),
                ),
            )
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { WorkBuddyAccountManager.fetchCredits(getApplication(), profileId) }
            }
            _state.update { s ->
                val current = s.apiConfig?.workBuddyAccount?.takeIf { it.profileId == profileId }
                    ?: return@update s
                val updated = result.fold(
                    onSuccess = { bal -> current.copy(balance = bal, balanceLoading = false, balanceError = null) },
                    onFailure = { err -> current.copy(balanceLoading = false, balanceError = err.message ?: "读取积分失败") },
                )
                s.copy(apiConfig = s.apiConfig.copy(workBuddyAccount = updated))
            }
        }
    }

    fun checkinWorkBuddy(profileId: String) {
        if (profileId.isBlank()) return
        val active = _state.value.apiConfig?.workBuddyAccount?.takeIf { it.profileId == profileId }
        if (active?.checkinBusy == true) return
        _state.update { s ->
            val current = s.apiConfig?.workBuddyAccount?.takeIf { it.profileId == profileId }
                ?: return@update s
            s.copy(
                apiConfig = s.apiConfig.copy(
                    workBuddyAccount = current.copy(checkinBusy = true, checkinMessage = ""),
                ),
            )
        }
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching { WorkBuddyAccountManager.checkin(getApplication(), profileId) }
                    .getOrElse { WorkBuddyWire.CheckinOutcome(false, it.message ?: "签到失败") }
            }
            _state.update { s ->
                val current = s.apiConfig?.workBuddyAccount?.takeIf { it.profileId == profileId }
                    ?: return@update s
                s.copy(
                    apiConfig = s.apiConfig.copy(
                        workBuddyAccount = current.copy(checkinBusy = false, checkinMessage = outcome.message),
                    ),
                )
            }
            if (outcome.ok) refreshWorkBuddyBalance(profileId)
        }
    }

    private fun loadWorkBuddyAccountForProfile(profile: ApiProfile?) {
        if (profile == null || profile.protocol != com.zhizhu.zhicode.compose.model.ApiProtocol.WORKBUDDY) {
            _state.update { it.copy(apiConfig = it.apiConfig?.copy(workBuddyAccount = null)) }
            return
        }
        viewModelScope.launch {
            val cred = withContext(Dispatchers.IO) {
                WorkBuddyAccountManager.loadCredential(getApplication(), profile.id)
            }
            val region = cred?.region ?: WorkBuddyWire.regionOf(profile.baseUrl)
            _state.update { s ->
                val current = s.apiConfig ?: return@update s
                if (current.form?.id != profile.id) return@update s
                s.copy(
                    apiConfig = current.copy(
                        workBuddyAccount = WorkBuddyAccountUiState(
                            profileId = profile.id,
                            region = region,
                            nickname = cred?.nickname.orEmpty(),
                            uid = cred?.uid.orEmpty(),
                            balanceLoading = cred != null,
                            balanceError = if (cred == null) "凭证缺失，请重新登录" else null,
                        ),
                    ),
                )
            }
            if (cred != null) refreshWorkBuddyBalance(profile.id)
        }
    }

    fun openTraeRealmPicker(reloginProfileId: String? = null) {
        cancelPiSubscriptionLogin()
        cancelWorkBuddyLogin()
        cancelTraeLogin()
        _state.update {
            it.copy(
                apiConfig = it.apiConfig?.copy(
                    traeLogin = TraeLoginState(
                        pickingRealm = true,
                        reloginProfileId = reloginProfileId,
                    ),
                ),
            )
        }
    }

    fun startTraeLogin(region: TraeWire.Region, reloginProfileId: String? = null) {
        val targetReloginId = reloginProfileId ?: _state.value.apiConfig?.traeLogin?.reloginProfileId
        cancelPiSubscriptionLogin()
        cancelWorkBuddyLogin()
        traeLoginRun++
        val run = traeLoginRun
        traeLoginJob?.cancel()
        runCatching { traeAuthServer?.close() }
        traeAuthServer = null
        _state.update {
            it.copy(
                apiConfig = it.apiConfig?.copy(
                    traeLogin = TraeLoginState(
                        pickingRealm = false,
                        region = region,
                        reloginProfileId = targetReloginId,
                    ),
                ),
            )
        }
        traeLoginJob = viewModelScope.launch {
            val server = TraeAuthServer(region)
            traeAuthServer = server
            try {
                val authUrl = withContext(Dispatchers.IO) { server.start() }
                if (run != traeLoginRun) return@launch
                _state.update { s ->
                    val current = s.apiConfig?.traeLogin ?: return@update s
                    s.copy(apiConfig = s.apiConfig.copy(traeLogin = current.copy(url = authUrl)))
                }
                openExternalBrowser(authUrl)
                val credential = withContext(Dispatchers.IO) {
                    server.awaitCredential(timeoutMs = 300_000L)
                }
                if (run != traeLoginRun) return@launch
                val saved = withContext(Dispatchers.IO) {
                    val savedProfile = TraeAccountManager.saveLoggedInAccount(
                        context = getApplication(),
                        region = region,
                        credential = credential,
                        reloginProfileId = targetReloginId,
                    )
                    if (_state.value.apiConfig?.standalone == true) {
                        ApiConfigStore.select(getApplication(), savedProfile.id)
                    }
                    savedProfile
                }
                val loaded = withContext(Dispatchers.IO) { ApiConfigStore.read(getApplication()) }
                val uiProfile = loaded.profiles.firstOrNull { it.id == saved.id }
                val accountState = TraeAccountUiState(
                    profileId = saved.id,
                    region = region,
                    nickname = credential.nickname,
                    uid = credential.uid,
                    balanceLoading = true,
                )
                _state.update { s ->
                    val current = s.apiConfig
                    val nextForm = if (targetReloginId != null && current?.form != null) {
                        current.form
                    } else {
                        uiProfile?.let { ApiProfileDraft.from(it) } ?: current?.form
                    }
                    s.copy(
                        apiConfig = current?.copy(
                            profiles = loaded.profiles,
                            activeId = loaded.activeId,
                            form = nextForm,
                            traeLogin = null,
                            traeAccount = accountState,
                        ),
                        message = "Trae（${region.label}）已登录",
                        messageIsError = false,
                    )
                }
                syncActiveProfile()
                refreshModelPickerProfiles()
                refreshTraeBalance(saved.id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (run != traeLoginRun) return@launch
                _state.update { s ->
                    val current = s.apiConfig?.traeLogin ?: return@update s
                    val msg = if (error is java.util.concurrent.TimeoutException) {
                        "Trae 授权超时，请重试"
                    } else {
                        error.message ?: "Trae 登录失败，请重试"
                    }
                    s.copy(
                        apiConfig = s.apiConfig.copy(
                            traeLogin = current.copy(error = msg, url = ""),
                        ),
                    )
                }
            } finally {
                runCatching { server.close() }
                if (traeAuthServer === server) traeAuthServer = null
            }
        }
    }

    fun cancelTraeLogin() {
        traeLoginRun++
        traeLoginJob?.cancel()
        traeLoginJob = null
        runCatching { traeAuthServer?.close() }
        traeAuthServer = null
        _state.update { it.copy(apiConfig = it.apiConfig?.copy(traeLogin = null)) }
    }

    fun openTraeBrowser() {
        val url = _state.value.apiConfig?.traeLogin?.url.orEmpty()
        openExternalBrowser(url)
    }

    fun refreshTraeBalance(profileId: String) {
        if (profileId.isBlank()) return
        _state.update { s ->
            val current = s.apiConfig?.traeAccount?.takeIf { it.profileId == profileId }
                ?: return@update s
            s.copy(
                apiConfig = s.apiConfig.copy(
                    traeAccount = current.copy(balanceLoading = true, balanceError = null),
                ),
            )
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { TraeAccountManager.fetchBalance(getApplication(), profileId) }
            }
            _state.update { s ->
                val current = s.apiConfig?.traeAccount?.takeIf { it.profileId == profileId }
                    ?: return@update s
                val updated = result.fold(
                    onSuccess = { bal -> current.copy(balance = bal, balanceLoading = false, balanceError = null) },
                    onFailure = { err -> current.copy(balanceLoading = false, balanceError = err.message ?: "读取额度失败") },
                )
                s.copy(apiConfig = s.apiConfig.copy(traeAccount = updated))
            }
        }
    }

    fun checkinTrae(profileId: String) {
        if (profileId.isBlank()) return
        val active = _state.value.apiConfig?.traeAccount?.takeIf { it.profileId == profileId }
        if (active?.checkinBusy == true) return
        _state.update { s ->
            val current = s.apiConfig?.traeAccount?.takeIf { it.profileId == profileId }
                ?: return@update s
            s.copy(
                apiConfig = s.apiConfig.copy(
                    traeAccount = current.copy(checkinBusy = true, checkinMessage = ""),
                ),
            )
        }
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching { TraeAccountManager.checkin(getApplication(), profileId) }
                    .getOrElse { TraeWire.CheckinOutcome(false, it.message ?: "签到失败") }
            }
            _state.update { s ->
                val current = s.apiConfig?.traeAccount?.takeIf { it.profileId == profileId }
                    ?: return@update s
                s.copy(
                    apiConfig = s.apiConfig.copy(
                        traeAccount = current.copy(checkinBusy = false, checkinMessage = outcome.message),
                    ),
                )
            }
            if (outcome.ok) refreshTraeBalance(profileId)
        }
    }

    private fun loadTraeAccountForProfile(profile: ApiProfile?) {
        if (profile == null || profile.protocol != com.zhizhu.zhicode.compose.model.ApiProtocol.TRAE) {
            _state.update { it.copy(apiConfig = it.apiConfig?.copy(traeAccount = null)) }
            return
        }
        viewModelScope.launch {
            val cred = withContext(Dispatchers.IO) {
                TraeAccountManager.loadCredential(getApplication(), profile.id)
            }
            val region = cred?.region ?: if (profile.baseUrl.contains("trae.ai", ignoreCase = true)) {
                TraeWire.Region.GLOBAL
            } else {
                TraeWire.Region.CN
            }
            _state.update { s ->
                val current = s.apiConfig ?: return@update s
                if (current.form?.id != profile.id) return@update s
                s.copy(
                    apiConfig = current.copy(
                        traeAccount = TraeAccountUiState(
                            profileId = profile.id,
                            region = region,
                            nickname = cred?.nickname.orEmpty(),
                            uid = cred?.uid.orEmpty(),
                            balanceLoading = cred != null,
                            balanceError = if (cred == null) "凭证缺失，请重新登录" else null,
                        ),
                    ),
                )
            }
            if (cred != null) refreshTraeBalance(profile.id)
        }
    }

    /** 从市场详情打开仓库或主页，只接受 https。 */
    fun openPiMarketUrl(url: String) = openExternalBrowser(url)

    private fun openExternalBrowser(rawUrl: String, clipLabel: String = "", clipText: String = "") {
        if (rawUrl.isBlank()) return
        val url = Uri.parse(rawUrl)
        if (url.scheme != "https" || url.host.isNullOrBlank()) return
        val app = getApplication<Application>()
        if (clipText.isNotBlank()) {
            app.getSystemService(ClipboardManager::class.java)
                ?.setPrimaryClip(ClipData.newPlainText(clipLabel, clipText))
        }
        runCatching {
            app.startActivity(Intent(Intent.ACTION_VIEW, url)
                .addCategory(Intent.CATEGORY_BROWSABLE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure {
            _state.update { it.copy(message = "无法打开系统浏览器", messageIsError = true) }
        }
    }

    fun submitPiSubscriptionCode(code: String) {
        val login = _state.value.apiConfig?.subscriptionLogin ?: return
        if (!login.needsCode) return
        val answer = code.trim()
        if ((!login.allowEmpty && answer.isEmpty()) || answer.any { it == '\r' || it == '\n' }) return
        if (login.promptOptions.isNotEmpty() && login.promptOptions.none { it.id == answer }) return
        val input = subscriptionInput ?: return
        _state.update { it.copy(apiConfig = it.apiConfig?.copy(subscriptionLogin = login.copy(needsCode = false))) }
        val response = JSONObject().put("id", login.promptId).put("value", answer).toString() + "\n"
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                input.write(response.toByteArray(Charsets.UTF_8))
                input.flush()
            }
        }
    }

    fun logoutPiSubscription(profile: ApiProfile) {
        val provider = profile.subscription ?: return
        if (subscriptionJob?.isActive == true) return
        subscriptionJob = viewModelScope.launch {
            try {
                PiSubscriptionRuntime.logout(getApplication(), provider)
                withContext(Dispatchers.IO) { ApiConfigStore.delete(getApplication(), profile.id).getOrThrow() }
                refreshSubscriptionProfiles(provider.title + " 已退出登录")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _state.update { it.copy(message = error.message ?: "退出登录失败", messageIsError = true) }
            }
        }
    }

    private suspend fun refreshSubscriptionProfiles(message: String) = withContext(Dispatchers.IO) {
        val loaded = ApiConfigStore.read(getApplication())
        _state.update { s ->
            val current = s.apiConfig
            val finishingLogin = current?.subscriptionLogin != null
            s.copy(
                apiConfig = current?.takeUnless { finishingLogin && it.standalone }?.copy(
                    profiles = loaded.profiles,
                    activeId = loaded.activeId,
                    form = if (finishingLogin) null else current.form,
                    subscriptionLogin = null,
                ),
                message = message,
                messageIsError = false,
            )
        }
        syncActiveProfile()
        refreshModelPickerProfiles()
    }

    fun openApiConfigManageFromPicker() {
        _state.update { it.copy(modelPicker = null) }
        openApiConfig()
    }

    fun openApiConfigEditActiveProvider() {
        val targetProfileId = _state.value.modelProfileId
        hideSidebarForNavigation()
        ZhiFrameTrace.begin("page:api")
        _state.update {
            it.copy(
                modelThinkingPicker = null,
                apiConfig = ApiConfigState(
                    profiles = emptyList(),
                    activeId = "",
                    loading = true,
                    freeModelsBusy = freeModelsJob?.isActive == true,
                    autoCompact = it.settings.autoCompact,
                    autoCompactPercent = it.settings.autoCompactPercent,
                    customSystemPrompt = it.settings.customSystemPrompt,
                ),
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            val loaded = runCatching { ApiConfigStore.read(getApplication()) }.getOrNull()
            val active = loaded?.let { cfg ->
                cfg.profiles.firstOrNull { it.id == targetProfileId }
                    ?: cfg.profiles.firstOrNull { it.id == cfg.activeId }
                    ?: cfg.profiles.firstOrNull()
            }
            val editable = active?.takeUnless { it.protocol == ApiProtocol.KILO_FREE }
            _state.update { s ->
                val current = s.apiConfig ?: return@update s
                s.copy(
                    apiConfig = loaded?.copy(
                        form = if (active == null) ApiProfileDraft.blank() else editable?.let { ApiProfileDraft.from(it) },
                        autoCompact = s.settings.autoCompact,
                        autoCompactPercent = s.settings.autoCompactPercent,
                        customSystemPrompt = s.settings.customSystemPrompt,
                        freeModelsBusy = current.freeModelsBusy,
                    ) ?: current.copy(loading = false),
                )
            }
            if (loaded != null) {
                syncActiveProfile()
                syncRoleCardFromStore()
                loadWorkBuddyAccountForProfile(active)
                loadTraeAccountForProfile(active)
            }
        }
    }

    fun updateContextAndPromptFromApiConfig(
        autoCompact: Boolean,
        autoCompactPercent: Int,
        customSystemPrompt: String,
    ) {
        val baseDraft = _state.value.settingsDraft ?: SettingsDraft.from(_state.value)
        val nextDraft = baseDraft.copy(
            autoCompact = autoCompact,
            autoCompactPercent = autoCompactPercent,
            customSystemPrompt = customSystemPrompt,
        )
        applySettingsDraft(nextDraft)
        _state.update { s ->
            s.copy(
                apiConfig = s.apiConfig?.copy(
                    autoCompact = s.settings.autoCompact,
                    autoCompactPercent = s.settings.autoCompactPercent,
                    customSystemPrompt = s.settings.customSystemPrompt,
                ),
            )
        }
    }

    fun openApiProfileFormFromModelPicker() {
        hideSidebarForNavigation()
        _state.update {
            it.copy(
                apiConfig = ApiConfigState(
                    // 列表载荷与这条链路无关（页面不渲染列表），给空是安全的：
                    // `ApiConfigPage` 里只有列表分支会读它们，而 standalone 不渲染列表。
                    profiles = emptyList(),
                    activeId = "",
                    form = ApiProfileDraft.blank(),
                    standalone = true,
                ),
            )
        }
    }

    // ---------------------------------------------------------------- 搜索服务

    /** 打开「搜索服务」页（形态对齐 RikkaHub：多服务列表 + 当前生效项）。 */
    fun openSearchServices() {
        hideSidebarForNavigation()
        ZhiFrameTrace.begin("page:search")
        // 先同步推页、数据后读 —— 理由见 openApiConfig。原来这里同样把
        // `SearchServiceStore.read()`（还带上迁移）夹在「读盘」和「翻页」之间。
        val page = SearchServicesState(loading = true)
        _state.update {
            it.copy(
                searchServices = page,
                settingsOpen = true,
                settingsDraft = it.settingsDraft ?: SettingsDraft.from(it),
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            val loaded = runCatching { SearchServiceStore.read(getApplication()) }.getOrNull()
            _state.update { s ->
                // 读盘期间用户可能已经返回：载荷已置空，结果丢弃。
                val current = s.searchServices ?: return@update s
                if (current.pageToken !== page.pageToken) return@update s
                s.copy(searchServices = current.copy(
                    services = loaded?.services ?: current.services,
                    activeId = loaded?.activeId ?: current.activeId,
                    loading = false,
                ))
            }
        }
    }

    fun closeSearchServices() = _state.update { it.copy(searchServices = null) }

    /** 编辑页返回：只关表单、留在列表（与 API/MCP 页的 cancelForm 同一语义）。 */
    fun cancelSearchServiceForm() = _state.update {
        it.copy(searchServices = it.searchServices?.copy(form = null))
    }

    fun newSearchService() = _state.update {
        it.copy(searchServices = it.searchServices?.copy(form = SearchServiceDraft.blank()))
    }

    fun editSearchService(service: SearchService) = _state.update {
        it.copy(searchServices = it.searchServices?.copy(form = SearchServiceDraft.from(service)))
    }

    fun updateSearchServiceDraft(transform: (SearchServiceDraft) -> SearchServiceDraft) = _state.update {
        it.copy(searchServices = it.searchServices?.copy(form = transform(it.searchServices.form ?: SearchServiceDraft.blank())))
    }

    fun saveSearchService() {
        val page = _state.value.searchServices ?: return
        val draft = page.form ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val result = SearchServiceStore.save(getApplication(), draft)
            result.fold(
                onSuccess = {
                    val services = SearchServiceStore.read(getApplication())
                    _state.update { s ->
                        s.copy(
                            searchServices = s.searchServices?.applyResult(page, services, draft),
                            message = "已保存搜索服务：${draft.name}",
                            messageIsError = false,
                        )
                    }
                    syncSearchServiceToEngine()
                },
                onFailure = { failure ->
                    _state.update {
                        it.copy(message = failure.message ?: "保存失败", messageIsError = true)
                    }
                },
            )
        }
    }

    fun selectSearchService(serviceId: String) {
        val page = _state.value.searchServices ?: return
        viewModelScope.launch(Dispatchers.IO) {
            SearchServiceStore.select(getApplication(), serviceId).fold(
                onSuccess = {
                    val services = SearchServiceStore.read(getApplication())
                    val name = services.services.firstOrNull { it.id == serviceId }?.name.orEmpty()
                    _state.update {
                        it.copy(searchServices = it.searchServices?.applyResult(page, services), message = "搜索服务已切换：$name", messageIsError = false)
                    }
                    syncSearchServiceToEngine()
                },
                onFailure = {
                    _state.update { s -> s.copy(message = "切换失败", messageIsError = true) }
                },
            )
        }
    }

    fun deleteSearchService(serviceId: String) {
        val page = _state.value.searchServices ?: return
        viewModelScope.launch(Dispatchers.IO) {
            SearchServiceStore.delete(getApplication(), serviceId).fold(
                onSuccess = {
                    val services = SearchServiceStore.read(getApplication())
                    _state.update {
                        it.copy(searchServices = it.searchServices?.applyResult(page, services), message = "已删除搜索服务", messageIsError = false)
                    }
                    syncSearchServiceToEngine()
                },
                onFailure = {
                    _state.update { s -> s.copy(message = "删除失败", messageIsError = true) }
                },
            )
        }
    }

    /** 把「当前生效的搜索服务」推给引擎。 */
    private fun syncSearchServiceToEngine() {
        runCatching { engine.configure(engineOverrides()) }
    }

    /** 新增：给一张空表单。 */
    fun newApiProfile() = _state.update {
        it.copy(apiConfig = it.apiConfig?.copy(form = ApiProfileDraft.blank()))
    }

    /** 编辑：**故意不回填密钥**（见 ApiConfigStore 的说明）。 */
    fun editApiProfile(profile: ApiProfile) {
        _state.update {
            it.copy(apiConfig = it.apiConfig?.copy(form = ApiProfileDraft.from(profile)))
        }
        loadWorkBuddyAccountForProfile(profile)
        loadTraeAccountForProfile(profile)
    }

    fun updateApiProfileDraft(transform: (ApiProfileDraft) -> ApiProfileDraft) = _state.update {
        val config = it.apiConfig ?: return@update it
        val form = config.form ?: return@update it
        it.copy(apiConfig = config.copy(form = transform(form)))
    }

    fun cancelApiProfileForm() = _state.update {
        it.copy(apiConfig = it.apiConfig?.copy(form = null, workBuddyAccount = null, traeAccount = null))
    }

    /** 保存一条 API 配置。 */
    fun saveApiProfile() {
        val form = _state.value.apiConfig?.form ?: return
        if (!form.saveable) return
        // 这条链路是"从模型面板进来加一条配置"，保存完就该回去接着挑模型 ——
        // 所以先把标记抄出来，等写盘成功后再决定是关页还是留在列表页。
        val standalone = _state.value.apiConfig?.standalone == true
        viewModelScope.launch(Dispatchers.IO) {
            val result = ApiConfigStore.save(getApplication(), form)
            if (result.isFailure) {
                val error = result.exceptionOrNull()
                _state.update { it.copy(message = "保存失败：" + (error?.message ?: "未知原因"), messageIsError = true) }
                return@launch
            }
            val state = ApiConfigStore.read(getApplication())
            _state.update {
                if (standalone) {
                    /* standalone：关掉配置页（回到工作区），模型面板原样还开着。 */
                    it.copy(apiConfig = null, message = "API 配置已保存")
                } else {
                    it.copy(
                        apiConfig = state.copy(
                            autoCompact = it.settings.autoCompact,
                            autoCompactPercent = it.settings.autoCompactPercent,
                            customSystemPrompt = it.settings.customSystemPrompt,
                        ),
                        message = "API 配置已保存",
                    )
                }
            }
            syncActiveProfile()
            syncRoleCardFromStore()
            if (standalone) refreshModelPickerProfiles()
        }
    }

    fun applyApiPreset(preset: PiProviderPreset) = _state.update {
        val config = it.apiConfig ?: return@update it
        it.copy(apiConfig = config.copy(form = ApiProfileDraft.fromPreset(preset)))
    }

    suspend fun fetchDraftModelCatalog(draft: ApiProfileDraft): Result<List<ModelOption>> =
        withContext(Dispatchers.IO) {
            ModelCatalogStore.fetchForDraft(
                context = getApplication(),
                profileId = draft.id,
                protocolWire = when (draft.protocol) {
                    com.zhizhu.zhicode.compose.model.ApiProtocol.OPENAI_RESPONSES -> "openai-responses"
                    com.zhizhu.zhicode.compose.model.ApiProtocol.OPENAI_CHAT -> "openai-chat"
                    com.zhizhu.zhicode.compose.model.ApiProtocol.ANTHROPIC -> "anthropic"
                    com.zhizhu.zhicode.compose.model.ApiProtocol.GOOGLE_GENERATIVE_AI -> "google-generative-ai"
                    com.zhizhu.zhicode.compose.model.ApiProtocol.GOOGLE_INTERACTIONS -> "google-interactions"
                    com.zhizhu.zhicode.compose.model.ApiProtocol.BEDROCK_CONVERSE_STREAM -> "bedrock-converse-stream"
                    com.zhizhu.zhicode.compose.model.ApiProtocol.MISTRAL_CONVERSATIONS -> "mistral-conversations"
                    com.zhizhu.zhicode.compose.model.ApiProtocol.CODEX_RESPONSES -> "codex-responses"
                    com.zhizhu.zhicode.compose.model.ApiProtocol.ZCODE -> "zcode"
                    com.zhizhu.zhicode.compose.model.ApiProtocol.WORKBUDDY -> WorkBuddyWire.WIRE_NAME
                    com.zhizhu.zhicode.compose.model.ApiProtocol.TRAE -> TraeWire.WIRE_NAME
                    ApiProtocol.KILO_FREE -> KiloFreeCatalog.ID
                    com.zhizhu.zhicode.compose.model.ApiProtocol.DEBUG_SCRIPTED -> "debug-scripted"
                },
                baseUrl = draft.baseUrl,
                rawApiKey = draft.apiKey,
                extraHeaders = draft.extraHeaders,
            ).map { it.models }.recoverCatching { err ->
                throw IllegalStateException(ModelCatalogStore.friendlyError(err))
            }
        }

    private suspend fun refreshModelPickerProfiles() {
        val config = withContext(Dispatchers.IO) { ApiConfigStore.read(getApplication()) }
        _state.update { s ->
            val picker = s.modelPicker ?: return@update s
            s.copy(
                modelPicker = picker.copy(
                    profiles = config.profiles.map { it.toPickerTab() },
                    activeProfileId = config.activeId,
                ),
            )
        }
    }

    fun selectApiProfile(profileId: String) {
        val sessionSeq = openSessionSeq
        viewModelScope.launch(Dispatchers.IO) {
            val result = ApiConfigStore.select(getApplication(), profileId)
            val state = ApiConfigStore.read(getApplication())
            _state.update {
                it.copy(
                    apiConfig = state.copy(
                        autoCompact = it.settings.autoCompact,
                        autoCompactPercent = it.settings.autoCompactPercent,
                        customSystemPrompt = it.settings.customSystemPrompt,
                    ),
                    message = if (result.isSuccess) "已切换 API 配置" else "切换失败：${result.exceptionOrNull()?.message ?: "未知原因"}",
                )
            }
            if (result.isSuccess && openSessionSeq == sessionSeq) {
                withContext(Dispatchers.Main) {
                    val profile = state.profiles.firstOrNull { it.id == profileId }
                    if (profile != null && openSessionSeq == sessionSeq && !restoringSession) {
                        selectSessionModel(profile, profile.model, _state.value.effort)
                    }
                }
            }
            syncActiveProfile()
            syncRoleCardFromStore()
        }
    }

    fun deleteApiProfile(profileId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = ApiConfigStore.delete(getApplication(), profileId)
            val state = ApiConfigStore.read(getApplication())
            _state.update {
                it.copy(
                    apiConfig = state.copy(
                        autoCompact = it.settings.autoCompact,
                        autoCompactPercent = it.settings.autoCompactPercent,
                        customSystemPrompt = it.settings.customSystemPrompt,
                    ),
                    message = if (result.isSuccess) "配置已删除" else "无法删除：${result.exceptionOrNull()?.message ?: "未知原因"}",
                )
            }
            syncActiveProfile()
            syncRoleCardFromStore()
        }
    }

    // ---------- MCP 配置 ----------

    /** 打开 MCP 服务器配置（列表页）。 */
    /** `/mcp` 的子命令（对齐 IQ Code 0.30.4 的 `handleMcpSlash`）。 */
    private fun handleMcpSlash(arg: String) {
        val a = arg.trim()
        if (a.isEmpty()) {
            openMcpConfig()
            return
        }
        val op = a.substringBefore(' ').lowercase(Locale.US)
        val name = a.substringAfter(' ', "").trim()
        val projectPath = _state.value.projectPath
        when (op) {
            "list", "列表" -> showMcpSummary()
            "add", "添加" -> {
                openMcpConfig()
                mcpOpenFormWhenReady = true
            }
            "enable", "disable" -> {
                if (name.isEmpty()) {
                    _state.update { it.copy(message = "用法：/mcp $op <服务器名称>", messageIsError = true) }
                    return
                }
                val target = _state.value.mcpConfig?.servers?.firstOrNull { it.name.equals(name, ignoreCase = true) }
                    ?: runCatching { McpStore.read(projectPath).servers.firstOrNull { it.name.equals(name, ignoreCase = true) } }.getOrNull()
                if (target == null) {
                    _state.update { it.copy(message = "未找到 MCP 服务器：$name", messageIsError = true) }
                    return
                }
                val wantEnabled = op == "enable"
                if (target.enabled == wantEnabled) {
                    _state.update { it.copy(message = "${target.name} 已经是${if (wantEnabled) "启用" else "停用"}状态") }
                    return
                }
                val result = McpStore.setEnabled(projectPath, target, wantEnabled)
                _state.update {
                    it.copy(
                        message = if (result.isSuccess) {
                            "${if (wantEnabled) "已启用" else "已停用"}：${target.name}"
                        } else {
                            "保存失败：${result.exceptionOrNull()?.message ?: "未知原因"}"
                        },
                        messageIsError = result.isFailure,
                    )
                }
                if (result.isSuccess) viewModelScope.launch(Dispatchers.IO) { notifyPiPluginsChanged() }
            }
            "remove", "delete", "删除" -> {
                if (name.isEmpty()) {
                    _state.update { it.copy(message = "用法：/mcp $op <服务器名称>", messageIsError = true) }
                    return
                }
                val target = _state.value.mcpConfig?.servers?.firstOrNull { it.name.equals(name, ignoreCase = true) }
                    ?: runCatching { McpStore.read(projectPath).servers.firstOrNull { it.name.equals(name, ignoreCase = true) } }.getOrNull()
                if (target == null) {
                    _state.update { it.copy(message = "未找到 MCP 服务器：$name", messageIsError = true) }
                    return
                }
                val result = McpStore.delete(projectPath, target)
                _state.update {
                    it.copy(
                        message = if (result.isSuccess) "已删除 MCP 服务器：${target.name}"
                        else "删除失败：${result.exceptionOrNull()?.message ?: "未知原因"}",
                        messageIsError = result.isFailure,
                    )
                }
                if (result.isSuccess) viewModelScope.launch(Dispatchers.IO) { notifyPiPluginsChanged() }
            }
            else -> _state.update {
                it.copy(
                    message = "/mcp 支持：list、add、enable <名称>、disable <名称>、remove <名称>",
                    messageIsError = true,
                )
            }
        }
    }

    private var mcpOpenFormWhenReady = false

    private fun showMcpSummary() {
        val servers = runCatching { McpStore.read(_state.value.projectPath).servers }.getOrDefault(emptyList())
        val body = buildString {
            if (servers.isEmpty()) {
                append("当前没有配置 MCP 服务器。输入 `/mcp` 打开配置页。")
            } else {
                servers.forEach { server ->
                    append(if (server.enabled) "● " else "○ ")
                    append("**").append(server.name).append("** · `").append(server.type.value).append("`")
                    append(" · `").append(server.exposure.value).append("`")
                    append(" · ").append(if (server.scope == McpScope.PROJECT) "项目" else "全局")
                    append('\n')
                    append("  `").append(if (server.type.needsCommand) server.command else server.url).append("`")
                    append("\n\n")
                }
            }
        }
        appendInfo("MCP 服务器", body.trimEnd())
    }

    fun openMcpConfig() {
        hideSidebarForNavigation()
        ZhiFrameTrace.begin("page:mcp")
        _state.update {
            it.copy(
                mcpConfig = McpConfigState(servers = emptyList(), filePath = "", loading = true),
                settingsOpen = true,
                settingsDraft = it.settingsDraft ?: SettingsDraft.from(it),
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            val loaded = runCatching { McpStore.read(_state.value.projectPath) }.getOrNull()
            _state.update { s ->
                val current = s.mcpConfig ?: return@update s
                var next = loaded ?: current.copy(loading = false)
                if (mcpOpenFormWhenReady) {
                    mcpOpenFormWhenReady = false
                    next = next.copy(form = McpServerDraft(originalName = null))
                }
                s.copy(mcpConfig = next)
            }
        }
    }

    fun closeMcpConfig() {
        _state.update { it.copy(mcpConfig = null) }
        refreshExtensions()
    }

    // ------------------------------------------------------------------ Pi 插件管理

    fun openPiPlugins() {
        hideSidebarForNavigation()
        ZhiFrameTrace.begin("page:piPlugins")
        val projectPath = _state.value.projectPath
        _state.update {
            it.copy(
                piPlugins = PiPluginsState(projectPath = projectPath, loading = true),
                settingsOpen = true,
                settingsDraft = it.settingsDraft ?: SettingsDraft.from(it),
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            val loaded = runCatching { PiPluginStore.readState(projectPath) }.getOrNull()
            _state.update { s ->
                val current = s.piPlugins ?: return@update s
                s.copy(piPlugins = loaded ?: current.copy(loading = false))
            }
        }
    }

    fun closePiPlugins() {
        _state.update { it.copy(piPlugins = null) }
        refreshExtensions()
    }

    fun refreshPiPlugins() {
        val current = _state.value.piPlugins ?: return
        val projectPath = _state.value.projectPath
        viewModelScope.launch(Dispatchers.IO) {
            val fresh = runCatching { PiPluginStore.readState(projectPath) }.getOrNull() ?: return@launch
            _state.update { s ->
                val active = s.piPlugins ?: return@update s
                s.copy(
                    piPlugins = fresh.copy(
                        query = active.query,
                        detailKey = active.detailKey,
                        installDraft = active.installDraft,
                        gitPrompt = active.gitPrompt,
                        busyAction = active.busyAction,
                    ),
                )
            }
        }
    }

    fun setPiPluginsQuery(query: String) = _state.update {
        it.copy(piPlugins = it.piPlugins?.copy(query = query))
    }

    // ------------------------------------------------------------------ Pi 插件市场

    fun openPiMarket() {
        _state.update {
            it.copy(piMarket = PiMarketState(loading = true), settingsOpen = true)
        }
        loadPiMarket(from = 0, append = false)
    }

    fun closePiMarket() = _state.update { it.copy(piMarket = null) }

    fun setPiMarketQuery(query: String) {
        val current = _state.value.piMarket ?: return
        if (current.query == query) return
        _state.update { it.copy(piMarket = it.piMarket?.copy(query = query)) }
        loadPiMarket(from = 0, append = false)
    }

    fun selectPiMarketCategory(category: PiMarketCategory) {
        val current = _state.value.piMarket ?: return
        if (current.category == category) return
        _state.update { it.copy(piMarket = it.piMarket?.copy(category = category)) }
        loadPiMarket(from = 0, append = false)
    }

    fun openPiMarketDetail(name: String) = _state.update {
        it.copy(piMarket = it.piMarket?.copy(detailName = name))
    }

    fun closePiMarketDetail() = _state.update {
        it.copy(piMarket = it.piMarket?.copy(detailName = null))
    }

    fun loadMorePiMarket() {
        val current = _state.value.piMarket ?: return
        if (current.loading || current.loadingMore || !current.hasMore) return
        loadPiMarket(from = current.entries.size, append = true)
    }

    /** 市场是只读发现层：只负责拉列表，安装仍走 `pi install`。 */
    private fun loadPiMarket(from: Int, append: Boolean) {
        val current = _state.value.piMarket ?: return
        val category = current.category
        val query = current.query
        _state.update { s ->
            val m = s.piMarket ?: return@update s
            s.copy(piMarket = m.copy(loading = !append, loadingMore = append, error = null))
        }
        viewModelScope.launch(Dispatchers.IO) {
            val outcome = runCatching { PiMarketClient.search(category, query, from) }
            _state.update { s ->
                val m = s.piMarket ?: return@update s
                // 请求回来时用户可能已经改了搜索词或分类，过期的结果直接丢掉。
                if (m.category != category || m.query != query) return@update s
                outcome.fold(
                    onSuccess = { page ->
                        val merged = if (append) m.entries + page.entries else page.entries
                        s.copy(
                            piMarket = m.copy(
                                entries = merged.distinctBy { it.name },
                                loading = false,
                                loadingMore = false,
                                hasMore = page.hasMore,
                                error = null,
                            ),
                        )
                    },
                    onFailure = { e ->
                        s.copy(
                            piMarket = m.copy(
                                entries = if (append) m.entries else emptyList(),
                                loading = false,
                                loadingMore = false,
                                hasMore = false,
                                error = e.message ?: "市场请求失败",
                            ),
                        )
                    },
                )
            }
        }
    }

    /** 从市场安装：拼出钉版本的 npm spec，交给既有安装链路。 */
    fun installFromPiMarket(entry: PiMarketEntry, scope: PiPluginScope = PiPluginScope.USER) {
        closePiMarket()
        _state.update {
            it.copy(piPlugins = it.piPlugins?.copy(installDraft = null, gitPrompt = null))
        }
        runBusy("piPlugins.op") { runPiPluginInstall(entry.installSpec, scope) }
    }

    fun openPiPluginDetail(entry: PiPluginEntry) = _state.update {
        it.copy(piPlugins = it.piPlugins?.copy(detailKey = entry.key))
    }

    fun closePiPluginDetail() = _state.update {
        it.copy(piPlugins = it.piPlugins?.copy(detailKey = null))
    }

    fun openPiPluginInstall(scope: PiPluginScope = PiPluginScope.USER) = _state.update {
        it.copy(piPlugins = it.piPlugins?.copy(installDraft = PiPluginInstallDraft(scope = scope)))
    }

    fun updatePiPluginInstallDraft(transform: (PiPluginInstallDraft) -> PiPluginInstallDraft) = _state.update {
        val state = it.piPlugins ?: return@update it
        val draft = state.installDraft ?: return@update it
        it.copy(piPlugins = state.copy(installDraft = transform(draft)))
    }

    fun cancelPiPluginInstall() = _state.update {
        it.copy(piPlugins = it.piPlugins?.copy(installDraft = null))
    }

    fun dismissPiGitPrompt() = _state.update {
        it.copy(piPlugins = it.piPlugins?.copy(gitPrompt = null))
    }

    fun confirmPiPluginInstall() {
        val draft = _state.value.piPlugins?.installDraft ?: return
        if (!draft.ready) return
        val source = draft.trimmedSource
        val scope = draft.scope
        runBusy("piPlugins.op") { runPiPluginInstall(source, scope) }
    }

    private fun runPiPluginInstall(source: String, scope: PiPluginScope) {
        val projectPath = _state.value.projectPath
        _state.update {
            it.copy(piPlugins = it.piPlugins?.copy(busyAction = "正在安装 $source…", gitPrompt = null))
        }
        val res = piPluginRuntime.install(source, scope, projectPath) { line ->
            _state.update { s -> s.copy(piPlugins = s.piPlugins?.copy(busyAction = "正在安装：$line")) }
        }
        applyPiRuntimeResult(
            result = res,
            pendingIfGitMissing = PiGitPendingAction.Install(source, scope),
            onSuccess = {
                _state.update { s -> s.copy(piPlugins = s.piPlugins?.copy(installDraft = null)) }
                notifyPiPluginsChanged()
            },
            onFailure = { msg ->
                _state.update { s ->
                    val p = s.piPlugins ?: return@update s
                    s.copy(piPlugins = p.copy(installDraft = p.installDraft?.copy(error = msg)))
                }
            },
        )
    }

    fun importPiPluginDocument(uri: Uri, scope: PiPluginScope) {
        runBusy("piPlugins.op") {
            val projectPath = _state.value.projectPath
            _state.update { it.copy(piPlugins = it.piPlugins?.copy(busyAction = "正在导入本地插件…")) }
            val outcome = runCatching {
                val imported = PiPluginStore.importFromDocumentUri(getApplication(), uri, scope, projectPath)
                installImportedPackageDepsIfNeeded(imported)
            }
            finishPiPluginImport(outcome)
        }
    }

    fun importPiPluginTree(treeUri: Uri, scope: PiPluginScope) {
        runBusy("piPlugins.op") {
            val projectPath = _state.value.projectPath
            _state.update { it.copy(piPlugins = it.piPlugins?.copy(busyAction = "正在导入本地插件目录…")) }
            val outcome = runCatching {
                val imported = PiPluginStore.importFromTreeUri(getApplication(), treeUri, scope, projectPath)
                installImportedPackageDepsIfNeeded(imported)
            }
            finishPiPluginImport(outcome)
        }
    }

    private fun installImportedPackageDepsIfNeeded(imported: PiPluginStore.ImportedPackage): String {
        if (!imported.needsNpmInstall) return "已导入插件：${imported.displayName}"
        _state.update { it.copy(piPlugins = it.piPlugins?.copy(busyAction = "正在安装插件依赖…")) }
        return when (val depRes = piPluginRuntime.installImportedDeps(imported.hostDir) { line ->
            _state.update { s -> s.copy(piPlugins = s.piPlugins?.copy(busyAction = "安装依赖：$line")) }
        }) {
            is PiPluginRuntime.OpResult.Success -> "已导入插件并完成依赖安装：${imported.displayName}"
            is PiPluginRuntime.OpResult.Failure -> "已导入 ${imported.displayName}（依赖安装未完成：${depRes.message}）"
            is PiPluginRuntime.OpResult.GitMissing -> "已导入 ${imported.displayName}"
        }
    }

    private fun finishPiPluginImport(outcome: Result<String>) {
        val projectPath = _state.value.projectPath
        val fresh = runCatching { PiPluginStore.readState(projectPath) }.getOrNull()
        _state.update { s ->
            val cur = s.piPlugins
            s.copy(
                piPlugins = fresh?.copy(query = cur?.query.orEmpty(), installDraft = null)
                    ?: cur?.copy(busyAction = null),
                message = outcome.fold(onSuccess = { it }, onFailure = { "导入失败：${it.message ?: "未知原因"}" }),
                messageIsError = outcome.isFailure,
            )
        }
        if (outcome.isSuccess) notifyPiPluginsChanged()
    }

    fun togglePiPluginEnabled(entry: PiPluginEntry) {
        val projectPath = _state.value.projectPath
        val nextEnabled = !entry.enabled
        viewModelScope.launch(Dispatchers.IO) {
            val rootfs = com.zhizhu.zhicode.ContainerPaths.rootfsDir()
            val projDir = projectPath.trim().takeIf { it.isNotEmpty() }?.let { File(it) }
            val ok = PiPluginStore.setPackageEnabled(rootfs, projDir, entry.source, entry.scope, nextEnabled)
            val fresh = runCatching { PiPluginStore.readState(projectPath) }.getOrNull()
            _state.update { s ->
                val cur = s.piPlugins
                s.copy(
                    piPlugins = fresh?.copy(
                        query = cur?.query.orEmpty(),
                        detailKey = cur?.detailKey,
                    ) ?: cur,
                    message = if (ok) {
                        if (nextEnabled) "已启用插件：${entry.displayName}" else "已停用插件：${entry.displayName}"
                    } else {
                        "未找到对应插件配置"
                    },
                    messageIsError = !ok,
                )
            }
            if (ok) notifyPiPluginsChanged()
        }
    }

    fun togglePiPluginResourceType(entry: PiPluginEntry, type: PiPluginResourceType) {
        val projectPath = _state.value.projectPath
        val nextEnabled = type in entry.disabledTypes
        viewModelScope.launch(Dispatchers.IO) {
            val rootfs = com.zhizhu.zhicode.ContainerPaths.rootfsDir()
            val projDir = projectPath.trim().takeIf { it.isNotEmpty() }?.let { File(it) }
            val ok = PiPluginStore.setPackageResourceTypeEnabled(rootfs, projDir, entry.source, entry.scope, type, nextEnabled)
            val fresh = runCatching { PiPluginStore.readState(projectPath) }.getOrNull()
            _state.update { s ->
                val cur = s.piPlugins
                s.copy(
                    piPlugins = fresh?.copy(
                        query = cur?.query.orEmpty(),
                        detailKey = cur?.detailKey,
                    ) ?: cur,
                )
            }
            if (ok) notifyPiPluginsChanged()
        }
    }

    fun togglePiStandaloneExtension(ext: PiStandaloneExtension) {
        val projectPath = _state.value.projectPath
        val nextEnabled = !ext.enabled
        viewModelScope.launch(Dispatchers.IO) {
            val rootfs = com.zhizhu.zhicode.ContainerPaths.rootfsDir()
            val projDir = projectPath.trim().takeIf { it.isNotEmpty() }?.let { File(it) }
            PiPluginStore.setStandaloneExtensionEnabled(rootfs, projDir, ext.relativePath, ext.scope, nextEnabled)
            val fresh = runCatching { PiPluginStore.readState(projectPath) }.getOrNull()
            _state.update { s ->
                val cur = s.piPlugins
                s.copy(
                    piPlugins = fresh?.copy(query = cur?.query.orEmpty(), detailKey = cur?.detailKey) ?: cur,
                    message = if (nextEnabled) "已启用扩展：${ext.displayName}" else "已停用扩展：${ext.displayName}",
                    messageIsError = false,
                )
            }
            notifyPiPluginsChanged()
        }
    }

    fun deletePiStandaloneExtension(ext: PiStandaloneExtension) {
        val projectPath = _state.value.projectPath
        viewModelScope.launch(Dispatchers.IO) {
            val rootfs = com.zhizhu.zhicode.ContainerPaths.rootfsDir()
            val projDir = projectPath.trim().takeIf { it.isNotEmpty() }?.let { File(it) }
            val deleted = PiPluginStore.deleteStandaloneExtension(rootfs, projDir, ext.relativePath, ext.scope)
            val fresh = runCatching { PiPluginStore.readState(projectPath) }.getOrNull()
            _state.update { s ->
                val cur = s.piPlugins
                s.copy(
                    piPlugins = fresh?.copy(query = cur?.query.orEmpty(), detailKey = cur?.detailKey) ?: cur,
                    message = if (deleted) "已删除扩展：${ext.displayName}" else "删除失败",
                    messageIsError = !deleted,
                )
            }
            if (deleted) notifyPiPluginsChanged()
        }
    }

    fun updatePiPlugin(entry: PiPluginEntry) = runBusy("piPlugins.op") {
        runPiPluginUpdate(entry.source, entry.displayName)
    }

    fun updateAllPiPlugins() = runBusy("piPlugins.op") {
        runPiPluginUpdate(null, null)
    }

    private fun runPiPluginUpdate(source: String?, displayName: String?) {
        val curState = _state.value.piPlugins
        val projectPath = _state.value.projectPath
        val hasGitPlugin = curState?.plugins?.any {
            it.sourceKind == com.zhizhu.zhicode.compose.model.PiPluginSourceKind.GIT
        } == true
        val trusted = curState?.projectTrusted == true
        val label = displayName?.let { "正在更新 $it…" } ?: "正在检查插件更新…"
        _state.update { it.copy(piPlugins = it.piPlugins?.copy(busyAction = label, gitPrompt = null)) }
        val res = piPluginRuntime.update(source, hasGitPlugin, projectPath, trusted) { line ->
            _state.update { s -> s.copy(piPlugins = s.piPlugins?.copy(busyAction = "更新：$line")) }
        }
        applyPiRuntimeResult(
            result = res,
            pendingIfGitMissing = PiGitPendingAction.Update(source),
            onSuccess = { notifyPiPluginsChanged() },
        )
    }

    fun removePiPlugin(entry: PiPluginEntry) {
        runBusy("piPlugins.op") {
            val projectPath = _state.value.projectPath
            _state.update { it.copy(piPlugins = it.piPlugins?.copy(busyAction = "正在移除 ${entry.displayName}…")) }
            val res = piPluginRuntime.remove(entry, projectPath) { line ->
                _state.update { s -> s.copy(piPlugins = s.piPlugins?.copy(busyAction = "移除：$line")) }
            }
            applyPiRuntimeResult(
                result = res,
                pendingIfGitMissing = null,
                onSuccess = {
                    _state.update { s ->
                        val p = s.piPlugins ?: return@update s
                        s.copy(piPlugins = if (p.detailKey == entry.key) p.copy(detailKey = null) else p)
                    }
                    notifyPiPluginsChanged()
                },
            )
        }
    }

    fun installGitForPiPlugins() {
        val pending = _state.value.piPlugins?.gitPrompt?.pendingAction
        runBusy("piPlugins.op") {
            _state.update { it.copy(piPlugins = it.piPlugins?.copy(busyAction = "正在安装 git 环境…", gitPrompt = null)) }
            val res = piPluginRuntime.installGit { line ->
                _state.update { s -> s.copy(piPlugins = s.piPlugins?.copy(busyAction = "git：$line")) }
            }
            applyPiRuntimeResult(
                result = res,
                pendingIfGitMissing = null,
                onSuccess = {
                    when (pending) {
                        is PiGitPendingAction.Install -> runPiPluginInstall(pending.source, pending.scope)
                        is PiGitPendingAction.Update -> runPiPluginUpdate(pending.source, pending.source)
                        null -> Unit
                    }
                },
            )
        }
    }

    fun setPiProjectTrusted(trusted: Boolean) {
        val projectPath = _state.value.projectPath
        if (projectPath.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val rootfs = com.zhizhu.zhicode.ContainerPaths.rootfsDir()
            val guest = com.zhizhu.zhicode.ContainerPaths.hostToGuest(projectPath)
            PiPluginStore.setProjectTrusted(rootfs, guest, trusted)
            val fresh = runCatching { PiPluginStore.readState(projectPath) }.getOrNull()
            _state.update { s ->
                val cur = s.piPlugins
                s.copy(
                    piPlugins = fresh?.copy(query = cur?.query.orEmpty(), detailKey = cur?.detailKey) ?: cur,
                    message = if (trusted) "已信任当前项目的 Pi 配置" else "已取消信任当前项目的 Pi 配置",
                    messageIsError = false,
                )
            }
            notifyPiPluginsChanged()
        }
    }

    private fun applyPiRuntimeResult(
        result: PiPluginRuntime.OpResult,
        pendingIfGitMissing: PiGitPendingAction?,
        onSuccess: () -> Unit = {},
        onFailure: (String) -> Unit = {},
    ) {
        val projectPath = _state.value.projectPath
        val fresh = runCatching { PiPluginStore.readState(projectPath) }.getOrNull()
        when (result) {
            is PiPluginRuntime.OpResult.Success -> {
                _state.update { s ->
                    val cur = s.piPlugins
                    s.copy(
                        piPlugins = fresh?.copy(
                            query = cur?.query.orEmpty(),
                            detailKey = cur?.detailKey,
                            installDraft = cur?.installDraft,
                        ) ?: cur?.copy(busyAction = null),
                        message = result.message,
                        messageIsError = false,
                    )
                }
                onSuccess()
            }
            is PiPluginRuntime.OpResult.GitMissing -> {
                _state.update { s ->
                    val cur = s.piPlugins
                    val prompt = pendingIfGitMissing?.let { PiGitInstallPrompt(result.message, it) }
                    s.copy(
                        piPlugins = (fresh ?: cur)?.copy(
                            busyAction = null,
                            query = cur?.query.orEmpty(),
                            detailKey = cur?.detailKey,
                            installDraft = cur?.installDraft,
                            gitPrompt = prompt,
                        ),
                        message = result.message,
                        messageIsError = true,
                    )
                }
            }
            is PiPluginRuntime.OpResult.Failure -> {
                _state.update { s ->
                    val cur = s.piPlugins
                    s.copy(
                        piPlugins = (fresh ?: cur)?.copy(
                            busyAction = null,
                            query = cur?.query.orEmpty(),
                            detailKey = cur?.detailKey,
                            installDraft = cur?.installDraft,
                        ),
                        message = result.message,
                        messageIsError = true,
                    )
                }
                onFailure(result.message)
            }
        }
    }

    private fun notifyPiPluginsChanged() {
        refreshExtensions()
        runCatching {
            val overrides = engineOverrides()
            engine.configure(overrides)
            if (engine.hasEngine() && !engine.isBusy()) {
                engine.prewarm(overrides)
            }
        }
    }

    /** `/skills` 的子命令（对齐 IQ Code 0.30.4 的 `/skills` */
    private fun handleSkillsSlash(arg: String) {
        val name = arg.trim()
        if (name.isEmpty()) {
            openSkills()
            return
        }
        // 同名的项目级与用户级可以共存：优先项目级（更贴近当前工作目录）。
        val skills = runCatching { SkillStore.list(_state.value.projectPath) }.getOrDefault(emptyList())
        val target = skills.firstOrNull { it.name.equals(name, ignoreCase = true) && it.scope == SkillScope.PROJECT }
            ?: skills.firstOrNull { it.name.equals(name, ignoreCase = true) }
        if (target == null) {
            _state.update {
                it.copy(
                    message = "未找到技能：$name（输入 /skills 看清单）",
                    messageIsError = true,
                )
            }
            return
        }
        attachSkill(target)
    }

    fun newMcpServer() = _state.update {
        it.copy(mcpConfig = it.mcpConfig?.copy(form = McpServerDraft(originalName = null)))
    }

    fun editMcpServer(server: McpServer) {
        val raw = McpStore.rawOf(_state.value.projectPath, server)
        _state.update {
            val config = it.mcpConfig ?: return@update it
            val draft = if (raw != null) McpStore.draftOf(server, raw.first, raw.second, raw.third)
            else McpStore.draftOf(server, emptyList(), "", "")
            it.copy(mcpConfig = config.copy(form = draft))
        }
    }

    fun updateMcpDraft(transform: (McpServerDraft) -> McpServerDraft) = _state.update {
        val config = it.mcpConfig ?: return@update it
        val form = config.form ?: return@update it
        it.copy(mcpConfig = config.copy(form = transform(form)))
    }

    fun cancelMcpForm() = _state.update {
        it.copy(mcpConfig = it.mcpConfig?.copy(form = null))
    }

    fun setMcpQuery(query: String) = _state.update {
        it.copy(mcpConfig = it.mcpConfig?.copy(query = query))
    }

    fun saveMcpServer() = runBusy("mcp.save") {
        val projectPath = _state.value.projectPath
        val form = _state.value.mcpConfig?.form ?: return@runBusy
        if (!form.saveable) return@runBusy
        val result = McpStore.save(projectPath, form)
        _state.update {
            val cur = it.mcpConfig
            val fresh = McpStore.read(projectPath)
            it.copy(
                mcpConfig = if (result.isSuccess) {
                    fresh.copy(query = cur?.query.orEmpty(), status = cur?.status.orEmpty())
                } else {
                    fresh.copy(query = cur?.query.orEmpty(), form = form, status = cur?.status.orEmpty())
                },
                message = if (result.isSuccess) "MCP 配置已保存"
                else "保存失败：${result.exceptionOrNull()?.message ?: "未知原因"}",
                messageIsError = result.isFailure,
            )
        }
        if (result.isSuccess) notifyPiPluginsChanged()
    }

    fun toggleMcpServer(server: McpServer) = runBusy("mcp.toggle") {
        val projectPath = _state.value.projectPath
        val result = McpStore.setEnabled(projectPath, server, !server.enabled)
        _state.update {
            val cur = it.mcpConfig
            it.copy(
                mcpConfig = McpStore.read(projectPath).copy(
                    query = cur?.query.orEmpty(),
                    status = cur?.status.orEmpty(),
                ),
                message = when {
                    result.isFailure -> "保存失败：${result.exceptionOrNull()?.message ?: "未知原因"}"
                    server.enabled -> "已停用：${server.name}"
                    else -> "已启用：${server.name}"
                },
                messageIsError = result.isFailure,
            )
        }
        if (result.isSuccess) notifyPiPluginsChanged()
    }

    fun deleteMcpServer(server: McpServer) = runBusy("mcp.delete") {
        val projectPath = _state.value.projectPath
        val result = McpStore.delete(projectPath, server)
        _state.update {
            val cur = it.mcpConfig
            it.copy(
                mcpConfig = McpStore.read(projectPath).copy(
                    query = cur?.query.orEmpty(),
                    status = (cur?.status.orEmpty()) - server.name,
                ),
                message = if (result.isSuccess) "已删除 MCP 服务器：${server.name}"
                else "删除失败：${result.exceptionOrNull()?.message ?: "未知原因"}",
                messageIsError = result.isFailure,
            )
        }
        if (result.isSuccess) notifyPiPluginsChanged()
    }

    fun testMcpServer(name: String) {
        val projectPath = _state.value.projectPath
        viewModelScope.launch {
            _state.update { state ->
                val config = state.mcpConfig ?: return@update state
                state.copy(mcpConfig = config.copy(testing = config.testing + name))
            }
            val result = withContext(Dispatchers.IO) { engine.mcpStatus(projectPath) }
            _state.update { state ->
                val config = state.mcpConfig ?: return@update state
                val testing = config.testing - name
                result.fold(
                    onSuccess = { rows ->
                        val row = rows.firstOrNull { it.name.equals(name, ignoreCase = true) }
                        state.copy(
                            mcpConfig = config.copy(
                                testing = testing,
                                status = config.status + (name to (row ?: McpServerStatus(
                                    name = name,
                                    connected = false,
                                    stateLabel = "unloaded",
                                    error = "当前项目未受信任或未在生效列表里",
                                ))),
                            ),
                            message = when {
                                row == null -> "未在 Pi 生效列表里找到：$name"
                                row.connected -> "$name 已连接，发现 ${row.tools.size} 个工具"
                                row.needsAuth -> "$name 需要 OAuth 登录认证"
                                row.stateLabel == "disabled" -> "$name 当前已停用"
                                else -> "$name 连接失败"
                            },
                            messageIsError = row?.connected == false && row.stateLabel != "disabled",
                        )
                    },
                    onFailure = { error ->
                        state.copy(
                            mcpConfig = config.copy(testing = testing),
                            message = "测试失败：${error.message ?: "未知原因"}",
                            messageIsError = true,
                        )
                    },
                )
            }
        }
    }

    fun testAllMcpServers() {
        val config = _state.value.mcpConfig ?: return
        if (config.servers.none { it.enabled }) {
            _state.update { it.copy(message = "没有启用中的服务器可测试", messageIsError = true) }
            return
        }
        if (config.testing.isNotEmpty()) return
        val projectPath = _state.value.projectPath
        val names = config.servers.filter { it.enabled }.map { it.name }
        viewModelScope.launch {
            _state.update { state ->
                val current = state.mcpConfig ?: return@update state
                state.copy(mcpConfig = current.copy(testing = names.toSet()))
            }
            val result = withContext(Dispatchers.IO) { engine.mcpStatus(projectPath) }
            _state.update { state ->
                val current = state.mcpConfig ?: return@update state
                result.fold(
                    onSuccess = { rows ->
                        val activeRows = rows.filter { it.stateLabel != "disabled" }
                        val connected = activeRows.count { it.connected }
                        state.copy(
                            mcpConfig = current.copy(
                                testing = emptySet(),
                                status = rows.associateBy { it.name },
                            ),
                            message = "测试完成：$connected / ${activeRows.size} 台已连接",
                            messageIsError = connected < activeRows.size,
                        )
                    },
                    onFailure = { error ->
                        state.copy(
                            mcpConfig = current.copy(testing = emptySet()),
                            message = "测试失败：${error.message ?: "未知原因"}",
                            messageIsError = true,
                        )
                    },
                )
            }
            refreshExtensions()
        }
    }

    fun openMcpImport() = _state.update {
        it.copy(
            mcpConfig = it.mcpConfig?.copy(importText = "", importError = null, form = null),
        )
    }

    fun updateMcpImportText(text: String) = _state.update {
        it.copy(mcpConfig = it.mcpConfig?.copy(importText = text, importError = null))
    }

    fun updateMcpImportScope(scope: McpScope) = _state.update {
        it.copy(mcpConfig = it.mcpConfig?.copy(importScope = scope, importError = null))
    }

    fun cancelMcpImport() = _state.update {
        it.copy(mcpConfig = it.mcpConfig?.copy(importText = null, importError = null))
    }

    fun importMcpJson() = runBusy("mcp.import") {
        val mcp = _state.value.mcpConfig ?: return@runBusy
        val text = mcp.importText ?: return@runBusy
        val projectPath = _state.value.projectPath
        val result = McpStore.importJson(projectPath, text, mcp.importScope)
        result.fold(
            onSuccess = { imported ->
                _state.update {
                    it.copy(
                        mcpConfig = McpStore.read(projectPath).copy(
                            query = it.mcpConfig?.query.orEmpty(),
                            status = it.mcpConfig?.status.orEmpty(),
                        ),
                        message = buildString {
                            append("已导入 ${imported.added.size} 个服务器")
                            if (imported.skipped.isNotEmpty()) {
                                append("，${imported.skipped.size} 个同名已跳过")
                            }
                            if (imported.invalid.isNotEmpty()) {
                                append("，${imported.invalid.size} 个不合规未导入")
                            }
                        },
                        messageIsError = imported.added.isEmpty(),
                    )
                }
            },
            onFailure = { error ->
                _state.update {
                    it.copy(
                        mcpConfig = it.mcpConfig?.copy(
                            importError = error.message ?: "无法解析",
                        ),
                    )
                }
            },
        )
        if (result.isSuccess) notifyPiPluginsChanged()
    }

    fun setMcpToolExposure(server: McpServer, toolName: String, exposureOrNull: McpExposure?) {
        val projectPath = _state.value.projectPath
        viewModelScope.launch(Dispatchers.IO) {
            val result = McpStore.setToolExposure(projectPath, server, toolName, exposureOrNull)
            val effective = exposureOrNull ?: server.exposure
            val hasOverride = exposureOrNull != null && exposureOrNull != server.exposure
            val fresh = McpStore.read(projectPath)
            _state.update { state ->
                val config = state.mcpConfig ?: return@update state
                val prevStatus = config.status[server.name]
                val nextStatus = prevStatus?.copy(
                    tools = prevStatus.tools.map { tool ->
                        if (tool.name == toolName) {
                            tool.copy(effectiveExposure = effective, hasOverride = hasOverride)
                        } else {
                            tool
                        }
                    },
                )
                state.copy(
                    mcpConfig = fresh.copy(
                        query = config.query,
                        form = config.form,
                        status = if (nextStatus != null) config.status + (server.name to nextStatus) else config.status,
                    ),
                    message = if (result.isSuccess) "$toolName：已设为 ${effective.shortLabel}"
                    else "保存失败：${result.exceptionOrNull()?.message ?: "未知原因"}",
                    messageIsError = result.isFailure,
                )
            }
            if (result.isSuccess) notifyPiPluginsChanged()
        }
    }

    fun loginMcpServer(server: McpServer) = runBusy("mcp.auth") {
        val projectPath = _state.value.projectPath
        _state.update { it.copy(mcpConfig = it.mcpConfig?.copy(authBusyServer = server.name)) }
        val res = engine.mcpLogin(projectPath, server.name, server.scope)
        val statusRes = if (res.isSuccess) engine.mcpStatus(projectPath) else null
        _state.update { state ->
            val cur = state.mcpConfig ?: return@update state
            val nextStatus = statusRes?.getOrNull()?.associateBy { it.name } ?: cur.status
            state.copy(
                mcpConfig = cur.copy(authBusyServer = null, status = nextStatus),
                message = res.getOrElse { it.message ?: "登录失败" },
                messageIsError = res.isFailure,
            )
        }
        if (res.isSuccess) notifyPiPluginsChanged()
    }

    fun logoutMcpServer(server: McpServer) = runBusy("mcp.auth") {
        val projectPath = _state.value.projectPath
        _state.update { it.copy(mcpConfig = it.mcpConfig?.copy(authBusyServer = server.name)) }
        val res = engine.mcpLogout(projectPath, server.name, server.scope)
        val statusRes = if (res.isSuccess) engine.mcpStatus(projectPath) else null
        _state.update { state ->
            val cur = state.mcpConfig ?: return@update state
            val nextStatus = statusRes?.getOrNull()?.associateBy { it.name } ?: cur.status
            state.copy(
                mcpConfig = cur.copy(authBusyServer = null, status = nextStatus),
                message = res.getOrElse { it.message ?: "退出登录失败" },
                messageIsError = res.isFailure,
            )
        }
        if (res.isSuccess) notifyPiPluginsChanged()
    }

    fun trustProjectForMcp() {
        val path = _state.value.projectPath
        if (path.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val rootfs = com.zhizhu.zhicode.ContainerPaths.rootfsDir()
            val guest = com.zhizhu.zhicode.ContainerPaths.hostToGuest(path)
            PiPluginStore.setProjectTrusted(rootfs, guest, true)
            val fresh = McpStore.read(path)
            _state.update { s ->
                val cur = s.mcpConfig
                s.copy(
                    mcpConfig = fresh.copy(
                        query = cur?.query.orEmpty(),
                        status = cur?.status.orEmpty(),
                    ),
                    message = "已信任当前项目，项目级 .pi/mcp.json 已启用",
                    messageIsError = false,
                )
            }
            notifyPiPluginsChanged()
        }
    }

    /** 把当前生效的 API 配置同步到界面摘要，并让引擎重新读取。 */
    private fun syncActiveProfile() {
        val config = ApiConfigStore.read(getApplication())
        _state.update { s ->
            val scoped = config.profiles.firstOrNull { it.id == s.modelProfileId && !s.debugAppMode }
            val profile = scoped ?: config.profiles.firstOrNull { it.id == config.activeId }
            val selectedModel = if (scoped != null) {
                val current = configuredModelIdOrNull(s.modelLabel)
                current?.takeIf { scoped.effectiveModels().isEmpty() || scoped.resolveModel(it) != null }
            } else {
                null
            }
            s.withActiveModel(profile, selectedModel, keepProfileScope = scoped != null)
        }
        if (!restoringSession) runCatching { engine.configure(engineOverrides()) }
    }

    private fun WorkspaceUiState.withActiveModel(
        profile: ApiProfile?,
        selectedModelId: String? = null,
        selectedEffort: EffortLevel = effort,
        keepProfileScope: Boolean = selectedModelId != null,
    ): WorkspaceUiState {
        val hasKey = when {
            profile == null -> false
            profile.subscription != null -> PiSubscriptionRuntime.signedIn(profile.subscription)
            profile.protocol == com.zhizhu.zhicode.compose.model.ApiProtocol.WORKBUDDY ->
                runCatching { WorkBuddyAccountManager.loadCredential(getApplication(), profile.id) != null }.getOrDefault(false)
            profile.protocol == com.zhizhu.zhicode.compose.model.ApiProtocol.TRAE ->
                runCatching { TraeAccountManager.loadCredential(getApplication(), profile.id) != null }.getOrDefault(false)
            profile.protocol == ApiProtocol.KILO_FREE -> true
            else -> runCatching {
                !ApiSettingsStore(getApplication()).resolveProfile(profile.id, null)?.apiKey.isNullOrBlank()
            }.getOrDefault(false)
        }
        return applyResolvedActiveModel(
            state = this,
            profile = profile,
            selectedModelId = selectedModelId,
            selectedEffort = selectedEffort,
            keepProfileScope = keepProfileScope,
            apiKeyConfigured = hasKey,
        )
    }

    private fun appendInfo(title: String, body: String) {
        _state.update {
            it.copy(transcript = it.transcript + ChatItem(id = nextId("i"), kind = ChatKind.INFO, title = title, body = body))
        }
    }

    /** 把 **Compose 树之外**发生的事件写进对话流。 */
    fun reportExternalEvent(title: String, body: String) = appendInfo(title, body)

    // ---------- 输入器下拉（权限 / 推理）----------

    /* 输入器页脚的权限 / 推理两个 chip 现在是**下拉菜单** */

    private suspend fun restoreRuntimeChoices() = withContext(Dispatchers.IO) {
        val o = readEngineSettings(ApiSettingsStore(getApplication())) ?: return@withContext
        val restoreRoot = o.rootExecutionEnabled == true
        val restoreShizuku = o.shizukuExecutionEnabled == true &&
            ShizukuBridge.state(getApplication()) == ShizukuBridge.GRANTED
        val mode = engineModeToUi(o.permissionMode)
        val effort = engineEffortToUi(o.effort)
        // 搜索后端只按名字回匹配；匹配不上（比如盘上留着旧版本写下的别名）就保持界面原值，
        // 不要拿一个猜出来的值覆盖 —— 那与"设置被冲掉"是同一类伤害。
        val provider = o.webSearchProvider?.let { stored ->
            WebSearchProvider.entries.firstOrNull { it.name.equals(stored, ignoreCase = true) }
        }
        _state.update { s ->
            s.copy(
                permissionMode = mode,
                effort = effort,
                contextWindow = o.contextWindow ?: s.contextWindow,
                projectPath = o.projectDirectory?.takeIf { it.isNotBlank() } ?: s.projectPath,
                settings = s.settings.copy(
                    visionEnabled = o.visionEnabled ?: s.settings.visionEnabled,
                    customSystemPrompt = o.customSystemPrompt ?: s.settings.customSystemPrompt,
                    initPrompt = o.initPrompt ?: s.settings.initPrompt,
                    summaryPrompt = o.summaryPrompt ?: s.settings.summaryPrompt,
                    compactPromptHead = o.compactPromptHead ?: s.settings.compactPromptHead,
                    autoCompact = o.autoCompact ?: s.settings.autoCompact,
                    autoCompactPercent = o.autoCompactPercent ?: s.settings.autoCompactPercent,
                    webSearchEnabled = o.webSearchEnabled ?: s.settings.webSearchEnabled,
                    webSearchProvider = provider ?: s.settings.webSearchProvider,
                    webSearchMaxResults = o.webSearchMaxResults ?: s.settings.webSearchMaxResults,
                    webSearchTimeoutSec = o.webTimeoutSec ?: s.settings.webSearchTimeoutSec,
                    webSearchSearxngUrl = o.webSearchBaseUrl ?: s.settings.webSearchSearxngUrl,
                    rootExecutionEnabled = false,
                    shizukuExecutionEnabled = restoreShizuku,
                    forcedKeepAliveEnabled = o.forcedKeepAliveEnabled ?: s.settings.forcedKeepAliveEnabled,
                    maxConcurrentSubagents = o.maxConcurrentSubagents ?: s.settings.maxConcurrentSubagents,
                ),
                // 设置页若已经开着（正常不会，这一步在启动路径上），草稿也要跟着对齐，
                // 否则页面显示的是旧值、点一下又把它写回去。
                settingsDraft = s.settingsDraft?.let { draft ->
                    draft.copy(
                        permissionMode = mode,
                        effort = effort,
                        contextWindow = o.contextWindow ?: draft.contextWindow,
                        projectPath = o.projectDirectory?.takeIf { p -> p.isNotBlank() } ?: draft.projectPath,
                        customSystemPrompt = o.customSystemPrompt ?: draft.customSystemPrompt,
                        initPrompt = o.initPrompt ?: draft.initPrompt,
                        summaryPrompt = o.summaryPrompt ?: draft.summaryPrompt,
                        compactPromptHead = o.compactPromptHead ?: draft.compactPromptHead,
                        visionEnabled = o.visionEnabled ?: draft.visionEnabled,
                        autoCompact = o.autoCompact ?: draft.autoCompact,
                        autoCompactPercent = o.autoCompactPercent ?: draft.autoCompactPercent,
                        webSearchEnabled = o.webSearchEnabled ?: draft.webSearchEnabled,
                        webSearchProvider = provider ?: draft.webSearchProvider,
                        webSearchMaxResults = o.webSearchMaxResults ?: draft.webSearchMaxResults,
                        webSearchTimeoutSec = o.webTimeoutSec ?: draft.webSearchTimeoutSec,
                        webSearchSearxngUrl = o.webSearchBaseUrl ?: draft.webSearchSearxngUrl,
                        rootExecutionEnabled = false,
                        shizukuExecutionEnabled = restoreShizuku,
                        forcedKeepAliveEnabled = o.forcedKeepAliveEnabled ?: draft.forcedKeepAliveEnabled,
                        maxConcurrentSubagents = o.maxConcurrentSubagents ?: draft.maxConcurrentSubagents,
                    )
                },
            )
        }
        withContext(Dispatchers.Main) {
            if (o.shizukuExecutionEnabled == true && !restoreShizuku) scheduleSettingsPersist(debounce = false)
            if (restoreRoot) checkAndEnableAgentRoot(reportResult = false)
        }
    }

    private fun persistRuntimeChoice(mode: PermissionMode? = null, effort: EffortLevel? = null) {
        if (mode == null && effort == null) return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val store = ApiSettingsStore(getApplication())
                val config = store.load()
                mode?.let { config.permissionMode = it.toEngineMode() }
                effort?.let { config.effort = it.toEngineEffort() }
                store.saveGlobalSettings(config, false)
            }
        }
    }

    fun setPermissionMode(mode: PermissionMode) {
        _state.update { it.copy(permissionMode = mode, message = "权限模式：${mode.label}") }
        persistRuntimeChoice(mode = mode)
        if (engine.hasEngine() && !engine.isBusy()) {
            runCatching { engine.configure(engineOverrides()) }
        }
    }

    fun setEffort(level: EffortLevel) {
        applyEffortSelection(level, closeChoicePicker = false)
    }

    private fun applyEffortSelection(level: EffortLevel, closeChoicePicker: Boolean) {
        val snapshot = _state.value
        val config = ApiConfigStore.read(getApplication())
        val profileId = snapshot.modelProfileId ?: config.activeId
        val profile = config.profiles.firstOrNull { it.id == profileId }
        val updated = _state.updateAndGet { s ->
            val currentModel = configuredModelIdOrNull(s.modelLabel) ?: profile?.model.orEmpty()
            val clamped = clampThinkingLevel(profile?.resolveModel(currentModel), level.toPiLevel()).toUiEffort()
            s.copy(
                choicePicker = if (closeChoicePicker) null else s.choicePicker,
                effort = clamped,
                settingsDraft = s.settingsDraft?.copy(effort = clamped),
                message = "推理强度：${clamped.label}",
            )
        }
        val sessionId = updated.activeSessionId.ifEmpty {
            engine.sessionId()?.takeIf { updated.composerBusy }.orEmpty()
        }
        if (profile != null && sessionId.isNotEmpty()) {
            val modelId = configuredModelIdOrNull(updated.modelLabel) ?: profile.model
            persistSessionModel(sessionId, profile.id, modelId, updated.effort)
        } else if (updated.modelProfileId == null) {
            persistRuntimeChoice(effort = updated.effort)
        }
        if (engine.hasEngine() && !engine.isBusy()) {
            runCatching { engine.configure(engineOverrides()) }
        }
    }

    fun showPermissionPicker() {
        val values = PermissionMode.entries
        _state.update {
            it.copy(
                choicePicker = ChoicePickerState(
                    title = "权限模式",
                    intent = ChoiceIntent.PERMISSION_MODE,
                    options = values.map { mode ->
                        ChoiceOption(
                            label = mode.label,
                            detail = mode.detail,
                            checked = mode == it.permissionMode,
                        )
                    },
                )
            )
        }
    }

    fun showEffortPicker() {
        val values = _state.value.availableEfforts.ifEmpty { EffortLevel.DEFAULT_AVAILABLE }
        _state.update {
            it.copy(
                choicePicker = ChoicePickerState(
                    title = "推理强度",
                    intent = ChoiceIntent.EFFORT,
                    options = values.map { level -> ChoiceOption(level.label, checked = level == it.effort) },
                )
            )
        }
    }

    // ---------- 附加项目文件（浏览器，不是搜索） ----------

    fun openAttachPicker() {
        val root = _state.value.projectPath
        _state.update {
            it.copy(
                attachPickerOpen = true,
                attachBrowser = AttachBrowserState(root = FileRoot.HOME, path = root),
            )
        }
        reloadAttachEntries(root)
    }

    fun closeAttachPicker() = _state.update {
        it.copy(attachPickerOpen = false, attachBrowser = AttachBrowserState())
    }

    fun updateAttachFilter(filter: String) = _state.update {
        it.copy(attachBrowser = it.attachBrowser.copy(filter = filter))
    }

    /** 进入一个目录（面包屑点某一级、或点某一行的目录）。 */
    fun attachNavigateTo(path: String) {
        _state.update {
            it.copy(attachBrowser = it.attachBrowser.copy(path = path, filter = ""))
        }
        reloadAttachEntries(path)
    }

    /** 上一级。 */
    fun attachUp() {
        val browser = _state.value.attachBrowser
        val root = attachRootPath(browser.root)
        if (browser.path == root) return
        val parent = browser.path.substringBeforeLast('/', "")
        if (parent.isEmpty() || parent.length < root.length) {
            attachNavigateTo(root)
            return
        }
        attachNavigateTo(parent)
    }

    /** 切换选择器的根。切过去时回到该根的顶层（同文件面板 `switchFileRoot`）。 */
    fun attachSwitchRoot(root: FileRoot) {
        val path = attachRootPath(root)
        _state.update {
            it.copy(attachBrowser = AttachBrowserState(root = root, path = path))
        }
        reloadAttachEntries(path)
    }

    /** 某个 [FileRoot] 的顶层路径。与文件面板的 `rootPath()` 同一套对应关系。 */
    private fun attachRootPath(root: FileRoot): String = when (root) {
        FileRoot.HOME -> TermuxConstants.TERMUX_HOME_DIR_PATH
        FileRoot.SHARED -> StorageLinks.EXTERNAL_ROOT
    }

    private fun reloadAttachEntries(path: String) {
        viewModelScope.launch {
            val entries = withContext(Dispatchers.IO) { FileBrowser.children(path) }
            // 空态要说清**为什么**空：与文件面板 reloadFiles 同一套判据，
            // 否则权限不足看起来和"这个目录是空的"一模一样。
            val dir = java.io.File(path)
            val note = when {
                entries.isNotEmpty() -> ""
                !dir.isDirectory -> if (dir.exists()) "不是目录：$path" else "目录不存在：$path"
                dir.list() == null -> "无法读取（权限不足）：$path"
                else -> ""
            }
            _state.update { s ->
                if (s.attachBrowser.path != path) return@update s
                s.copy(attachBrowser = s.attachBrowser.copy(entries = entries, note = note))
            }
        }
    }

    fun attachProjectFile(path: String) {
        val draft = currentAttachmentDraft()
        val project = _state.value.projectPath
        viewModelScope.launch {
            val name = File(path).name
            if (!attachPath(path, name, project, draft) && draft === currentAttachmentDraft()) {
                _state.update { it.copy(message = "附加失败：$name 不是文本文件或读不了", messageIsError = true) }
            }
        }
    }

    private suspend fun attachPath(path: String, label: String, project: String, draft: ComposerAttachmentDrafts.Draft): Boolean {
        val (body, size) = withContext(Dispatchers.IO) { FileBrowser.readTextForAttachment(path) to File(path).length() }
        if (body == null || draft.discarded) return false
        val root = project.trimEnd('/')
        val key = if (root.isNotEmpty() && path.startsWith("$root/")) path.removePrefix("$root/") else path
        addTextAttachment(draft, "file", label, key, size, body)
        return true
    }

    internal fun attachDocument(uri: android.net.Uri, draft: ComposerAttachmentDrafts.Draft) {
        if (draft.discarded) return
        viewModelScope.launch {
            val context = getApplication<android.app.Application>()
            val label = withContext(Dispatchers.IO) { documentDisplayName(context, uri) } ?: "文件"
            val body = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)?.use { FileBrowser.readTextForAttachment(it) } }.getOrNull()
            }
            if (draft.discarded) return@launch
            if (body == null) {
                if (draft === currentAttachmentDraft()) {
                    _state.update { it.copy(message = "附加失败：$label 不是文本文件或读不了", messageIsError = true) }
                }
                return@launch
            }
            addTextAttachment(draft, "doc", label, uri.toString(), body.size.toLong(), body)
        }
    }

    private fun addTextAttachment(
        draft: ComposerAttachmentDrafts.Draft,
        prefix: String,
        label: String,
        key: String,
        size: Long,
        body: FileBrowser.TextAttachment,
    ) {
        val attachment = Attachment(
            id = nextId(prefix), label = label, detail = key, isImage = false, textBody = body.text,
            sizeLabel = attachmentSizeLabel(size, body), textTruncated = body.truncated,
        )
        draft.attachments = draft.attachments.filterNot { !it.isImage && it.detail == key } + attachment
        if (draft === currentAttachmentDraft()) _state.update {
            it.copy(attachments = draft.attachments, message = "已附加文件：$label", messageIsError = false)
        }
    }

    /** SAF 文档的显示名。取不到就返回 null，由调用方给个兜底标签。 */
    private fun documentDisplayName(context: android.content.Context, uri: android.net.Uri): String? =
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() }

    private fun attachmentSizeLabel(size: Long, body: FileBrowser.TextAttachment): String =
        if (body.truncated || body.text.length > TEXT_ATTACHMENT_LIMIT) "内容已截断" else FileFormat.size(size)

    /** 打开模型选择面板。 */
    private fun ApiProfile.toPickerTab(): ModelProfileTab = ModelProfileTab(
        id = id,
        name = name,
        protocolLabel = protocol.label,
        modelLabel = model.ifBlank { effectiveModels().firstOrNull()?.id ?: "未设置模型" },
        models = effectiveModels(),
    )

    /** 打开纯供应商切换面板（纯本地读取，不拉取在线模型目录）。 */
    fun showModelPicker() {
        val config = ApiConfigStore.read(getApplication())
        _state.update { s ->
            val activeId = s.modelProfileId ?: config.activeId
            s.copy(
                modelPicker = ModelPickerState(
                    profileName = s.profileName,
                    currentModel = s.modelLabel,
                    query = "",
                    loading = false,
                    status = "",
                    models = emptyList(),
                    profiles = config.profiles.map { it.toPickerTab() },
                    activeProfileId = activeId,
                ),
            )
        }
    }

    fun closeModelPicker() {
        modelCatalogJob?.cancel()
        modelCatalogJob = null
        _state.update { it.copy(modelPicker = null) }
    }

    /** 切换当前会话的供应商。 */
    fun selectModelPickerProfile(profileId: String) {
        if (_state.value.transcriptLoading) return
        val profile = ApiConfigStore.read(getApplication()).profiles.firstOrNull { it.id == profileId } ?: return
        closeModelPicker()
        selectSessionModel(profile, profile.model, _state.value.effort)
        _state.update { it.copy(message = "已切换供应商：${profile.name}", messageIsError = false) }
    }

    /** 打开本地模型与思考强度两级选择菜单（完全本地配置，不发起网络请求）。 */
    fun openModelThinkingPicker() {
        val config = ApiConfigStore.read(getApplication())
        _state.update { s ->
            val active = config.profiles.firstOrNull { it.id == (s.modelProfileId ?: config.activeId) }
            s.copy(
                modelThinkingPicker = ModelThinkingPickerState(
                    providerId = active?.id.orEmpty(),
                    providerName = active?.name ?: s.profileName,
                    models = active?.effectiveModels().orEmpty(),
                    currentModelId = s.modelLabel,
                    currentEffort = s.effort,
                    expandedModel = null,
                ),
            )
        }
    }

    fun closeModelThinkingPicker() {
        _state.update { it.copy(modelThinkingPicker = null) }
    }

    fun enterModelThinkingSubmenu(model: PiModelConfig) {
        _state.update { s ->
            s.copy(modelThinkingPicker = s.modelThinkingPicker?.copy(expandedModel = model))
        }
    }

    fun backToModelThinkingList() {
        _state.update { s ->
            s.copy(modelThinkingPicker = s.modelThinkingPicker?.copy(expandedModel = null))
        }
    }

    fun selectModelAndEffort(modelId: String, effort: EffortLevel) {
        val snapshot = _state.value
        val target = modelId.trim()
        if (target.isEmpty() || snapshot.transcriptLoading) return
        val config = ApiConfigStore.read(getApplication())
        val profileId = snapshot.modelProfileId ?: config.activeId
        val profile = config.profiles.firstOrNull { it.id == profileId } ?: return
        if (profile.resolveModel(target) == null) return
        closeModelThinkingPicker()
        selectSessionModel(profile, target, effort)
        _state.update { it.copy(message = "已切换：$target · ${it.effort.label}", messageIsError = false) }
    }

    private fun selectSessionModel(profile: ApiProfile, modelId: String, effort: EffortLevel) {
        val state = _state.updateAndGet {
            it.withActiveModel(profile, modelId, effort, keepProfileScope = true)
        }
        val sessionId = state.activeSessionId.ifEmpty {
            engine.sessionId()?.takeIf { state.composerBusy }.orEmpty()
        }
        if (sessionId.isNotEmpty()) {
            persistSessionModel(sessionId, profile.id, modelId, state.effort)
        }
        if (!restoringSession && !engine.isBusy()) {
            engine.configureAsync(engineOverrides())
        }
    }

    private fun persistSessionModel(sessionId: String, profileId: String, modelId: String, effort: EffortLevel) {
        val seq = openSessionSeq
        val saved = engine.saveSessionModel(sessionId, profileId, modelId, effort.toEngineEffort())
        sessionModelSave = saved
        viewModelScope.launch {
            saved.await().onFailure { failure ->
                if (sessionModelSave === saved && seq == openSessionSeq) {
                    val detail = failure.cause?.message ?: failure.message ?: "未知原因"
                    _state.update { it.copy(message = "模型配置保存失败：$detail", messageIsError = true) }
                }
            }
        }
    }

    fun showMessageActions(item: ChatItem) {
        val options = when (item.kind) {
            ChatKind.USER -> if (item.quietContext) listOf("复制", "自由复制")
                else listOf("复制", "自由复制", "再次发送", "编辑后发送", "删除")
            ChatKind.ASSISTANT, ChatKind.ERROR ->
                listOf("复制", "自由复制", "重新生成", "删除")
            else -> listOf("复制概要", "自由复制")
        }
        // 与 showSessionActions 同理：动作在**选择器回调**里执行，那时拿到的只有选项文案，
        // 不记住来源就会"复制了别的消息"。
        pendingMessageAction = item
        _state.update {
            it.copy(
                choicePicker = ChoicePickerState(
                    title = "消息操作",
                    intent = ChoiceIntent.MESSAGE_ACTION,
                    // 锚到这条消息自己：列表里只有它的 Box 会认领这份菜单
                    anchorId = item.id,
                    options = options.map { ChoiceOption(it) },
                )
            )
        }
    }

    fun applyToolAction(itemId: String, toolId: String, label: String) {
        val (target, tool) = _state.value.transcript.firstOrNull { it.id == itemId }?.let { item ->
            item.findTool(toolId)?.let { item to it }
        } ?: findItemAndTool(toolId) ?: run {
            _state.update { it.copy(message = "找不到目标工具，操作已取消") }
            return
        }

        if (ToolActions.isToggle(label)) {
            setToolExpanded(target.id, toolId, ToolActions.toggledTo(label))
            return
        }

        when (ToolActions.copySource(label)) {
            ToolActions.CopySource.COMMAND -> copyText(tool.command.ifBlank { tool.summary }, "工具命令")
            ToolActions.CopySource.OUTPUT -> copyText(tool.output, "工具输出")
            ToolActions.CopySource.LIVE_OUTPUT ->
                copyText(tool.output, "工具实时输出")
            ToolActions.CopySource.DIFF -> copyText(tool.diff.ifBlank { tool.output }, "工具 Diff")
            ToolActions.CopySource.INPUT -> copyText(toolActionInput(target, toolId), "工具参数")
            null -> _state.update { it.copy(message = "不支持的操作：$label") }
        }
    }

    /** "复制参数"要复制的东西。 */
    private fun toolActionInput(item: ChatItem, toolId: String): String {
        val tool = item.findTool(toolId) ?: return ""
        return listOfNotNull(
            tool.displayName.takeIf { it.isNotBlank() },
            tool.summary.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
    }

    // ---------- 剪贴板 ----------

    /** 复制一条消息的可见文本。 */
    fun copyMessage(item: ChatItem) {
        copyText(item.copyText(), "ZhiCode 消息")
    }

    /** 一条消息对用户**可见的那份文本**。 */
    private fun ChatItem.copyText(): String = when (kind) {
        ChatKind.ASSISTANT, ChatKind.ERROR -> displayBody().ifBlank { displayThinking() }
        ChatKind.TOOL_GROUP -> tools.joinToString("\n") { tool ->
            listOfNotNull(
                tool.displayName.takeIf { it.isNotBlank() },
                tool.summary.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
        }
        else -> body
    }

    /** 打开「自由复制」抽屉：把这条消息的原文摊开，让用户自己划词取一段。 */
    fun openFreeCopy(item: ChatItem) {
        val text = item.copyText()
        if (text.isBlank()) {
            _state.update { it.copy(message = "这条消息没有可复制的文本", messageIsError = true) }
            return
        }
        val label = when (item.kind) {
            ChatKind.USER -> "你的消息"
            ChatKind.ASSISTANT -> "ZhiCode 回复"
            ChatKind.ERROR -> "错误信息"
            ChatKind.TOOL_GROUP -> "工具调用摘要"
            else -> "消息"
        }
        _state.update { it.copy(copySheet = CopySheetState(title = label, text = text)) }
    }

    fun closeCopySheet() {
        _state.update { it.copy(copySheet = null) }
    }

    /** 抽屉里的「复制全部」：复制的是抽屉里摊开的那一份，不是重新再算一遍。 */
    fun copySheetAll() {
        val sheet = _state.value.copySheet ?: return
        copyText(sheet.text, sheet.title)
        closeCopySheet()
    }

    fun openTurnChangesSheet(members: List<ChatItem>) {
        val summary = summarizeTurnChanges(members) ?: return
        val itemIds = members.map { it.id }
        val itemIdSet = itemIds.toSet()
        val needIds = members.flatMap { it.allTools() }
            .filter { it.completed && !it.failed && needsFullToolDiff(it) }
            .map { it.id }
            .distinct()
        val sessionId = _state.value.activeSessionId
        val shouldLoadFull = needIds.isNotEmpty() && sessionId.isNotEmpty()
        _state.update {
            it.copy(
                turnChangesSheet = TurnChangesSheetState(
                    files = summary.files,
                    totalAdditions = summary.totalAdditions,
                    totalDeletions = summary.totalDeletions,
                    itemIds = itemIds,
                    loadingFullDiff = shouldLoadFull,
                ),
            )
        }
        if (!shouldLoadFull) return
        viewModelScope.launch(Dispatchers.IO) {
            val loaded = buildMap {
                for (toolId in needIds) {
                    val full = SessionStore.readToolDiff(sessionId, toolId)
                    if (full.isNotEmpty()) put(toolId, full)
                }
            }
            _state.update { s ->
                val updatedTranscript = if (loaded.isEmpty()) s.transcript else s.transcript.map { item ->
                    if (item.id !in itemIdSet) item
                    else {
                        var next = item
                        for ((tid, fullDiff) in loaded) {
                            if (next.findTool(tid) != null) {
                                next = updateToolInItem(next, tid) { it.copy(diff = fullDiff) }
                            }
                        }
                        next
                    }
                }
                val currentSheet = s.turnChangesSheet
                val refreshedSheet = if (currentSheet == null || currentSheet.itemIds != itemIds) {
                    currentSheet
                } else {
                    val refreshed = if (loaded.isEmpty()) null else {
                        updatedTranscript.filter { it.id in itemIdSet }.let(::summarizeTurnChanges)
                    }
                    if (refreshed == null) {
                        currentSheet.copy(loadingFullDiff = false)
                    } else {
                        val nextSelected = refreshed.files.firstOrNull { it.path == currentSheet.selectedPath }
                            ?.path ?: refreshed.files.firstOrNull()?.path.orEmpty()
                        currentSheet.copy(
                            files = refreshed.files,
                            totalAdditions = refreshed.totalAdditions,
                            totalDeletions = refreshed.totalDeletions,
                            selectedPath = nextSelected,
                            loadingFullDiff = false,
                        )
                    }
                }
                s.copy(
                    transcript = updatedTranscript,
                    transcriptRevision = if (loaded.isEmpty()) s.transcriptRevision else s.transcriptRevision + 1,
                    turnChangesSheet = refreshedSheet,
                )
            }
        }
    }

    fun selectTurnChangeFile(path: String) {
        _state.update { s ->
            val sheet = s.turnChangesSheet ?: return@update s
            if (sheet.selectedPath == path) s
            else s.copy(turnChangesSheet = sheet.copy(selectedPath = path))
        }
    }

    fun closeTurnChangesSheet() {
        _state.update { it.copy(turnChangesSheet = null) }
    }

    fun copyTurnChangeDiff(diff: String) {
        if (diff.isBlank()) return
        copyText(diff, "改动 Diff")
    }

    /** `/copy`：复制最近一条助手回复。 */
    fun copyLatestAssistantReply() {
        val latest = _state.value.transcript.lastOrNull {
            it.kind == ChatKind.ASSISTANT && it.body.isNotBlank()
        }
        if (latest == null) {
            _state.update { it.copy(message = "还没有可复制的回复", messageIsError = true) }
            return
        }
        copyText(latest.body, "ZhiCode 回复")
    }

    private fun copyText(text: String, label: String) {
        val ok = Clipboard.copy(getApplication(), label, text)
        _state.update {
            it.copy(
                message = when {
                    !ok -> "复制失败：内容为空或剪贴板不可用"
                    // Android 13 起系统自己会弹「已复制」，应用再弹一次就是重复打扰。
                    Clipboard.systemShowsCopyToast() -> ""
                    else -> "已复制到剪贴板"
                },
            )
        }
    }

    fun showSessionActions(session: SessionSummary) {
        // 记住操作对象：动作是在**选择器回调**里执行的，那时只能拿到选项文案，
        // 拿不到是哪条会话 —— 不记住就会出现"删掉了当前会话"这种错删。
        pendingSessionAction = session
        val options = listOf("重命名", "删除会话")
        _state.update {
            it.copy(
                choicePicker = ChoicePickerState(
                    title = session.title,
                    intent = ChoiceIntent.SESSION_ACTION,
                    // 锚到这条会话自己：侧栏只有它的 Box 会认领这份菜单
                    anchorId = session.id,
                    options = options.map { ChoiceOption(it) },
                )
            )
        }
    }

    /** 打开备注编辑：没有选项，只靠自由输入提交，输入框预填当前备注。 */
    private fun editSessionNote(session: SessionSummary) {
        // 二级弹窗也要记得操作对象：SESSION_ACTION 分派时已经把它清空了，
        // 不补回去的话 onSubmitFreeForm 拿到 null，「备注未保存」是必现结果。
        pendingSessionAction = session
        _state.update {
            it.copy(
                choicePicker = ChoicePickerState(
                    title = "会话备注",
                    intent = ChoiceIntent.SESSION_NOTE,
                    options = emptyList(),
                    allowFreeForm = true,
                    freeFormHint = "例如：修好了相册崩溃",
                    initialFreeForm = session.note,
                    submitLabel = "保存",
                ),
            )
        }
    }

    /** 打开重命名：同样只靠自由输入提交，输入框预填当前标题。 */
    private fun editSessionTitle(session: SessionSummary) {
        pendingSessionAction = session
        _state.update {
            it.copy(
                choicePicker = ChoicePickerState(
                    title = "重命名会话",
                    intent = ChoiceIntent.SESSION_RENAME,
                    options = emptyList(),
                    allowFreeForm = true,
                    freeFormHint = "会话名称",
                    initialFreeForm = session.title,
                    freeFormSingleLine = true,
                    submitLabel = "保存",
                ),
            )
        }
    }

    /** 写入备注到存储。空字符串表示清除。 */
    private fun saveSessionNote(session: SessionSummary, note: String) {
        viewModelScope.launch(Dispatchers.IO) {
            // titleOverride 传空串 = 不覆盖标题，只改备注。
            val ok = SessionReader.updateMetadata(session.id, note, "")
            val sessions = SessionReader.listAll()
            _state.update {
                it.copy(
                    sessions = sessions,
                    message = if (ok) {
                        if (note.isEmpty()) "已清除备注" else "备注已保存"
                    } else {
                        "备注保存失败"
                    },
                )
            }
        }
    }

    /** 写入标题覆盖到存储，备注原样保留。 */
    private fun saveSessionTitle(session: SessionSummary, title: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = SessionReader.updateMetadata(session.id, session.note, title)
            val sessions = SessionReader.listAll()
            _state.update {
                it.copy(
                    sessions = sessions,
                    message = if (ok) "标题已更新" else "标题保存失败",
                )
            }
        }
    }

    /** 用户主动关闭当前选择器（「取消」按钮 / 点空白 / 返回键）。 */
    fun closeChoicePicker() {
        if (_state.value.choicePicker?.intent == ChoiceIntent.QUESTION) {
            cancelQuestions()
            return
        }
        pendingSessionAction = null
        _state.update { it.copy(choicePicker = null) }
    }

    fun dismissChoicePicker() {
        // 提问流程的「取消」必须把空答案回执给引擎，否则引擎会一直等
        // （`QuestionGate.ask` 的闩锁要等 30 分钟才超时）。
        if (_state.value.choicePicker?.intent == ChoiceIntent.QUESTION) {
            cancelQuestions()
            return
        }
        val current = _state.value.choicePicker?.intent
        if (current == ChoiceIntent.SESSION_RENAME ||
            current == ChoiceIntent.SESSION_DELETE_CONFIRM ||
            current == ChoiceIntent.MESSAGE_DELETE_CONFIRM
        ) {
            return
        }
        _state.update { it.copy(choicePicker = null) }
    }

    /** 提交选择器里选中的项。 */
    fun onSubmitSelection(indices: List<Int>) {
        val picker = _state.value.choicePicker ?: return
        // 提问流程走自己的分步状态机，答案要按问题原文累积。
        if (picker.intent == ChoiceIntent.QUESTION) {
            val labels = indices.mapNotNull { picker.options.getOrNull(it)?.label }
            val answer: Any? = when {
                labels.isEmpty() -> null
                picker.multiSelect -> JSONArray(labels)
                else -> labels.first()
            }
            advanceQuestion(answer)
            return
        }
        // 单选选择器语义不变：等价于点第一项。
        onChoiceSelected(indices.firstOrNull() ?: -1)
    }

    fun onChoiceSelected(index: Int) {
        val picker = _state.value.choicePicker ?: return
        val option = picker.options.getOrNull(index) ?: return
        when (picker.intent) {
            // 这两条只服务斜杠命令 `/permissions`、`/effort`（见 showPermissionPicker）。
            // 输入器上的入口是下拉菜单，走 setPermissionMode / setEffort，不经过这里。
            ChoiceIntent.PERMISSION_MODE -> {
                val mode = PermissionMode.entries.getOrNull(index)
                if (mode != null) {
                    _state.update {
                        it.copy(choicePicker = null, permissionMode = mode, message = "权限模式：${mode.label}")
                    }
                    // 斜杠命令这条路与输入器下拉是**同一件事**，落盘也不能只做一边
                    persistRuntimeChoice(mode = mode)
                } else _state.update { it.copy(choicePicker = null) }
            }
            ChoiceIntent.EFFORT -> {
                val available = _state.value.availableEfforts.ifEmpty { EffortLevel.DEFAULT_AVAILABLE }
                val level = available.getOrNull(index)
                if (level != null) {
                    applyEffortSelection(level, closeChoicePicker = true)
                } else {
                    _state.update { it.copy(choicePicker = null) }
                }
            }
            // 这里**没有** MODEL：模型面板要异步拉目录并写回配置记录，
            // 用 5 个固定选项的通用选择器表达不了，已换成 ui/dialogs/ModelPickerOverlay。
            ChoiceIntent.MESSAGE_ACTION -> {
                val target = pendingMessageAction
                pendingMessageAction = null
                _state.update { it.copy(choicePicker = null) }
                if (target == null) {
                    // 拿不到来源就不猜：宁可无反应，也不能复制到别的消息。
                    _state.update { it.copy(message = "找不到目标消息，操作已取消") }
                } else when (option.label) {
                    // 「复制概要」而不是「复制」：工具组没有正文，复制的是各工具的
                    "复制概要" -> copyMessage(target)
                    "复制" -> copyMessage(target)
                    // 抽屉里摊开原文，交给自己划词。
                    "自由复制" -> openFreeCopy(target)
                    "再次发送" -> resendMessage(target)
                    "编辑后发送" -> _state.update {
                        it.copy(
                            composerText = target.body,
                            composerTextEpoch = it.composerTextEpoch + 1,
                            editingMessageId = target.id,
                            message = "正在编辑这条消息，发送后改写它",
                        )
                    }
                    "重试上一问", "重新生成" -> retryLastUserPrompt(target)
                    "删除" -> confirmDeleteTranscriptMessage(target)
                    else -> _state.update { it.copy(message = "不支持的操作：${option.label}") }
                }
            }
            // 单个工具的动作**不经过这里**：那一行的 `⋯` 是 Miuix 下拉菜单
            ChoiceIntent.SESSION_ACTION -> {
                val target = pendingSessionAction
                pendingSessionAction = null
                _state.update { it.copy(choicePicker = null) }
                if (target == null) {
                    // 拿不到操作对象就什么都不做。宁可无反应，也不能猜一条会话删掉。
                    _state.update { it.copy(message = "找不到目标会话，操作已取消") }
                } else when (option.label) {
                    "重命名" -> editSessionTitle(target)
                    // ⚠️ 不再直接删：先弹二次确认（用户要求「删除会话也要加个 dialog」）。
                    // 原来这一行是 `deleteSession(target.id)`，误触即不可恢复。
                    "删除会话" -> {
                        confirmDeleteSession(target)
                    }
                    // 「恢复会话」已经不在菜单里（点这一行就会打开）。这一支留着是为了
                    // 兼容**旧的**待办：选择器是异步的，理论上仍可能带着老选项回来。
                    "恢复会话" -> openSession(target)
                    "编辑备注" -> editSessionNote(target)
                    "清除备注" -> saveSessionNote(target, "")
                    else -> _state.update { it.copy(message = "${option.label}（未接线）") }
                }
            }
            ChoiceIntent.SESSION_NOTE -> {
                // 这个分支正常不会走到（备注靠自由输入提交），留作兜底。
                _state.update { it.copy(choicePicker = null) }
            }
            ChoiceIntent.SESSION_RENAME -> {
                // 同上：重命名也只靠自由输入提交，这里只是穷尽性兜底。
                _state.update { it.copy(choicePicker = null) }
            }
            // 删除确认的同理兜底：真正的执行在 `onSubmit`（选中第二层唯一的选项）。
            // 保留这个分支是因为 `when` 必须穷尽，且将来若改成按钮式确认会用到。
            ChoiceIntent.SESSION_DELETE_CONFIRM -> {
                val target = pendingSessionAction
                pendingSessionAction = null
                _state.update { it.copy(choicePicker = null) }
                if (target != null) doDeleteSession(target.id)
            }
            ChoiceIntent.QUESTION -> {
                // 提问流程正常走 onSubmitSelection / dismissChoicePicker；
                // 单选回调真落到这里时按「跳过本步」处理，不要静默什么都不做。
                advanceQuestion(null)
            }
            /* 删除某条历史消息的确认。 */
            ChoiceIntent.MESSAGE_DELETE_CONFIRM -> {
                val targetId = picker.anchorId
                _state.update { it.copy(choicePicker = null) }
                val target = _state.value.transcript.firstOrNull { it.id == targetId }
                if (target == null) {
                    _state.update { it.copy(message = "这条消息已经不在对话里了") }
                } else {
                    deleteTranscriptMessage(target)
                }
            }
            // 通用选择器：没有任何附加语义，选中只意味着"用户做了选择"。
            ChoiceIntent.RUNTIME_REINSTALL_CONFIRM -> {
                _state.update { it.copy(choicePicker = null, environmentOpen = true) }
                beginRuntimeInstall()
            }
            ChoiceIntent.GENERIC -> _state.update {
                it.copy(choicePicker = null, message = "已选择：${option.label}")
            }
            // 计划模式下的「目标澄清」：用户选定的目标本身就是一条提示词。
            // 计划正文由引擎产出（不再由界面拼），所以这里只是把它发出去。
            ChoiceIntent.PLAN_GOAL -> {
                val goal = if (option.detail.isNotEmpty()) "${option.label} —— ${option.detail}" else option.label
                _state.update { it.copy(choicePicker = null, composerText = goal, composerTextEpoch = it.composerTextEpoch + 1) }
                send()
            }
        }
    }

    /** 选择窗口里的「其他回答…」提交：不走选项，直接把这段自由文本当作输入。 */
    fun onSubmitFreeForm(text: String) {
        val trimmed = text.trim()
        val picker = _state.value.choicePicker
        if (picker == null) return
        // 备注可以提交空字符串（= 清除），所以不能和"空输入就关闭"混在一起；
        // 重命名反过来：空标题无效，直接提示而不是当作"恢复原名"。
        if (picker.intent == ChoiceIntent.SESSION_NOTE || picker.intent == ChoiceIntent.SESSION_RENAME) {
            val rename = picker.intent == ChoiceIntent.SESSION_RENAME
            val target = pendingSessionAction
            pendingSessionAction = null
            _state.update { it.copy(choicePicker = null) }
            when {
                target == null ->
                    _state.update { it.copy(message = if (rename) "找不到目标会话，标题未保存" else "找不到目标会话，备注未保存") }
                rename && trimmed.isEmpty() ->
                    _state.update { it.copy(message = "标题不能为空") }
                rename -> saveSessionTitle(target, trimmed)
                else -> saveSessionNote(target, trimmed)
            }
            return
        }
        if (picker.intent == ChoiceIntent.QUESTION) {
            if (trimmed.isEmpty()) cancelQuestions() else advanceQuestion(trimmed)
            return
        }
        if (trimmed.isEmpty()) {
            dismissChoicePicker()
            return
        }
        if (picker.intent == ChoiceIntent.PLAN_GOAL) {
            _state.update { it.copy(choicePicker = null, composerText = trimmed, composerTextEpoch = it.composerTextEpoch + 1) }
            send()
            return
        }
        _state.update {
            it.copy(
                choicePicker = null,
                composerText = trimmed,
                composerTextEpoch = it.composerTextEpoch + 1,
                slashQuery = null,
                slashMatches = emptyList(),
                message = null,
            )
        }
    }

    // ---------- 会话 ----------

    /** 新建会话。 */
    fun newSession() {
        agentLiveActivity.closeRun()
        openSessionSeq++
        restoringSession = false
        composerQueue.clear()
        activeComposerMessage = null
        if (_state.value.editingMessageId != null) clearAttachments()
        pendingQuestions = null
        engine.resetConversation()
        discardStreamingAssistant()
        turnSessionId = null
        clearTurnStreamingState()
        pendingPermissionId = null
        // 换了会话，上一轮的停止流程不再属于任何东西：留着它会让新会话
        // 一打开就显示"正在停止"，而且看门狗还会去问一个已经作废的回合。
        resetStopTracking()
        val defaultProfile = ApiConfigStore.activeProfile(getApplication())
        val defaultEffort = engineEffortToUi(readEngineSettings(ApiSettingsStore(getApplication()))?.effort)
        _state.update {
            it.clearSessionInteractions().withActiveModel(defaultProfile, selectedEffort = defaultEffort).copy(
                // 占位条目的 id 用空串而不是伪造 id：它不是真实文件，
                // 若被当成路径去打开会失败，空串能让"打不开"这件事显式化。
                activeSessionId = "",
                attachments = attachmentDrafts.forSession("").attachments,
                stopping = false,
                transcript = emptyList(),
                subagents = emptyMap(),
                subagentOpenRun = null,
                subagentView = null,
                transcriptLoading = false,
                transcriptHasOlder = false,
                transcriptOldestSeq = -1L,
                transcriptLoadingOlder = false,
                transcriptPrependRevision = 0,
                transcriptHasNewer = false,
                transcriptJumpRevision = 0,
                tasks = emptyList(),
                contextTokens = 0,
                contextStats = ContextStats(),
                composerBusy = false,
                workingStatus = null,
                tab = WorkspaceTab.CHAT,
                sidebarOpen = false,
                modelPicker = null,
                modelThinkingPicker = null,
                message = "已开始新会话，第一条消息会创建会话记录",
            )
        }
        if (!restoringSession && !engine.isBusy()) {
            engine.configureAsync(engineOverrides())
        }
    }

    /** 打开一条历史会话。 */
    fun openSession(session: SessionSummary) {
        viewModelScope.launch { restoreSession(session) }
    }

    internal fun setAgentActivityForeground(visible: Boolean) {
        agentLiveActivity.setForeground(visible)
    }

    internal fun openAgentActivity(runId: String?, sessionId: String?) {
        if ((runId != null && agentLiveActivity.owns(runId)) ||
            (!sessionId.isNullOrBlank() && _state.value.activeSessionId == sessionId)
        ) {
            revealAgentConversation()
            return
        }
        if (sessionId.isNullOrBlank()) return
        viewModelScope.launch {
            initialSessionJob?.join()
            val active = _state.value.activeSessionId
            if (active == sessionId || (active.isEmpty() && engine.sessionId() == sessionId)) {
                revealAgentConversation()
            } else if (!engine.isBusy() && !_state.value.composerBusy) {
                val session = withContext(Dispatchers.IO) { SessionReader.listAll().firstOrNull { it.id == sessionId } }
                if (session != null && !engine.isBusy() && !_state.value.composerBusy) {
                    revealAgentConversation()
                    restoreSession(session)
                }
            }
        }
    }

    private fun revealAgentConversation() {
        flushSettings()
        _state.update { it.revealAgentConversation() }
    }

    private suspend fun restoreSession(session: SessionSummary) {
        if (session.id.isEmpty()) {
            _state.update { it.copy(message = "会话标识为空，无法打开", messageIsError = true) }
            refreshSessions()
            return
        }
        // 切会话必须先把引擎这一轮停掉：否则旧会话的回调还会继续往新的
        // transcript 里写（引擎的 cancel 会连带取消三个门控）。
        agentLiveActivity.closeRun()
        engine.cancel()
        composerQueue.clear()
        activeComposerMessage = null
        if (_state.value.editingMessageId != null) clearAttachments()
        pendingQuestions = null
        discardStreamingAssistant()
        clearTurnStreamingState()
        pendingPermissionId = null
        // 见 newSession()：换会话时停止流程一并作废。
        resetStopTracking()
        val seq = ++openSessionSeq
        restoringSession = true

        val targetPath = session.projectPath.takeIf { it.isNotBlank() }?.let { canonicalWorkspacePath(it) }
        val switchingProject = targetPath != null && targetPath != canonicalWorkspacePath(_state.value.projectPath)
        if (switchingProject && targetPath != null) {
            switchProjectPathInternal(targetPath)
        }

        _state.update {
            it.clearSessionInteractions().copy(
                sidebarOpen = false,
                tab = WorkspaceTab.CHAT,
                workingStatus = null,
                transcriptLoading = true,
                transcript = emptyList(),
                subagents = emptyMap(),
                subagentOpenRun = null,
                subagentView = null,
                contextTokens = 0,
                contextStats = ContextStats(),
                transcriptHasOlder = false,
                transcriptHasNewer = false,
                transcriptLoadingOlder = false,
                modelPicker = null,
                modelThinkingPicker = null,
            )
        }
        supervisorScope {
            val startedAt = android.os.SystemClock.elapsedRealtime()
            val pageDeferred = async(Dispatchers.IO) { runCatching { SessionReader.openPage(session.id) } }
            val modelDeferred = async(Dispatchers.IO) {
                sessionModelSave?.join()
                val binding = SessionStore.loadProfileBinding(session.id)
                val history = engine.sessionHistory(session.id)
                val config = ApiConfigStore.read(getApplication())
                val usedKeys = HashSet<String>()
                val historyProfile = config.profiles.withIndex().firstOrNull { (index, profile) ->
                    val key = PiConfigSync.allocateUniqueKey(profile.providerKey.ifBlank { profile.name }, "provider-${index + 1}", usedKeys)
                    key == history.providerId
                }?.value
                val boundProfile = config.profiles.firstOrNull { it.id == binding?.profileId }
                val savedChoice = boundProfile != null && !binding?.effort.isNullOrBlank()
                val profile = if (savedChoice) boundProfile else historyProfile ?: boundProfile
                val model = when {
                    savedChoice -> binding?.model
                    historyProfile != null -> history.modelId
                    else -> binding?.model
                }?.takeIf { it.isNotBlank() }
                val effort = binding?.effort?.takeIf { savedChoice }
                    ?: history.thinkingLevel.takeIf { historyProfile != null && it.isNotBlank() }
                    ?: readEngineSettings(ApiSettingsStore(getApplication()))?.effort
                val fallback = config.profiles.firstOrNull { it.id == config.activeId }
                val modelState = _state.value.withActiveModel(
                    profile = profile ?: fallback,
                    selectedModelId = model.takeIf { profile != null },
                    selectedEffort = engineEffortToUi(effort),
                    keepProfileScope = profile != null,
                )
                modelState to history
            }
            val page = pageDeferred.await().getOrElse { error ->
                modelDeferred.cancel()
                showSessionLoadFailure(seq, error)
                return@supervisorScope
            }
            ZhiMemory.log(
                "openPage session=" + session.id +
                    " n=" + page.items.size +
                    " hasOlder=" + page.hasMore +
                    " ms=" + (android.os.SystemClock.elapsedRealtime() - startedAt),
            )
            val (modelState, history) = runCatching { modelDeferred.await() }.getOrElse { error ->
                showSessionLoadFailure(seq, error)
                return@supervisorScope
            }
            val fastTokens = history.contextTokens
            if (seq != openSessionSeq) return@supervisorScope
            // SQLite 本地分页先到先展示，不阻塞用户阅读历史对话等待 PRoot / Pi 冷启动握手。
            _state.update {
                it.copy(
                    activeSessionId = session.id,
                    attachments = attachmentDrafts.forSession(session.id).attachments,
                    profileName = modelState.profileName,
                    modelProfileId = modelState.modelProfileId,
                    modelLabel = modelState.modelLabel,
                    apiKeyConfigured = modelState.apiKeyConfigured,
                    effort = modelState.effort,
                    availableEfforts = modelState.availableEfforts,
                    contextWindow = modelState.contextWindow,
                    settingsDraft = it.settingsDraft?.copy(
                        profileName = modelState.profileName,
                        modelLabel = modelState.modelLabel,
                        effort = modelState.effort,
                        availableEfforts = modelState.availableEfforts,
                        contextWindow = modelState.contextWindow,
                    ),
                    transcript = page.items,
                    subagents = page.subagents,
                    transcriptHasOlder = page.hasMore,
                    transcriptOldestSeq = page.oldestSeq,
                    transcriptLoadingOlder = false,
                    transcriptPrependRevision = 0,
                    transcriptHasNewer = false,
                    transcriptJumpRevision = 0,
                    tasks = page.tasks,
                    contextTokens = fastTokens,
                    contextStats = history.contextStats,
                    stopping = false,
                    composerBusy = false,
                    workingStatus = null,
                    transcriptLoading = false,
                )
            }
            // 会话内容已上屏，揭幕不必再等 Pi 握手，动画期间握手在后台继续。
            _startup.compareAndSet(StartupPhase.Loading, StartupPhase.Ready)
            val resumed = runCatching {
                engine.resumeConversation(session.id, engineOverrides(), history).await().getOrThrow()
            }
            if (seq != openSessionSeq) return@supervisorScope
            val footprint = engine.memoryFootprint()
            ZhiMemory.log(
                "resumeConversation session=" + session.id +
                    " engineMsgs=" + footprint.first +
                    " historyChars=" + ZhiMemory.size(footprint.second) +
                    " ms=" + (android.os.SystemClock.elapsedRealtime() - startedAt),
            )
            val measuredTokens = engine.estimateContextTokens()
            val finalTokens = if (measuredTokens > 0) measuredTokens else fastTokens
            val liveStats = engine.contextStats()
            val finalStats = if (resumed.isFailure) history.contextStats else liveStats
            _state.update {
                it.copy(
                    restoringSession = false,
                    sessionRestoreFailed = resumed.isFailure,
                    contextTokens = finalTokens,
                    contextStats = finalStats,
                    messageIsError = resumed.isFailure,
                    message = resumed.exceptionOrNull()?.let { error ->
                        "会话历史已显示，但引擎恢复失败：" + (error.message ?: "未知原因")
                    },
                )
            }
        }
    }

    private fun showSessionLoadFailure(seq: Long, error: Throwable) {
        if (seq != openSessionSeq) return
        _state.update {
            it.copy(
                restoringSession = false,
                sessionRestoreFailed = true,
                transcriptLoading = false,
                workingStatus = null,
                message = "会话载入失败：" + (error.message ?: "未知原因"),
                messageIsError = true,
            )
        }
    }

    /** 往前补一页更早的历史（列表滚到顶时调用）。 */
    fun loadOlderTranscript() {
        val snapshot = _state.value
        val sessionId = snapshot.activeSessionId
        if (sessionId.isEmpty() || snapshot.transcriptLoadingOlder || !snapshot.transcriptHasOlder) return
        val before = snapshot.transcriptOldestSeq
        if (before <= 0L) {
            _state.update { it.copy(transcriptHasOlder = false) }
            return
        }
        _state.update { it.copy(transcriptLoadingOlder = true) }
        viewModelScope.launch(Dispatchers.IO) {
            val page = SessionReader.olderPage(sessionId, before)
            _state.update { current ->
                // 读的过程中可能已经切走会话（或者又删了它）：那就把这一页丢掉，
                // 绝不能把上一个会话的历史接到新会话头上。
                if (current.activeSessionId != sessionId) {
                    current.copy(transcriptLoadingOlder = false)
                } else if (page == null || page.items.isEmpty()) {
                    current.copy(transcriptLoadingOlder = false, transcriptHasOlder = false)
                } else {
                    val merged = SessionReader.merge(page.items, current.transcript)
                    // 补页之后**必须**从尾部淘汰（见 trimResidentTail 的说明）：
                    // 只加不减的话，用户往上翻完整条会话就等于把整条会话又装回内存。
                    val kept = trimResidentTail(merged, current)
                    ZhiMemory.log(
                        "olderPage n=" + page.items.size +
                            " held=" + kept.items.size +
                            " trimmed=" + kept.trimmed +
                            " hasOlder=" + page.hasMore,
                    )
                    current.copy(
                        transcript = kept.items,
                        transcriptHasNewer = current.transcriptHasNewer || kept.trimmed,
                        transcriptHasOlder = page.hasMore,
                        transcriptOldestSeq = page.oldestSeq,
                        transcriptLoadingOlder = false,
                        // 让列表知道这次变长是**往前补**的（见 UiModels 里的说明）。
                        transcriptPrependRevision = current.transcriptPrependRevision + 1,
                        // 前插了几条：列表据此把视口还原到原来那条，做到"不动"。
                        transcriptPrependCount = page.items.size,
                    )
                }
            }
        }
    }

    /** 回到最新：用**最新一页**替换常驻窗口，并把列表落到底。 */
    fun jumpToLatest() {
        val sessionId = _state.value.activeSessionId
        if (sessionId.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val page = SessionReader.openPage(sessionId)
            ZhiMemory.log("jumpToLatest session=" + sessionId + " n=" + page.items.size)
            _state.update { current ->
                if (current.activeSessionId != sessionId) current
                else current.copy(
                    transcript = page.items + current.transcript.filterNot { it.id.startsWith("session-") },
                    transcriptHasOlder = page.hasMore,
                    transcriptHasNewer = false,
                    transcriptOldestSeq = page.oldestSeq,
                    transcriptLoadingOlder = false,
                    // 计一次"往前补"，让列表**不要**为这次替换吸底 
                    transcriptPrependRevision = current.transcriptPrependRevision + 1,
                    transcriptJumpRevision = current.transcriptJumpRevision + 1,
                    tasks = page.tasks,
                )
            }
        }
    }

    /** [trimResidentTail] 的结果。 */
    private class Trimmed(val items: List<ChatItem>, val trimmed: Boolean)

    /** 常驻条数的上限。 */
    private val maxResidentItems = 600

    private fun trimResidentTail(items: List<ChatItem>, state: WorkspaceUiState): Trimmed {
        if (items.size <= maxResidentItems) return Trimmed(items, false)
        val busy = state.workingStatus != null || state.composerBusy ||
            state.permissionRequest != null || state.planApproval != null ||
            state.choicePicker != null || pendingPermissionId != null
        if (busy) return Trimmed(items, false)
        return Trimmed(ArrayList(items.subList(0, maxResidentItems)), true)
    }

    /** 弹出「删除会话」的**二次确认**。 */
    private fun confirmDeleteSession(session: SessionSummary) {
        pendingSessionAction = session
        _state.update {
            it.copy(
                choicePicker = ChoicePickerState(
                    title = "删除会话",
                    intent = ChoiceIntent.SESSION_DELETE_CONFIRM,
                    prompt = "「${session.title}」会被永久删除，包含 ${session.messageCount} 条消息。" +
                        "这个操作无法撤销。",
                    options = listOf(ChoiceOption("确认删除")),
                ),
            )
        }
    }

    private fun doDeleteSession(id: String) = deleteSession(id)

    /** 删除会话。 */
    fun deleteSession(id: String) {
        if (id.isEmpty()) {
            attachmentDrafts.discard("").forEach { attachmentPayloads.remove(it.id) }
            if (_state.value.activeSessionId.isEmpty()) composerTextState.clear()
            _state.update {
                it.copy(
                    activeSessionId = "",
                    attachments = emptyList(),
                    transcript = emptyList(),
                    subagents = emptyMap(),
                    subagentOpenRun = null,
                    subagentView = null,
                    transcriptHasOlder = false,
                    transcriptOldestSeq = -1L,
                    transcriptLoadingOlder = false,
                    transcriptPrependRevision = 0,
                    transcriptHasNewer = false,
                    transcriptJumpRevision = 0,
                    tasks = emptyList(),
                    message = "会话已清空",
                )
            }
            return
        }
        viewModelScope.launch {
            val removed = withContext(Dispatchers.IO) { SessionReader.delete(id) }
            if (!removed) {
                _state.update { it.copy(message = "删除失败：会话可能已被移除", messageIsError = true) }
                return@launch
            }
            val sessions = withContext(Dispatchers.IO) { SessionReader.listAll() }
            val wasActive = _state.value.activeSessionId == id
            if (wasActive) composerTextState.clear()
            composerTextState.dropDraft(id)
            attachmentDrafts.discard(id).forEach { attachmentPayloads.remove(it.id) }
            if (wasActive) {
                agentLiveActivity.closeRun()
                engine.resetConversation()
                discardStreamingAssistant()
            }
            val next = sessions.firstOrNull()
            _state.update {
                it.copy(
                    sessions = sessions,
                    activeSessionId = if (wasActive) "" else it.activeSessionId,
                    attachments = if (wasActive) attachmentDrafts.forSession("").attachments else it.attachments,
                    transcript = if (wasActive) emptyList() else it.transcript,
                    subagents = if (wasActive) emptyMap() else it.subagents,
                    transcriptHasOlder = if (wasActive) false else it.transcriptHasOlder,
                    transcriptOldestSeq = if (wasActive) -1L else it.transcriptOldestSeq,
                    transcriptLoadingOlder = if (wasActive) false else it.transcriptLoadingOlder,
                    transcriptPrependRevision = if (wasActive) 0 else it.transcriptPrependRevision,
                    transcriptHasNewer = if (wasActive) false else it.transcriptHasNewer,
                    transcriptJumpRevision = if (wasActive) 0 else it.transcriptJumpRevision,
                    tasks = if (wasActive) emptyList() else it.tasks,
                    contextTokens = if (wasActive) 0 else it.contextTokens,
                    contextStats = if (wasActive) ContextStats() else it.contextStats,
                    message = "会话已删除",
                    messageIsError = false,
                )
            }
            // 删除后仍留历史时，顺手把最近一条打开，避免出现"删完一片空白"。
            if (wasActive && next != null) openSession(next)
        }
    }

    private fun switchProjectPathInternal(cleanPath: String) {
        val baseDraft = _state.value.settingsDraft ?: SettingsDraft.from(_state.value)
        applySettingsDraft(baseDraft.copy(projectPath = cleanPath))
        workspaceStore.saveLastActivePath(cleanPath)
        if (!restoringSession) runCatching { engine.configure(engineOverrides()) }
    }

    /** 在侧栏会话管理中切换项目目录并确保其已注册为一个工作区。 */
    fun updateProjectDirectory(rawPath: String) {
        val clean = canonicalWorkspacePath(rawPath)
        if (clean.isEmpty()) return
        addWorkspace(clean, WorkspacePaths.nameOf(clean), switchToIt = true)
    }

    /** 添加并持久化一个工作区目录。 */
    fun addWorkspace(rawPath: String, customLabel: String = "", switchToIt: Boolean = true) {
        val clean = canonicalWorkspacePath(rawPath)
        if (clean.isEmpty()) return
        if (!runCatching { WorkspacePaths.ensure(clean) }.getOrDefault(false)) {
            _state.update { it.copy(message = "无法打开或创建工作区目录：$clean", messageIsError = true) }
            return
        }
        val defaultPath = canonicalWorkspacePath(WorkspacePaths.defaultProject())
        val label = customLabel.trim().ifEmpty {
            if (clean == defaultPath) "默认工作区" else WorkspacePaths.nameOf(clean)
        }
        val current = _state.value.workspaces
        val exists = current.any { canonicalWorkspacePath(it.path) == clean }
        val updated = if (exists) {
            current.map {
                if (canonicalWorkspacePath(it.path) == clean) it.copy(expanded = true, label = if (customLabel.isNotBlank()) label else it.label)
                else it
            }
        } else {
            val fresh = WorkspaceEntry(
                id = clean,
                path = clean,
                label = label,
                isDefault = clean == defaultPath,
                expanded = true,
                createdAt = System.currentTimeMillis(),
            )
            listOf(fresh) + current
        }
        workspaceStore.saveWorkspaces(updated)
        _state.update { it.copy(workspaces = updated) }
        if (switchToIt) {
            switchProjectPathInternal(clean)
            _state.update { it.copy(message = "已切换工作区：$label", messageIsError = false) }
        }
        refreshSessions()
    }

    fun renameWorkspace(path: String, newLabel: String) {
        val clean = canonicalWorkspacePath(path)
        val trimmed = newLabel.trim()
        if (trimmed.isEmpty()) return
        val updated = _state.value.workspaces.map {
            if (canonicalWorkspacePath(it.path) == clean && !it.isDefault) it.copy(label = trimmed) else it
        }
        workspaceStore.saveWorkspaces(updated)
        _state.update { it.copy(workspaces = updated, message = "已重命名工作区：$trimmed", messageIsError = false) }
    }

    fun removeWorkspace(path: String) {
        val clean = canonicalWorkspacePath(path)
        val updated = _state.value.workspaces.filterNot {
            canonicalWorkspacePath(it.path) == clean && !it.isDefault
        }
        workspaceStore.saveWorkspaces(updated)
        val defaultPath = canonicalWorkspacePath(WorkspacePaths.defaultProject())
        if (canonicalWorkspacePath(_state.value.projectPath) == clean) {
            switchProjectPathInternal(defaultPath)
        }
        _state.update { it.copy(workspaces = updated, message = "已从侧栏移除工作区", messageIsError = false) }
    }

    fun toggleWorkspaceExpanded(path: String) {
        val clean = canonicalWorkspacePath(path)
        val current = _state.value.workspaces
        val hasEntry = current.any { canonicalWorkspacePath(it.path) == clean }
        val updated = if (hasEntry) {
            current.map {
                if (canonicalWorkspacePath(it.path) == clean) it.copy(expanded = !it.expanded) else it
            }
        } else {
            current + WorkspaceEntry(
                id = clean,
                path = clean,
                label = WorkspacePaths.nameOf(clean),
                expanded = false,
            )
        }
        workspaceStore.saveWorkspaces(updated)
        _state.update { it.copy(workspaces = updated) }
    }

    fun setAllWorkspacesExpanded(expanded: Boolean) {
        val updated = _state.value.workspaces.map { it.copy(expanded = expanded) }
        workspaceStore.saveWorkspaces(updated)
        _state.update { it.copy(workspaces = updated) }
    }

    fun setSidebarOrderBy(orderBy: SidebarOrderBy) {
        workspaceStore.saveOrderBy(orderBy)
        _state.update { it.copy(sidebarOrderBy = orderBy) }
    }

    /** 在指定工作区目录内直接开始新会话。 */
    fun newSessionInWorkspace(workspacePath: String) {
        val clean = canonicalWorkspacePath(workspacePath)
        if (clean.isNotEmpty() && clean != canonicalWorkspacePath(_state.value.projectPath)) {
            switchProjectPathInternal(clean)
        }
        newSession()
    }

    /** 从磁盘重新读取全量会话列表（跨所有工作区）。 */
    fun refreshSessions() {
        viewModelScope.launch(Dispatchers.IO) {
            val sessions = SessionReader.listAll()
            _state.update { state -> state.copy(sessions = sessions) }
        }
    }



    fun openSidebar() {
        // 每次拉开侧栏都重读一次会话列表：新会话是在**第一轮消息之后**才落库的，
        // 不刷新的话"刚聊完的会话"在侧栏里看不到。
        refreshSessions()
        maybeRunStorageMaintenance()
        _state.update { it.copy(sidebarOpen = true) }
    }

    /** 手动维护入口（设置/调试页用）。 */
    fun maintainStorage() {
        viewModelScope.launch(Dispatchers.IO) {
            val result = SessionReader.maintain()
            _state.update { it.copy(message = result, messageIsError = result.startsWith("维护失败")) }
        }
    }

    /** 读取真实的存储占用报告（设置/调试页用）。 */
    fun storageReport() {
        viewModelScope.launch(Dispatchers.IO) {
            val report = SessionReader.storageReport()
            _state.update { it.copy(message = report, messageIsError = report.startsWith("存储信息读不出来")) }
        }
    }

    /** 把当前会话导出到系统文件选择器交给的 Uri。 */
    fun exportSessionTo(uri: Uri) {
        val sessionId = _state.value.activeSessionId
        if (sessionId.isEmpty()) {
            _state.update { it.copy(message = "没有打开的会话", messageIsError = true) }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val result = runCatching {
                withTemporarySessionArchive(cacheDir()) { temp ->
                    SessionStore.exportSession(sessionId, temp)
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { output ->
                        temp.inputStream().use { input -> input.copyTo(output) }
                    } ?: error("无法打开目标文件")
                }
                "会话已导出"
            }.getOrElse { "导出失败：" + (it.message ?: "未知原因") }
            _state.update { it.copy(message = result, messageIsError = result.startsWith("导出失败")) }
        }
    }

    /** 从系统文件选择器得到的 Uri 导入一条新会话。 */
    fun importSessionFrom(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = runCatching {
                val id = withTemporarySessionArchive(cacheDir()) { temp ->
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
                        temp.outputStream().use { output -> input.copyTo(output) }
                    } ?: error("无法读取归档")
                    SessionStore.importSession(temp)
                }
                refreshSessions()
                "已导入会话：" + id.take(8)
            }.getOrElse { "导入失败：" + (it.message ?: "未知原因") }
            _state.update { it.copy(message = result, messageIsError = result.startsWith("导入失败")) }
        }
    }

    private fun cacheDir(): File = getApplication<Application>().cacheDir
    fun closeSidebar() = _state.update { it.copy(sidebarOpen = false) }

    private fun hideSidebarForNavigation() {
        _state.update { it.copy(sidebarOpen = false) }
    }


    // ---------- 工作区 ----------

    /** 新 Activity 从启动器打开时回到对话页。 */
    fun resetTabForLaunch() {
        _state.update {
            it.copy(
                tab = WorkspaceTab.CHAT,
                fileSelection = emptySet(),
                fileSelectionMode = false,
            )
        }
    }

    fun selectTab(tab: WorkspaceTab) {
        _state.update {
            it.copy(
                tab = tab,
                fileSelection = if (tab == WorkspaceTab.FILES) it.fileSelection else emptySet(),
                fileSelectionMode = if (tab == WorkspaceTab.FILES) it.fileSelectionMode else false,
            )
        }
    }

    fun cycleThemeMode() {
        var next = ThemeMode.SYSTEM
        _state.update {
            next = when (it.themeMode) {
                ThemeMode.SYSTEM -> ThemeMode.LIGHT
                ThemeMode.LIGHT -> ThemeMode.DARK
                ThemeMode.DARK -> ThemeMode.SYSTEM
            }
            // 三个字段一起写：`themeSettings` 是真源，`themeMode` 是它的缓存
            it.copy(
                themeMode = next,
                themeSettings = it.themeSettings.copy(mode = next),
                settingsDraft = it.settingsDraft?.copy(themeMode = next),
                message = "主题：${next.label}",
            )
        }
        persistTheme(next)
    }

    fun updateThemeSettings(transform: (com.zhizhu.zhicode.compose.data.ThemeSettings) ->
        com.zhizhu.zhicode.compose.data.ThemeSettings) {
        _state.update { s ->
            val next = transform(s.themeSettings)
            s.copy(
                themeMode = next.mode,
                themeSettings = next,
                settingsDraft = s.settingsDraft?.copy(themeMode = next.mode),
            )
        }
        // 登记"有一笔主题改动还没落盘"。
        scheduleThemePersist()
    }

    /** 安排一次主题落盘（与 [scheduleSettingsPersist] 同一套去抖语义，但走主题自己的 */
    private fun scheduleThemePersist() {
        settingsPersistJob?.cancel()
        settingsPersistJob = viewModelScope.launch {
            delay(SettingsPersistDebounceMs)
            persistThemeSettings()
            settingsPersistJob = null
        }
    }

    /** 立刻把主题设置写盘（切主题、关设置页时用）。 */
    fun persistThemeSettings() {
        val settings = _state.value.themeSettings
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { ThemeStore.write(getApplication(), settings) }
        }
    }

    // ---------- 内置 Termux 运行环境 ----------

    private fun bootstrapVersionSection(): String {
        val installed = runCatching { installer.installedVersion() }.getOrNull()
        val bundled = runCatching { installer.bundledVersion() }.getOrNull() ?: return ""
        val same = runCatching { installer.isUpToDate() }.getOrDefault(false)
        return buildString {
            append("\n\n## 内置环境版本\n")
            append("- 已装：").append(installed ?: "（无标记文件，视为未初始化）").append('\n')
            append("- 内置：").append(bundled).append('\n')
            append(
                if (same) "- 状态：一致 ✅"
                else "- 状态：**不一致** — 启动时会自动更新内置 Node.js 与 Pi（`/root` 工作区与个人数据会保留）"
            )
        }
    }

    /** 生成自检报告。 */
    private fun buildEnvironmentReport(): String = runCatching {
        EnvDoctor.report(getApplication()) + bootstrapVersionSection()
    }.getOrElse { error ->
        "# ZhiCode · 环境自检\n\n" +
            "自检本身失败了：\n" +
            "${error.javaClass.name}: ${error.message}\n\n" +
            "堆栈：\n" +
            error.stackTraceToString() +
            "\n— 报告结束，可整段复制"
    }

    /** 打开「环境自检」：现场跑一遍探测并生成可复制的报告。 */
    // ---------------------------------------------------------------- OOBE 引导

    fun refreshOobePermissions() {
        val snap = OobePermissions.inspect(getApplication())
        _state.update { it.copy(oobePermissions = snap) }
        refreshSharedStoragePermission()
    }

    /** 同意当前版本协议并落盘，关掉协议页。 */
    fun acceptAgreement() {
        com.zhizhu.zhicode.compose.data.AgreementStore.accept(getApplication())
        _state.update { it.copy(agreementAccepted = true, agreementPromptOpen = false) }
    }

    fun reopenOobeFromSettings() {
        hideSidebarForNavigation()
        val snap = OobePermissions.inspect(getApplication())
        _state.update {
            it.copy(
                oobeOpen = true,
                oobeStep = OobeStep.PERMISSIONS,
                oobePermissions = snap,
            )
        }
    }

    fun dismissReopenedOobe() {
        _state.update { it.copy(oobeOpen = false) }
    }

    fun advanceOobeStep() {
        val current = _state.value
        when (current.oobeStep) {
            OobeStep.PERMISSIONS -> {
                val snap = OobePermissions.inspect(getApplication())
                if (!oobeNextEnabled(snap.allRequiredGranted)) {
                    _state.update {
                        it.copy(
                            oobePermissions = snap,
                            message = "请先授予全部基础权限",
                            messageIsError = true,
                        )
                    }
                    return
                }
                val upToDate = runCatching { installer.isUpToDate() }.getOrDefault(false)
                val ready = runCatching { installer.isInstalled() }.getOrDefault(false)
                _state.update {
                    it.copy(
                        oobePermissions = snap,
                        oobeStep = OobeStep.RUNTIME,
                        runtimeReady = ready,
                        runtimeMessage = if (upToDate) "Ubuntu 24.04 运行环境已就绪" else if (ready) "正在校验内置 Node.js 与 Pi…" else "",
                    )
                }
                if (ready && !upToDate && !current.runtimeInstalling) {
                    autoInstallRuntimeIfStale()
                }
            }
            OobeStep.RUNTIME -> {
                val blocked = !current.runtimeReady || current.runtimeInstalling
                if (blocked && !com.zhizhu.zhicode.compose.BuildConfig.DEBUG) return
                _state.update { it.copy(oobeStep = OobeStep.APPEARANCE) }
            }
            OobeStep.APPEARANCE -> {
                persistThemeSettings()
                _state.update { it.copy(oobeStep = OobeStep.MODEL) }
                viewModelScope.launch(Dispatchers.IO) { syncActiveProfile() }
            }
            OobeStep.MODEL -> completeOobe()
        }
    }

    fun goBackOobeStep() {
        val current = _state.value
        when (current.oobeStep) {
            // 第一步没有「上一步」。
            OobeStep.PERMISSIONS -> Unit
            OobeStep.RUNTIME -> if (!current.runtimeInstalling) {
                refreshOobePermissions()
                _state.update { it.copy(oobeStep = OobeStep.PERMISSIONS) }
            }
            OobeStep.APPEARANCE -> _state.update { it.copy(oobeStep = OobeStep.RUNTIME) }
            OobeStep.MODEL -> _state.update { it.copy(oobeStep = OobeStep.APPEARANCE) }
        }
    }

    fun updateOobeTheme(transform: (com.zhizhu.zhicode.compose.data.ThemeSettings) ->
        com.zhizhu.zhicode.compose.data.ThemeSettings) {
        if (_state.value.oobeStep == OobeStep.APPEARANCE) {
            updateThemeSettings(transform)
        }
    }

    fun selectPreviousOobeStep(step: OobeStep) {
        val current = _state.value
        if (step.index >= current.oobeStep.index || current.runtimeInstalling) return
        if (step == OobeStep.PERMISSIONS) refreshOobePermissions()
        _state.update { it.copy(oobeStep = step) }
    }

    fun openApiConfigFromOobe() {
        _state.update {
            it.copy(apiConfig = ApiConfigState(profiles = emptyList(), activeId = "", loading = true))
        }
        viewModelScope.launch(Dispatchers.IO) {
            val loaded = runCatching { ApiConfigStore.read(getApplication()) }.getOrNull()
            _state.update { s ->
                val current = s.apiConfig ?: return@update s
                s.copy(apiConfig = loaded ?: current.copy(loading = false))
            }
            if (loaded != null) {
                syncActiveProfile()
                syncRoleCardFromStore()
            }
        }
    }

    fun completeOobe() {
        if (!_state.value.oobeOpen) return
        // 协议不放在引导流程里：先收起引导，再单独弹协议页，同意后才走流光特效。
        if (!_state.value.agreementAccepted) {
            _state.update { it.copy(agreementPromptOpen = true) }
            return
        }
        beginOobeFade()
    }

    /** 协议页同意：落盘、关页，然后继续原本的流光特效。 */
    fun acceptAgreementThenContinue() {
        acceptAgreement()
        beginOobeFade()
    }

    /** 进入流光：引导完成时启动相位可能停在 Loading 或已离开 Idle，直接置位比 compareAndSet 可靠。 */
    private fun beginOobeFade() {
        _startup.value = StartupPhase.OobeFade
    }

    internal fun finishOobeFade() {
        if (!_startup.compareAndSet(StartupPhase.OobeFade, StartupPhase.OobeLoading)) return
        _state.update { it.copy(oobeOpen = false, settingsOpen = false, apiConfig = null) }
        viewModelScope.launch(Dispatchers.IO) {
            finishRuntimeStartup(StartupPhase.OobeLoading, StartupPhase.OobeReady, StartupPhase.OobeFailed) {
                if (installer.isInstalled()) installer.setupStorageLinks()
                ensureWorkspace()
                syncActiveProfile()
                prewarmRuntime()
            }
        }
    }

    internal fun enterAfterOobe() {
        val phase = _startup.value
        if (phase != StartupPhase.OobeReady && phase != StartupPhase.OobeFailed) return
        OobeStore.markCompleted(getApplication())
        _startup.value = if (phase == StartupPhase.OobeReady) StartupPhase.OobeReveal else StartupPhase.Idle
    }

    fun openEnvironment() {
        // 见 hideSidebarForNavigation：侧栏里点进来的行必须先收起侧栏。
        hideSidebarForNavigation()
        val reportText = buildEnvironmentReport()
        _state.update {
            it.copy(
                environmentOpen = true,
                environmentReport = reportText,
                runtimeReady = runCatching { installer.isInstalled() }.getOrDefault(false),
            )
        }
    }

    fun closeEnvironment() = _state.update { it.copy(environmentOpen = false) }

    /** 重新生成自检报告（安装前后各跑一次，便于对比）。 */
    fun refreshEnvironmentReport() {
        val reportText = buildEnvironmentReport()
        _state.update {
            it.copy(
                environmentReport = reportText,
                runtimeReady = runCatching { installer.isInstalled() }.getOrDefault(false),
            )
        }
    }

    fun selectUbuntuMirror(mirrorId: String) {
        val mirror = UbuntuMirrorSource.findById(mirrorId) ?: return
        installer.setSelectedMirror(mirror)
        _state.update {
            it.copy(
                ubuntuMirrorId = mirror.id,
                runtimeMessage = if (!it.runtimeReady && it.runtimeMessage == "请先选择 Ubuntu 24.04 下载源") "" else it.runtimeMessage,
            )
        }
    }

    fun installRuntimeFromMirror(mirrorId: String) {
        if (_state.value.runtimeInstalling) return
        selectUbuntuMirror(mirrorId)
        installRuntime()
    }

    fun installRuntimeFromTerminal() {
        if (UbuntuMirrorSource.findById(_state.value.ubuntuMirrorId) == null && installer.savedMirrorOrNull() == null) {
            openEnvironment()
        } else {
            installRuntime()
        }
    }

    /** 安装（或重新初始化）Ubuntu 24.04 + 内置 Node.js + Pi 环境。 */
    fun installRuntime() {
        if (_state.value.runtimeInstalling) return
        // 用「能否运行」判断而不是目录是否存在：filesDir/usr 在初始化时就会建出来，
        // 空目录或半成品会让重装确认框把真正的安装永久挡住。
        if (runCatching { installer.isInstalled() }.getOrDefault(false)) {
            _state.update {
                it.copy(
                    environmentOpen = false,
                    choicePicker = ChoicePickerState(
                        title = "重新安装 Ubuntu",
                        intent = ChoiceIntent.RUNTIME_REINSTALL_CONFIRM,
                        prompt = "重装会关闭终端会话，只保留容器内的 /root。/etc、/usr/local 和额外安装的软件包会被替换，请先备份。",
                        options = listOf(ChoiceOption("确认重装")),
                    ),
                )
            }
            return
        }
        beginRuntimeInstall()
    }

    private fun beginRuntimeInstall() {
        if (_state.value.runtimeInstalling) return
        val mirror = UbuntuMirrorSource.findById(_state.value.ubuntuMirrorId)
            ?: installer.savedMirrorOrNull()
        if (mirror == null) {
            _state.update {
                it.copy(runtimeMessage = "请先选择 Ubuntu 24.04 下载源")
            }
            return
        }
        val preparing = "正在从 ${mirror.displayName} 准备下载…"
        _state.update {
            it.copy(
                ubuntuMirrorId = mirror.id,
                runtimeInstalling = true,
                runtimeProgress = 0,
                runtimeMessage = preparing,
            )
        }
        viewModelScope.launch(Dispatchers.IO) { installRuntimeBlocking(mirror, preparing) }
    }

    private suspend fun installRuntimeBlocking(mirror: UbuntuMirrorSource, preparing: String) {
        withContext(Dispatchers.Main) { releaseTerminalPane() }

        _state.update { it.copy(runtimeMessage = preparing) }
        val failure = installRuntimeReporting(mirror)
        if (failure != null) {
            appendRuntimeLog("安装失败：$failure")
            _state.update {
                it.copy(
                    runtimeInstalling = false,
                    runtimeReady = runCatching { installer.isInstalled() }.getOrDefault(false),
                    runtimeMessage = "初始化失败：$failure",
                )
            }
            return
        }
        appendRuntimeLog("安装完成：已装=${runCatching { installer.installedVersion() }.getOrNull() ?: "(无)"}")
        val reportText = buildEnvironmentReport()
        _state.update {
            it.copy(
                runtimeInstalling = false,
                runtimeProgress = 100,
                runtimeMessage = "Ubuntu 24.04 + Node.js + Pi 安装完成，请点击「下一步」",
                runtimeReady = installer.isInstalled(),
                environmentReport = reportText,
                message = if (it.oobeOpen) "Ubuntu 24.04 运行环境已安装完成" else it.message,
                messageIsError = if (it.oobeOpen) false else it.messageIsError,
            )
        }
        ensureWorkspace()
    }

    private suspend fun installRuntimeReporting(mirror: UbuntuMirrorSource): String? = runCatching {
        installer.install(mirror) { message, percent ->
            _state.update {
                it.copy(
                    runtimeMessage = message,
                    runtimeProgress = percent,
                )
            }
        }
    }.exceptionOrNull()?.let { error ->
        error.message ?: error.javaClass.simpleName
    }

    /** 幂等修复：清半成品目录、补齐 apt/dpkg 兼容层。适用于 apt 升级过或上次中断。 */
    fun repairRuntime() {
        if (_state.value.runtimeInstalling) return
        _state.update { it.copy(runtimeInstalling = true, runtimeMessage = "正在修复…") }
        viewModelScope.launch(Dispatchers.IO) {
            val ok = runCatching { installer.repairIfInstalled() }.isSuccess
            val reportText = buildEnvironmentReport()
            _state.update {
                it.copy(
                    runtimeInstalling = false,
                    runtimeMessage = if (ok) "已修复" else "修复失败",
                    runtimeReady = installer.isInstalled(),
                    environmentReport = reportText,
                )
            }
        }
    }

    /** 复制自检报告到剪贴板，便于把真机现状整段发出来定位问题。 */
    fun copyEnvironmentReport(): Boolean {
        val app = getApplication<Application>()
        val text = _state.value.environmentReport.ifBlank { buildEnvironmentReport() }
        val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return false
        clipboard.setPrimaryClip(ClipData.newPlainText("ZhiCode 环境自检", text))
        _state.update { it.copy(message = "环境自检报告已复制") }
        return true
    }

    // ---------- 设置 ----------

    /** 打开设置弹窗：从当前 state 快照一份 draft。 */
    fun openSettings() {
        _state.update {
            it.copy(
                settingsOpen = true,
                // 见 hideSidebarForNavigation：点侧栏里的入口要先收起侧栏。
                sidebarOpen = false,
                settingsDraft = SettingsDraft.from(it),
            )
        }
        refreshExtensions()
    }

    /** 统计「扩展」组要显示的数量（MCP / 技能 / 角色卡）。 */
    fun refreshExtensions() {
        viewModelScope.launch(Dispatchers.IO) {
            val projectPath = _state.value.projectPath
            val (piTotal, piEnabled) = runCatching {
                PiPluginStore.countsSummary(projectPath)
            }.getOrDefault(0 to 0)
            val mcpServers = runCatching { McpStore.read(projectPath).servers }.getOrDefault(emptyList())
            val skills = runCatching { SkillStore.list(projectPath) }.getOrDefault(emptyList())
            val summary = ExtensionSummary(
                mcpTotal = mcpServers.size,
                mcpEnabled = mcpServers.count { it.enabled },
                skillTotal = skills.size,
                projectSkills = skills.count { it.scope == com.zhizhu.zhicode.compose.model.SkillScope.PROJECT },
                userSkills = skills.count { it.scope == com.zhizhu.zhicode.compose.model.SkillScope.USER },
                roleCardTotal = runCatching {
                    RoleCardStore.list(getApplication()).size
                }.getOrDefault(0),
                piPluginTotal = piTotal,
                piPluginEnabled = piEnabled,
                loaded = true,
            )
            _state.update { state ->
                val connected = state.mcpConfig?.status?.values?.count { it.connected } ?: 0
                state.copy(extensions = summary.copy(mcpConnected = connected))
            }
        }
    }

    /** 设置落盘的去抖窗口。 */
    private val SettingsPersistDebounceMs = 400L

    fun closeSettings() {
        // 关页面前把去抖窗口里那次改动兑现：用户"在提示词里打完字就走"时，
        // 那一次改动还没到 [SettingsPersistDebounceMs] 就会被丢掉。
        flushSettings()
        _state.update { it.copy(settingsDraft = null, settingsOpen = false, subagentSettingsOpen = false) }
    }

    /** 打开「UI 调试」整页（**仅 debug 构建**）。 */
    fun openUiDebug() {
        // 见 hideSidebarForNavigation。
        hideSidebarForNavigation()
        _state.update { it.copy(uiDebugOpen = true) }
    }

    /** 关闭 UI 调试页。若它是由设置页打开的，设置主页会随之露出来（栈自动回退一层）。 */
    fun closeUiDebug() = _state.update { it.copy(uiDebugOpen = false) }

    /** 重置 UI 调试页的样例数据。 */
    fun requestUiDebugReset() = _state.update { it.copy(uiDebugResetToken = it.uiDebugResetToken + 1) }

    /** 开关**全局调试浮层**。 */
    fun setDebugOverlayEnabled(enabled: Boolean) = _state.update {
        it.copy(debugOverlayEnabled = enabled, debugOverlayExpanded = enabled)
    }

    /** 展开 / 收起调试浮层（收起态是贴边的窄药丸）。 */
    fun setDebugOverlayExpanded(expanded: Boolean) = _state.update {
        it.copy(debugOverlayExpanded = expanded)
    }

    /** 开关**主体调试模式**：真实界面就地显示调试信息（不另开页面）。 */
    fun setDebugAppMode(enabled: Boolean) {
        // 双保险：开关本身在 debug 独有页面里，但这里再挡一道 ——
        // 发布包绝不该因为某处误接线而切到脚本化传输。
        if (!com.zhizhu.zhicode.compose.BuildConfig.DEBUG) return
        if (!enabled) {
            val previous = _state.value.debugPreviousProfileId
            _state.update { it.copy(debugAppMode = false, debugPreviousProfileId = "") }
            val restored = if (previous.isBlank()) {
                Result.failure(IllegalStateException("没有记录到原来的配置"))
            } else {
                DebugApiProfile.restore(getApplication(), previous)
            }
            syncActiveProfile()
            _state.update {
                it.copy(
                    message = if (restored.isSuccess) "已退出调试模式，API 配置还原为「${it.profileName}」"
                    else "已退出调试模式，但没能切回原配置（${restored.exceptionOrNull()?.message ?: "未知原因"}）；" +
                        "请在「API 配置记录」里手动选一条",
                )
            }
            return
        }
        // 先记下当前生效的那条，再切走 —— 顺序反了会记成调试配置自己。
        val previous = runCatching { ApiConfigStore.active(getApplication())?.profileId }.getOrNull().orEmpty()
        val activated = DebugApiProfile.activate(getApplication())
        _state.update {
            it.copy(
                debugAppMode = true,
                debugPreviousProfileId = if (activated.isSuccess) previous else "",
            )
        }
        syncActiveProfile()
        _state.update {
            it.copy(
                message = if (activated.isSuccess) {
                    "调试模式已开启：当前 API 切到「${DebugApiProfile.NAME}」，发消息不会出网，" +
                        "工具仍按真实链路执行"
                } else {
                    "调试模式已开启，但没能写入调试 API 配置（${activated.exceptionOrNull()?.message ?: "未知原因"}）；" +
                        "请到「API 配置记录」手动新增一条，协议选「调试 · 本地模拟（无网络）」"
                },
            )
        }
    }

    fun applySettingsDraft(draft: SettingsDraft) {
        val settings = _state.value.settings
        applyVerifiedSettingsDraft(draft.copy(
            rootExecutionEnabled = settings.rootExecutionEnabled,
            shizukuExecutionEnabled = settings.shizukuExecutionEnabled,
        ))
    }

    private fun applyVerifiedSettingsDraft(draft: SettingsDraft) {
        val previous = _state.value.settingsDraft
        val previousRoot = _state.value.settings.rootExecutionEnabled
        _state.update { draft.applyTo(it, keepDraft = true) }
        /* 「强制后台保活」必须**立刻**落到真正的服务上。 */
        if (previous == null || previous.forcedKeepAliveEnabled != draft.forcedKeepAliveEnabled ||
            (draft.forcedKeepAliveEnabled && previousRoot != draft.rootExecutionEnabled)
        ) {
            syncKeepAlive(draft.forcedKeepAliveEnabled)
        }
        val typingOnly = previous != null && differsOnlyInFreeText(previous, draft)
        scheduleSettingsPersist(debounce = typingOnly)
    }

    /** 把「强制后台保活」开关同步到真正的服务。 */
    private fun syncKeepAlive(enabled: Boolean) {
        val context = getApplication<Application>()
        if (enabled) {
            KeepAliveService.start(context, _state.value.settings.rootExecutionEnabled)
        } else {
            KeepAliveService.stop(context)
        }
    }

    /** 回到前台时按**当前状态**补一次保活。 */
    fun resumeKeepAliveIfEnabled() {
        if (_state.value.settings.forcedKeepAliveEnabled) {
            syncKeepAlive(true)
        }
    }

    /** `/keepalive on|off|check` —— 与 IQ-Code-Android 的 `handleKeepAliveSlash` 同一套取值。 */
    private fun handleKeepAliveSlash(arg: String) {
        when (arg.lowercase(Locale.US)) {
            "on", "enable" -> {
                updateKeepAliveSetting(true)
                _state.update {
                    it.copy(message = "强制后台保活已开启；Root 可用时会自动强化系统后台策略")
                }
            }

            "off", "disable", "revoke" -> {
                updateKeepAliveSetting(false)
                _state.update { it.copy(message = "强制后台保活已关闭") }
            }

            else -> {
                val on = _state.value.settings.forcedKeepAliveEnabled
                _state.update {
                    it.copy(
                        message = if (on) {
                            "强制后台保活：已开启"
                        } else {
                            "强制后台保活：未开启；使用 /keepalive on 开启"
                        },
                    )
                }
            }
        }
    }

    /** 改写保活开关：走草稿 → 状态 → 服务 → 落盘这条同一条链路，避免两条真源。 */
    private fun updateKeepAliveSetting(enabled: Boolean) {
        val draft = _state.value.settingsDraft ?: SettingsDraft.from(_state.value)
        applySettingsDraft(draft.copy(forcedKeepAliveEnabled = enabled))
    }

    /** `/root on|off|check` —— Agent Root 开关。 */
    private fun handleRootSlash(arg: String) {
        val current = _state.value.settings.rootExecutionEnabled
        when (arg.lowercase(Locale.US)) {
            "on", "enable" -> setAgentRootExecution(true)
            "off", "disable" -> setAgentRootExecution(false)

            else -> {
                _state.update {
                    it.copy(message = if (current) "Agent Root：已开启" else "Agent Root：未开启；使用 /root on 开启")
                }
            }
        }
    }

    fun setAgentRootExecution(enabled: Boolean) {
        if (enabled) {
            checkAndEnableAgentRoot(reportResult = true)
        } else {
            agentRootCheck?.cancel()
            agentRootCheck = null
            applyAgentExecutionSettings(root = false)
            _state.update { it.copy(message = "Agent Root 已关闭", messageIsError = false) }
        }
    }

    private fun checkAndEnableAgentRoot(reportResult: Boolean) {
        if (agentRootCheck?.isActive == true) return
        agentRootCheck = viewModelScope.launch {
            val granted = withContext(Dispatchers.IO) { AgentExecutionPermissions.rootGranted(getApplication()) }
            applyAgentExecutionSettings(root = granted)
            if (!granted && !reportResult) scheduleSettingsPersist(debounce = false)
            if (reportResult) {
                val message = if (granted) "Agent Root 已开启" else "请先授予 ZhiCode Root 权限"
                _state.update { it.copy(message = message, messageIsError = !granted) }
            }
        }
    }

    private fun applyAgentExecutionSettings(root: Boolean? = null, shizuku: Boolean? = null) {
        val snapshot = _state.value
        val current = snapshot.settings
        val rootEnabled = root ?: current.rootExecutionEnabled
        val shizukuEnabled = shizuku ?: current.shizukuExecutionEnabled
        if (rootEnabled == current.rootExecutionEnabled && shizukuEnabled == current.shizukuExecutionEnabled) return
        val draft = snapshot.settingsDraft ?: SettingsDraft.from(snapshot)
        applyVerifiedSettingsDraft(draft.copy(rootExecutionEnabled = rootEnabled, shizukuExecutionEnabled = shizukuEnabled))
        runCatching { engine.configure(engineOverrides()) }
    }

    /** 两次草稿是否**只**在自由文本字段上不同。 */
    private fun differsOnlyInFreeText(a: SettingsDraft, b: SettingsDraft): Boolean =
        a.copy(
            customSystemPrompt = b.customSystemPrompt,
            initPrompt = b.initPrompt,
            summaryPrompt = b.summaryPrompt,
            compactPromptHead = b.compactPromptHead,
            projectPath = b.projectPath,
            contextWindow = b.contextWindow,
            webSearchMaxResults = b.webSearchMaxResults,
            webSearchTimeoutSec = b.webSearchTimeoutSec,
            autoCompactPercent = b.autoCompactPercent,
        ) == b

    /** 安排一次设置落盘。 */
    private fun scheduleSettingsPersist(debounce: Boolean) {
        settingsPersistJob?.cancel()
        if (!debounce) {
            settingsPersistJob = null
            persistSettingsNow()
            return
        }
        settingsPersistJob = viewModelScope.launch {
            delay(SettingsPersistDebounceMs)
            persistSettingsNow()
        }
    }

    fun flushSettings() {
        if (settingsPersistJob == null) return
        settingsPersistJob?.cancel()
        settingsPersistJob = null
        // 两份存储，两条都要兑现（顺序无所谓，它们互不依赖）。
        persistThemeSettings()
        persistSettingsNow()
    }

    private fun persistSettingsNow() {
        val snapshot = _state.value
        val overrides = engineOverrides().forGlobalSettings()
        val draft = SettingsDraft.from(snapshot)
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val store = ApiSettingsStore(getApplication())
                val config = store.load()
                applyEngineOverrides(config, overrides)
                store.saveGlobalSettings(config, true)
            }
            // 主题与搜索密钥**不在** SessionConfig 里，configure() 那次落盘罩不到它们，
            // 各自补一次（密钥走加密槽，见 ApiSettingsStore.setWebSearchKey）。
            persistTheme(draft.themeMode)
            // 主题设置是**另一份**存储（预设 / Monet / 显示开关），一起兑现，
            // 否则「改了预设就大退」会丢掉这一批改动。
            persistThemeSettings()
            persistWebSearchKey(draft)
            // 子 Agent 并发上限属于会话全局配置，已通过 applyEngineOverrides + saveDurable 落盘。
            // 终端输入类型也不在 SessionConfig 里（终端是独立 Activity，不读会话配置）。
            runCatching {
                ApiSettingsStore.setTerminalCharMode(getApplication(), draft.terminalCharMode)
            }
        }
    }

    /** 把主题写回磁盘。 */
    private fun persistTheme(mode: ThemeMode) {
        runCatching { ApiSettingsStore.setThemeMode(getApplication(), mode.name.lowercase()) }
        // 同一份语义住在两处存储里：`theme_mode` 是深浅三态（老键，编辑器 Activity
        persistThemeSettings()
    }

    /** 持久化**当前选中服务**的密钥（界面只可能改这一个）。 */
    private fun persistWebSearchKey(draft: SettingsDraft) {
        val provider = draft.webSearchProvider
        if (!provider.needsKey) return
        val key = draft.webSearchKeys[provider].orEmpty()
        runCatching { ApiSettingsStore.setWebSearchKey(getApplication(), provider.name.lowercase(), key) }
    }

    /** 分类页里的「入口类」条目：先关掉设置弹窗，再把对应目标打开。 */
    fun navigateFromSettings(target: String) {
        // rikkahub 式导航：hub 保留在下层，子页盖上来；返回回 hub 时 draft 原样。
        // 「保存」只在 hub 顶栏点（draft 语义不变）。
        when (target) {
            "apiProfiles" -> openApiConfig()
            "mcp" -> openMcpConfig()
            "piPlugins" -> openPiPlugins()
            "skills" -> openSkills()
            "searchServices" -> openSearchServices()
            "roleCards" -> openRoleCards()
            "memory" -> openMemory()
            "prompts" -> openPrompts()
            "theme" -> openThemePage()
            "chatDisplay" -> openChatDisplay()
            "subagents" -> _state.update { it.copy(subagentSettingsOpen = true) }
            // 从设置页进来时设置页仍然开着，于是返回会先回到设置主页 ——
            // 这正是从设置里点进去的人期望的。
            "about" -> openAbout()
            "oobe" -> reopenOobeFromSettings()
            "uiDebug" -> openUiDebug()
            else -> Unit
        }
    }

    // ---------- 对话流交互 ----------

    fun toggleToolExpanded(id: String) {
        val (targetItem, targetTool) = findItemAndTool(id) ?: return
        val willExpand = !targetTool.expanded
        updateTranscriptItem(targetItem.id, bumpRevision = true) { item ->
            updateToolInItem(item, id) { it.copy(expanded = !it.expanded) }
        }
        if (willExpand) loadFullToolOutput(id)
    }

    /** 展开一条工具时按需从存储层补全被截断的输出与 diff。 */
    private fun loadFullToolOutput(toolUseId: String) {
        if (toolUseId.isEmpty()) return
        val sessionId = _state.value.activeSessionId
        if (sessionId.isEmpty()) return
        val (targetItem, already) = findItemAndTool(toolUseId) ?: return
        val needOutput = already.outputTruncated
        val needDiff = already.diff.isBlank() && (already.additions > 0 || already.deletions > 0) ||
            already.diff.endsWith("（输出过长，展开查看全文）")
        if (!needOutput && !needDiff) return

        viewModelScope.launch(Dispatchers.IO) {
            val fullOutput = if (needOutput) SessionStore.readToolResult(sessionId, toolUseId) else ""
            val fullDiff = if (needDiff) SessionStore.readToolDiff(sessionId, toolUseId) else ""
            if (fullOutput.isEmpty() && fullDiff.isEmpty()) return@launch
            updateTranscriptItem(targetItem.id, bumpRevision = true) { item ->
                updateToolInItem(item, toolUseId) { tool ->
                    tool.copy(
                        output = if (fullOutput.isNotEmpty()) fullOutput else tool.output,
                        outputTruncated = if (fullOutput.isNotEmpty()) false else tool.outputTruncated,
                        diff = if (fullDiff.isNotEmpty()) fullDiff else tool.diff,
                    )
                }
            }
        }
    }

    /** 把某一条工具的展开状态设成**指定值**（不是取反）。 */
    private fun setToolExpanded(itemId: String, toolId: String, expanded: Boolean) {
        val actualId = _state.value.transcript.firstOrNull { it.id == itemId && it.findTool(toolId) != null }?.id
            ?: findItemAndTool(toolId)?.first?.id
            ?: return
        updateTranscriptItem(actualId, bumpRevision = true) { item ->
            updateToolInItem(item, toolId) { it.copy(expanded = expanded) }
        }
        if (expanded) loadFullToolOutput(toolId)
    }

    fun toggleGroupExpanded(id: String, groupKey: String) {
        if (groupKey.isEmpty()) return
        updateTranscriptItem(id, bumpRevision = true) { item ->
            val open = item.expandedGroups
            item.copy(
                expandedGroups = if (groupKey in open) open - groupKey else open + groupKey,
            )
        }
    }

    fun toggleThinking(id: String) {
        updateTranscriptItem(id, bumpRevision = true) { item ->
            if (item.blocks.none { it is ChatBlock.Thinking }) {
                item.copy(thinkingExpandedOverride = !item.thinkingExpanded)
            } else {
                val targetExpanded = !item.thinkingExpanded
                item.copy(
                    thinkingExpandedOverride = targetExpanded,
                    blocks = item.blocks.map { block ->
                        if (block is ChatBlock.Thinking) block.copy(expandedOverride = !block.expanded)
                        else block
                    },
                )
            }
        }
    }

    fun toggleBlockThinking(itemId: String, blockId: String) {
        updateTranscriptItem(itemId, bumpRevision = true) { item ->
            if (item.blocks.isEmpty()) {
                item.copy(thinkingExpandedOverride = !item.thinkingExpanded)
            } else {
                item.copy(
                    blocks = item.blocks.map { block ->
                        if (block is ChatBlock.Thinking && block.id == blockId) {
                            block.copy(expandedOverride = !block.expanded)
                        } else block
                    },
                )
            }
        }
    }

    // ---------- 文件 ----------

    fun openDirectory(entry: FileEntry) {
        navigateTo(entry.path)
    }

    /** 刷新文件面板。Agent 改动文件后用它重新列目录。 */
    fun refreshFiles() {
        viewModelScope.launch(Dispatchers.IO) {
            reloadFiles()
            _state.update { it.copy(message = "已刷新文件列表") }
        }
    }

    fun navigateTo(path: String) {
        _state.update { it.copy(filePath = path, pendingEditorOpen = null, fileSelection = emptySet(), fileSelectionMode = false, fileListOptions = FileListOptions()) }
        scheduleFileReload()
    }

    fun navigateUp() {
        val current = _state.value.filePath
        val root = rootPath()
        if (current == root) return
        val parent = current.substringBeforeLast('/', "")
        if (parent.isEmpty() || parent.length < root.length) {
            // 已经到根（或再往上会越过根）：回到根，而不是继续往外走。
            navigateTo(root)
            return
        }
        navigateTo(parent)
    }

    /** 点开一条列表项：目录就进去，文件就交给**编辑器那个独立 Activity**。 */
    fun openFile(entry: FileEntry) {
        if (entry.directory) {
            openDirectory(entry)
            return
        }
        requestOpenEditor(entry.path)
    }

    /** 请求把某个文件交给编辑器打开（新建文件后立即打开也走它）。 */
    fun requestOpenEditor(path: String) = _state.update { it.copy(pendingEditorOpen = path) }

    /** 界面已经拿着这个路径去启动编辑器了，清掉标志，避免重组时重复启动。 */
    fun consumePendingEditorOpen() = _state.update { it.copy(pendingEditorOpen = null) }

    /** 文件面板的根路径（内置 Termux home 不存在时回退到应用私有目录）。 */
    /** 文件面板当前的根，取决于用户在界面上选的 [FileRoot]。 */
    private fun rootPath(): String = when (_state.value.fileRoot) {
        FileRoot.HOME -> TermuxConstants.TERMUX_HOME_DIR_PATH
        FileRoot.SHARED -> StorageLinks.EXTERNAL_ROOT
    }

    /** 切换文件面板的根。切过去时**回到该根的顶层**，而不是停在别的根里的路径上。 */
    fun switchFileRoot(root: FileRoot) {
        _state.update {
            it.copy(
                fileRoot = root,
                filePath = when (root) {
                    FileRoot.HOME -> TermuxConstants.TERMUX_HOME_DIR_PATH
                    FileRoot.SHARED -> StorageLinks.EXTERNAL_ROOT
                },
                pendingEditorOpen = null,
                fileNameForm = null,
                fileDeletePrompt = null,
                // 同 navigateTo：跨根之后旧路径完全没有意义。
                fileSelection = emptySet(),
                fileSelectionMode = false,
                fileEntries = emptyList(),
                fileNote = "",
                fileListOptions = FileListOptions(),
            )
        }
        scheduleFileReload()
    }

    private fun scheduleFileReload(debounceMs: Long = 0L) {
        fileReloadJob?.cancel()
        fileReloadJob = viewModelScope.launch(Dispatchers.IO) {
            if (debounceMs > 0) delay(debounceMs)
            reloadFiles()
        }
    }

    fun updateFileQuery(query: String) {
        _state.update { it.copy(fileListOptions = it.fileListOptions.copy(query = query)) }
        scheduleFileReload(debounceMs = 180L)
    }

    fun updateFileSort(key: FileSortKey, descending: Boolean = _state.value.fileListOptions.descending) {
        _state.update { it.copy(fileListOptions = it.fileListOptions.copy(sortKey = key, descending = descending)) }
        scheduleFileReload()
    }

    fun toggleFileSortDirection() {
        val current = _state.value.fileListOptions
        updateFileSort(current.sortKey, !current.descending)
    }

    /** 文件管理器式排序：目录永远在文件之前，正序/倒序只改变每组内部顺序。 */
    private fun fileComparator(options: FileListOptions): Comparator<FileEntry> {
        val inside = when (options.sortKey) {
            FileSortKey.NAME -> compareBy<FileEntry> { it.name.lowercase() }
            FileSortKey.SIZE -> compareBy<FileEntry> { it.size }.thenBy { it.name.lowercase() }
            FileSortKey.MODIFIED -> compareBy<FileEntry> { it.modifiedAt }.thenBy { it.name.lowercase() }
            FileSortKey.TYPE -> compareBy<FileEntry> {
                it.name.substringAfterLast('.', "").lowercase()
            }.thenBy { it.name.lowercase() }
        }
        val orderedInside = if (options.descending) inside.reversed() else inside
        return compareBy<FileEntry> { if (it.directory) 0 else 1 }.then(orderedInside)
    }

    fun refreshSharedStoragePermission() {
        val granted = OobePermissions.canAccessSharedStorage(getApplication())
        val state = _state.value
        if (state.sharedStorageGranted == granted) return
        _state.update { it.copy(sharedStorageGranted = granted) }
        if (state.fileRoot == FileRoot.SHARED) scheduleFileReload()
    }


    // ---------- 文件：新建 / 重命名 / 删除 ----------

    /** 打开「新建」表单。 */
    fun newFileForm() {
        _state.update { it.copy(fileNameForm = FileNameForm(title = "新建", draft = "")) }
    }

    /** 打开「重命名」表单。 */
    fun renameForm(entry: FileEntry) {
        _state.update {
            it.copy(fileNameForm = FileNameForm(title = "重命名", target = entry, draft = entry.name))
        }
    }

    fun updateFileNameDraft(text: String) = _state.update { s ->
        // 改名字就把上一次的失败原因清掉：不清的话"已经存在"会一直挂在那里，
        // 用户明明已经换成另一个名字了，看到的还是上一个错。
        s.copy(fileNameForm = s.fileNameForm?.copy(draft = text, failure = null))
    }

    fun cancelFileNameForm() = _state.update { it.copy(fileNameForm = null) }

    /** 提交「新建 / 重命名」。 */
    fun submitFileNameForm(directory: Boolean = false) {
        val form = _state.value.fileNameForm ?: return
        val dir = File(_state.value.filePath)
        viewModelScope.launch(Dispatchers.IO) {
            val name = form.draft
            val error = if (form.target != null) {
                FileOps.rename(File(form.target.path), name)
            } else if (directory) {
                FileOps.createDirectory(dir, name)
            } else {
                FileOps.createFile(dir, name)
            }
            if (error != null) {
                _state.update { s ->
                    s.copy(fileNameForm = s.fileNameForm?.copy(failure = error))
                }
                return@launch
            }
            _state.update { it.copy(fileNameForm = null, message = if (form.target != null) "已重命名为 $name" else "已新建 $name") }
            val created = File(dir, name)
            if (form.target == null && created.isDirectory) {
                navigateTo(created.absolutePath)
            } else {
                reloadFiles()
                if (form.target == null && created.isFile) {
                    // 「新建了个文件然后还要自己找出来」是一步没必要的手续：直接交给编辑器打开。
                    requestOpenEditor(created.absolutePath)
                }
            }
        }
    }

    /** 打开单条删除确认（带"会一起消失多少条"）。 */
    fun requestDelete(entry: FileEntry) {
        openDeletePrompt(listOf(entry))
    }

    private fun openDeletePrompt(entries: List<FileEntry>) {
        if (entries.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            // 数条数要递归读盘（`countForDelete`），放 IO 线程。
            val count = entries.sumOf { FileOps.countForDelete(File(it.path)) }
            _state.update { it.copy(fileDeletePrompt = FileDeletePrompt(entries = entries, count = count)) }
        }
    }

    fun cancelDelete() = _state.update { it.copy(fileDeletePrompt = null) }

    fun confirmDelete() {
        val prompt = _state.value.fileDeletePrompt ?: return
        val targets = prompt.entries
        viewModelScope.launch(Dispatchers.IO) {
            var failed: String? = null
            targets.forEach { entry ->
                val error = FileOps.delete(File(entry.path))
                if (error != null && failed == null) failed = error
            }
            if (failed != null) {
                _state.update { it.copy(fileDeletePrompt = null, message = failed, messageIsError = true) }
                return@launch
            }
            val removed = targets.map { it.path }.toSet()
            _state.update { s ->
                s.copy(
                    fileDeletePrompt = null,
                    // 选中的东西被删掉之后选择模式自然结束（空集合＝不在选择模式）。
                    fileSelection = s.fileSelection - removed,
                    fileSelectionMode = false,
                    message = if (targets.size == 1) "已删除 ${targets[0].name}" else "已删除 ${targets.size} 项",
                )
            }
            reloadFiles()
        }
    }

    // 退出确认与保存都不再在这里：编辑器是独立 Activity，它自己的 EditorViewModel

    // ---------- 文件：选择模式（长按多选） ----------

    /** 长按一行：**进入选择模式并选中它**。 */
    fun longPressFileEntry(entry: FileEntry) {
        _state.update { state ->
            val selection = if (state.fileSelectionMode && entry.path in state.fileSelection) {
                state.fileSelection - entry.path
            } else {
                state.fileSelection + entry.path
            }
            state.copy(fileSelectionMode = true, fileSelection = selection)
        }
    }

    fun setFileSelection(paths: Set<String>) {
        _state.update { s ->
            if (!s.fileSelectionMode) s else s.copy(fileSelection = paths.intersect(s.fileEntries.map { it.path }.toSet()))
        }
    }

    /** 点一行。 */
    fun toggleFileSelection(entry: FileEntry) {
        _state.update { s ->
            s.copy(
                fileSelection = if (s.fileSelection.contains(entry.path)) s.fileSelection - entry.path
                else s.fileSelection + entry.path,
            )
        }
    }

    /** 选择模式是否开着。 */
    private fun selectionOn(): Boolean = _state.value.fileSelectionMode

    fun clearFileSelection() = _state.update { it.copy(fileSelection = emptySet(), fileSelectionMode = false) }

    fun toggleSelectAllFiles() {
        val all = _state.value.fileEntries.map { it.path }.toSet()
        _state.update { s ->
            val allSelected = all.isNotEmpty() && s.fileSelection.containsAll(all)
            s.copy(fileSelection = if (allSelected) emptySet() else all)
        }
    }

    /** 选择模式下选中的那些条目（按当前列表里的条目还原）。 */
    private fun selectedEntries(): List<FileEntry> {
        val selection = _state.value.fileSelection
        return _state.value.fileEntries.filter { it.path in selection }
    }

    /** 将选中项暂存为复制任务；切换目录后使用「粘贴」放入目标目录。 */
    fun copySelectedEntries() = stageSelectedEntries(move = false)

    /** 将选中项暂存为移动任务；源文件只在目标副本成功后删除。 */
    fun moveSelectedEntries() = stageSelectedEntries(move = true)

    private fun stageSelectedEntries(move: Boolean) {
        val paths = selectedEntries().map { it.path }
        if (paths.isEmpty()) return
        _state.update {
            it.copy(
                fileClipboard = paths,
                fileClipboardMove = move,
                fileSelection = emptySet(),
                fileSelectionMode = false,
                message = if (move) "已选择 ${paths.size} 项移动，请打开目标目录后粘贴"
                else "已选择 ${paths.size} 项复制，请打开目标目录后粘贴",
                messageIsError = false,
            )
        }
    }

    /** 把暂存的文件粘贴到当前目录；目标冲突逐项保留原文件并反馈。 */
    fun pasteFilesIntoCurrentDirectory() = runBusy("files.paste") {
        val snapshot = _state.value
        val paths = snapshot.fileClipboard
        if (paths.isEmpty()) return@runBusy
        val destination = File(snapshot.filePath)
        run {
            val failures = mutableListOf<String>()
            val movedPaths = mutableSetOf<String>()
            var completed = 0
            paths.forEach { path ->
                val source = File(path)
                val error = if (snapshot.fileClipboardMove) FileOps.move(source, destination)
                else FileOps.copy(source, destination)
                if (error == null) {
                    completed++
                    if (snapshot.fileClipboardMove) movedPaths += path
                } else failures += "${source.name}：$error"
            }
            reloadFiles()
            _state.update { current ->
                val remainingMovePaths = current.fileClipboard.filterNot { it in movedPaths }
                val allSucceeded = failures.isEmpty()
                current.copy(
                    fileClipboard = if (snapshot.fileClipboardMove) remainingMovePaths else current.fileClipboard,
                    fileClipboardMove = if (snapshot.fileClipboardMove && remainingMovePaths.isEmpty()) false else current.fileClipboardMove,
                    // 粘贴完退出选择态：否则点条目仍是"切换选中"，看起来像进不去文件夹。
                    fileSelection = emptySet(),
                    fileSelectionMode = false,
                    message = if (allSucceeded) {
                        if (snapshot.fileClipboardMove) "已移动 $completed 项" else "已复制 $completed 项"
                    } else "已完成 $completed 项，${failures.size} 项失败：${failures.joinToString("；")}",
                    messageIsError = failures.isNotEmpty(),
                )
            }
        }
    }

    /** 重命名选中的那一条（只在**恰好选中一条**时可用）。 */
    fun renameSelectedEntry() {
        val entry = selectedEntries().singleOrNull() ?: return
        clearFileSelection()
        renameForm(entry)
    }

    /** 删除选中的那些（走同一个确认弹窗，代价按条累加）。 */
    fun deleteSelectedEntries() {
        val entries = selectedEntries()
        if (entries.isEmpty()) return
        openDeletePrompt(entries)
    }

    /** 把选中的文件附加到下一条消息。 */
    fun attachSelectedEntries() {
        val entries = selectedEntries()
        // 附加的语义是读取文件正文；目录或文件夹/文件混选时明确置灰，避免
        // 用户点下后悄悄忽略一部分选择。
        if (entries.isEmpty() || entries.any { it.directory }) return
        clearFileSelection()
        val draft = currentAttachmentDraft()
        val project = _state.value.projectPath
        viewModelScope.launch {
            var attached = 0
            val refused = mutableListOf<String>()
            entries.forEach { entry ->
                if (attachPath(entry.path, entry.name, project, draft)) attached++ else refused += entry.name
            }
            if (draft !== currentAttachmentDraft()) return@launch
            // 附加完切到对话页：附件是给「下一条消息」的，留在文件页看不到它们，
            // 用户会以为没生效。
            _state.update {
                it.copy(
                    message = if (refused.isEmpty()) "已附加 $attached 个文件"
                    else "已附加 $attached 个，${refused.size} 个读不了（${refused.joinToString("、")}）",
                    messageIsError = refused.isNotEmpty(),
                    tab = if (attached > 0) WorkspaceTab.CHAT else it.tab,
                )
            }
        }
    }

    /** 进入选择模式时用：共享存储没授权时给一个真能点的入口。 */
    fun openSharedStorageSettings() {
        val context = getApplication<android.app.Application>()
        val pkg = context.packageName
        val launched = runCatching {
            val intent = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                android.content.Intent(
                    android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    android.net.Uri.parse("package:$pkg"),
                )
            } else {
                // API 30 以下没有「所有文件访问权限」这一页，退到应用详情页。
                android.content.Intent(
                    android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:$pkg"),
                )
            }
            context.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        launched.onFailure { error ->
            // ViewModel 手里只有 Application 上下文，必须带 NEW_TASK（见 openSandbox）。
            // 有些 ROM 把这两个页面也裁掉了 —— 失败就如实说，不静默吞掉。
            _state.update {
                it.copy(
                    message = "打不开系统设置页：${error.javaClass.simpleName}。请手动到「设置 → 应用 → ZhiCode → 权限 → 文件和媒体 → 允许管理所有文件」",
                    messageIsError = true,
                )
            }
        }
    }


    /** 手动关掉当前提示（点提示条本身，或自动超时）。 */
    fun clearMessage(text: String? = null) {
        _state.update { current ->
            if (text != null && current.message != text) current
            else current.copy(message = null, messageIsError = false)
        }
    }

    companion object {
        fun clockLabel(): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

        fun formatTokens(value: Int): String = when {
            value >= 1_000_000 -> trimZero(value / 1_000_000f) + "m"
            value >= 1_000 -> trimZero(value / 1_000f) + "k"
            else -> "$value"
        }

        /** 200.0k → 200k，省出顶栏 chip 的横向空间。 */
        private fun trimZero(value: Float): String =
            if (value >= 100f || value % 1f == 0f) String.format(Locale.US, "%.0f", value)
            else String.format(Locale.US, "%.1f", value)

        /** SAF 文档附加的字节上限。 */

        /** 思考块保存字符上限。 */
        private const val THINKING_LIMIT = 160_000

        /** 单条工具实时输出的上限（原版 `liveOutput` 上限 40000）。 */
        private const val LIVE_OUTPUT_LIMIT = 40_000

        /** 内置环境安装日志保留的行数。 */
        private const val RUNTIME_LOG_MAX_LINES = 200

        /** 按下停止之后，等多久去问一次"到底停了没有"（第一档）。 */
        private const val STOP_CONFIRM_MS = 3_000L

        /** 第一档之后仍未确认时，再等多久就解锁输入框（第二档）。 */
        private const val STOP_UNLOCK_MS = 9_000L

        /** 助手气泡上保留的过程步骤条数上限（原版 12）。 */
        private const val PROCESS_STEP_LIMIT = 12

        /** 压缩摘要回显上限：摘要是给人看要点的，整段贴进对话会把记录淹掉。 */
        private const val COMPACT_SUMMARY_LIMIT = 600

        /** 引擎"没什么可压缩"时返回的前缀。 */
        private const val ENGINE_NOTHING_TO_COMPACT = "上下文已经足够精简"

        /** 文本附件（技能）拼进提示词的长度上限，与原版一致。 */

        private const val UNSET_MODEL_LABEL = "未设置"

        private fun configuredModelIdOrNull(label: String): String? =
            label.trim().takeIf { it.isNotEmpty() && it != UNSET_MODEL_LABEL }

        private fun PiThinkingLevel.toUiEffort(): EffortLevel =
            EffortLevel.entries.firstOrNull { it.wire == id } ?: EffortLevel.HIGH

        /** 同步当前供应商与模型到界面状态及已打开的设置草稿。 */
        internal fun applyResolvedActiveModel(
            state: WorkspaceUiState,
            profile: ApiProfile?,
            selectedModelId: String? = null,
            selectedEffort: EffortLevel = state.effort,
            keepProfileScope: Boolean = selectedModelId != null,
            apiKeyConfigured: Boolean = state.apiKeyConfigured,
        ): WorkspaceUiState {
            val activeModelId = selectedModelId?.let(::configuredModelIdOrNull)
                ?.takeIf { profile?.protocol != ApiProtocol.KILO_FREE || profile.resolveModel(it) != null }
                ?: profile?.model.orEmpty()
            val activeModelCfg = profile?.resolveModel(activeModelId)
                ?: activeModelId.takeIf { it.isNotBlank() }?.let { id ->
                    PiCatalogAndPresets.inferModelConfig(
                        id,
                        id,
                        profile?.protocol?.toPiFormat() ?: com.zhizhu.zhicode.pi.PiApiFormat.OPENAI_COMPLETIONS,
                    )
                }
            val supported = resolveSupportedThinkingLevels(activeModelCfg).map { it.toUiEffort() }
            val clampedEffort = clampThinkingLevel(activeModelCfg, selectedEffort.toPiLevel()).toUiEffort()
            val window = activeModelCfg?.contextWindow ?: state.contextWindow
            val nextProfileName = profile?.name ?: "未配置"
            val nextModelLabel = activeModelId.ifBlank { UNSET_MODEL_LABEL }
            return state.copy(
                profileName = nextProfileName,
                modelProfileId = profile?.id?.takeIf { keepProfileScope },
                modelLabel = nextModelLabel,
                apiKeyConfigured = apiKeyConfigured,
                contextWindow = window,
                availableEfforts = supported,
                effort = clampedEffort,
                settingsDraft = state.settingsDraft?.copy(
                    profileName = nextProfileName,
                    modelLabel = nextModelLabel,
                    contextWindow = window,
                    availableEfforts = supported,
                    effort = clampedEffort,
                ),
            )
        }

        /** `/init` 的指令**搬走了**。 */

    }
}

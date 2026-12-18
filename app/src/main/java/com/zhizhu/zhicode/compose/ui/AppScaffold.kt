package com.zhizhu.zhicode.compose.ui

import com.zhizhu.zhicode.compose.ui.pages.LocalZhiPageSet
import com.zhizhu.zhicode.compose.ui.settings.LandscapeSettings
import com.zhizhu.zhicode.compose.ui.settings.SettingsLandingPane
import com.zhizhu.zhicode.compose.ui.settings.currentSettingsSubPage
import com.zhizhu.zhicode.compose.ui.settings.openSettingsCategory
import com.zhizhu.zhicode.compose.ui.settings.LandscapeSettingsScaffold
import com.zhizhu.zhicode.compose.ui.skin.m3e.M3eNavTransition
import com.zhizhu.zhicode.compose.ui.debug.ZhiFrameTrace
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.app.Application
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStoreOwner
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.zhizhu.zhicode.compose.editor.EditorActivity
import com.zhizhu.zhicode.compose.theme.ZhiAppTheme
import com.zhizhu.zhicode.compose.theme.ZhiColors
import com.zhizhu.zhicode.compose.theme.findActivity
import com.zhizhu.zhicode.compose.model.ApiConfigState
import com.zhizhu.zhicode.compose.model.McpConfigState
import com.zhizhu.zhicode.compose.model.SearchServicesState
import com.zhizhu.zhicode.compose.model.SkillsState
import com.zhizhu.zhicode.compose.model.PiMarketState
import com.zhizhu.zhicode.compose.model.PiPluginsState
import com.zhizhu.zhicode.compose.model.RoleCardsState
import com.zhizhu.zhicode.compose.model.MemoryState
import com.zhizhu.zhicode.compose.model.SettingsDraft
import com.zhizhu.zhicode.compose.theme.ZhiThemeMode
import com.zhizhu.zhicode.compose.model.WorkspaceUiState
import com.zhizhu.zhicode.compose.runtime.OobeStep
import com.zhizhu.zhicode.compose.runtime.StartupPhase
import com.zhizhu.zhicode.compose.state.WorkspaceViewModel
import com.zhizhu.zhicode.compose.state.WorkspaceViewModelFactory
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavController
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.NavKey
import top.yukonga.miuix.kmp.nav.core.navBackStackOf
import top.yukonga.miuix.kmp.nav.core.rememberNavSystemCornerRadius
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection
import top.yukonga.miuix.kmp.nav.transition.NavTransitions

/** 应用入口：主题 + 主界面。 */
@Composable
fun ZhiCodeApp(provideViewModel: (() -> WorkspaceViewModel)? = null) {
    val context = LocalContext.current
    val initialDark = ZhiThemeMode.rememberCurrentDark(context)
    var viewModel by remember { mutableStateOf<WorkspaceViewModel?>(null) }
    var composeWorkspace by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        viewModel = provideViewModel?.invoke()
            ?: (context.findActivity() as? ViewModelStoreOwner)?.let { owner ->
                ViewModelProvider(
                    owner,
                    WorkspaceViewModelFactory(context.applicationContext as Application),
                )[WorkspaceViewModel::class.java]
            }
        withFrameNanos { }
        composeWorkspace = true
    }

    val vm = viewModel
    val state = vm?.state?.collectAsStateWithLifecycle()?.value
    val startup = vm?.startup?.collectAsStateWithLifecycle()?.value ?: StartupPhase.Loading
    val phase = if (state?.oobeOpen == true && startup == StartupPhase.Loading) StartupPhase.Idle else startup

    // 深/浅只有一处判定（见 ZhiThemeMode 的推导）：应用设置 `ThemeMode` + 系统深浅。
    val isDark = if (state != null) ZhiThemeMode.rememberCurrentDark(state.themeMode) else initialDark
    // 主题栈只有一处（theme/ZhiAppTheme.kt）：编辑器那个独立 Activity 用的是同一个，
    // 所以"应用内切主题后两屏颜色不一致"这类问题不会再出现。
    /* MIUIX 的 `WindowNavigationEventBridge()` **不挂**。 */
    // 这里**不再**挂常开的帧泵。
    StartupAnimation(
        phase = phase,
        dark = isDark,
        backdrop = if (isDark) androidx.compose.ui.graphics.Color.Black else androidx.compose.ui.graphics.Color.White,
        onOobeFaded = { vm?.finishOobeFade() },
        onOobeEntered = { vm?.enterAfterOobe() },
        onFinished = { finished -> vm?.dismissStartupAnimation(finished) },
    ) {
        if (vm != null && state != null && (composeWorkspace || phase == StartupPhase.Idle)) {
            ZhiAppTheme(theme = state.themeSettings) {
                ZhiCodeScreen(state = state, viewModel = vm, isDark = isDark)
            }
        }
    }
    // 协议页独立于引导与流光：引导点「完成」后先读协议，同意才继续流光特效。
    if (vm != null && state != null && state.agreementPromptOpen) {
        ZhiAppTheme(theme = state.themeSettings) {
            com.zhizhu.zhicode.compose.ui.skin.miuix.AgreementPage(
                onAccept = vm::acceptAgreementThenContinue,
            )
        }
    }
}

@Composable
private fun ZhiCodeScreen(
    state: WorkspaceUiState,
    viewModel: WorkspaceViewModel,
    isDark: Boolean,
) {
    val geometry = rememberAdaptiveWorkspaceGeometry()
    val wide = geometry.wide

    // 刘海策略走窗口属性（见 MainActivity.applyIgnoreNotch）：设置一变就立刻刷新。
    val activity = LocalContext.current.findActivity()
    val ignoreCutout = state.themeSettings.ignoreDisplayCutout
    LaunchedEffect(activity, ignoreCutout) {
        (activity as? com.zhizhu.zhicode.compose.MainActivity)?.applyIgnoreNotch(ignoreCutout)
    }

    // 帧耗时测量的出口：结果以一条 INFO 消息落在对话流里（仅 debug 构建会触发）。
    val traceContext = LocalContext.current
    LaunchedEffect(viewModel) {
        // 主落点：filesDir（沙箱里宿主机可直接读，路径见上面注释）。
        ZhiFrameTrace.bindLogFile(
            java.io.File(traceContext.filesDir, "zhi-frame.log"),
            // 第二落点：`Android/media/<包名>/`。
            shared = traceContext.getExternalMediaDirs()?.firstOrNull()?.let { dir ->
                runCatching {
                    dir.mkdirs()
                    java.io.File(dir, "zhi-frame.log")
                }.getOrNull()
            },
        )
        ZhiFrameTrace.sink = { line -> viewModel.reportExternalEvent("帧耗时", line) }
    }

    // 每秒汇总一次重组计数（仅 debug 构建真的执行；release 里 `ZhiFrameTrace.enabled` 为假）。
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(1000L)
            ZhiFrameTrace.flushRecomposeCounts()
        }
    }

    // 各整页在退出动画期间的「最后内容」缓存（见下方 settingsUi / apiUi 的说明）。
    var lastSettingsDraft by remember { mutableStateOf<SettingsDraft?>(null) }
    var lastApiConfig by remember { mutableStateOf<ApiConfigState?>(null) }
    var lastMcpConfig by remember { mutableStateOf<McpConfigState?>(null) }
    var lastSearchServices by remember { mutableStateOf<SearchServicesState?>(null) }
    var lastSkills by remember { mutableStateOf<SkillsState?>(null) }
    var lastPiPlugins by remember { mutableStateOf<PiPluginsState?>(null) }
    var lastPiMarket by remember { mutableStateOf<PiMarketState?>(null) }
    var lastRoleCards by remember { mutableStateOf<RoleCardsState?>(null) }
    var lastMemory by remember { mutableStateOf<MemoryState?>(null) }
    var lastSubagentRun by remember { mutableStateOf<String?>(null) }

    // ---- 编辑器（独立 Activity）
    val context = LocalContext.current
    val editorLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) viewModel.refreshFiles()
    }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/gzip"),
    ) { uri -> uri?.let(viewModel::exportSessionTo) }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let(viewModel::importSessionFrom) }
    LaunchedEffect(state.pendingEditorOpen) {
        val path = state.pendingEditorOpen ?: return@LaunchedEffect
        viewModel.consumePendingEditorOpen()
        editorLauncher.launch(EditorActivity.intent(context, path))
    }

    // 每页保留「最后一次非空状态」：关闭动作会先把状态置空，而退出动画还要跑
    // 几百毫秒，没有保留值那段时间页面内容会整个闪没（只剩空背景）。
    val settingsUi = state.settingsDraft ?: lastSettingsDraft
    lastSettingsDraft = settingsUi
    val apiUi = state.apiConfig ?: lastApiConfig
    lastApiConfig = apiUi
    val mcpUi = state.mcpConfig ?: lastMcpConfig
    lastMcpConfig = mcpUi
    val searchServicesUi = state.searchServices ?: lastSearchServices
    lastSearchServices = searchServicesUi
    val skillsUi = state.skills ?: lastSkills
    lastSkills = skillsUi
    val piPluginsUi = state.piPlugins ?: lastPiPlugins
    lastPiPlugins = piPluginsUi
    val piMarketUi = state.piMarket ?: lastPiMarket
    lastPiMarket = piMarketUi
    val roleCardsUi = state.roleCards ?: lastRoleCards
    lastRoleCards = roleCardsUi
    val memoryUi = state.memory ?: lastMemory
    lastMemory = memoryUi
    val subagentRun = state.subagentOpenRun ?: lastSubagentRun
    lastSubagentRun = subagentRun


    // 玻璃对象分两层，因为捕获节点不能包含自己
    val glassMain = rememberGlass()
    val glass = rememberGlass()

    /* 页面组的解析必须落在每个 NavDisplay entry 的内部（读取 `LocalZhiPageSet.current`） */

    val oobeRequired = remember(state.oobeOpen) {
        com.zhizhu.zhicode.compose.data.OobeStore.isRequired(context)
    }

    // UI 重构（S1/S2）：顶栏迁入官方 `topBar` 槽位（与 Miuix example 的
    val nav = remember {
        NavController(
            navBackStackOf(if (state.oobeOpen && oobeRequired) AppKey.Oobe else AppKey.Workspace)
        )
    }

    // 由 ViewModel 状态派生的「期望栈」：VM 仍是打开/关闭的唯一入口，
    // 这里只把它翻译成栈，增量 reconcile —— pop 触发弹出动画、push 触发推入动画。
    val desiredStack: List<NavKey> = remember(state, oobeRequired) {
        buildAppBackStack(state, oobeRequired = oobeRequired)
    }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(desiredStack, state.tab, state.sidebarOpen) {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }
    LaunchedEffect(desiredStack) {
        reconcileBackStack(nav.backStack, desiredStack)
    }


    // ---- 正交效果层（圆角裁剪 + 调暗）与手势返回方向 
    val navCornerRadius = rememberNavSystemCornerRadius()
    val navBackdrop = ZhiColors.backdrop()
    val reducedVisuals = LegacyVisualPolicy.usesReducedVisuals()
    val navEffects = remember(navCornerRadius, navBackdrop, reducedVisuals) {
        if (reducedVisuals) NavDisplayEffects.None else NavDisplayEffects(
            cornerClipRadius = navCornerRadius,
            dimAmount = 0.5f,
            backdropColor = navBackdrop,
        )
    }
    // 滑动关闭是 **opt-in**（Miuix 默认全关）。
    val swipeBack: NavSwipeDirection? = if (!reducedVisuals && state.themeSettings.edgeSwipeBack) {
        when (LocalLayoutDirection.current) {
            LayoutDirection.Rtl -> NavSwipeDirection.RightToLeft
            else -> NavSwipeDirection.LeftToRight
        }
    } else {
        null
    }

    // 整页（设置 / 二级页 / UI 调试）底部的反馈条数据源。
    val pageFeedback = remember(state.message, state.messageIsError, viewModel) {
        PageFeedbackData(
            message = state.message,
            isError = state.messageIsError,
            onDismiss = viewModel::clearMessage,
        )
    }

    // 双栏下只登记当前分类与编辑态守卫，侧栏在导航容器外。
    val settingsLayout: @Composable (NavKey, @Composable () -> Unit) -> Unit = { route, content ->
        LandscapeSettings(geometry.splitSettings, geometry.widthDp, route, state, viewModel, content)
    }

    var oobeEntryVisible by remember { mutableStateOf(false) }
    val anchorSidebar = shouldAnchorLandscapeSettings(state, geometry.splitSettings, oobeEntryVisible)

    val displayStack = nav.backStack

    CompositionLocalProvider(
        LocalPageFeedback provides pageFeedback,
        LocalActionBusy provides state.inFlight,
        LocalComposerCamera provides rememberComposerCamera(viewModel),
    ) {
    val navHost: @Composable () -> Unit = {
    NavDisplay(
        backStack = displayStack,
        modifier = Modifier.fillMaxSize(),
        transition = when {
            reducedVisuals -> LegacyFadeNavTransition.transition
            LocalZhiPageSet.current.isM3e -> M3eNavTransition.transition
            else -> NavTransitions.MiuixDefault
        },
        effects = navEffects,
        onBack = {
            // 系统返回：按当前栈顶逐级回退，并同步关掉 VM 的对应状态。
            val live = viewModel.state.value
            when {
                live.oobeOpen -> when {
                    live.apiConfig != null -> viewModel.closeApiConfig()
                    live.oobeStep != OobeStep.PERMISSIONS -> viewModel.goBackOobeStep()
                    !com.zhizhu.zhicode.compose.data.OobeStore.isRequired(context) ->
                        commitReopenedOobeBack(displayStack, viewModel::dismissReopenedOobe)
                }
                live.uiDebugOpen -> viewModel.closeUiDebug()
                live.updatePageOpen -> viewModel.closeUpdate()
                live.privacyOpen -> viewModel.closePrivacy()
                live.licensesOpen -> viewModel.closeLicenses()
                live.developersOpen -> viewModel.closeDevelopers()
                live.aboutOpen -> viewModel.closeAbout()
                live.promptsOpen -> viewModel.closePrompts()
                live.apiConfig != null -> viewModel.closeApiConfig()
                live.mcpConfig != null -> viewModel.closeMcpConfig()
                live.piMarket != null -> viewModel.closePiMarket()
                live.piPlugins != null -> viewModel.closePiPlugins()
                live.searchServices != null -> viewModel.closeSearchServices()
                live.skills != null -> viewModel.closeSkills()
                live.roleCards != null -> viewModel.closeRoleCards()
                live.memory != null -> viewModel.closeMemory()
                live.themePageOpen -> viewModel.closeThemePage()
                live.chatDisplayOpen -> viewModel.closeChatDisplay()
                live.subagentOpenRun != null -> viewModel.closeSubagentSession()
                live.subagentSettingsOpen -> viewModel.closeSubagentSettings()
                live.settingsOpen -> viewModel.closeSettings()
            }
        },
    ) {
        val oobeSwipeDismiss = if (!oobeRequired && state.oobeStep == OobeStep.PERMISSIONS) {
            swipeBack
        } else {
            null
        }
        entry<AppKey.Oobe>(swipeDismiss = oobeSwipeDismiss) {
            DisposableEffect(Unit) {
                oobeEntryVisible = true
                onDispose { oobeEntryVisible = false }
            }
            NavigationBackHandler(
                state = rememberNavigationEventState(NavigationEventInfo.None),
                isBackEnabled = handlesOobeStepBack(state, displayStack.lastOrNull()),
                onBackCompleted = {
                    if (handlesOobeStepBack(viewModel.state.value, displayStack.lastOrNull())) {
                        viewModel.goBackOobeStep()
                    }
                },
            )
            LocalZhiPageSet.current.Oobe(state = state, viewModel = viewModel)
        }
        entry<AppKey.Workspace> {
            // 双栏时工作区被左栏覆盖，自带的侧栏会和锚定栏重叠。
            if (!anchorSidebar) {
                LocalZhiPageSet.current.Workspace(
                    state = state,
                    viewModel = viewModel,
                    isDark = isDark,
                    wide = wide,
                    glass = glass,
                    glassMain = glassMain,
                )
            }
        }
        entry<AppKey.SubagentSession>(swipeDismiss = swipeBack) {
            com.zhizhu.zhicode.compose.ui.chat.SubagentSessionPage(
                activity = subagentRun?.let { state.subagents[it] },
                view = state.subagentView,
                onBack = viewModel::closeSubagentSession,
            )
        }
        // 设置页与它的二级页开启边缘滑动返回（Miuix 的 opt-in）；root 工作区不开 ——
        // 它下面没有可回退的页，而内部已经有侧栏抽屉与面板切换在横向上处理手势。
        entry<SettingsKey.Hub>(swipeDismiss = swipeBack) {
            // 双栏时设置主页本体在左栏，仅在自身是栈顶时给右栏一个落点。
            if (anchorSidebar) {
                if (nav.backStack.lastOrNull() == SettingsKey.Hub) {
                    SettingsLandingPane()
                }
            } else {
                settingsLayout(SettingsKey.Hub) {
                    LocalZhiPageSet.current.Settings(
                        draft = settingsUi,
                        viewModel = viewModel,
                        extensions = state.extensions,
                    )
                }
            }
        }
        val apiSwipeDismiss = if (apiUi?.form?.let { !it.pickingPreset && it.dirty } == true) NavSwipeDirection.None else swipeBack
        entry<SettingsKey.Api>(swipeDismiss = apiSwipeDismiss) {
            settingsLayout(SettingsKey.Api) {
                LocalZhiPageSet.current.ApiConfig(config = apiUi, viewModel = viewModel)
            }
        }
        entry<SettingsKey.Search>(swipeDismiss = swipeBack) {
            settingsLayout(SettingsKey.Search) {
                LocalZhiPageSet.current.SearchServices(state = searchServicesUi, viewModel = viewModel)
            }
        }
        entry<SettingsKey.Mcp>(swipeDismiss = swipeBack) {
            settingsLayout(SettingsKey.Mcp) {
                LocalZhiPageSet.current.McpConfig(config = mcpUi, viewModel = viewModel)
            }
        }
        entry<SettingsKey.PiPlugins>(swipeDismiss = swipeBack) {
            settingsLayout(SettingsKey.PiPlugins) {
                LocalZhiPageSet.current.PiPlugins(state = piPluginsUi, viewModel = viewModel)
            }
        }
        entry<SettingsKey.PiMarket>(swipeDismiss = swipeBack) {
            settingsLayout(SettingsKey.PiMarket) {
                LocalZhiPageSet.current.PiMarket(state = piMarketUi, viewModel = viewModel)
            }
        }
        entry<SettingsKey.Skills>(swipeDismiss = swipeBack) {
            settingsLayout(SettingsKey.Skills) {
                LocalZhiPageSet.current.Skills(state = skillsUi, viewModel = viewModel)
            }
        }
        entry<SettingsKey.RoleCards>(swipeDismiss = swipeBack) {
            settingsLayout(SettingsKey.RoleCards) {
                LocalZhiPageSet.current.RoleCards(state = roleCardsUi, viewModel = viewModel)
            }
        }
        entry<SettingsKey.Memory>(swipeDismiss = swipeBack) {
            settingsLayout(SettingsKey.Memory) {
                LocalZhiPageSet.current.Memory(state = memoryUi, viewModel = viewModel)
            }
        }
        entry<SettingsKey.Theme>(swipeDismiss = swipeBack) {
            settingsLayout(SettingsKey.Theme) {
                LocalZhiPageSet.current.Theme(theme = state.themeSettings, viewModel = viewModel)
            }
        }
        entry<SettingsKey.ChatDisplay>(swipeDismiss = swipeBack) {
            settingsLayout(SettingsKey.ChatDisplay) {
                LocalZhiPageSet.current.ChatDisplay(theme = state.themeSettings, viewModel = viewModel)
            }
        }
        entry<SettingsKey.Subagents>(swipeDismiss = swipeBack) {
            settingsLayout(SettingsKey.Subagents) {
                com.zhizhu.zhicode.compose.ui.settings.SubagentSettingsPage(
                    draft = settingsUi,
                    onChange = viewModel::applySettingsDraft,
                    onBack = viewModel::closeSubagentSettings,
                )
            }
        }
        entry<SettingsKey.Prompts>(swipeDismiss = swipeBack) {
            settingsLayout(SettingsKey.Prompts) {
                LocalZhiPageSet.current.Prompts(state = state, viewModel = viewModel)
            }
        }
        entry<AppKey.About>(swipeDismiss = swipeBack) {
            settingsLayout(AppKey.About) {
                LocalZhiPageSet.current.About(update = state.update, viewModel = viewModel)
            }
        }
        entry<AppKey.Update>(swipeDismiss = swipeBack) {
            settingsLayout(AppKey.Update) {
                LocalZhiPageSet.current.Update(state = state.update, viewModel = viewModel)
            }
        }
        entry<AppKey.Licenses>(swipeDismiss = swipeBack) {
            settingsLayout(AppKey.Licenses) {
                LocalZhiPageSet.current.Licenses(viewModel = viewModel)
            }
        }
        entry<AppKey.Developers>(swipeDismiss = swipeBack) {
            settingsLayout(AppKey.Developers) {
                LocalZhiPageSet.current.Developers(viewModel = viewModel)
            }
        }
        entry<AppKey.Privacy>(swipeDismiss = swipeBack) {
            settingsLayout(AppKey.Privacy) {
                LocalZhiPageSet.current.Privacy(viewModel = viewModel)
            }
        }
        // UI 调试整页（仅 debug 构建有入口）。它拿的是**真实 state 与 ViewModel**：
        // 页面里的输入器、各浮层入口都是真能用的，不是静态贴图。
        entry<AppKey.UiDebug>(swipeDismiss = swipeBack) {
            LocalZhiPageSet.current.UiDebug(
                state = state,
                viewModel = viewModel,
                glass = glass,
                onExportSession = { name -> exportLauncher.launch(name) },
                onImportSession = { importLauncher.launch(arrayOf("application/gzip", "application/octet-stream", "*/*")) },
            )
        }
    }
    }
    // 右栏详情直接渲染当前页，与导航栈里是同一份实现。
    val settingsDetail: @Composable (NavKey) -> Unit = { route ->
        when (route) {
            SettingsKey.Api -> LocalZhiPageSet.current.ApiConfig(config = apiUi, viewModel = viewModel)
            SettingsKey.Search -> LocalZhiPageSet.current.SearchServices(state = searchServicesUi, viewModel = viewModel)
            SettingsKey.Mcp -> LocalZhiPageSet.current.McpConfig(config = mcpUi, viewModel = viewModel)
            SettingsKey.PiPlugins -> LocalZhiPageSet.current.PiPlugins(state = piPluginsUi, viewModel = viewModel)
            SettingsKey.Skills -> LocalZhiPageSet.current.Skills(state = skillsUi, viewModel = viewModel)
            SettingsKey.RoleCards -> LocalZhiPageSet.current.RoleCards(state = roleCardsUi, viewModel = viewModel)
            SettingsKey.Memory -> LocalZhiPageSet.current.Memory(state = memoryUi, viewModel = viewModel)
            SettingsKey.Theme -> LocalZhiPageSet.current.Theme(theme = state.themeSettings, viewModel = viewModel)
            SettingsKey.ChatDisplay -> LocalZhiPageSet.current.ChatDisplay(theme = state.themeSettings, viewModel = viewModel)
            SettingsKey.Subagents -> com.zhizhu.zhicode.compose.ui.settings.SubagentSettingsPage(
                draft = settingsUi,
                onChange = viewModel::applySettingsDraft,
                onBack = viewModel::closeSubagentSettings,
            )
            SettingsKey.Prompts -> LocalZhiPageSet.current.Prompts(state = state, viewModel = viewModel)
            AppKey.About -> LocalZhiPageSet.current.About(update = state.update, viewModel = viewModel)
            AppKey.Update -> LocalZhiPageSet.current.Update(state = state.update, viewModel = viewModel)
            AppKey.Licenses -> LocalZhiPageSet.current.Licenses(viewModel = viewModel)
            AppKey.Developers -> LocalZhiPageSet.current.Developers(viewModel = viewModel)
            AppKey.Privacy -> LocalZhiPageSet.current.Privacy(viewModel = viewModel)
            else -> SettingsLandingPane()
        }
    }

    if (anchorSidebar) {
        LandscapeSettingsScaffold(
            widthDp = geometry.widthDp,
            // 左栏直接复用竖屏设置主页，版式与行为一致。
            directory = {
                LocalZhiPageSet.current.Settings(
                    draft = settingsUi,
                    viewModel = viewModel,
                    extensions = state.extensions,
                    showBack = false,
                    splitPane = true,
                    // 先清掉其他二级页，右栏才会切到新选中的那页。
                    onNavigate = { target -> openSettingsCategory(state, SettingsKey.Hub, target, viewModel) },
                )
            },
            // 右栏只渲染当前页，不经过导航栈。
            content = {
                val subPage = currentSettingsSubPage(state)
                if (subPage == null) {
                    SettingsLandingPane()
                } else {
                    settingsDetail(subPage)
                }
            },
        )
    } else {
        navHost()
    }
    }
}




// ------------------------------------------------------------------ 栈构建与同步

internal fun buildAppBackStack(
    state: WorkspaceUiState,
    oobeRequired: Boolean,
): List<NavKey> = buildList {
    if (state.oobeOpen && oobeRequired) {
        add(AppKey.Oobe)
        if (state.apiConfig != null) add(SettingsKey.Api)
        return@buildList
    }
    add(AppKey.Workspace)
    if (!state.oobeOpen && state.subagentOpenRun != null) add(AppKey.SubagentSession)
    if (state.settingsOpen) add(SettingsKey.Hub)
    if (!state.oobeOpen) {
        when {
            // 市场从插件页打开，叠在它上面，先判它才不会被打回插件页。
            state.piMarket != null -> add(SettingsKey.PiMarket)
            state.apiConfig != null -> add(SettingsKey.Api)
            state.mcpConfig != null -> add(SettingsKey.Mcp)
            state.piPlugins != null -> add(SettingsKey.PiPlugins)
            state.searchServices != null -> add(SettingsKey.Search)
            state.skills != null -> add(SettingsKey.Skills)
            state.roleCards != null -> add(SettingsKey.RoleCards)
            state.memory != null -> add(SettingsKey.Memory)
            state.themePageOpen -> add(SettingsKey.Theme)
            state.chatDisplayOpen -> add(SettingsKey.ChatDisplay)
            state.settingsOpen && state.subagentSettingsOpen -> add(SettingsKey.Subagents)
        }
        if (state.promptsOpen) add(SettingsKey.Prompts)
    }
    if (state.aboutOpen) {
        add(AppKey.About)
        if (state.developersOpen) add(AppKey.Developers)
        if (state.licensesOpen) add(AppKey.Licenses)
        if (state.privacyOpen) add(AppKey.Privacy)
        if (state.updatePageOpen) add(AppKey.Update)
    }
    if (state.uiDebugOpen) add(AppKey.UiDebug)
    if (state.oobeOpen) {
        add(AppKey.Oobe)
        if (state.apiConfig != null) add(SettingsKey.Api)
    }
}

internal fun <T> reconcileBackStack(stack: MutableList<T>, desired: List<T>) {
    if (desired.isEmpty()) return
    var commonPrefix = 0
    while (commonPrefix < stack.size && commonPrefix < desired.size && stack[commonPrefix] == desired[commonPrefix]) {
        commonPrefix++
    }
    if (commonPrefix == 0 && stack.size == 1 && desired.size == 1) {
        if (stack[0] != desired[0]) stack[0] = desired[0]
        return
    }
    while (stack.size > commonPrefix) {
        stack.removeAt(stack.lastIndex)
    }
    for (i in commonPrefix until desired.size) {
        stack.add(desired[i])
    }
}

internal fun commitReopenedOobeBack(stack: MutableList<NavKey>, onDismiss: () -> Unit) {
    if (stack.size < 2 || stack.last() != AppKey.Oobe) return
    stack.removeAt(stack.lastIndex)
    onDismiss()
}

internal fun handlesOobeStepBack(state: WorkspaceUiState, top: NavKey?): Boolean =
    top == AppKey.Oobe && state.oobeOpen && state.apiConfig == null && state.oobeStep != OobeStep.PERMISSIONS

internal fun shouldAnchorLandscapeSettings(
    state: WorkspaceUiState,
    splitSettings: Boolean,
    oobeEntryVisible: Boolean,
): Boolean = splitSettings && state.settingsOpen && !state.oobeOpen && !oobeEntryVisible &&
    state.apiConfig?.standalone != true

// ------------------------------------------------------------------ 页面栈 key

/** 应用根页。 */
internal sealed interface AppKey : NavKey {
    data object Oobe : AppKey
    data object Workspace : AppKey
    data object SubagentSession : AppKey

    /** UI 调试整页（debug 构建的设置页里有入口）。 */
    data object UiDebug : AppKey

    /** 关于页与第三方许可页。 */
    data object About : AppKey
    data object Licenses : AppKey
    data object Developers : AppKey

    /** 隐私政策。与 [Licenses] 平级：都从关于页进，压在关于之上。 */
    data object Privacy : AppKey

    /** 「检查更新」。 */
    data object Update : AppKey
}

/** 设置相关页面：hub 与各二级页。 */
internal sealed interface SettingsKey : NavKey {
    data object Hub : SettingsKey
    data object Api : SettingsKey
    data object Mcp : SettingsKey
    data object PiPlugins : SettingsKey
    data object PiMarket : SettingsKey
    data object Search : SettingsKey
    data object Skills : SettingsKey
    data object RoleCards : SettingsKey
    data object Memory : SettingsKey
    data object Prompts : SettingsKey
    data object Theme : SettingsKey

    /** 聊天显示（自定义字体 + 正文字号）。 */
    data object ChatDisplay : SettingsKey
    data object Subagents : SettingsKey
}


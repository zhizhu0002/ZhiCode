package com.zhizhu.zhicode.compose.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.model.WorkspaceUiState
import com.zhizhu.zhicode.compose.state.WorkspaceViewModel
import com.zhizhu.zhicode.compose.ui.AppKey
import com.zhizhu.zhicode.compose.ui.SettingsKey
import com.zhizhu.zhicode.compose.ui.ZhiVerticalDivider
import com.zhizhu.zhicode.compose.ui.buildAppBackStack
import com.zhizhu.zhicode.compose.ui.core.LocalSkinTokens
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.navigation3.runtime.NavKey

/** 当前打开的设置子页，深层优先（许可/隐私先于「关于」）。 */
internal fun currentSettingsSubPage(state: WorkspaceUiState): NavKey? = when {
    state.oobeOpen -> null
    // 「关于」的下一层
    state.licensesOpen -> AppKey.Licenses
    state.privacyOpen -> AppKey.Privacy
    state.developersOpen -> AppKey.Developers
    state.updatePageOpen -> AppKey.Update
    state.aboutOpen -> AppKey.About
    // 设置主页的下一层
    state.apiConfig != null -> SettingsKey.Api
    state.mcpConfig != null -> SettingsKey.Mcp
    state.piPlugins != null -> SettingsKey.PiPlugins
    state.searchServices != null -> SettingsKey.Search
    state.skills != null -> SettingsKey.Skills
    state.roleCards != null -> SettingsKey.RoleCards
    state.memory != null -> SettingsKey.Memory
    state.themePageOpen -> SettingsKey.Theme
    state.chatDisplayOpen -> SettingsKey.ChatDisplay
    state.subagentSettingsOpen -> SettingsKey.Subagents
    state.promptsOpen -> SettingsKey.Prompts
    else -> null
}

/** 当前栈顶属于哪个分类，主页自身也是分类。 */
internal fun settingsCategory(route: NavKey): NavKey? = when (route) {
    AppKey.Update, AppKey.Licenses, AppKey.Developers, AppKey.Privacy -> AppKey.About
    SettingsKey.Hub -> SettingsKey.Hub
    SettingsKey.Api, SettingsKey.Theme, SettingsKey.ChatDisplay, SettingsKey.Search,
    SettingsKey.Subagents, SettingsKey.Prompts, SettingsKey.Mcp, SettingsKey.PiPlugins,
    SettingsKey.Skills, SettingsKey.RoleCards, SettingsKey.Memory, AppKey.About,
    -> route
    else -> null
}

internal fun canSwitchSettingsCategory(state: WorkspaceUiState, from: NavKey): Boolean {
    if (!state.settingsOpen || state.oobeOpen || state.inFlight.isNotEmpty()) return false
    val stack = buildAppBackStack(state, oobeRequired = false)
    if (stack.lastOrNull() != from) return false
    if (from != SettingsKey.Hub && stack.getOrNull(stack.lastIndex - 1) != SettingsKey.Hub) return false
    return when (from) {
        SettingsKey.Api -> state.apiConfig?.run {
            !standalone && !loading && form == null && subscriptionLogin == null && workBuddyLogin == null && traeLogin == null
        } == true
        SettingsKey.Search -> state.searchServices?.run { !loading && form == null } == true
        SettingsKey.Mcp -> state.mcpConfig?.run { !loading && form == null && importText == null && authBusyServer == null } == true
        SettingsKey.PiPlugins -> state.piPlugins?.run {
            !loading && busyAction == null && detailKey == null && installDraft == null && gitPrompt == null
        } == true
        SettingsKey.Skills -> state.skills?.run {
            !loading && detail == null && createForm == null && editing == null && fileDraft == null && urlDraft == null
        } == true
        SettingsKey.RoleCards -> state.roleCards?.run { !loading && editor == null } == true
        SettingsKey.Memory -> state.memory?.run { !loading && editing == null } == true
        else -> settingsCategory(from) == from
    }
}

/** 切到另一个分类：先关掉所有二级页，再打开目标页。 */
internal fun openSettingsCategory(state: WorkspaceUiState, from: NavKey, target: String, viewModel: WorkspaceViewModel): Boolean {
    if (!state.settingsOpen || state.oobeOpen || state.inFlight.isNotEmpty()) return false
    if (target == "searchServices" && !state.settings.webSearchEnabled) return false
    // 并行字段且 buildAppBackStack 只取首个命中项，切换前必须清空。
    closeAllSubPages(viewModel)
    if (target.isNotEmpty()) viewModel.navigateFromSettings(target)
    return true
}

/** 关掉全部设置二级页，只留设置主页，不走带落盘副作用的关闭函数。 */
private fun closeAllSubPages(vm: WorkspaceViewModel) {
    vm.dismissSettingsSubPages()
}

/** 双栏外壳：左栏锚定（调用方传入竖屏设置主页本体），右栏是详情容器。 */
@Composable
internal fun LandscapeSettingsScaffold(
    widthDp: Int,
    directory: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = LocalSkinTokens.current
    val directoryWidth = MiSettingsSpec.directoryWidth(widthDp).dp
    Row(Modifier.fillMaxSize()) {
        // 安全区由各栏自己的 Scaffold 处理，这里不再补内边距。
        // 左栏固定宽度：左栏是竖屏主页本体，不夹住会把右栏挤出屏幕。
        Box(
            Modifier.width(directoryWidth)
                .widthIn(max = directoryWidth)
                .fillMaxHeight(),
        ) {
            directory()
        }
        ZhiVerticalDivider(thickness = 1.dp, color = colors.divider)
        // 右栏铺不透明底色并裁切，避免转场时下层页面盖住左栏。
        Box(
            Modifier.weight(1f).fillMaxHeight()
                .background(MaterialTheme.colorScheme.surface)
                .clipToBounds(),
        ) {
            CompositionLocalProvider(LocalSplitPaneSettings provides true) { content() }
        }
    }
}

@Composable
internal fun SettingsLandingPane() {
    val colors = LocalSkinTokens.current
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        androidx.compose.foundation.Image(
            painter = androidx.compose.ui.res.painterResource(com.zhizhu.zhicode.compose.R.drawable.ic_launcher_legacy),
            contentDescription = null,
            modifier = Modifier.size(64.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = com.zhizhu.zhicode.compose.theme.LocalThemeSettings.current.resolvedTopBrand,
            color = colors.onSurface,
            fontSize = MiSettingsSpec.TitleSize,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = com.zhizhu.zhicode.compose.BuildConfig.VERSION_NAME,
            color = colors.onSurfaceVariant,
            fontSize = MiSettingsSpec.SummarySize,
        )
        Spacer(Modifier.height(20.dp))
        Text(
            text = "从左侧选择一项开始配置",
            color = colors.onSurfaceVariant,
            fontSize = MiSettingsSpec.SummarySize,
        )
    }
}

/** 单栏设置：内容自己带整页骨架。 */
@Composable
internal fun LandscapeSettings(
    enabled: Boolean,
    widthDp: Int,
    route: NavKey,
    state: WorkspaceUiState,
    viewModel: WorkspaceViewModel,
    content: @Composable () -> Unit,
) {
    // 双栏时二级页在右栏独立容器里渲染（见 AppScaffold），不走这条单栏路径。
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalSplitPaneSettings provides false) { content() }
    }
}

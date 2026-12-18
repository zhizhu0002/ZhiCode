package com.zhizhu.zhicode.compose.ui.pages

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import com.zhizhu.zhicode.compose.data.ThemeSettings
import com.zhizhu.zhicode.compose.editor.EditorViewModel
import com.zhizhu.zhicode.compose.model.ApiConfigState
import com.zhizhu.zhicode.compose.model.ExtensionSummary
import com.zhizhu.zhicode.compose.model.McpConfigState
import com.zhizhu.zhicode.compose.model.MemoryState
import com.zhizhu.zhicode.compose.model.PiMarketState
import com.zhizhu.zhicode.compose.model.PiPluginsState
import com.zhizhu.zhicode.compose.model.RoleCardsState
import com.zhizhu.zhicode.compose.model.SearchServicesState
import com.zhizhu.zhicode.compose.model.SettingsDraft
import com.zhizhu.zhicode.compose.model.SkillsState
import com.zhizhu.zhicode.compose.model.UpdateUiState
import com.zhizhu.zhicode.compose.model.WorkspaceUiState
import com.zhizhu.zhicode.compose.state.WorkspaceViewModel
import com.zhizhu.zhicode.compose.ui.Glass
import com.zhizhu.zhicode.compose.ui.TopBarState
import com.zhizhu.zhicode.compose.theme.ZhiColors
import com.zhizhu.zhicode.compose.theme.ZhiRadius
import com.zhizhu.zhicode.compose.ui.skin.m3e.Material3ExpressivePageSet

interface ZhiPageSet {
    val id: String
    val isM3e: Boolean get() = id == M3E_PAGE_SET_ID
    val name: String
    val cardCorner: Dp get() = ZhiRadius.card
    val innerCorner: Dp get() = ZhiRadius.inner

    @Composable
    fun cardSurface(): Color = ZhiColors.cardSurface()

    @Composable
    fun Workspace(
        state: WorkspaceUiState,
        viewModel: WorkspaceViewModel,
        isDark: Boolean,
        wide: Boolean,
        glass: Glass,
        glassMain: Glass,
    )

    @Composable
    fun Settings(
        draft: SettingsDraft?,
        viewModel: WorkspaceViewModel,
        extensions: ExtensionSummary,
        showBack: Boolean = true,
        onNavigate: ((String) -> Unit)? = null,
        splitPane: Boolean = false,
    )

    @Composable
    fun Theme(theme: ThemeSettings, viewModel: WorkspaceViewModel)

    @Composable
    fun ChatDisplay(theme: ThemeSettings, viewModel: WorkspaceViewModel)

    @Composable
    fun Prompts(state: WorkspaceUiState, viewModel: WorkspaceViewModel)

    @Composable
    fun ApiConfig(config: ApiConfigState?, viewModel: WorkspaceViewModel)

    @Composable
    fun SearchServices(state: SearchServicesState?, viewModel: WorkspaceViewModel)

    @Composable
    fun McpConfig(config: McpConfigState?, viewModel: WorkspaceViewModel)

    @Composable
    fun PiPlugins(state: PiPluginsState?, viewModel: WorkspaceViewModel)

    @Composable
    fun PiMarket(state: PiMarketState?, viewModel: WorkspaceViewModel)

    @Composable
    fun Skills(state: SkillsState?, viewModel: WorkspaceViewModel)

    @Composable
    fun RoleCards(state: RoleCardsState?, viewModel: WorkspaceViewModel)

    @Composable
    fun Memory(state: MemoryState?, viewModel: WorkspaceViewModel)

    @Composable
    fun About(update: UpdateUiState, viewModel: WorkspaceViewModel)

    @Composable
    fun Update(state: UpdateUiState, viewModel: WorkspaceViewModel)

    @Composable
    fun Licenses(viewModel: WorkspaceViewModel)

    @Composable
    fun Developers(viewModel: WorkspaceViewModel)

    @Composable
    fun Privacy(viewModel: WorkspaceViewModel)

    @Composable
    fun Oobe(state: WorkspaceUiState, viewModel: WorkspaceViewModel)

    @Composable
    fun WideTopBar(
        state: WorkspaceUiState,
        viewModel: WorkspaceViewModel,
        onOpenSidebar: () -> Unit,
        onSettings: () -> Unit,
        modifier: Modifier = Modifier,
    )

    @Composable
    fun SandboxBoard(onExit: () -> Unit)

    @Composable
    fun Editor(viewModel: EditorViewModel, onExit: () -> Unit)

    @Composable
    fun UiDebug(
        state: WorkspaceUiState,
        viewModel: WorkspaceViewModel,
        glass: Glass,
        onExportSession: (String) -> Unit,
        onImportSession: () -> Unit,
    )

    @Composable
    fun ChatContent(
        state: WorkspaceUiState,
        viewModel: WorkspaceViewModel,
        wide: Boolean,
        modifier: Modifier,
        glass: Glass,
    )

    @Composable
    fun FilesContent(
        state: WorkspaceUiState,
        viewModel: WorkspaceViewModel,
        modifier: Modifier,
    )

    @Composable
    fun TerminalContent(
        state: WorkspaceUiState,
        viewModel: WorkspaceViewModel,
        modifier: Modifier,
    )
}

const val M3E_PAGE_SET_ID: String = "m3_expressive"

object ZhiPageSets {
    val all: List<ZhiPageSet> = listOf(Material3ExpressivePageSet)
    val default: ZhiPageSet get() = Material3ExpressivePageSet

    fun byId(id: String?): ZhiPageSet = all.firstOrNull { it.id == id } ?: default
}

val LocalZhiPageSet = staticCompositionLocalOf<ZhiPageSet> { Material3ExpressivePageSet }

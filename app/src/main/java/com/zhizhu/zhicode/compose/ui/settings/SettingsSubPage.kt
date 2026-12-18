package com.zhizhu.zhicode.compose.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.ui.PageFeedbackSlot
import com.zhizhu.zhicode.compose.ui.ZhiIcons
import com.zhizhu.zhicode.compose.ui.ZhiMotion
import com.zhizhu.zhicode.compose.ui.skinMotion
import com.zhizhu.zhicode.compose.ui.skin.m3e.M3eNavTransition
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import androidx.compose.material3.MaterialTheme

/** 二级页内部的一页。 */
internal data class SettingsPageKey(val id: String, val depth: Int) : NavKey

@Composable
internal fun SettingsPageStack(
    path: List<SettingsPageKey>,
    onBack: () -> Unit,
    content: @Composable (SettingsPageKey) -> Unit,
) {
    val expected = path.distinctBy { it.id }
    require(expected.isNotEmpty()) { "SettingsPageStack 的路径不能为空" }

    val nav = remember(expected.first()) { mutableStateListOf(expected.first()) }
    val layoutDirection = LocalLayoutDirection.current

    LaunchedEffect(expected) {
        val stack = nav
        while (stack.size > expected.size) stack.removeAt(stack.lastIndex)
        for (i in stack.size until expected.size) stack.add(expected[i])
        // 同深度换页（比如从一个二级页直接跳到另一个同级页）：替换栈顶。
        if (stack.isNotEmpty() && stack.last() != expected.last()) {
            stack[stack.lastIndex] = expected.last()
        }
    }

    NavDisplay(
        backStack = nav,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = M3eNavTransition.forward<SettingsPageKey>(layoutDirection),
        popTransitionSpec = M3eNavTransition.pop<SettingsPageKey>(layoutDirection),
        predictivePopTransitionSpec = M3eNavTransition.predictivePop<SettingsPageKey>(layoutDirection),
        onBack = {
            onBack()
        },
        entryProvider = entryProvider {
        // 一个 entry 就覆盖全部页面：DSL 是**按 key 的类型**注册的，
        // key 实例本身通过 content 的参数传进来（所以 `when (key.id)` 在调用方那边）。
        entry<SettingsPageKey> { key -> content(key) }
        },
    )
}

/** 设置的二级整页（API 配置 / MCP / 技能 / 角色卡 / 记忆），与设置主页同款骨架 */
@Composable
internal fun SettingsSubPage(
    title: String,
    onBack: () -> Unit,
    subtitle: String? = null,
    action: Pair<String, (() -> Unit)?>? = null,
    floatingActionButton: (@Composable () -> Unit)? = null,
    /** 向下滚动时把 FAB 收起来（参考实现的详情页就是这么做的）。 */
    hideFabOnScrollDown: Boolean = false,
    overlay: (@Composable () -> Unit)? = null,
    /** 顶栏动作是否可点。 */
    actionEnabled: Boolean = true,
    header: (@Composable () -> Unit)? = null,
    /** 列表滚动状态，交给调用方就可以做自动跟随。 */
    listState: LazyListState = rememberLazyListState(),
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val topAppBarScrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    // 双栏时目录在左栏，这里只要一条紧凑顶栏。
    val compactTopBar = LocalSplitPaneSettings.current
    // 双栏用 Column + verticalScroll，避免单 item 的 LazyColumn 被高撑坏。
    val scrollState = rememberScrollState()

    // FAB 的收放判定。`previousScroll` 用 IntArray(1) 避免在 derivedStateOf 求值期间写 Snapshot State。
    val previousScroll = remember { IntArray(1) }
    val fabVisible by remember {
        derivedStateOf {
            val current = listState.firstVisibleItemIndex * 100_000 + listState.firstVisibleItemScrollOffset
            val delta = current - previousScroll[0]
            previousScroll[0] = current
            delta <= 0
        }
    }

    Scaffold(
        // 安全区由本页 Scaffold 处理，双栏容器不再额外补，两栏标题才能对齐。
        contentWindowInsets = WindowInsets.systemBars,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        androidx.compose.material3.Text(title)
                        subtitle?.takeIf { it.isNotBlank() }?.let {
                            androidx.compose.material3.Text(it, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                },
                scrollBehavior = topAppBarScrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = scheme.surface),
                navigationIcon = {
                    if (!compactTopBar) {
                        IconButton(onClick = onBack) {
                            Icon(painter = ZhiIcons.back, contentDescription = "返回")
                        }
                    }
                },
                actions = {
                    if (action != null && action.second != null) {
                        TextButton(onClick = action.second!!, enabled = actionEnabled) {
                            androidx.compose.material3.Text(action.first)
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            floatingActionButton?.let { fab ->
                if (hideFabOnScrollDown) {
                    AnimatedVisibility(
                        visible = fabVisible,
                        // 与设置页 FAB 同款进出：淡变 + 缩放。
                        enter = fadeIn(skinMotion().fadeInSpec) +
                            scaleIn(animationSpec = ZhiMotion.scaleEnterSpec),
                        exit = fadeOut(skinMotion().fadeOutSpec) +
                            scaleOut(animationSpec = ZhiMotion.scaleExitSpec),
                    ) { fab() }
                } else {
                    fab()
                }
            }
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().imePadding()) {
            if (header != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        // 见 header 参数的说明：body 在 (0,0)，顶栏画在它上面，
                        // 不补这个 padding 的话 header 会被顶栏整个盖住。
                        .padding(top = padding.calculateTopPadding()),
                ) { header() }
            }
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) {
                if (compactTopBar) {
                    // 双栏改用 Column + verticalScroll，避开单 item 的高度测测问题。
                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .verticalScroll(scrollState),
                    ) {
                        androidx.compose.foundation.layout.Spacer(
                            Modifier.height(if (header == null) padding.calculateTopPadding() else 0.dp),
                        )
                        content()
                        androidx.compose.foundation.layout.Spacer(
                            Modifier.height(padding.calculateBottomPadding() + 16.dp),
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxHeight()
                            .nestedScroll(topAppBarScrollBehavior.nestedScrollConnection),
                        contentPadding = PaddingValues(
                            top = if (header == null) padding.calculateTopPadding() else 0.dp,
                            bottom = padding.calculateBottomPadding() + 16.dp,
                        ),
                    ) {
                        item(key = "subPageBody", contentType = "settings-subpage-body") { content() }
                    }
                }
                // 浮层挂在 Scaffold 的 composition 里、LazyColumn 之外 —— 见 overlay 参数的说明。
                overlay?.invoke()
            }
            // 二级页的操作反馈（「保存失败」「已删除技能」…）。
            PageFeedbackSlot(modifier = Modifier.fillMaxWidth())
        }
    }
}

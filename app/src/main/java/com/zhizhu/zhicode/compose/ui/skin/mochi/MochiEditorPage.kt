package com.zhizhu.zhicode.compose.ui.skin.mochi

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import com.zhizhu.zhicode.compose.editor.EditorFileIo
import com.zhizhu.zhicode.compose.editor.EditorViewModel
import com.zhizhu.zhicode.compose.theme.LocalZhiDark
import com.zhizhu.zhicode.compose.ui.panes.SoraEditor
import com.zhizhu.zhicode.compose.ui.panes.SoraEditorHost
import io.github.rosemoe.sora.lang.Language
import io.github.rosemoe.sora.widget.CodeEditor
import io.github.rosemoe.sora.widget.EditorSearcher
import io.github.rosemoe.sora.widget.component.EditorAutoCompletion
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme
import io.github.rosemoe.sora.widget.schemes.SchemeDarcula
import io.github.rosemoe.sora.widget.schemes.SchemeGitHub
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.basic.Text
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiTitleBar
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme

private const val MochiEditorPrefs = "zhi_editor"

@Composable
internal fun MochiEditorPage(viewModel: EditorViewModel, onExit: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val dark = LocalZhiDark.current
    val prefs = remember(context) {
        context.getSharedPreferences(MochiEditorPrefs, Context.MODE_PRIVATE)
    }

    var editor by remember { mutableStateOf<CodeEditor?>(null) }
    var language by remember { mutableStateOf<Language?>(null) }
    var soraScheme by remember(dark) {
        mutableStateOf<EditorColorScheme>(if (dark) SchemeDarcula() else SchemeGitHub())
    }
    val sheet = rememberMochiSheetState()
    var searchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var currentMatch by remember { mutableIntStateOf(0) }
    var totalMatches by remember { mutableIntStateOf(0) }
    var matchCase by remember { mutableStateOf(false) }
    var wordwrap by remember { mutableStateOf(prefs.getBoolean("wordwrap", true)) }
    var completion by remember { mutableStateOf(prefs.getBoolean("completion", true)) }
    var lineNumbers by remember { mutableStateOf(prefs.getBoolean("line_number", true)) }
    var highlightLine by remember { mutableStateOf(prefs.getBoolean("highlight_line", true)) }

    val readOnly = !state.writable

    LaunchedEffect(state.fileName, dark) {
        language = SoraEditorHost.languageFor(context, state.fileName)
        soraScheme = withContext(Dispatchers.IO) { SoraEditorHost.colorScheme(context, dark) }
    }

    var noticeText by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(state.notice) {
        noticeText = state.notice
        if (state.notice != null) {
            delay(2000)
            noticeText = null
        }
    }

    fun searcher(): EditorSearcher? = editor
        ?.takeUnless { it.isReleased }
        ?.let { runCatching { it.getSearcher() }.getOrNull() }

    fun clearMatches() {
        currentMatch = 0
        totalMatches = 0
    }

    fun updateMatches() {
        val active = searcher()
        if (active == null || !active.hasQuery()) {
            clearMatches()
            return
        }
        runCatching {
            totalMatches = active.getMatchedPositionCount().coerceAtLeast(0)
            currentMatch = (active.getCurrentMatchedPositionIndex() + 1).coerceIn(0, totalMatches)
        }.onFailure { clearMatches() }
    }

    fun applySearch(pattern: String = searchQuery) {
        val active = searcher() ?: return clearMatches()
        if (pattern.isEmpty()) {
            runCatching { active.stopSearch() }
            clearMatches()
            return
        }
        val type = EditorSearcher.SearchOptions.TYPE_NORMAL
        if (runCatching { active.search(pattern, EditorSearcher.SearchOptions(type, !matchCase)) }.isFailure) {
            runCatching { active.stopSearch() }
        }
        updateMatches()
    }

    LaunchedEffect(searchVisible, searchQuery, matchCase) {
        if (searchVisible) applySearch() else clearMatches()
    }

    val requestExit: () -> Unit = {
        if (state.dirty) viewModel.requestExitConfirm() else onExit()
    }

    Box(Modifier.fillMaxSize().background(MochiDefaults.groupedBackground()).imePadding()) {
        val content = state.content
        if (content == null) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = if (state.loading) "正在打开 ${state.fileName}…" else state.error ?: "无法打开这个文件",
                    style = MochiTheme.textStyles.bodyMedium,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 52.dp)) {
                SoraEditor(
                    modifier = Modifier.fillMaxSize(),
                    content = content,
                    isReadOnly = readOnly,
                    language = language,
                    scheme = soraScheme,
                    wordwrap = wordwrap,
                    lineNumberEnabled = lineNumbers,
                    highlightLine = highlightLine,
                    onTextChange = viewModel::markDirty,
                    onSearchResult = ::updateMatches,
                    onEditorCreated = { created ->
                        editor = created
                        created.isWordwrap = wordwrap
                        created.setLineNumberEnabled(lineNumbers)
                        created.setHighlightCurrentLine(highlightLine)
                        created.getComponent(EditorAutoCompletion::class.java).setEnabled(completion)
                    },
                )
            }
        }

        MochiTitleBar(
            title = if (state.dirty) "• ${state.fileName}" else state.fileName,
            navigationIcon = { MochiBackButton(onClick = requestExit) },
            actions = {
                if (content != null && !readOnly) {
                    MochiBarButton(text = "保存", onClick = { viewModel.save() })
                }
                MochiBarButton(text = "更多", onClick = { sheet.show() })
            },
        )

        AnimatedVisibility(
            visible = searchVisible,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 52.dp),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .background(MochiTheme.colorScheme.surfaceContainer, MochiTheme.shapes.large)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MochiTextField(
                    value = searchQuery,
                    onValueChange = {
                        searchQuery = it
                        applySearch(it)
                    },
                    placeholder = "搜索",
                    supportingText = "$currentMatch / $totalMatches",
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!readOnly) {
                    MochiTextField(
                        value = replaceQuery,
                        onValueChange = { replaceQuery = it },
                        placeholder = "替换为",
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MochiButton(
                        onClick = { matchCase = !matchCase },
                        style = if (matchCase) MochiButtonStyle.Filled else MochiButtonStyle.Tonal,
                    ) { Text("Aa") }
                    MochiButton(
                        onClick = {
                            searcher()?.takeIf { it.hasQuery() }?.let { runCatching { it.gotoPrevious() } }
                            updateMatches()
                        },
                        style = MochiButtonStyle.Tonal,
                    ) { Text("上一个") }
                    MochiButton(
                        onClick = {
                            searcher()?.takeIf { it.hasQuery() }?.let { runCatching { it.gotoNext() } }
                            updateMatches()
                        },
                        style = MochiButtonStyle.Tonal,
                    ) { Text("下一个") }
                    MochiButton(
                        onClick = {
                            searchVisible = false
                            searchQuery = ""
                            replaceQuery = ""
                            runCatching { searcher()?.stopSearch() }
                            clearMatches()
                        },
                        style = MochiButtonStyle.Text,
                    ) { Text("关闭") }
                }
                if (!readOnly) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MochiButton(
                            onClick = {
                                searcher()?.takeIf { it.hasQuery() }?.let {
                                    runCatching { it.replaceCurrentMatch(replaceQuery) }
                                    applySearch()
                                }
                            },
                            style = MochiButtonStyle.Tonal,
                        ) { Text("替换") }
                        MochiButton(
                            onClick = {
                                searcher()?.takeIf { it.hasQuery() }?.let {
                                    runCatching { it.replaceAll(replaceQuery) { applySearch() } }
                                    applySearch()
                                }
                            },
                            style = MochiButtonStyle.Tonal,
                        ) { Text("全部替换") }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = noticeText != null,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 60.dp),
        ) {
            Text(
                text = noticeText.orEmpty(),
                style = MochiTheme.textStyles.labelLarge,
                color = MochiTheme.colorScheme.onSurface,
                modifier = Modifier
                    .background(MochiTheme.colorScheme.surfaceContainerHigh, MochiTheme.shapes.medium)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }

    MochiSheet(state = sheet, onDismiss = { sheet.hide() }) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp),
        ) {
            MochiListSection(header = "查看") {
                MochiListRow(
                    title = "搜索",
                    enabled = state.content != null,
                    onClick = {
                        sheet.hide()
                        searchVisible = true
                    },
                )
            }
            MochiListSection(header = "编辑器") {
                MochiListRow(
                    title = "自动换行",
                    checked = wordwrap,
                    onClick = {
                        wordwrap = !wordwrap
                        prefs.edit().putBoolean("wordwrap", wordwrap).apply()
                        editor?.isWordwrap = wordwrap
                    },
                )
                MochiListRow(
                    title = "代码补全",
                    checked = completion,
                    onClick = {
                        completion = !completion
                        prefs.edit().putBoolean("completion", completion).apply()
                        editor?.getComponent(EditorAutoCompletion::class.java)?.setEnabled(completion)
                    },
                )
                MochiListRow(
                    title = "行号",
                    checked = lineNumbers,
                    onClick = {
                        lineNumbers = !lineNumbers
                        prefs.edit().putBoolean("line_number", lineNumbers).apply()
                        editor?.setLineNumberEnabled(lineNumbers)
                    },
                )
                MochiListRow(
                    title = "当前行高亮",
                    checked = highlightLine,
                    onClick = {
                        highlightLine = !highlightLine
                        prefs.edit().putBoolean("highlight_line", highlightLine).apply()
                        editor?.setHighlightCurrentLine(highlightLine)
                    },
                )
            }
            MochiListSection(header = "编码") {
                EditorFileIo.selectableCharsets.forEach { charset ->
                    MochiListRow(
                        title = charset,
                        value = if (charset.equals(state.charsetName, true)) "当前" else null,
                        onClick = {
                            sheet.hide()
                            viewModel.reload(charset)
                        },
                    )
                }
            }
        }
    }

    if (state.exitConfirm) {
        MochiDialog(
            visible = true,
            onDismissRequest = viewModel::cancelExitConfirm,
            title = "保存更改",
            message = "「${state.fileName}」有未保存的修改，退出前要保存吗？",
            actions = persistentListOf(
                MochiDialogAction("取消", MochiDialogActionRole.Cancel, onClick = viewModel::cancelExitConfirm),
                MochiDialogAction(
                    "不保存",
                    MochiDialogActionRole.Destructive,
                    onClick = {
                        viewModel.discardAndExit()
                        onExit()
                    },
                ),
                MochiDialogAction(
                    "保存并退出",
                    MochiDialogActionRole.Primary,
                    onClick = {
                        viewModel.save { saved ->
                            if (saved) {
                                viewModel.discardAndExit()
                                onExit()
                            }
                        }
                    },
                ),
            ),
        )
    }
    if (state.saving) {
        MochiDialog(
            visible = true,
            onDismissRequest = viewModel::cancelSave,
            title = "正在保存",
            message = "正在写入 ${state.fileName}…",
            actions = persistentListOf(
                MochiDialogAction("取消", MochiDialogActionRole.Cancel, onClick = viewModel::cancelSave),
            ),
        )
    }
    state.saveError?.let { message ->
        MochiDialog(
            visible = true,
            onDismissRequest = viewModel::dismissSaveError,
            title = "保存失败",
            message = message,
            actions = persistentListOf(
                MochiDialogAction("知道了", MochiDialogActionRole.Primary, onClick = viewModel::dismissSaveError),
            ),
        )
    }
}

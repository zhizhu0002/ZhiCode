package com.zhizhu.zhicode.compose.ui.skin.mochi

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.zhizhu.zhicode.compose.data.ChatFontFamily
import com.zhizhu.zhicode.compose.data.ThemeSettings
import com.zhizhu.zhicode.compose.data.ThemeStore
import com.zhizhu.zhicode.compose.data.ChatFontLoader
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.Text
import ui.feice.mochi.list.MochiListPickerRow
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListSectionFooter
import ui.feice.mochi.list.MochiListSliderRow
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme

@Composable
fun MochiChatDisplayPage(
    theme: ThemeSettings,
    onBack: () -> Unit,
    onChange: ((ThemeSettings) -> ThemeSettings) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var errorText by remember { mutableStateOf<String?>(null) }

    val fontPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val name = runCatching {
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
                }
            }.getOrNull().orEmpty()
            val result = withContext(Dispatchers.IO) {
                ChatFontLoader.import(context, uri, name)
            }
            result.onSuccess { imported ->
                errorText = null
                onChange {
                    it.copy(
                        chatFont = ChatFontFamily.CUSTOM.name,
                        customFontPath = imported.relativePath,
                        customFontName = imported.displayName,
                    )
                }
            }.onFailure { error ->
                errorText = "导入失败：${error.message ?: error.javaClass.simpleName}"
            }
        }
    }

    val families = ChatFontFamily.entries
    val currentFamily = families.firstOrNull { it.name == theme.chatFont } ?: ChatFontFamily.DEFAULT
    val resolvedFamily = ChatFontLoader.resolve(context, theme)

    MochiLazyCompactTitleScaffold(
        title = "聊天显示",
        navigationIcon = { MochiBackButton(onClick = onBack) },
    ) {
        item {
            MochiListSection(header = "字体") {
                MochiListPickerRow(
                    title = "正文字体",
                    options = families.map { it.label }.toImmutableList(),
                    selectedIndex = families.indexOf(currentFamily),
                    onSelect = { index ->
                        val family = families[index]
                        if (family == ChatFontFamily.CUSTOM && theme.customFontPath.isBlank()) {
                            fontPicker.launch(ChatFontLoader.MIME_TYPES)
                        } else {
                            onChange { it.copy(chatFont = family.name) }
                        }
                    },
                )
                MochiListRow(
                    title = "导入字体文件",
                    subtitle = theme.customFontName.ifBlank { "未导入" },
                    value = "选择",
                    chevron = true,
                    onClick = { fontPicker.launch(ChatFontLoader.MIME_TYPES) },
                )
                if (theme.customFontPath.isNotBlank()) {
                    MochiListRow(
                        title = "删除自定义字体",
                        subtitle = "删掉已导入的文件，并切回默认字体",
                        destructive = true,
                        onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    ChatFontLoader.delete(context, theme.customFontPath)
                                }
                                onChange {
                                    it.copy(
                                        chatFont = ChatFontFamily.DEFAULT.name,
                                        customFontPath = "",
                                        customFontName = "",
                                    )
                                }
                            }
                        },
                    )
                }
            }
        }

        if (errorText != null) {
            item {
                Text(
                    text = errorText.orEmpty(),
                    style = MochiTheme.textStyles.bodySmall,
                    color = MochiTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
        }

        item {
            MochiListSection(header = "字号") {
                var draft by remember(theme.chatFontScale) { mutableStateOf(theme.chatFontScale) }
                MochiListSliderRow(
                    value = draft,
                    onValueChange = { draft = it },
                    onValueChangeFinished = {
                        onChange { it.copy(chatFontScale = ThemeStore.clampChatFontScale(draft)) }
                    },
                    valueRange = ThemeStore.CHAT_FONT_SCALE_MIN..ThemeStore.CHAT_FONT_SCALE_MAX,
                    title = "正文字号",
                    valueText = "${(draft * 100).toInt()}%",
                    supportingText = "只改聊天正文；按钮与图标的大小由「界面缩放」控制",
                )
            }
        }

        item {
            MochiListSection(header = "数学公式") {
                MochiListRow(
                    title = "启用 LaTeX 渲染",
                    subtitle = "关闭时完全跳过解析，没有任何开销",
                    trailing = {
                        MochiSwitch(
                            checked = theme.latexEnabled,
                            onCheckedChange = { enabled -> onChange { it.copy(latexEnabled = enabled) } },
                        )
                    },
                )
            }
        }

        item {
            MochiListSection(header = "代码显示") {
                MochiListRow(
                    title = "代码块自动换行",
                    subtitle = "关闭时横向滚动，保留缩进结构",
                    trailing = {
                        MochiSwitch(
                            checked = theme.codeWrap,
                            onCheckedChange = { enabled -> onChange { it.copy(codeWrap = enabled) } },
                        )
                    },
                )
                MochiListRow(
                    title = "代码块自动折叠",
                    subtitle = "超过 12 行时先折叠，底部给「展开全部」",
                    trailing = {
                        MochiSwitch(
                            checked = theme.codeCollapse,
                            onCheckedChange = { enabled -> onChange { it.copy(codeCollapse = enabled) } },
                        )
                    },
                )
                MochiListRow(
                    title = "显示行号",
                    subtitle = "复制时不会带上行号",
                    trailing = {
                        MochiSwitch(
                            checked = theme.codeLineNumbers,
                            onCheckedChange = { enabled -> onChange { it.copy(codeLineNumbers = enabled) } },
                        )
                    },
                )
            }
        }

        item {
            MochiListSectionFooter("预览")
        }
        item {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .background(MochiDefaults.groupedContainer(), MochiTheme.shapes.extraLarge)
                    .padding(16.dp),
            ) {
                Text(
                    text = "这是聊天正文的预览。Adjust the size until it reads comfortably.",
                    style = MochiTheme.textStyles.body.copy(
                        fontSize = MochiTheme.textStyles.body.fontSize * theme.chatFontScale,
                        fontFamily = resolvedFamily,
                    ),
                    color = MochiTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "0123456789 · 行高、字距与字形都取自当前设置",
                    style = MochiTheme.textStyles.bodyMedium.copy(
                        fontSize = MochiTheme.textStyles.bodyMedium.fontSize * theme.chatFontScale,
                        fontFamily = resolvedFamily,
                    ),
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}


package com.zhizhu.zhicode.compose.ui.skin.miuix

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import com.zhizhu.zhicode.compose.ui.effects.ZhiSquircle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.data.ChatFontFamily
import com.zhizhu.zhicode.compose.data.ChatFontLoader
import com.zhizhu.zhicode.compose.data.ThemeSettings
import com.zhizhu.zhicode.compose.data.ThemeStore
import com.zhizhu.zhicode.compose.theme.ZhiRadius
import com.zhizhu.zhicode.compose.theme.ZhiSpacing
import com.zhizhu.zhicode.compose.ui.ZhiIcons
import com.zhizhu.zhicode.compose.ui.settings.SettingsEntry
import com.zhizhu.zhicode.compose.ui.settings.SettingsGroup
import com.zhizhu.zhicode.compose.ui.settings.SettingsPlateColors
import com.zhizhu.zhicode.compose.ui.settings.SettingsSliderRow
import com.zhizhu.zhicode.compose.ui.settings.SettingsSubPage
import com.zhizhu.zhicode.compose.ui.settings.SettingsToggle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun ChatDisplayPage(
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
                // 如实上报：'不是字体' 与 '读不到文件' 是两件事，
                // 用户据此决定换一个还是重选。
                errorText = "导入失败：${error.message ?: error.javaClass.simpleName}"
            }
        }
    }

    val currentFamily = ChatFontFamily.entries
        .firstOrNull { it.name == theme.chatFont } ?: ChatFontFamily.DEFAULT
    val resolvedFamily = ChatFontLoader.resolve(context, theme)

    SettingsSubPage(title = "聊天显示", onBack = onBack) {
        // ---- 字体 ----
        SettingsGroup("字体") {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(
                    text = "正文字体",
                    color = MiuixTheme.colorScheme.onSurface,
                    fontSize = MiuixTheme.textStyles.body2.fontSize,
                    modifier = Modifier.padding(bottom = 10.dp),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ChatFontFamily.entries.forEach { family ->
                        FontChoice(
                            family = family,
                            selected = family == currentFamily,
                            sampleFamily = when (family) {
                                ChatFontFamily.DEFAULT -> FontFamily.Default
                                ChatFontFamily.SERIF -> FontFamily.Serif
                                ChatFontFamily.MONOSPACE -> FontFamily.Monospace
                                ChatFontFamily.CUSTOM -> resolvedFamily
                            },
                            onClick = {
                                if (family == ChatFontFamily.CUSTOM && theme.customFontPath.isBlank()) {
                                    // 还没导入过就点了「自定义」——直接开选择器，
                                    // 而不是先切到一个没有文件的空状态。
                                    fontPicker.launch(ChatFontLoader.MIME_TYPES)
                                } else {
                                    onChange { it.copy(chatFont = family.name) }
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        SettingsGroup("自定义字体文件") {
            SettingsEntry(
                title = "导入字体文件",
                valueText = theme.customFontName.ifBlank { "未导入" },
                onClick = { fontPicker.launch(ChatFontLoader.MIME_TYPES) },
                summary = "支持 .ttf / .otf / .ttc；导入后会立刻切换到该字体",
                icon = ZhiIcons.link,
                plate = SettingsPlateColors.blue,
            )
            if (theme.customFontPath.isNotBlank()) {
                SettingsEntry(
                    title = "删除自定义字体",
                    valueText = "回落默认",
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
                    summary = "删掉已导入的字体文件，并切回默认字体",
                    icon = ZhiIcons.collapse,
                    plate = SettingsPlateColors.red,
                )
            }
        }

        errorText?.let { message ->
            Text(
                text = message,
                color = MiuixTheme.colorScheme.error,
                fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }

        // ---- 字号 ----
        SettingsGroup("字号") {
            SettingsSliderRow(
                title = "正文字号",
                summary = "只改聊天正文；按钮与图标的大小由「界面缩放」控制，两者互不影响",
                value = theme.chatFontScale,
                valueText = "${(theme.chatFontScale * 100).toInt()}%",
                valueTextFor = { "${(it * 100).toInt()}" },
                unit = "%",
                dialogScale = 100f,
                // 拖动中不落盘：字号比例要重排整段 Markdown（含代码块与公式位图），
                // 逐帧落盘会让滑杆发涩。行内草稿负责跟手显示。
                onValueChange = { },
                commitValue = { scale ->
                    onChange { it.copy(chatFontScale = ThemeStore.clampChatFontScale(scale)) }
                },
                valueRange = ThemeStore.CHAT_FONT_SCALE_MIN..ThemeStore.CHAT_FONT_SCALE_MAX,
                showKeyPoints = true,
                keyPoints = listOf(
                    ThemeStore.CHAT_FONT_SCALE_MIN,
                    1.0f,
                    ThemeStore.CHAT_FONT_SCALE_MAX,
                ),
                magnetThreshold = 0.01f,
                icon = ZhiIcons.tune,
                plate = SettingsPlateColors.orange,
            )
        }

        // ---- 数学公式 ----
        SettingsGroup("数学公式") {
            SettingsToggle(
                title = "启用 LaTeX 渲染",
                checked = theme.latexEnabled,
                onCheckedChange = { enabled -> onChange { it.copy(latexEnabled = enabled) } },
                summary = "识别 $…$、$$…$$、\\(…\\)、\\[…\\] 并用 LaTeX 语法渲染；" +
                    "关闭时完全跳过解析，没有任何开销",
                icon = ZhiIcons.tune,
                plate = SettingsPlateColors.purple,
            )
        }

        // ---- 代码显示 ----
        SettingsGroup("代码显示") {
            SettingsToggle(
                title = "代码块自动换行",
                checked = theme.codeWrap,
                onCheckedChange = { enabled -> onChange { it.copy(codeWrap = enabled) } },
                summary = "关闭时横向滚动，保留缩进结构；打开时长行折到下一行",
                icon = ZhiIcons.file,
                plate = SettingsPlateColors.blue,
            )
            SettingsToggle(
                title = "代码块自动折叠",
                checked = theme.codeCollapse,
                onCheckedChange = { enabled -> onChange { it.copy(codeCollapse = enabled) } },
                summary = "超过 12 行时先折叠，底部给「展开全部」",
                icon = ZhiIcons.collapse,
                plate = SettingsPlateColors.green,
            )
            SettingsToggle(
                title = "显示行号",
                checked = theme.codeLineNumbers,
                onCheckedChange = { enabled -> onChange { it.copy(codeLineNumbers = enabled) } },
                summary = "在代码块左侧显示行号；复制时不会带上行号",
                icon = ZhiIcons.file,
                plate = SettingsPlateColors.gray,
            )
        }

        // ---- 桌面宠物 ----
        SettingsGroup("桌面宠物") {
            SettingsToggle(
                title = "显示小织（Weavy）",
                checked = theme.mascotEnabled,
                onCheckedChange = { enabled -> onChange { it.copy(mascotEnabled = enabled) } },
                summary = "站在输入区上方陪伴并反映思考、编码、待确认、15 秒未操作打盹等状态，可戳可拽",
                icon = ZhiIcons.debug,
                plate = SettingsPlateColors.purple,
            )
            SettingsToggle(
                title = "通过陀螺仪影响小织（Weavy）",
                checked = theme.mascotGyroEnabled,
                enabled = theme.mascotEnabled,
                onCheckedChange = { enabled -> onChange { it.copy(mascotGyroEnabled = enabled) } },
                summary = "手机左右明显倾斜超过一定角度时，小织会顺着重力滑向低侧（默认关闭）",
                icon = ZhiIcons.refresh,
                plate = SettingsPlateColors.blue,
            )
        }

        // ---- 预览 ----
        Text(
            text = "预览",
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            fontSize = MiuixTheme.textStyles.footnote1.fontSize,
            modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 6.dp),
        )
        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = ZhiSpacing.pageMargin),
            cornerRadius = ZhiRadius.card,
            colors = CardDefaults.defaultColors(MiuixTheme.colorScheme.surfaceContainer),
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                // 两段：一段中文、一段中英混排 + 数字。字体选择最容易暴露问题的
                // 就是"英文好看但中文回落"与"数字不等宽"，两段一起看能同时覆盖。
                Text(
                    text = "这是聊天正文的预览。Adjust the size until it reads comfortably.",
                    color = MiuixTheme.colorScheme.onSurface,
                    fontSize = MiuixTheme.textStyles.body1.fontSize * theme.chatFontScale,
                    fontFamily = resolvedFamily,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "0123456789 · 行高、字距与字形都取自当前设置",
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = MiuixTheme.textStyles.body2.fontSize * theme.chatFontScale,
                    fontFamily = resolvedFamily,
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun FontChoice(
    family: ChatFontFamily,
    selected: Boolean,
    sampleFamily: FontFamily,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MiuixTheme.colorScheme
    Column(
        modifier = modifier
            .clip(ZhiSquircle(ZhiRadius.inner))
            .background(if (selected) scheme.secondaryContainer else scheme.surfaceContainerHigh)
            .padding(vertical = 8.dp)
            .then(
                Modifier.clickableWithoutRipple(onClick),
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Aa",
            color = if (selected) scheme.onSecondaryContainer else scheme.onSurface,
            fontSize = MiuixTheme.textStyles.title2.fontSize,
            fontFamily = sampleFamily,
        )
        Text(
            text = family.label,
            color = if (selected) scheme.onSecondaryContainer else scheme.onSurfaceVariantSummary,
            fontSize = MiuixTheme.textStyles.footnote2.fontSize,
            maxLines = 1,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

/** 无涟漪点击：色块底色本身已经表达了选中态，涟漪叠上去只会变脏。 */
@Composable
private fun Modifier.clickableWithoutRipple(onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    return this.clickable(
        interactionSource = source,
        indication = null,
        onClick = onClick,
    )
}

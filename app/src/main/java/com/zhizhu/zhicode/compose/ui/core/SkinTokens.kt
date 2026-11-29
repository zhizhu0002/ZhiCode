package com.zhizhu.zhicode.compose.ui.core

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 共享渲染器的外观取值。
 *
 * 问题的来源：`ZhiMarkdown`（784 行）、`ZhiImage`（468 行）、`chat/ToolOutputText`
 * 这些是**纯渲染逻辑** —— 解析 Markdown、把图片按屏幕宽排布、给输出加行号 ——
 * 和主题无关。但它们现在直接读 `MiuixTheme.colorScheme`，于是 M3E 下渲染出来的
 * 是 Miuix 的配色与字阶。
 *
 * 两种解法都试过取舍：
 *
 * | 方案 | 代价 |
 * | --- | --- |
 * | 给每套 skin 复制一份渲染器 | 784 × 2 + 468 × 2 行，改一个解析 bug 要改两处 |
 * | **取色走 CompositionLocal（本文件）** | 每个 skin 多 20 行 provider |
 *
 * 选后者：渲染逻辑共享、外观由当前 skin 注入。这与「两套 skin 独立」不冲突 ——
 * 独立的是**组件词汇与数值档位**（`Card` vs `Surface`、`MiuixTheme.textStyles` vs
 * `MaterialTheme.typography`），不是「同一段解析代码抄两遍」。
 *
 * ⚠️ 只放**渲染器真正用到的**角色。不要把它做成第三个色板 ——
 * 它是桥，不是主题。新增字段必须先确认两套 skin 都有对应语义。
 */
@Immutable
internal class SkinTokens(
    /** 主文字色。 */
    val onSurface: Color,
    /** 次要文字色（说明、时间戳、输出正文）。 */
    val onSurfaceVariant: Color,
    /** 强调色（链接、可点动作）。 */
    val primary: Color,
    /** 错误文字色。 */
    val error: Color,
    /** 错误条填充色。 */
    val errorContainer: Color,
    /** 比底板高一层的容器（代码块、引用块）。 */
    val containerHigh: Color,
    /** 再高一层的容器（内嵌代码、行内块）。 */
    val containerHighest: Color,
    /** 次级填充（标签底、附件芯片）。 */
    val secondaryContainer: Color,
    /** 分隔线。 */
    val divider: Color,
    /** 终端井底色（工具输出、diff 块）。 */
    val terminalSurface: Color,
    /** 标题级字号。 */
    val titleSize: TextUnit,
    /** 正文级字号，也是 Markdown 的默认字号来源。 */
    val bodySize: TextUnit,
    /** 说明级字号。 */
    val labelSize: TextUnit,
    /** 最小一级字号（脚注、计数）。 */
    val captionSize: TextUnit,
    /** 卡片内再嵌一层的小块圆角（代码块、diff 块）。 */
    val innerCorner: Dp,
    /** 卡片/面板圆角。 */
    val cardCorner: Dp,
    /** 浮层/Sheet 圆角（比 [cardCorner] 大一档）。 */
    val floatingCorner: Dp,
)

/**
 * 兜底值：没有任何 skin 提供时用中性灰。
 *
 * 不用 `error()` 抛异常 —— 这个 local 会被导出图片、编辑器等入口用到，
 * 那些路径不一定经过完整主题链；渲染成灰字远好过崩掉。
 */
private val FallbackTokens = SkinTokens(
    onSurface = Color(0xFF1A1A1A),
    onSurfaceVariant = Color(0xFF6E6E76),
    primary = Color(0xFF3182FF),
    error = Color(0xFFD93025),
    errorContainer = Color(0xFFFFDAD6),
    containerHigh = Color(0xFFFAFAFC),
    containerHighest = Color(0xFFF7F7F8),
    secondaryContainer = Color(0xFFF2F2F4),
    divider = Color(0x1F000000),
    terminalSurface = Color(0xFFEAEAEE),
    titleSize = 17.sp,
    bodySize = 14.sp,
    labelSize = 13.sp,
    captionSize = 11.sp,
    innerCorner = 12.dp,
    cardCorner = 16.dp,
    floatingCorner = 20.dp,
)

internal val LocalSkinTokens = compositionLocalOf { FallbackTokens }

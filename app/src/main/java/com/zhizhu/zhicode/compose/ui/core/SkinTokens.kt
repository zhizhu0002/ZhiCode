package com.zhizhu.zhicode.compose.ui.core

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 共享渲染器的外观取值 */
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

/** 兜底值：没有任何 skin 提供时用中性灰 */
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

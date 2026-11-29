package com.zhizhu.zhicode.compose.ui.skin.m3e

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.zhizhu.zhicode.compose.theme.ZhiColors
import com.zhizhu.zhicode.compose.ui.core.SkinTokens
import androidx.compose.ui.unit.dp

/**
 * M3E 侧的共享渲染取值。
 *
 * 与 Miuix 侧一一对照，但来源不同：色值取 `MaterialTheme.colorScheme`，
 * 字号取 `MaterialTheme.typography`。因为 M3E 主题**不覆盖** typography
 * （见 UI-SPEC.md §2.1），这里读到的就是 M3 基线字阶。
 */
@Composable
internal fun rememberM3eSkinTokens(): SkinTokens {
    val scheme = MaterialTheme.colorScheme
    val text = MaterialTheme.typography
    val terminal = ZhiColors.terminalSurface()
    return remember(scheme, text, terminal) {
        SkinTokens(
            onSurface = scheme.onSurface,
            onSurfaceVariant = scheme.onSurfaceVariant,
            primary = scheme.primary,
            error = scheme.error,
            errorContainer = scheme.errorContainer,
            containerHigh = scheme.surfaceContainerHigh,
            containerHighest = scheme.surfaceContainerHighest,
            secondaryContainer = scheme.secondaryContainer,
            // M3 没有 dividerLine 这一档；outlineVariant 就是它的分隔线语义。
            divider = scheme.outlineVariant,
            terminalSurface = terminal,
            titleSize = text.titleMedium.fontSize,
            bodySize = text.bodyMedium.fontSize,
            labelSize = text.labelMedium.fontSize,
            captionSize = text.labelSmall.fontSize,
            // M3 的形状档位是固定值（4/8/12/16/28），`CornerBasedShape` 也反推不出 Dp，
            // 所以这里直接写档位值并在此标注来源，而不是绕一圈从 shapes 里猜。
            innerCorner = 12.dp,   // = shapes.medium
            cardCorner = 16.dp,    // = shapes.large
            floatingCorner = 32.dp, // = shapes.extraLargeIncreased（全宽浮层档）
        )
    }
}

/** 输入框描边色。 */
@Composable
internal fun m3eFieldBorder(): Color {
    val scheme = MaterialTheme.colorScheme
    return lerp(scheme.outline, scheme.onSurface, 0.3f)
}

package com.zhizhu.zhicode.compose.ui.skin.miuix

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.zhizhu.zhicode.compose.theme.ZhiColors
import com.zhizhu.zhicode.compose.theme.ZhiRadius
import com.zhizhu.zhicode.compose.ui.core.SkinTokens
import com.zhizhu.zhicode.compose.ui.pages.LocalZhiPageSet
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Miuix 侧的共享渲染取值。
 *
 * 值全部现读 `MiuixTheme`，不写死数字 —— 用户换种子色 / 深浅模式 / 调 UI 缩放时，
 * Markdown 与图片渲染要跟着变。
 */
@Composable
internal fun rememberMiuixSkinTokens(): SkinTokens {
    val scheme = MiuixTheme.colorScheme
    val text = MiuixTheme.textStyles
    val terminal = ZhiColors.terminalSurface()
    val pageSet = LocalZhiPageSet.current
    return remember(scheme, text, terminal, pageSet) {
        SkinTokens(
            onSurface = scheme.onSurface,
            onSurfaceVariant = scheme.onSurfaceVariantSummary,
            primary = scheme.primary,
            error = scheme.error,
            errorContainer = scheme.errorContainer,
            containerHigh = scheme.surfaceContainerHigh,
            containerHighest = scheme.surfaceContainerHighest,
            secondaryContainer = scheme.secondaryContainer,
            divider = scheme.dividerLine,
            terminalSurface = terminal,
            titleSize = text.title1.fontSize,
            bodySize = text.body1.fontSize,
            labelSize = text.footnote1.fontSize,
            captionSize = text.footnote2.fontSize,
            innerCorner = pageSet.innerCorner,
            cardCorner = pageSet.cardCorner,
            floatingCorner = ZhiRadius.floating,
        )
    }
}

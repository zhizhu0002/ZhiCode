package com.zhizhu.zhicode.compose.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.zhizhu.zhicode.compose.data.ThemeSettings
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Material 3 Expressive 与 Miuix 并存的唯一主题桥接层。 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ZhiMaterial3ExpressiveTheme(
    theme: ThemeSettings,
    content: @Composable () -> Unit,
) {
    val isDark = ZhiThemeMode.rememberCurrentDark(theme.mode)
    val colors = rememberZhiM3eColors(theme = theme, isDark = isDark)

    /*
     * 刻意**不传** `shapes` 与 `typography`，见 UI-SPEC.md §2.1 / §2.2：
     *
     * - `shapes`：M3 的内部组件（ListItem / Card / Sheet / Dialog / Menu）直接引
     *   `ShapeTokens` / `ListTokens` 的档位，外面再传只会改外层，组件内部仍用自己的档位，
     *   结果是同一屏出现两套角。
     *
     * - `typography`：`Typography()` 的 15 个角色已经是完整层级，逐处覆盖会「自己长出
     *   一套字号」，和组件默认值对不上。需要强调时在调用点传 `fontWeight`，不改主题。
     *
     * 历史上这里传过二者，其中 shapes 传的是 4/8/12/16/28 —— 与 M3 基线完全一致，
     * 等于白传；typography 则把 7 个角色的字重调粗，是实质偏离。
     */
    MaterialExpressiveTheme(
        colorScheme = colors,
        motionScheme = MotionScheme.expressive(),
    ) {
        // 共享渲染器（Markdown / 图片 / 工具输出）从这里取 M3E 的色与字号，
        // 见 ui/core/SkinTokens.kt。放在 MaterialExpressiveTheme 之内，
        // 才能读到刚建好的 ColorScheme。
        CompositionLocalProvider(
            com.zhizhu.zhicode.compose.ui.core.LocalSkinTokens provides
                com.zhizhu.zhicode.compose.ui.skin.m3e.rememberM3eSkinTokens(),
        ) {
            content()
        }
    }
}

@Composable
private fun rememberZhiM3eColors(theme: ThemeSettings, isDark: Boolean): ColorScheme {
    val miuix = MiuixTheme.colorScheme
    val fixedLightPalette = !isDark && !theme.dynamicColor
    val lightBackdrop = if (fixedLightPalette) ZhiColors.backdrop() else miuix.background
    return remember(miuix, theme.dynamicColor, theme.presetId, theme.customSeedArgb, isDark) {
        if (isDark) {
            val base = darkColorScheme()
            val surface = miuix.background
            val fixedDarkPalette = !theme.dynamicColor
            val containerLowest = Color.Black
            val containerLow = if (fixedDarkPalette) Color(0xFF303030) else lerp(miuix.background, miuix.surfaceContainer, 0.55f)
            val container = if (fixedDarkPalette) Color(0xFF373737) else miuix.surfaceContainer
            val containerHigh = if (fixedDarkPalette) Color(0xFF404040) else miuix.surfaceContainerHigh
            val containerHighest = if (fixedDarkPalette) Color(0xFF494949) else miuix.surfaceContainerHighest
            val primaryContainer = if (fixedDarkPalette) {
                lerp(miuix.primaryContainer, miuix.primary, 0.2f)
            } else {
                miuix.primaryContainer
            }
            base.copy(
                primary = miuix.primary,
                onPrimary = miuix.onPrimary,
                primaryContainer = primaryContainer,
                onPrimaryContainer = miuix.onPrimaryContainer,
                secondary = miuix.secondary,
                onSecondary = miuix.onSecondary,
                secondaryContainer = miuix.secondaryContainer,
                onSecondaryContainer = miuix.onSecondaryContainer,
                tertiaryContainer = miuix.tertiaryContainer,
                onTertiaryContainer = miuix.onTertiaryContainer,
                background = miuix.background,
                onBackground = miuix.onBackground,
                surface = surface,
                onSurface = miuix.onSurface,
                surfaceVariant = if (fixedDarkPalette) Color(0xFF3A3A3A) else miuix.surfaceVariant,
                onSurfaceVariant = miuix.onSurfaceVariantSummary,
                surfaceContainerLowest = containerLowest,
                surfaceContainerLow = containerLow,
                surfaceContainer = container,
                surfaceContainerHigh = containerHigh,
                surfaceContainerHighest = containerHighest,
                outline = miuix.outline,
                outlineVariant = miuix.outline.copy(alpha = 0.45f),
                error = miuix.error,
                onError = miuix.onError,
                errorContainer = miuix.errorContainer,
                onErrorContainer = miuix.onErrorContainer,
            )
        } else {
            val base = lightColorScheme()
            val containerLow = if (fixedLightPalette) Color.White else lerp(miuix.background, miuix.surfaceContainer, 0.5f)
            val primaryContainer = if (fixedLightPalette) {
                lerp(miuix.primaryContainer, miuix.primary, 0.2f)
            } else {
                miuix.primaryContainer
            }
            base.copy(
                primary = miuix.primary,
                onPrimary = miuix.onPrimary,
                primaryContainer = primaryContainer,
                onPrimaryContainer = miuix.onPrimaryContainer,
                secondary = miuix.secondary,
                onSecondary = miuix.onSecondary,
                secondaryContainer = miuix.secondaryContainer,
                onSecondaryContainer = miuix.onSecondaryContainer,
                tertiaryContainer = miuix.tertiaryContainer,
                onTertiaryContainer = miuix.onTertiaryContainer,
                background = lightBackdrop,
                onBackground = miuix.onBackground,
                surface = lightBackdrop,
                onSurface = miuix.onSurface,
                surfaceVariant = miuix.surfaceVariant,
                onSurfaceVariant = miuix.onSurfaceVariantSummary,
                surfaceContainerLowest = Color.White,
                surfaceContainerLow = containerLow,
                surfaceContainer = miuix.surfaceContainer,
                surfaceContainerHigh = miuix.surfaceContainerHigh,
                surfaceContainerHighest = miuix.surfaceContainerHighest,
                outline = miuix.outline,
                outlineVariant = miuix.outline.copy(alpha = 0.5f),
                error = miuix.error,
                onError = miuix.onError,
                errorContainer = miuix.errorContainer,
                onErrorContainer = miuix.onErrorContainer,
            )
        }
    }
}

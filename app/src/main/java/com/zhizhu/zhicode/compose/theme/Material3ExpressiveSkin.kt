package com.zhizhu.zhicode.compose.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import com.zhizhu.zhicode.compose.data.ThemeSettings
import com.zhizhu.zhicode.compose.ui.pages.M3E_PAGE_SET_ID
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Material 3 Expressive 与 Miuix 并存的唯一主题桥接层。 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ZhiMaterial3ExpressiveTheme(
    theme: ThemeSettings,
    fontFamily: FontFamily = FontFamily.Default,
    content: @Composable () -> Unit,
) {
    val isDark = ZhiThemeMode.rememberCurrentDark(theme.mode)
    val colors = zhiM3eColors(theme = theme, isDark = isDark)

    /*
     * 刻意**不传** `shapes`，`typography` 只传界面字体，见 UI-SPEC.md §2.1 / §2.2：
     *
     * - `shapes`：M3 的内部组件（ListItem / Card / Sheet / Dialog / Menu）直接引
     *   `ShapeTokens` / `ListTokens` 的档位，外面再传只会改外层，组件内部仍用自己的档位，
     *   结果是同一屏出现两套角。
     *
     * - `typography`：`Typography()` 的 15 个角色已经是完整层级，逐处覆盖会「自己长出
     *   一套字号」，和组件默认值对不上。需要强调时在调用点传 `fontWeight`，不改主题。
     *   这里只为用户导入的界面字体覆盖各角色的 `fontFamily`，字号字重仍是 M3 基线。
     *
     * 历史上这里传过二者，其中 shapes 传的是 4/8/12/16/28 —— 与 M3 基线完全一致，
     * 等于白传；typography 则把 7 个角色的字重调粗，是实质偏离。
     */
    MaterialExpressiveTheme(
        colorScheme = colors,
        motionScheme = MotionScheme.expressive(),
        typography = remember(fontFamily) { m3eTypography(fontFamily) },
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

/** 在 M3 基线字号字重上只替换字体。 */
private fun m3eTypography(family: FontFamily): Typography {
    val base = Typography()
    fun TextStyle.withFamily(): TextStyle = copy(fontFamily = family)
    return Typography(
        displayLarge = base.displayLarge.withFamily(),
        displayMedium = base.displayMedium.withFamily(),
        displaySmall = base.displaySmall.withFamily(),
        headlineLarge = base.headlineLarge.withFamily(),
        headlineMedium = base.headlineMedium.withFamily(),
        headlineSmall = base.headlineSmall.withFamily(),
        titleLarge = base.titleLarge.withFamily(),
        titleMedium = base.titleMedium.withFamily(),
        titleSmall = base.titleSmall.withFamily(),
        bodyLarge = base.bodyLarge.withFamily(),
        bodyMedium = base.bodyMedium.withFamily(),
        bodySmall = base.bodySmall.withFamily(),
        labelLarge = base.labelLarge.withFamily(),
        labelMedium = base.labelMedium.withFamily(),
        labelSmall = base.labelSmall.withFamily(),
    )
}

@Composable
private fun zhiM3eColors(theme: ThemeSettings, isDark: Boolean): ColorScheme {
    val miuix = MiuixTheme.colorScheme
    val fixedM3ePalette = !theme.dynamicColor && theme.pageSetId == M3E_PAGE_SET_ID
    val legacyFixedPalette = !theme.dynamicColor && !fixedM3ePalette
    val background = if (!isDark && legacyFixedPalette) ZhiColors.backdrop() else miuix.background
    val base = remember(isDark) { if (isDark) darkColorScheme() else lightColorScheme() }
    val legacyDark = isDark && legacyFixedPalette
    return base.copy(
        primary = miuix.primary,
        onPrimary = miuix.onPrimary,
        primaryContainer = if (legacyFixedPalette) lerp(miuix.primaryContainer, miuix.primary, 0.2f) else miuix.primaryContainer,
        onPrimaryContainer = miuix.onPrimaryContainer,
        secondary = miuix.secondary,
        onSecondary = miuix.onSecondary,
        secondaryContainer = miuix.secondaryContainer,
        onSecondaryContainer = miuix.onSecondaryContainer,
        tertiaryContainer = miuix.tertiaryContainer,
        onTertiaryContainer = miuix.onTertiaryContainer,
        background = background,
        onBackground = miuix.onBackground,
        surface = background,
        onSurface = miuix.onSurface,
        surfaceVariant = if (legacyDark) Color(0xFF3A3A3A) else miuix.surfaceVariant,
        onSurfaceVariant = miuix.onSurfaceVariantSummary,
        surfaceTint = if (fixedM3ePalette) miuix.primary else base.surfaceTint,
        surfaceDim = if (fixedM3ePalette) (if (isDark) background else miuix.surfaceContainerHighest) else base.surfaceDim,
        surfaceBright = if (fixedM3ePalette) (if (isDark) miuix.surfaceContainerHighest else background) else base.surfaceBright,
        surfaceContainerLowest = if (isDark) Color.Black else Color.White,
        surfaceContainerLow = when {
            fixedM3ePalette -> miuix.surface
            legacyDark -> Color(0xFF303030)
            legacyFixedPalette -> Color.White
            else -> lerp(background, miuix.surfaceContainer, if (isDark) 0.55f else 0.5f)
        },
        surfaceContainer = if (legacyDark) Color(0xFF373737) else miuix.surfaceContainer,
        surfaceContainerHigh = if (legacyDark) Color(0xFF404040) else miuix.surfaceContainerHigh,
        surfaceContainerHighest = if (legacyDark) Color(0xFF494949) else miuix.surfaceContainerHighest,
        outline = miuix.outline,
        outlineVariant = miuix.outline.copy(alpha = if (isDark) 0.45f else 0.5f),
        error = miuix.error,
        onError = miuix.onError,
        errorContainer = miuix.errorContainer,
        onErrorContainer = miuix.onErrorContainer,
    )
}

internal fun Colors.withM3eFixedPalette(isDark: Boolean, seedArgb: Long, darkBackdropArgb: Long?): Colors {
    val highest = Color(if (isDark) 0xFF354151 else 0xFFD4E1F1)
    val selectionBase = if (isDark) 0xFF11151C else 0xFFFFFFFF
    val selection = Color(mixArgb(seedArgb, selectionBase, if (isDark) 0.62f else 0.66f))
    return copy(
        background = Color(if (isDark) darkBackdropArgb ?: 0xFF101318 else 0xFFFBFCFF),
        surface = Color(if (isDark) 0xFF1D222B else 0xFFEDF2FA),
        surfaceContainer = Color(if (isDark) 0xFF242B35 else 0xFFE5EDF8),
        surfaceContainerHigh = Color(if (isDark) 0xFF2C3541 else 0xFFDDE7F5),
        surfaceContainerHighest = highest,
        surfaceVariant = highest,
        secondaryContainer = selection,
        onSecondaryContainer = onSurface,
    )
}

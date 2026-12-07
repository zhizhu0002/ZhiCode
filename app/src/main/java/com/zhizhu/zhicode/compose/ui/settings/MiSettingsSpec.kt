package com.zhizhu.zhicode.compose.ui.settings

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 横屏双栏设置的尺寸，取自小米平板设置 15.03.1211.10 的 miuix 偏好规格。 */
internal object MiSettingsSpec {
    /** 导航行与偏好行高度。 */
    val RowHeight = 56.dp

    /** 行首图标边长。 */
    val IconSize = 34.dp

    /** 行首图标与文字间距。 */
    val IconGap = 13.dp

    /** 行左右内边距。 */
    val RowPaddingStart = 16.dp
    val RowPaddingEnd = 28.dp

    /** 选中遮罩圆角。 */
    val MaskCorner = 16.dp

    /** 分组卡片外边距。 */
    val CardMargin = 12.dp

    /** 分组卡片圆角。 */
    val CardCorner = 16.dp

    /** 行标题字号。 */
    val TitleSize = 17.sp

    /** 行摘要字号。 */
    val SummarySize = 14.sp

    /** 分组标题字号。 */
    val SectionSize = 14.sp

    /** 紧凑顶栏高度。 */
    val TopBarHeight = 56.dp

    /** 选中遮罩透明度，深色主题用 [SelectedAlphaDark]，浅色用 [SelectedAlphaLight]。 */
    const val SelectedAlphaDark = 0.12f
    const val SelectedAlphaLight = 0.08f

    /** 左栏宽度，留足摘要空间并保证右栏可用。 */
    fun directoryWidth(widthDp: Int): Int = (widthDp * .42f).toInt().coerceIn(280, 400)
}

/** 设置页是否处于横屏双栏。二级页据此切换紧凑顶栏与卡片间距。 */
internal val LocalSplitPaneSettings = compositionLocalOf { false }

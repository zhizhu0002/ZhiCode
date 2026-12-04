package com.zhizhu.zhicode.compose.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import top.yukonga.miuix.kmp.theme.TextStyles
import top.yukonga.miuix.kmp.theme.defaultTextStyles

/** 全局文字样式；[family] 是界面字体，系统字体时保持默认样式原样。 */
fun zhiTextStyles(family: FontFamily = FontFamily.Default): TextStyles {
    val base = defaultTextStyles()
    if (family == FontFamily.Default) return base
    fun TextStyle.withFamily(): TextStyle = copy(fontFamily = family)
    return TextStyles(
        main = base.main.withFamily(),
        body1 = base.body1.withFamily(),
        body2 = base.body2.withFamily(),
        button = base.button.withFamily(),
        footnote1 = base.footnote1.withFamily(),
        footnote2 = base.footnote2.withFamily(),
        headline1 = base.headline1.withFamily(),
        headline2 = base.headline2.withFamily(),
        subtitle = base.subtitle.withFamily(),
        title1 = base.title1.withFamily(),
        title2 = base.title2.withFamily(),
        title3 = base.title3.withFamily(),
        title4 = base.title4.withFamily(),
        paragraph = base.paragraph.withFamily(),
    )
}

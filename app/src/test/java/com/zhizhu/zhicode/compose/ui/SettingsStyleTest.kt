package com.zhizhu.zhicode.compose.ui

import com.zhizhu.zhicode.compose.data.SETTINGS_STYLE_CLASSIC
import com.zhizhu.zhicode.compose.data.SETTINGS_STYLE_IOS
import com.zhizhu.zhicode.compose.data.ThemeSettings
import com.zhizhu.zhicode.compose.data.normalizeSettingsStyle
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsStyleTest {
    @Test
    fun defaultsToClassicSoExistingUsersSeeNoChange() {
        assertEquals(SETTINGS_STYLE_CLASSIC, ThemeSettings().settingsStyle)
    }

    @Test
    fun unknownValuesFallBackToClassic() {
        // 存的是字符串：历史版本或手改过的值不认识时回落默认，
        // 而不是让界面拿到一个渲染不出东西的 id。
        assertEquals(SETTINGS_STYLE_CLASSIC, normalizeSettingsStyle(null))
        assertEquals(SETTINGS_STYLE_CLASSIC, normalizeSettingsStyle(""))
        assertEquals(SETTINGS_STYLE_CLASSIC, normalizeSettingsStyle("zzz"))
        assertEquals(SETTINGS_STYLE_IOS, normalizeSettingsStyle(SETTINGS_STYLE_IOS))
        assertEquals(SETTINGS_STYLE_CLASSIC, normalizeSettingsStyle(SETTINGS_STYLE_CLASSIC))
    }

    @Test
    fun styleCanBeSwitchedOnTheSettingsCopy() {
        val ios = ThemeSettings().copy(settingsStyle = SETTINGS_STYLE_IOS)
        assertEquals(SETTINGS_STYLE_IOS, ios.settingsStyle)
        // 切换版式不应动到别的字段。
        assertEquals(ThemeSettings(), ios.copy(settingsStyle = SETTINGS_STYLE_CLASSIC))
    }
}

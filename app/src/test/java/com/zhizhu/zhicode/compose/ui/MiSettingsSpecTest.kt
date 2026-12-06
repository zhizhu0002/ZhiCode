package com.zhizhu.zhicode.compose.ui

import com.zhizhu.zhicode.compose.ui.settings.MiSettingsSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MiSettingsSpecTest {
    @Test
    fun directoryWidthStaysWithinTabletPaneBounds() {
        // 左栏放竖屏设置主页本体，摘要需要横向空间，所以下限 280dp 起。
        assertEquals(280, MiSettingsSpec.directoryWidth(560))
        assertEquals(280, MiSettingsSpec.directoryWidth(640))
        assertEquals(400, MiSettingsSpec.directoryWidth(1440))
        // 左右两栏都必须留出可用宽度。
        assertTrue(MiSettingsSpec.directoryWidth(560) < 560)
        assertTrue(560 - MiSettingsSpec.directoryWidth(560) >= 240)
    }
}

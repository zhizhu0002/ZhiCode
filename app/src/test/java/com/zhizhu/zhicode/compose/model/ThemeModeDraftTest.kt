package com.zhizhu.zhicode.compose.model

import com.zhizhu.zhicode.compose.data.ThemeSettings
import org.junit.Assert.assertEquals
import org.junit.Test

/** `SettingsDraft` 与 `ThemeSettings` 这两个"真假源"之间的一致性 */
class ThemeModeDraftTest {

    @Test
    fun `applyTo 会用 draft 里的深浅覆盖 state`() {
        val state = WorkspaceUiState(
            themeMode = ThemeMode.DARK,
            themeSettings = ThemeSettings(mode = ThemeMode.DARK),
        )
        // 一个**旧**的 draft（用户切到深色之前抓的）
        val staleDraft = SettingsDraft.from(state).copy(themeMode = ThemeMode.LIGHT)

        val applied = staleDraft.applyTo(state, keepDraft = true)

        // 这就是"被盖回去"的现场：state 里的深色变成了浅色，
        // 而且 themeSettings.mode 一起变了 —— 所以界面和设置页都显示旧值。
        assertEquals(ThemeMode.LIGHT, applied.themeMode)
        assertEquals(ThemeMode.LIGHT, applied.themeSettings.mode)
    }

    @Test
    fun `from 取的是当下值所以新建的 draft 不会覆盖`() {
        val state = WorkspaceUiState(
            themeMode = ThemeMode.DARK,
            themeSettings = ThemeSettings(mode = ThemeMode.DARK),
        )
        // 从最新 state 抓 draft，再 apply 回去：值必须原样保留。
        val applied = SettingsDraft.from(state).applyTo(state, keepDraft = true)
        assertEquals(ThemeMode.DARK, applied.themeMode)
        assertEquals(ThemeMode.DARK, applied.themeSettings.mode)
    }

    @Test
    fun `没有 draft 时 applyTo 仍然自洽`() {
        // `settingsDraft` 为 null 是常态（用户没打开过设置页）。
        // 这条防的是"为了修上面那个 bug 而在 ViewModel 里对 null 硬解包"。
        val state = WorkspaceUiState(themeMode = ThemeMode.SYSTEM)
        val applied = SettingsDraft.from(state).applyTo(state, keepDraft = false)
        assertEquals(ThemeMode.SYSTEM, applied.themeMode)
        assertEquals(null, applied.settingsDraft)
    }

    @Test
    fun `topBrandSignature 为空或仅空白时回落默认 ZhiCode`() {
        assertEquals("ZhiCode", ThemeSettings().resolvedTopBrand)
        assertEquals("ZhiCode", ThemeSettings(topBrandSignature = "   ").resolvedTopBrand)
        assertEquals("MyCode", ThemeSettings(topBrandSignature = "  MyCode  ").resolvedTopBrand)
    }
}

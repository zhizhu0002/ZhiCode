package com.zhizhu.zhicode.compose.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import com.zhizhu.zhicode.compose.data.ThemeSettings
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyVisualPolicyTest {
    @Test
    fun legacyAndroidUsesReducedVisualsWithoutChangingThemeSettings() {
        val preferredTheme = ThemeSettings(uiScale = 1.1f)
        for (apiLevel in listOf(24, 29)) {
            assertTrue(LegacyVisualPolicy.usesReducedVisuals(apiLevel))
        }
        assertSame(preferredTheme, LegacyVisualPolicy.themeForDisplay(preferredTheme))
    }

    @Test
    fun api30KeepsSelectedStyleAndFullPageMotion() {
        assertFalse(LegacyVisualPolicy.usesReducedVisuals(30))
        val preferredTheme = ThemeSettings()
        assertSame(preferredTheme, LegacyVisualPolicy.themeForDisplay(preferredTheme))
    }

    @Test
    fun shaderEffectsRequireApi33() {
        assertFalse(LegacyVisualPolicy.shaderEffectsEnabled(29))
        assertFalse(LegacyVisualPolicy.shaderEffectsEnabled(32))
        assertTrue(LegacyVisualPolicy.shaderEffectsEnabled(33))
    }

    @Test
    fun reducedPageMotionUsesOnlyTimedFades() {
        val fade = legacyPageFade()
        assertEquals(fadeIn(tween(180)), fade.targetContentEnter)
        assertEquals(fadeOut(tween(180)), fade.initialContentExit)
        assertNull(fade.sizeTransform)
    }

    @Test
    fun m3eChildAndOnboardingPagesUseLegacyFade() {
        val sources = sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .first { it.isDirectory }
            .resolve("com/zhizhu/zhicode/compose/ui/skin/m3e")
        val legacyBranch = Regex("""if \(reducedVisuals\) \{\s*legacyPageFade\(\)""")
        val pageTransitions = listOf(
            "M3eComponents.kt" to "m3ePageStack",
            "M3eOobePage.kt" to "m3eOobeStep",
        )
        for ((fileName, label) in pageTransitions) {
            val source = sources.resolve(fileName).readText()
            val transition = source.substringBefore("label = \"$label\"").substringAfterLast("transitionSpec = {")
            assertTrue(label, legacyBranch.containsMatchIn(transition))
        }
    }
}

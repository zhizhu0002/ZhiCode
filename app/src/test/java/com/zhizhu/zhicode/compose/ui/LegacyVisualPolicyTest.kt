package com.zhizhu.zhicode.compose.ui

import com.zhizhu.zhicode.compose.ui.pages.M3E_PAGE_SET_ID
import com.zhizhu.zhicode.compose.ui.pages.MIUIX_PAGE_SET_ID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyVisualPolicyTest {
    @Test
    fun api29UsesReducedVisualsAndM3eWithoutChangingPreferredStyle() {
        val preferredPageSetId = MIUIX_PAGE_SET_ID
        assertTrue(LegacyVisualPolicy.usesReducedVisuals(29))
        assertEquals(M3E_PAGE_SET_ID, LegacyVisualPolicy.effectivePageSetId(preferredPageSetId, 29))
        assertEquals(MIUIX_PAGE_SET_ID, preferredPageSetId)
    }

    @Test
    fun api30KeepsSelectedStyleAndFullPageMotion() {
        assertFalse(LegacyVisualPolicy.usesReducedVisuals(30))
        assertEquals(MIUIX_PAGE_SET_ID, LegacyVisualPolicy.effectivePageSetId(MIUIX_PAGE_SET_ID, 30))
    }

    @Test
    fun shaderEffectsRequireNewerApiAndRuntimeSupport() {
        assertFalse(LegacyVisualPolicy.canUseShaderEffects(29, runtimeShaderSupported = true))
        assertFalse(LegacyVisualPolicy.canUseShaderEffects(33, runtimeShaderSupported = false))
        assertTrue(LegacyVisualPolicy.canUseShaderEffects(33, runtimeShaderSupported = true))
    }
}

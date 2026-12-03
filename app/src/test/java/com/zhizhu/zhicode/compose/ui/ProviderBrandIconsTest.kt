package com.zhizhu.zhicode.compose.ui

import com.zhizhu.zhicode.compose.R
import com.zhizhu.zhicode.pi.PiCatalogAndPresets
import com.zhizhu.zhicode.pi.PiSubscription
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderBrandIconsTest {

    @Test
    fun copilotAndTraeIconsResolveCleanly() {
        val copilotSpec = ProviderBrandIcons.resolve(PiSubscription.COPILOT.icon)
        assertNotNull(copilotSpec)
        assertEquals(R.drawable.ccs_githubcopilot, copilotSpec?.resId)
        assertTrue(copilotSpec?.tintable == true)

        assertEquals(R.drawable.ccs_githubcopilot, ProviderBrandIcons.resolve("githubcopilot")?.resId)
        assertEquals(R.drawable.ccs_githubcopilot, ProviderBrandIcons.resolve("copilot")?.resId)
        assertEquals(R.drawable.ccs_github, ProviderBrandIcons.resolve("github")?.resId)

        val traeSpec = ProviderBrandIcons.resolve("trae")
        assertNotNull(traeSpec)
        assertEquals(R.drawable.ccs_trae, traeSpec?.resId)
        assertTrue(traeSpec?.tile == true)
    }

    @Test
    fun resolveIconKeyHandlesAccountProvidersAndSubscriptions() {
        assertEquals("github-copilot", PiCatalogAndPresets.resolveIconKey("github-copilot", "GitHub Copilot"))
        assertEquals("github-copilot", PiCatalogAndPresets.resolveIconKey("", "GitHub Copilot"))
        assertEquals("github", PiCatalogAndPresets.resolveIconKey("github", "GitHub"))
        assertEquals("openai", PiCatalogAndPresets.resolveIconKey("openai-codex", "ChatGPT"))
        assertEquals("trae", PiCatalogAndPresets.resolveIconKey("trae", "Trae（国内版）· demo"))
        assertEquals("tencent", PiCatalogAndPresets.resolveIconKey("workbuddy", "WorkBuddy（国内版）· demo"))
    }
}

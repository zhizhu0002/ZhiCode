package com.zhizhu.zhicode.background

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class KeepAliveRestartTest {
    @Test
    fun stickyRestartUsesPersistedSwitchesAndStopHonorsItsStartId() {
        val source = sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .map { File(it, "com/zhizhu/zhicode/background/KeepAliveService.java") }
            .first { it.isFile }
            .readText()

        assertTrue(source.contains("intent == null && !ApiSettingsStore.isForcedKeepAliveEnabled(this)"))
        assertTrue(source.contains("? ApiSettingsStore.isRootExecutionEnabled(this)"))
        assertTrue(source.contains("stopSelfResult(startId)"))
    }
}

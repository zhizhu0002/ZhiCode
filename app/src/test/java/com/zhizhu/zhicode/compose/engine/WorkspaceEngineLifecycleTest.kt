package com.zhizhu.zhicode.compose.engine

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkspaceEngineLifecycleTest {
    @Test
    fun releasesEngineWhenWorkspaceViewModelIsCleared() {
        val root = sequenceOf(File("app/src/main/java"), File("src/main/java")).first { it.isDirectory }
        val workspace = File(root, "com/zhizhu/zhicode/compose/state/WorkspaceViewModel.kt").readText()
        val onCleared = workspace.substringAfter("override fun onCleared()").substringBefore("private fun autoInstallRuntimeIfStale")
        assertTrue(onCleared.contains("engine.shutdown()"))

        val controller = File(root, "com/zhizhu/zhicode/compose/engine/ZhiEngineController.kt").readText()
        val shutdown = controller.substringAfter("fun shutdown()").substringBefore("fun respondPermission")
        val worker = shutdown.indexOf("engineOps.execute")
        assertTrue(worker in 0 until shutdown.indexOf("piBackend?.shutdown()"))
        assertTrue(shutdown.contains("engineOps.shutdown()"))
    }
}

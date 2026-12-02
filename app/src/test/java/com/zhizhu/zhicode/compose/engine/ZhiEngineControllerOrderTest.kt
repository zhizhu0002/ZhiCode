package com.zhizhu.zhicode.compose.engine

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZhiEngineControllerOrderTest {

    @Test
    fun `uses unified ordered delta queue and non-blocking prewarm`() {
        val controller = sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .map { File(it, "com/zhizhu/zhicode/compose/engine/ZhiEngineController.kt") }
            .first { it.isFile }
            .readText()

        assertTrue(controller.contains("pendingStreamDeltas"))
        assertTrue(controller.contains("seenStreamBlockKeys"))
        assertTrue(controller.contains("flushDeltasNow()"))
        assertFalse("不得保留分裂竞态的 thinkingLock", controller.contains("thinkingLock"))

        val prewarm = controller.substringAfter("fun prewarm(").substringBefore("private fun configurationFingerprint(")
        assertTrue(prewarm.contains("prewarmOps.execute"))
        assertFalse(prewarm.contains("engineOps.execute"))

        val retry = controller.substringAfterLast("override fun onResponseRetry()").substringBefore("override fun onUsage(")
        assertTrue(retry.contains("clearStreamBuffers(resetStep = true)"))

        val respondQ = controller.substringAfter("fun respondQuestion(").substringBefore("fun respondPlanApproval(")
        assertTrue(respondQ.contains("piBackend?.respondQuestion("))
        val respondPlan = controller.substringAfter("fun respondPlanApproval(").substringBefore("fun planWorkflowState(")
        assertTrue(respondPlan.contains("piBackend?.respondPlanApproval("))
    }
}

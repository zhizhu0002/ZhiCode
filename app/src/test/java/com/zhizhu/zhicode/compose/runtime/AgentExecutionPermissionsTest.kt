package com.zhizhu.zhicode.compose.runtime

import com.zhizhu.zhicode.shizuku.ShizukuBridge
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentExecutionPermissionsTest {
    @Test
    fun rootRequiresSuccessfulProbeWithUidZero() {
        assertFalse(AgentExecutionPermissions.rootProbeGranted(1, false, "0"))
        assertFalse(AgentExecutionPermissions.rootProbeGranted(0, true, "0"))
        assertFalse(AgentExecutionPermissions.rootProbeGranted(0, false, "2000"))
        assertFalse(AgentExecutionPermissions.rootProbeGranted(0, false, ""))
        assertTrue(AgentExecutionPermissions.rootProbeGranted(0, false, "0\n"))
    }

    @Test
    fun shizukuRequiresRunningServiceAndGrant() {
        assertNotNull(AgentExecutionPermissions.shizukuDenial(ShizukuBridge.UNAVAILABLE))
        assertNotNull(AgentExecutionPermissions.shizukuDenial(ShizukuBridge.NOT_RUNNING))
        assertNotNull(AgentExecutionPermissions.shizukuDenial(ShizukuBridge.DENIED))
        assertNull(AgentExecutionPermissions.shizukuDenial(ShizukuBridge.GRANTED))
    }
}

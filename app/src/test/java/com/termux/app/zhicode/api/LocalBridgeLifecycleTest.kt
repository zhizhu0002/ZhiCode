package com.termux.app.zhicode.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class LocalBridgeLifecycleTest {
    @Test
    fun mainAndSubagentProvidersCanKeepDifferentBridgesActive() {
        val stopped = mutableSetOf<String>()
        fun entry(id: String) = object : LocalBridgeEntry<String, Unit> {
            override val key = id
            override fun ensureStarted(context: Unit) = LocalBridgeEndpoint(1234, "test")
            override fun scheduleStop() { stopped.add(id) }
            override fun stopNow() {}
        }
        val coordinator = LocalBridgeCoordinator(listOf(entry("workbuddy"), entry("trae"), entry("unused")))
        assertEquals(setOf("workbuddy", "trae"), coordinator.reconcile(Unit, setOf("workbuddy", "trae")).keys)
        assertEquals(setOf("unused"), stopped)
    }


    private class FakeBridge(
        override var port: Int,
    ) : StoppableBridge {
        @Volatile var inFlight = 0
        val closeCalls = AtomicInteger(0)

        override val inFlightCount: Int
            get() = inFlight

        override fun close() {
            closeCalls.incrementAndGet()
            port = -1
        }
    }

    private fun newScheduler() = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "bridge-test-reaper").apply { isDaemon = true }
    }

    private fun awaitTrue(timeoutMs: Long = 2_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(10L)
        }
        assertTrue("Condition was not met within ${timeoutMs}ms", condition())
    }

    @Test
    fun defaultGracePeriodIsFifteenSeconds() {
        assertEquals(15_000L, ManagedLocalBridge.DEFAULT_STOP_DELAY_MS)
    }

    @Test
    fun delayedStopWaitsBeforeClosingAndCancelsWhenReselected() {
        val scheduler = newScheduler()
        try {
            val bridge = ManagedLocalBridge<FakeBridge>(stopDelayMs = 80L, scheduler = scheduler)
            val created = mutableListOf<FakeBridge>()
            val basePort = AtomicInteger(40_000)

            val ep1 = bridge.ensureStarted {
                FakeBridge(basePort.incrementAndGet()).also { created += it }
            }
            assertTrue(bridge.isRunning)
            assertEquals(1, created.size)

            bridge.scheduleStop()
            assertTrue(bridge.hasPendingStop)
            assertTrue(bridge.isRunning)
            assertEquals(0, created.single().closeCalls.get())

            // 在宽限期内切回同一个供应商，应直接取消待终止定时器并复用原端口
            val ep2 = bridge.ensureStarted {
                FakeBridge(basePort.incrementAndGet()).also { created += it }
            }
            assertEquals(ep1, ep2)
            assertFalse(bridge.hasPendingStop)
            Thread.sleep(140L)
            assertEquals(1, created.size)
            assertEquals(0, created.single().closeCalls.get())
            assertTrue(bridge.isRunning)

            // 再次切走并等待超过宽限期，应释放实例
            bridge.scheduleStop()
            val closing = created.single()
            awaitTrue { closing.closeCalls.get() == 1 }
            assertFalse(bridge.isRunning)
            assertFalse(bridge.hasPendingStop)
        } finally {
            scheduler.shutdownNow()
        }
    }

    @Test
    fun inFlightRequestDefersCloseUntilIdle() {
        val scheduler = newScheduler()
        try {
            val bridge = ManagedLocalBridge<FakeBridge>(stopDelayMs = 60L, scheduler = scheduler)
            lateinit var fake: FakeBridge
            bridge.ensureStarted { FakeBridge(41_001).also { fake = it } }
            fake.inFlight = 1

            bridge.scheduleStop()
            Thread.sleep(120L)
            assertTrue(bridge.isRunning)
            assertEquals(0, fake.closeCalls.get())

            fake.inFlight = 0
            awaitTrue { fake.closeCalls.get() == 1 }
            assertFalse(bridge.isRunning)
        } finally {
            scheduler.shutdownNow()
        }
    }

    @Test
    fun stopNowClosesImmediatelyAndCancelsPendingTimer() {
        val scheduler = newScheduler()
        try {
            val bridge = ManagedLocalBridge<FakeBridge>(stopDelayMs = 5_000L, scheduler = scheduler)
            lateinit var fake: FakeBridge
            bridge.ensureStarted { FakeBridge(42_001).also { fake = it } }
            bridge.scheduleStop()
            assertTrue(bridge.hasPendingStop)

            bridge.stopNow()
            assertFalse(bridge.isRunning)
            assertFalse(bridge.hasPendingStop)
            assertEquals(1, fake.closeCalls.get())
        } finally {
            scheduler.shutdownNow()
        }
    }

    @Test
    fun coordinatorStartsOnlyActiveBridgeAndStopsDeselectedAfterDelay() {
        val scheduler = newScheduler()
        try {
            val wb = ManagedLocalBridge<FakeBridge>(stopDelayMs = 70L, scheduler = scheduler)
            val trae = ManagedLocalBridge<FakeBridge>(stopDelayMs = 70L, scheduler = scheduler)
            val future = ManagedLocalBridge<FakeBridge>(stopDelayMs = 70L, scheduler = scheduler)
            val nextPort = AtomicInteger(43_000)

            fun entry(name: String, managed: ManagedLocalBridge<FakeBridge>) =
                object : LocalBridgeEntry<String, Unit> {
                    override val key: String = name
                    override fun ensureStarted(context: Unit): LocalBridgeEndpoint =
                        managed.ensureStarted { FakeBridge(nextPort.incrementAndGet()) }
                    override fun scheduleStop() = managed.scheduleStop()
                    override fun stopNow() = managed.stopNow()
                }

            val coordinator = LocalBridgeCoordinator(
                listOf(
                    entry("workbuddy", wb),
                    entry("trae", trae),
                    entry("future", future),
                ),
            )

            // 选中普通供应商时，所有本地转发服务都不启动
            val noneActive = coordinator.reconcile(Unit, "openai")
            assertTrue(noneActive.isEmpty())
            assertFalse(wb.isRunning)
            assertFalse(trae.isRunning)
            assertFalse(future.isRunning)

            // 选中 WorkBuddy 时只启动 WorkBuddy
            val wbActive = coordinator.reconcile(Unit, "workbuddy")
            assertEquals(setOf("workbuddy"), wbActive.keys)
            assertTrue(wb.isRunning)
            assertFalse(trae.isRunning)
            assertFalse(future.isRunning)

            // 切换到 Trae 时：Trae 立刻启动，WorkBuddy 保留宽限期并在到期后停止
            val traeActive = coordinator.reconcile(Unit, "trae")
            assertEquals(setOf("trae"), traeActive.keys)
            assertTrue(trae.isRunning)
            assertTrue(wb.isRunning)
            awaitTrue { !wb.isRunning }
            assertTrue(trae.isRunning)
            assertFalse(future.isRunning)

            coordinator.stopAll()
            assertFalse(trae.isRunning)
        } finally {
            scheduler.shutdownNow()
            scheduler.awaitTermination(500, TimeUnit.MILLISECONDS)
        }
    }
}

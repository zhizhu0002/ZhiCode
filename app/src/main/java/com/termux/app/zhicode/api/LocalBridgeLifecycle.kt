package com.termux.app.zhicode.api

import java.io.Closeable
import java.util.UUID
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit

interface StoppableBridge : Closeable {
    val port: Int
    val inFlightCount: Int get() = 0
}

data class LocalBridgeEndpoint(val port: Int, val secret: String) {
    fun baseUrlFor(profileId: String): String = "http://127.0.0.1:$port/p/$profileId/v1"
}

/** 本地转发服务按需托管：未选中时延迟 15 秒释放，切回时取消定时器复用实例。 */
class ManagedLocalBridge<S : StoppableBridge>(
    private val stopDelayMs: Long = DEFAULT_STOP_DELAY_MS,
    private val scheduler: ScheduledExecutorService = DEFAULT_SCHEDULER,
) {
    companion object {
        const val DEFAULT_STOP_DELAY_MS = 15_000L

        private val DEFAULT_SCHEDULER: ScheduledExecutorService by lazy {
            ScheduledThreadPoolExecutor(1) { runnable ->
                Thread(runnable, "zhi-bridge-reaper").apply { isDaemon = true }
            }.apply {
                removeOnCancelPolicy = true
            }
        }
    }

    private val lock = Any()
    private val secret = UUID.randomUUID().toString()
    private var server: S? = null
    private var desiredActive = false
    private var stopGeneration = 0L
    private var pendingStop: ScheduledFuture<*>? = null

    val isRunning: Boolean
        get() = synchronized(lock) { server?.let { it.port > 0 } == true }

    val hasPendingStop: Boolean
        get() = synchronized(lock) { pendingStop != null }

    fun ensureStarted(startFactory: (secret: String) -> S): LocalBridgeEndpoint {
        synchronized(lock) {
            desiredActive = true
            stopGeneration++
            cancelPendingStopLocked()
            val current = server
            if (current != null && current.port > 0) {
                return LocalBridgeEndpoint(current.port, secret)
            }
            val created = startFactory(secret)
            val boundPort = created.port
            check(boundPort > 0) { "本地转发服务未监听有效端口" }
            server = created
            return LocalBridgeEndpoint(boundPort, secret)
        }
    }

    fun scheduleStop() {
        synchronized(lock) {
            desiredActive = false
            val current = server
            if (current == null || current.port <= 0) {
                server = null
                stopGeneration++
                cancelPendingStopLocked()
                return
            }
            if (pendingStop == null) {
                scheduleStopLocked()
            }
        }
    }

    fun stopNow() {
        val toClose: S?
        synchronized(lock) {
            desiredActive = false
            stopGeneration++
            cancelPendingStopLocked()
            toClose = server
            server = null
        }
        runCatching { toClose?.close() }
    }

    private fun cancelPendingStopLocked() {
        pendingStop?.cancel(false)
        pendingStop = null
    }

    private fun scheduleStopLocked() {
        val gen = ++stopGeneration
        val delay = stopDelayMs.coerceAtLeast(0L)
        pendingStop = scheduler.schedule({
            val toClose = synchronized(lock) {
                if (desiredActive || gen != stopGeneration) return@schedule
                val current = server ?: run {
                    pendingStop = null
                    return@schedule
                }
                if (current.inFlightCount > 0) {
                    pendingStop = null
                    scheduleStopLocked()
                    return@schedule
                }
                pendingStop = null
                server = null
                current
            }
            runCatching { toClose.close() }
        }, delay, TimeUnit.MILLISECONDS)
    }
}

interface LocalBridgeEntry<K, C> {
    val key: K
    fun ensureStarted(context: C): LocalBridgeEndpoint
    fun scheduleStop()
    fun stopNow()
}

class LocalBridgeCoordinator<K, C>(
    private val entries: List<LocalBridgeEntry<K, C>>,
) {
    fun reconcile(context: C, activeKey: K?): Map<K, LocalBridgeEndpoint> {
        return reconcile(context, setOfNotNull(activeKey))
    }

    fun reconcile(context: C, activeKeys: Set<K>): Map<K, LocalBridgeEndpoint> {
        val active = linkedMapOf<K, LocalBridgeEndpoint>()
        for (entry in entries) {
            if (entry.key in activeKeys) {
                active[entry.key] = entry.ensureStarted(context)
            } else {
                entry.scheduleStop()
            }
        }
        return active
    }

    fun stopAll() {
        entries.forEach { it.stopNow() }
    }
}

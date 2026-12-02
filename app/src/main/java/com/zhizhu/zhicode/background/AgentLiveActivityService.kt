package com.zhizhu.zhicode.background

import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AgentLiveActivityService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var notifications: AgentActivityNotifications
    private lateinit var manager: NotificationManager
    private var observer: Job? = null
    private var foreground = false
    private var wakeLock: PowerManager.WakeLock? = null
    private var startId = 0
    private var display = AgentActivityNotifications.Display.STANDARD
    private val screenState = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val update = state.value ?: return
            if (foreground && update.outcome == null) manager.notify(NOTIFICATION_ID, notifications.running(update, display))
        }
    }

    override fun onCreate() {
        super.onCreate()
        manager = getSystemService(NotificationManager::class.java)
        notifications = AgentActivityNotifications(this, manager)
        registerReceiver(screenState, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        })
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        this.startId = startId
        if (intent?.action == ACTION_STOP) {
            val id = intent.getStringExtra(EXTRA_RUN)
            if (id != null && state.value?.id == id && state.value?.outcome == null) stopTask?.invoke()
            if (!foreground) stopSelfResult(startId)
            return START_NOT_STICKY
        }
        if (!foreground) {
            startForeground(NOTIFICATION_ID, notifications.running(state.value))
            foreground = true
        }
        if (observer?.isActive != true) observer = scope.launch {
            val refresh = flow {
                while (true) {
                    emit(Unit)
                    delay(120_000L)
                }
            }
            state.combine(refresh) { update, _ -> update }.collect(::render)
        }
        return START_NOT_STICKY
    }

    private suspend fun render(update: AgentActivityUpdate?) {
        setWakeLock(update != null && update.outcome == null && update.background)
        val vendor = withContext(Dispatchers.IO) { notifications.vendor(update) }
        if (state.value != update) return
        if (update != null && update.outcome == null) {
            display = vendor
            manager.notify(NOTIFICATION_ID, notifications.running(update, vendor))
            return
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        foreground = false
        if (update?.outcome != null && update.background) {
            manager.notify(RESULT_ID, notifications.finished(update))
        }
        stopSelfResult(startId)
    }

    private fun setWakeLock(hold: Boolean) {
        if (hold && wakeLock == null) {
            val power = getSystemService(PowerManager::class.java)
            wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ZhiCode:AgentActivity").apply {
                setReferenceCounted(false)
                acquire()
            }
        } else if (!hold) {
            wakeLock?.release()
            wakeLock = null
        }
    }

    override fun onDestroy() {
        unregisterReceiver(screenState)
        scope.cancel()
        notifications.close()
        setWakeLock(false)
        super.onDestroy()
    }

    internal companion object {
        const val ACTION_OPEN = "com.zhizhu.zhicode.action.OPEN_AGENT_ACTIVITY"
        const val ACTION_STOP = "com.zhizhu.zhicode.action.STOP_AGENT_ACTIVITY"
        const val EXTRA_RUN = "agent_activity_run"
        const val EXTRA_SESSION = "agent_activity_session"
        const val LINK_SCHEME = "zhicode"
        const val LINK_HOST = "agent-activity"
        private const val NOTIFICATION_ID = 19002
        private const val RESULT_ID = 19003
        private val state = MutableStateFlow<AgentActivityUpdate?>(null)
        private var stopTask: (() -> Unit)? = null

        fun update(update: AgentActivityUpdate) { state.value = update }

        fun begin(context: Context, onStop: () -> Unit): Boolean = try {
            stopTask = onStop
            val intent = Intent(context, AgentLiveActivityService::class.java)
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent) else context.startService(intent)
            context.getSystemService(NotificationManager::class.java).cancel(RESULT_ID)
            true
        } catch (error: RuntimeException) {
            Log.w("AgentLiveActivity", "任务实况前台服务启动失败", error)
            false
        }

        fun end(id: String, result: AgentActivityUpdate?) {
            if (state.value?.id != id) return
            stopTask = null
            state.value = result
        }
    }
}

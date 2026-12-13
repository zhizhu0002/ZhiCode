package com.zhizhu.zhicode.background

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import com.zhizhu.zhicode.compose.MainActivity
import com.zhizhu.zhicode.compose.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

internal class AgentActivityNotifications(private val context: Context, manager: NotificationManager) {
    enum class Display { STANDARD, HYPER_OS_2, HYPER_OS_3, COLOR_OS }

    private val colorOsDevice = isColorOsDevice()
    private val xiaomiDevice = Build.MANUFACTURER.equals("xiaomi", ignoreCase = true) ||
        Build.BRAND.lowercase() in setOf("xiaomi", "redmi", "poco")
    private val supportsLiveUpdates = (colorOsDevice || xiaomiDevice) &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA &&
        Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.BAKLAVA_1
    private val colorOs = if (colorOsDevice && !supportsLiveUpdates) ColorOsAgentActivity(context) else null
    private val channelId = if (supportsLiveUpdates || xiaomiDevice) LIVE_CHANNEL else CHANNEL
    private var focusProtocol = 0
    private var focusRun: String? = null

    init {
        if (Build.VERSION.SDK_INT >= 26) {
            val importance = if (channelId == LIVE_CHANNEL) NotificationManager.IMPORTANCE_DEFAULT else NotificationManager.IMPORTANCE_LOW
            manager.createNotificationChannel(NotificationChannel(channelId, "后台任务实况", importance).apply {
                setSound(null, null)
                enableVibration(false)
            })
        }
    }

    @Synchronized
    fun vendor(update: AgentActivityUpdate?): Display {
        if (update == null || update.outcome != null || !update.background) {
            colorOs?.clear()
            focusRun = null
            return Display.STANDARD
        }
        if (colorOs != null) return if (colorOs.display(update)) Display.COLOR_OS else Display.STANDARD
        if (!xiaomiDevice) return Display.STANDARD
        if (focusRun != update.id) {
            focusRun = update.id
            focusProtocol = queryFocusProtocol()
        }
        return when {
            focusProtocol >= 3 -> Display.HYPER_OS_3
            focusProtocol == 2 -> Display.HYPER_OS_2
            else -> Display.STANDARD
        }
    }

    fun close() {
        if (colorOs != null) CoroutineScope(Dispatchers.IO).launch { vendor(null) }
    }

    private fun queryFocusProtocol(): Int = runCatching {
        val resolver = context.contentResolver
        val protocol = Settings.System.getInt(resolver, "notification_focus_protocol", 0)
        if (protocol < 2) return 0
        if (protocol >= 3 && context.getString(R.string.hyper_os_activity_app_id).isBlank()) return 0
        val extras = Bundle().apply { putString("package", context.packageName) }
        val allowed = resolver.call(Uri.parse("content://miui.statusbar.notification.public"), "canShowFocus", null, extras)
        if (allowed?.getBoolean("canShowFocus") == true) protocol else 0
    }.getOrDefault(0)

    fun running(update: AgentActivityUpdate?, display: Display = Display.STANDARD): Notification {
        val stage = update?.status?.stage ?: AgentActivityStage.THINKING
        val title = stage.label
        val detail = update?.status?.detail
        val preview = update?.status?.preview?.takeIf { canShowThinking() }
        val nativeLiveUpdate = supportsLiveUpdates && display == Display.STANDARD && update?.background == true
        val cardTitle = if (nativeLiveUpdate && stage == AgentActivityStage.TOOL && detail != null) "$title · $detail" else title
        val expanded = listOfNotNull(
            detail ?: "ZhiCode",
            update?.status?.lastStep?.takeUnless { it == detail },
            preview,
        ).joinToString("\n")
        val builder = base(cardTitle)
            .setContentText((if (nativeLiveUpdate) preview ?: detail else detail) ?: "ZhiCode")
            .setCategory(Notification.CATEGORY_SERVICE)
            .setStyle(Notification.BigTextStyle().bigText(expanded))
            .setOngoing(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(base(title).setOngoing(true).build())
        if (Build.VERSION.SDK_INT >= 31) builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        if (update == null) return builder.build()

        val action = stopAction(update)
        builder.setContentIntent(openTask(update))
        if (!nativeLiveUpdate || (detail == null && preview == null)) {
            builder.setWhen(update.startedAt).setShowWhen(true).setUsesChronometer(true)
        }
        if (stage != AgentActivityStage.STOPPING) builder.addAction(action)
        when (display) {
            Display.HYPER_OS_2, Display.HYPER_OS_3 -> builder.addExtras(hyperOsExtras(update, display, action))
            Display.STANDARD -> if (nativeLiveUpdate && Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA &&
                Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.BAKLAVA_1
            ) {
                builder.setRequestPromotedOngoing(true).setShortCriticalText(title)
            }
            Display.COLOR_OS -> Unit
        }
        return builder.build()
    }

    private fun canShowThinking(): Boolean =
        context.getSystemService(PowerManager::class.java).isInteractive &&
            !context.getSystemService(KeyguardManager::class.java).isKeyguardLocked

    fun finished(update: AgentActivityUpdate): Notification {
        val builder = base(checkNotNull(update.outcome).label)
            .setContentIntent(openTask(update))
            .setAutoCancel(true)
        if (Build.VERSION.SDK_INT >= 26) builder.setTimeoutAfter(3_600_000L)
        return builder.build()
    }

    @Suppress("DEPRECATION")
    private fun base(title: String): Notification.Builder =
        (if (Build.VERSION.SDK_INT >= 26) Notification.Builder(context, channelId) else Notification.Builder(context))
            .setContentTitle(title)
            .setSmallIcon(R.drawable.ic_agent_activity)
            .setOnlyAlertOnce(true)
            .setLocalOnly(true)
            .setShowWhen(false)
            .setPriority(Notification.PRIORITY_LOW)

    private fun openTask(update: AgentActivityUpdate): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setAction(AgentLiveActivityService.ACTION_OPEN)
            .setData(activityLink(update.id))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(AgentLiveActivityService.EXTRA_SESSION, update.sessionId)
        return PendingIntent.getActivity(context, 0, intent, FLAGS)
    }

    private fun stopAction(update: AgentActivityUpdate): Notification.Action {
        val intent = Intent(context, AgentLiveActivityService::class.java)
            .setAction(AgentLiveActivityService.ACTION_STOP)
            .setData(activityLink(update.id))
            .putExtra(AgentLiveActivityService.EXTRA_RUN, update.id)
        val pending = PendingIntent.getService(context, 0, intent, FLAGS)
        return Notification.Action.Builder(Icon.createWithResource(context, android.R.drawable.ic_menu_close_clear_cancel), "停止任务", pending).build()
    }

    private fun hyperOsExtras(update: AgentActivityUpdate, display: Display, stop: Notification.Action): Bundle {
        val status = update.status
        val phase = status.stage.label
        val detail = listOfNotNull(status.detail, status.lastStep?.takeUnless { it == status.detail }).joinToString(" · ")
        val params = JSONObject()
            .put("protocol", 1)
            .put("business", "agent_task")
            .put("updatable", true)
            .put("islandFirstFloat", false)
            .put("enableFloat", false)
            .put("ticker", phase)
            .put("tickerPic", FOCUS_ICON)
            .put("baseInfo", JSONObject().put("type", 2).put("title", phase).put("content", detail.ifEmpty { "ZhiCode" }))
        if (display == Display.HYPER_OS_3) {
            val icon = JSONObject().put("type", 1).put("pic", FOCUS_ICON)
            val label = JSONObject().put("type", 1).put("picInfo", icon)
                .put("textInfo", JSONObject().put("title", phase))
            params.put("param_island", JSONObject().put("islandProperty", 1)
                .put("bigIslandArea", JSONObject().put("imageTextInfoLeft", label))
                .put("smallIslandArea", JSONObject().put("picInfo", icon)))
        }
        return Bundle().apply {
            if (status.stage != AgentActivityStage.STOPPING) {
                putBundle("miui.focus.actions", Bundle().apply { putParcelable(FOCUS_STOP, stop) })
                params.put("actions", JSONArray().put(JSONObject().put("action", FOCUS_STOP)))
            }
            putBundle("miui.focus.pics", Bundle().apply {
                putParcelable(FOCUS_ICON, Icon.createWithResource(context, R.drawable.ic_agent_activity))
            })
            putString("miui.focus.param", JSONObject().put("param_v2", params).toString())
        }
    }

    private companion object {
        const val CHANNEL = "zhicode_agent_activity"
        const val LIVE_CHANNEL = "zhicode_agent_live_updates"
        const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        const val FOCUS_ICON = "miui.focus.pic_agent_activity"
        const val FOCUS_STOP = "miui.focus.action_stop_agent"
    }
}

internal fun activityLink(runId: String): Uri = Uri.Builder()
    .scheme(AgentLiveActivityService.LINK_SCHEME)
    .authority(AgentLiveActivityService.LINK_HOST)
    .appendPath(runId)
    .build()

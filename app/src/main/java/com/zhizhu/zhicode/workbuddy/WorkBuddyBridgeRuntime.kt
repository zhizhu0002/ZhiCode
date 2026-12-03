package com.zhizhu.zhicode.workbuddy

import android.content.Context
import android.util.Log
import com.termux.app.zhicode.api.LocalBridgeEndpoint
import com.termux.app.zhicode.api.LocalBridgeEntry
import com.termux.app.zhicode.api.ManagedLocalBridge
import com.termux.app.zhicode.api.workbuddy.WorkBuddyBridgeServer
import com.zhizhu.zhicode.pi.PiApiFormat

/** 进程内按需拉起的 WorkBuddy Loopback 转发桥单例。 */
internal object WorkBuddyBridgeRuntime : LocalBridgeEntry<PiApiFormat, Context> {

    private const val TAG = "ZhiWorkBuddyBridge"
    override val key: PiApiFormat = PiApiFormat.WORKBUDDY
    private val bridge = ManagedLocalBridge<WorkBuddyBridgeServer>()

    override fun ensureStarted(context: Context): LocalBridgeEndpoint {
        val app = context.applicationContext
        return bridge.ensureStarted { secret ->
            WorkBuddyBridgeServer(
                secret = secret,
                resolveCredential = { profileId, forceRefresh ->
                    WorkBuddyAccountManager.resolveValidCredential(app, profileId, forceRefresh)
                },
                listModels = { profileId ->
                    WorkBuddyAccountManager.configuredModelIds(app, profileId)
                },
                logger = { msg, err -> Log.w(TAG, msg, err) },
            ).apply { start() }
        }
    }

    override fun scheduleStop() = bridge.scheduleStop()

    override fun stopNow() = bridge.stopNow()
}

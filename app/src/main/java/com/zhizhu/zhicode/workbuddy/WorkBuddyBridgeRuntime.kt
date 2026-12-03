package com.zhizhu.zhicode.workbuddy

import android.content.Context
import android.util.Log
import com.termux.app.zhicode.api.workbuddy.WorkBuddyBridgeServer
import java.util.UUID

/** 进程内按需拉起的 WorkBuddy Loopback 转发桥单例。 */
internal object WorkBuddyBridgeRuntime {

    private const val TAG = "ZhiWorkBuddyBridge"

    data class Endpoint(val port: Int, val secret: String) {
        fun baseUrlFor(profileId: String): String = "http://127.0.0.1:$port/p/$profileId/v1"
    }

    private val lock = Any()
    private val secret = UUID.randomUUID().toString()
    private var server: WorkBuddyBridgeServer? = null

    fun ensureStarted(context: Context): Endpoint {
        val app = context.applicationContext
        synchronized(lock) {
            val current = server
            if (current != null && current.port > 0) {
                return Endpoint(current.port, secret)
            }
            val created = WorkBuddyBridgeServer(
                secret = secret,
                resolveCredential = { profileId, forceRefresh ->
                    WorkBuddyAccountManager.resolveValidCredential(app, profileId, forceRefresh)
                },
                listModels = { profileId ->
                    WorkBuddyAccountManager.configuredModelIds(app, profileId)
                },
                logger = { msg, err -> Log.w(TAG, msg, err) },
            )
            val port = created.start()
            server = created
            return Endpoint(port, secret)
        }
    }
}

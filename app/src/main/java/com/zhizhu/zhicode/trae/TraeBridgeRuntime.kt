package com.zhizhu.zhicode.trae

import android.content.Context
import android.util.Log
import com.termux.app.zhicode.api.trae.TraeBridgeServer
import java.util.UUID

/** 进程内按需拉起的 Trae Loopback 转发桥单例。 */
internal object TraeBridgeRuntime {

    private const val TAG = "ZhiTraeBridge"

    data class Endpoint(val port: Int, val secret: String) {
        fun baseUrlFor(profileId: String): String = "http://127.0.0.1:$port/p/$profileId/v1"
    }

    private val lock = Any()
    private val secret = UUID.randomUUID().toString()
    private var server: TraeBridgeServer? = null

    fun ensureStarted(context: Context): Endpoint {
        val app = context.applicationContext
        synchronized(lock) {
            val current = server
            if (current != null && current.port > 0) {
                return Endpoint(current.port, secret)
            }
            val created = TraeBridgeServer(
                secret = secret,
                resolveCredential = { profileId, forceRefresh ->
                    TraeAccountManager.resolveValidCredential(app, profileId, forceRefresh)
                },
                listModels = { profileId ->
                    TraeAccountManager.configuredModelIds(app, profileId)
                },
                resolveRoutes = { profileId, cred ->
                    TraeAccountManager.resolveRoutes(app, profileId, cred)
                },
                logger = { msg, err -> Log.w(TAG, msg, err) },
            )
            val port = created.start()
            server = created
            return Endpoint(port, secret)
        }
    }
}

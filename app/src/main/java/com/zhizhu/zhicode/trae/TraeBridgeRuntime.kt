package com.zhizhu.zhicode.trae

import android.content.Context
import android.util.Log
import com.termux.app.zhicode.api.LocalBridgeEndpoint
import com.termux.app.zhicode.api.LocalBridgeEntry
import com.termux.app.zhicode.api.ManagedLocalBridge
import com.termux.app.zhicode.api.trae.TraeBridgeServer
import com.zhizhu.zhicode.pi.PiApiFormat

/** 进程内按需拉起的 Trae Loopback 转发桥单例。 */
internal object TraeBridgeRuntime : LocalBridgeEntry<PiApiFormat, Context> {

    private const val TAG = "ZhiTraeBridge"
    override val key: PiApiFormat = PiApiFormat.TRAE
    private val bridge = ManagedLocalBridge<TraeBridgeServer>()

    override fun ensureStarted(context: Context): LocalBridgeEndpoint {
        val app = context.applicationContext
        return bridge.ensureStarted { secret ->
            TraeBridgeServer(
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
            ).apply { start() }
        }
    }

    override fun scheduleStop() = bridge.scheduleStop()

    override fun stopNow() = bridge.stopNow()
}

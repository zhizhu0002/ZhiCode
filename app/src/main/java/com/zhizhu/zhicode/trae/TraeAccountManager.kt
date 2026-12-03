package com.zhizhu.zhicode.trae

import android.content.Context
import android.util.Log
import com.termux.app.zhicode.api.trae.TraeUpstreamClient
import com.termux.app.zhicode.api.trae.TraeWire
import com.termux.app.zhicode.model.ApiProfile
import com.termux.app.zhicode.storage.ApiSettingsStore
import com.zhizhu.zhicode.pi.PiModelConfig
import com.zhizhu.zhicode.pi.PiThinkingLevel
import java.util.concurrent.ConcurrentHashMap

/** Trae 账号凭证托管、Token 自动刷新、模型路由缓存、余额查询与 CN 签到门面。 */
internal object TraeAccountManager {

    private const val TAG = "ZhiTrae"
    private data class RouteEntry(val atMs: Long, val routes: Map<String, TraeWire.ModelRoute>)

    private val locks = ConcurrentHashMap<String, Any>()
    private val routeCache = ConcurrentHashMap<String, RouteEntry>()
    private val upstream = TraeUpstreamClient(
        logger = { msg, err -> Log.w(TAG, msg, err) },
    )

    private fun lockFor(profileId: String): Any = locks.computeIfAbsent(profileId) { Any() }

    fun loadCredential(context: Context, profileId: String): TraeWire.Credential? {
        if (profileId.isBlank()) return null
        val store = ApiSettingsStore(context.applicationContext)
        val profile = store.getProfile(profileId) ?: return null
        return TraeWire.Credential.fromJson(store.apiKeyForProfile(profile))
    }

    fun resolveValidCredential(
        context: Context,
        profileId: String,
        forceRefresh: Boolean = false,
    ): TraeWire.Credential? {
        if (profileId.isBlank()) return null
        val app = context.applicationContext
        synchronized(lockFor(profileId)) {
            val current = loadCredential(app, profileId) ?: return null
            if (!forceRefresh && !current.needsRefresh()) return current
            if (current.refreshToken.isBlank()) {
                return if (forceRefresh) null else current
            }
            return runCatching {
                val renewed = upstream.refreshToken(current)
                ApiSettingsStore(app).updateProfileSecret(profileId, renewed.toJson())
                renewed
            }.getOrElse { err ->
                Log.w(TAG, "Trae token refresh failed for $profileId", err)
                if (forceRefresh) null else current
            }
        }
    }

    fun saveLoggedInAccount(
        context: Context,
        region: TraeWire.Region,
        credential: TraeWire.Credential,
        reloginProfileId: String? = null,
    ): ApiProfile {
        val app = context.applicationContext
        val store = ApiSettingsStore(app)
        val normalized = credential.copy(region = region)
        val profiles = store.getProfiles()

        val target = when {
            !reloginProfileId.isNullOrBlank() -> profiles.firstOrNull { it.id == reloginProfileId }
            normalized.uid.isNotBlank() -> profiles.firstOrNull { existing ->
                existing.protocol.equals(TraeWire.WIRE_NAME, ignoreCase = true) &&
                    TraeWire.Credential.fromJson(store.apiKeyForProfile(existing))?.let {
                        it.region == region && it.uid == normalized.uid
                    } == true
            }
            else -> null
        }

        val profile = (target ?: ApiProfile()).apply {
            if (target == null) {
                name = defaultDisplayName(region, normalized)
                modelsJson = "[]"
                defaultModel = ""
            }
            protocol = TraeWire.WIRE_NAME
            baseUrl = normalized.resolvedApiBase()
            providerKey = TraeWire.WIRE_NAME
        }
        val saved = store.saveProfile(profile, normalized.toJson(), true)
        routeCache.remove(saved.id)
        return saved
    }

    fun fetchModels(context: Context, profileId: String): List<TraeWire.Model> {
        val models = withRefreshRetry(context, profileId) { cred -> upstream.fetchModels(cred) }
        routeCache[profileId] = RouteEntry(
            atMs = System.currentTimeMillis(),
            routes = models.associate { it.id to it.route },
        )
        return models
    }

    fun resolveRoutes(
        context: Context,
        profileId: String,
        credential: TraeWire.Credential,
    ): Map<String, TraeWire.ModelRoute> {
        val cached = routeCache[profileId]
        if (cached != null && System.currentTimeMillis() - cached.atMs < TraeWire.REREAD_MS) {
            return cached.routes
        }
        val fresh = runCatching { upstream.fetchModels(credential) }.getOrNull()
        if (fresh != null) {
            val map = fresh.associate { it.id to it.route }
            routeCache[profileId] = RouteEntry(System.currentTimeMillis(), map)
            return map
        }
        return cached?.routes.orEmpty()
    }

    fun fetchBalance(context: Context, profileId: String): TraeWire.Balance =
        withRefreshRetry(context, profileId) { cred -> upstream.fetchBalance(cred) }

    fun checkin(context: Context, profileId: String): TraeWire.CheckinOutcome =
        withRefreshRetry(context, profileId) { cred -> upstream.checkin(cred) }

    fun configuredModelIds(context: Context, profileId: String): List<String> {
        val profile = ApiSettingsStore(context.applicationContext).getProfile(profileId) ?: return emptyList()
        return PiModelConfig.decodeList(profile.modelsJson).map { it.id }
    }

    fun toPiModelConfig(model: TraeWire.Model): PiModelConfig {
        val levelMap = linkedMapOf<PiThinkingLevel, String?>()
        if (model.supportedEfforts.isNotEmpty()) {
            levelMap[PiThinkingLevel.OFF] = null
            for (level in PiThinkingLevel.entries) {
                if (level == PiThinkingLevel.OFF) continue
                levelMap[level] = if (level.id in model.supportedEfforts) level.id else null
            }
        }
        return PiModelConfig(
            id = model.id,
            name = model.name.ifBlank { model.id },
            reasoning = true,
            supportsImage = model.supportsImages,
            contextWindow = model.contextWindow.coerceAtLeast(PiModelConfig.MIN_CONTEXT_WINDOW),
            maxTokens = model.maxTokens.coerceAtLeast(PiModelConfig.MIN_MAX_TOKENS),
            thinkingLevelMap = levelMap,
        )
    }

    fun defaultDisplayName(region: TraeWire.Region, credential: TraeWire.Credential): String {
        val suffix = credential.nickname.ifBlank { credential.uid.take(8) }
        return if (suffix.isNotEmpty()) {
            "Trae（${region.label}）· $suffix"
        } else {
            "Trae（${region.label}）"
        }
    }

    private fun <T> withRefreshRetry(
        context: Context,
        profileId: String,
        block: (TraeWire.Credential) -> T,
    ): T {
        val app = context.applicationContext
        val first = resolveValidCredential(app, profileId, forceRefresh = false)
            ?: throw IllegalStateException("Trae 账号未登录或凭证缺失")
        return try {
            block(first)
        } catch (_: TraeUpstreamClient.UnauthorizedException) {
            val refreshed = resolveValidCredential(app, profileId, forceRefresh = true)
                ?: throw IllegalStateException("Trae 登录已失效，请重新登录")
            block(refreshed)
        }
    }
}

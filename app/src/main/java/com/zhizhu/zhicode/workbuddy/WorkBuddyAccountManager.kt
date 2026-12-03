package com.zhizhu.zhicode.workbuddy

import android.content.Context
import android.util.Log
import com.termux.app.zhicode.api.workbuddy.WorkBuddyUpstreamClient
import com.termux.app.zhicode.api.workbuddy.WorkBuddyWire
import com.termux.app.zhicode.model.ApiProfile
import com.termux.app.zhicode.storage.ApiSettingsStore
import com.zhizhu.zhicode.pi.PiModelConfig
import com.zhizhu.zhicode.pi.PiThinkingLevel
import java.util.concurrent.ConcurrentHashMap

/** WorkBuddy 账号凭证托管、Token 自动刷新、模型拉取、积分查询与签到门面。 */
internal object WorkBuddyAccountManager {

    private const val TAG = "ZhiWorkBuddy"
    private val locks = ConcurrentHashMap<String, Any>()
    private val upstream = WorkBuddyUpstreamClient(
        logger = { msg, err -> Log.w(TAG, msg, err) },
    )

    private fun lockFor(profileId: String): Any = locks.computeIfAbsent(profileId) { Any() }

    fun loadCredential(context: Context, profileId: String): WorkBuddyWire.Credential? {
        if (profileId.isBlank()) return null
        val store = ApiSettingsStore(context.applicationContext)
        val profile = store.getProfile(profileId) ?: return null
        return WorkBuddyWire.Credential.fromJson(store.apiKeyForProfile(profile))
    }

    fun resolveValidCredential(
        context: Context,
        profileId: String,
        forceRefresh: Boolean = false,
    ): WorkBuddyWire.Credential? {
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
                Log.w(TAG, "WorkBuddy token refresh failed for $profileId", err)
                if (forceRefresh) null else current
            }
        }
    }

    fun saveLoggedInAccount(
        context: Context,
        region: WorkBuddyWire.Region,
        credential: WorkBuddyWire.Credential,
        reloginProfileId: String? = null,
    ): ApiProfile {
        val app = context.applicationContext
        val store = ApiSettingsStore(app)
        val normalized = credential.copy(regionOverride = region)
        val profiles = store.getProfiles()

        val target = when {
            !reloginProfileId.isNullOrBlank() -> profiles.firstOrNull { it.id == reloginProfileId }
            normalized.uid.isNotBlank() -> profiles.firstOrNull { existing ->
                existing.protocol.equals(WorkBuddyWire.WIRE_NAME, ignoreCase = true) &&
                    WorkBuddyWire.Credential.fromJson(store.apiKeyForProfile(existing))?.let {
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
            protocol = WorkBuddyWire.WIRE_NAME
            baseUrl = WorkBuddyWire.chatBase(region)
            providerKey = WorkBuddyWire.WIRE_NAME
        }
        return store.saveProfile(profile, normalized.toJson(), true)
    }

    fun fetchModels(context: Context, profileId: String): List<WorkBuddyWire.Model> =
        withRefreshRetry(context, profileId) { cred -> upstream.fetchModels(cred) }

    fun fetchCredits(context: Context, profileId: String): WorkBuddyWire.Balance =
        withRefreshRetry(context, profileId) { cred -> upstream.fetchCredits(cred) }

    fun checkin(context: Context, profileId: String): WorkBuddyWire.CheckinOutcome =
        withRefreshRetry(context, profileId) { cred -> upstream.checkin(cred) }

    fun configuredModelIds(context: Context, profileId: String): List<String> {
        val profile = ApiSettingsStore(context.applicationContext).getProfile(profileId) ?: return emptyList()
        return PiModelConfig.decodeList(profile.modelsJson).map { it.id }
    }

    fun toPiModelConfig(model: WorkBuddyWire.Model): PiModelConfig {
        val levelMap = linkedMapOf<PiThinkingLevel, String?>()
        if (model.supportsReasoning) {
            if (model.supportedEfforts.isNotEmpty()) {
                levelMap[PiThinkingLevel.OFF] = if (model.canDisableThinking) "off" else null
                for (level in PiThinkingLevel.entries) {
                    if (level == PiThinkingLevel.OFF) continue
                    levelMap[level] = if (level.id in model.supportedEfforts) level.id else null
                }
            } else if (!model.canDisableThinking) {
                levelMap[PiThinkingLevel.OFF] = null
            }
        }
        return PiModelConfig(
            id = model.id,
            name = model.name.ifBlank { model.id },
            reasoning = model.supportsReasoning,
            supportsImage = model.supportsImages,
            contextWindow = model.contextWindow.coerceAtLeast(PiModelConfig.MIN_CONTEXT_WINDOW),
            maxTokens = model.maxTokens.coerceAtLeast(PiModelConfig.MIN_MAX_TOKENS),
            thinkingLevelMap = levelMap,
        )
    }

    fun defaultDisplayName(region: WorkBuddyWire.Region, credential: WorkBuddyWire.Credential): String {
        val suffix = credential.nickname.ifBlank { credential.uid.take(8) }
        return if (suffix.isNotEmpty()) {
            "WorkBuddy（${region.label}）· $suffix"
        } else {
            "WorkBuddy（${region.label}）"
        }
    }

    private fun <T> withRefreshRetry(
        context: Context,
        profileId: String,
        block: (WorkBuddyWire.Credential) -> T,
    ): T {
        val app = context.applicationContext
        val first = resolveValidCredential(app, profileId, forceRefresh = false)
            ?: throw IllegalStateException("WorkBuddy 账号未登录或凭证缺失")
        return try {
            block(first)
        } catch (_: WorkBuddyUpstreamClient.UnauthorizedException) {
            val refreshed = resolveValidCredential(app, profileId, forceRefresh = true)
                ?: throw IllegalStateException("WorkBuddy 登录已失效，请重新登录")
            block(refreshed)
        }
    }
}

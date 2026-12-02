package com.zhizhu.zhicode.compose.ui.settings

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.zhizhu.zhicode.background.AgentActivityPreferences
import com.zhizhu.zhicode.background.isColorOsDevice

@Composable
internal fun rememberAgentActivitySettings(): Pair<AgentActivityPreferences, (AgentActivityPreferences) -> Unit> {
    val context = LocalContext.current
    var settings by remember(context) { mutableStateOf(AgentActivityPreferences.read(context)) }
    return settings to { next ->
        next.save(context)
        settings = next
    }
}

@Composable
internal fun rememberFluidCloudSettingsAction(): (() -> Unit)? {
    val context = LocalContext.current
    if (Build.VERSION.SDK_INT < 36 || !isColorOsDevice()) return null
    return remember(context) {
        fun intent(action: String) = Intent(action).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        val promotion = intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS)
        val fallback = intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        val open: () -> Unit = {
            if (runCatching { context.startActivity(promotion) }.isFailure) {
                runCatching { context.startActivity(fallback) }
            }
        }
        open
    }
}

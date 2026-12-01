package com.zhizhu.zhicode.compose.ui.skin.miuix

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.ui.DeveloperAvatar
import com.zhizhu.zhicode.compose.ui.ZhiIcons
import com.zhizhu.zhicode.compose.ui.projectDevelopers
import com.zhizhu.zhicode.compose.ui.settings.SettingsGroup
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.preference.ArrowPreference

@Composable
internal fun DevelopersPage(onBack: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    Scaffold(
        topBar = {
            SmallTopAppBar(
                title = "开发者",
                defaultWindowInsetsPadding = false,
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painter = ZhiIcons.back, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding)
                .verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
        ) {
            SettingsGroup {
                projectDevelopers.forEach { developer ->
                    ArrowPreference(
                        title = developer.name,
                        summary = developer.login.takeIf { it != developer.name }?.let { "@$it" },
                        startAction = { DeveloperAvatar(developer) },
                        onClick = { runCatching { uriHandler.openUri(developer.profileUrl) } },
                    )
                }
            }
        }
    }
}

package com.zhizhu.zhicode.compose.ui.skin.m3e

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.ui.dialogs.PrimaryButton

/** 首次启动的协议页：独立一屏，同意后才进入流光特效。 */
@Composable
fun M3eAgreementPage(onAccept: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Scaffold(
        containerColor = scheme.surface,
        bottomBar = {
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                PrimaryButton(
                    text = "同意并继续",
                    onClick = onAccept,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 8.dp,
            ),
        ) {
            item(key = "agreement") { M3eAgreementBody() }
        }
    }
}

/** 协议正文：只负责读，动作由底部按钮承担。 */
@Composable
internal fun M3eAgreementBody() {
    val scheme = MaterialTheme.colorScheme
    val body = MaterialTheme.typography.bodyMedium
    val title = MaterialTheme.typography.headlineSmall
    val sections = listOf(
        "用户义务" to listOf(
            "使用本软件需自行承担网络服务及其他相关费用。",
            "你对自己使用本软件产生的行为与后果负责。",
            "请确保你的使用符合所在地区的法律法规。",
        ),
        "隐私与数据" to listOf(
            "本软件不主动收集你的个人信息，没有自己的服务器，不中转、不另存你的对话。",
            "你输入的对话内容只发送给你自己配置的模型服务商，由它按其隐私政策处理。",
            "配置项与会话保存在应用私有目录，卸载即全部删除。",
        ),
        "开源许可" to listOf(
            "ZhiCode 以 Apache-2.0 许可开源，随应用分发的第三方组件继续适用各自的许可。",
            "完整归属与许可文本可在「关于 → 第三方开源项目」中查阅。",
        ),
        "免责" to listOf(
            "本软件按「现状」提供，不附带任何明示或暗示的担保。",
            "因使用本软件造成的任何直接或间接损失，作者不承担责任。",
            "测试版本可能存在不稳定或功能缺失。",
        ),
    )
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text("ZhiCode 用户协议与隐私政策", color = scheme.onSurface, style = title)
        Text(
            text = "开始使用前请阅读以下条款。",
            color = scheme.onSurfaceVariant,
            style = body,
            modifier = Modifier.padding(top = 8.dp),
        )
        sections.forEach { (heading, lines) ->
            Text(
                text = heading,
                color = scheme.onSurface,
                fontWeight = FontWeight.Medium,
                style = body,
                modifier = Modifier.padding(top = 20.dp, bottom = 6.dp),
            )
            lines.forEach { line ->
                Text(
                    text = "· $line",
                    color = scheme.onSurfaceVariant,
                    style = body,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
        }
    }
}

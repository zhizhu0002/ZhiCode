package com.zhizhu.zhicode.compose.ui.skin.mochi

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.persistentListOf
import com.zhizhu.zhicode.compose.model.LicenseEntry
import com.zhizhu.zhicode.compose.model.PROJECT_URL
import com.zhizhu.zhicode.compose.model.THIRD_PARTY_LICENSES
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.Text
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListSectionFooter
import ui.feice.mochi.theme.MochiTheme

@Composable
fun MochiLicensesPage(onBack: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    val openUri: (String) -> Unit = { url -> runCatching { uriHandler.openUri(url) } }
    var selectedName by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = selectedName?.let { name -> THIRD_PARTY_LICENSES.firstOrNull { it.name == name } }
    val groups = remember { THIRD_PARTY_LICENSES.groupBy { it.group } }

    MochiLazyCompactTitleScaffold(
        title = "第三方开源项目",
        navigationIcon = { MochiBackButton(onClick = onBack) },
    ) {
        item {
            MochiListSectionFooter(
                "点击任意一项可以打开它的主页；没有主页的项点击查看本应用对它的改动说明。",
            )
        }

        groups.forEach { (groupName, entries) ->
            item(key = "group-$groupName") {
                MochiListSection(header = groupName) {
                    entries.forEach { entry ->
                        MochiListRow(
                            title = entry.name,
                            subtitle = "${entry.author} · ${entry.license}",
                            chevron = true,
                            onClick = {
                                val home = entry.homepage
                                if (home != null) openUri(home) else selectedName = entry.name
                            },
                        )
                    }
                }
            }
        }

        item {
            MochiListSection {
                MochiListRow(
                    title = "完整第三方声明（NOTICE）",
                    subtitle = "归属、修改说明与许可文本",
                    chevron = true,
                    onClick = { openUri("$PROJECT_URL/blob/main/NOTICE") },
                )
            }
        }
    }

    LicenseDetailDialog(entry = selected, onDismiss = { selectedName = null })
}

@Composable
private fun LicenseDetailDialog(entry: LicenseEntry?, onDismiss: () -> Unit) {
    MochiDialog(
        visible = entry != null,
        onDismissRequest = onDismiss,
        title = entry?.name.orEmpty(),
        actions = persistentListOf(
            MochiDialogAction("关闭", MochiDialogActionRole.Cancel, onClick = onDismiss),
        ),
        message = entry?.let { item ->
            "${item.author} · ${item.license}" + if (item.version != "—") " · ${item.version}" else ""
        },
    ) {
        val detail = entry?.detail.orEmpty()
        Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text(text = detail, style = MochiTheme.textStyles.body, color = MochiTheme.colorScheme.onSurface)
        }
    }
}

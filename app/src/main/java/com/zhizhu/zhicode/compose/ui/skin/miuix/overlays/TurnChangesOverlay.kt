package com.zhizhu.zhicode.compose.ui.skin.miuix.overlays

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.model.TurnChangesSheetState
import com.zhizhu.zhicode.compose.ui.chat.TurnChangesSheetBody
import com.zhizhu.zhicode.compose.ui.core.rememberLastNonNull
import com.zhizhu.zhicode.compose.ui.dialogs.ZhiSheetCardColors
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet

/** Miuix 皮肤下的单轮文件变更与 Diff 审查抽屉。 */
@Composable
fun TurnChangesOverlay(
    sheet: TurnChangesSheetState?,
    onSelectFile: (String) -> Unit,
    onCopyDiff: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val shown = rememberLastNonNull(sheet) ?: return
    val currentDiff = shown.selectedFile?.diff.orEmpty()
    OverlayBottomSheet(
        show = sheet != null,
        title = "已修改 ${shown.files.size} 个文件",
        onDismissRequest = onDismiss,
        endAction = {
            if (currentDiff.isNotBlank()) {
                TextButton(
                    text = "复制 Diff",
                    onClick = { onCopyDiff(currentDiff) },
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                colors = ZhiSheetCardColors(),
            ) {
                TurnChangesSheetBody(
                    sheet = shown,
                    onSelectFile = onSelectFile,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
    }
}

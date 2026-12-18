package com.zhizhu.zhicode.compose.ui.settings

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.data.ChatFontLoader
import com.zhizhu.zhicode.compose.data.ThemeSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme

/** 界面字体的导入与移除，以及最近一次失败的原因。 */
internal class ThemeAssetActions(
    val import: () -> Unit,
    val remove: () -> Unit,
    val error: String?,
)

@Composable
internal fun ThemeAssetError(error: String?) {
    error?.let { message ->
        Text(
            text = message,
            color = MaterialTheme.colorScheme.error,
            fontSize = MaterialTheme.typography.bodySmall.fontSize,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )
    }
}

@Composable
internal fun rememberAppFontActions(
    theme: ThemeSettings,
    onChange: ((ThemeSettings) -> ThemeSettings) -> Unit,
): ThemeAssetActions {
    val context = LocalContext.current
    val error = remember { mutableStateOf<String?>(null) }
    return ThemeAssetActions(
        import = rememberAssetPicker(ActivityResultContracts.OpenDocument(), ChatFontLoader.MIME_TYPES, error) { uri ->
            val imported = withContext(Dispatchers.IO) {
                ChatFontLoader.import(context, uri, displayName(context, uri), ChatFontLoader.Slot.APP)
            }.getOrThrow()
            onChange { it.copy(appFontPath = imported.relativePath, appFontName = imported.displayName) }
        },
        remove = rememberAssetAction(error) {
            withContext(Dispatchers.IO) { ChatFontLoader.delete(context, theme.appFontPath) }
            onChange { it.copy(appFontPath = "", appFontName = "") }
        },
        error = error.value,
    )
}

/** 用 [contract] 打开文件选择器，选中的文件交给 [action]。 */
@Composable
private fun <I> rememberAssetPicker(
    contract: ActivityResultContract<I, Uri?>,
    input: I,
    error: MutableState<String?>,
    action: suspend (Uri) -> Unit,
): () -> Unit {
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(contract) { uri ->
        if (uri != null) scope.launch { runAsset(error, uri) { action(uri) } }
    }
    return remember(picker, input) { { picker.launch(input) } }
}

/** 直接执行 [action]。 */
@Composable
private fun rememberAssetAction(error: MutableState<String?>, action: suspend () -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    return remember { { scope.launch { runAsset(error, null) { action() } } } }
}

/** 失败时把原因写进 [error]，失败文案按"导入"措辞。 */
private suspend fun runAsset(error: MutableState<String?>, uri: Uri?, block: suspend () -> Unit) {
    runCatching { block() }
        .onSuccess { error.value = null }
        .onFailure {
            Log.w("ZhiThemeAsset", "import failed: $uri", it)
            error.value = "导入失败：${it.message ?: it.javaClass.simpleName}"
        }
}

private fun displayName(context: Context, uri: Uri): String =
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull().orEmpty()

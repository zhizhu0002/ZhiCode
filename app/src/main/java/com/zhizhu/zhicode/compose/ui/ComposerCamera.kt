package com.zhizhu.zhicode.compose.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.zhizhu.zhicode.compose.state.WorkspaceViewModel
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ComposerCameraFileProvider : FileProvider()

internal val LocalComposerCamera = staticCompositionLocalOf<(() -> Unit)?> { null }

private val takeComposerPicture = object : ActivityResultContracts.TakePicture() {
    override fun createIntent(context: Context, input: Uri): Intent =
        super.createIntent(context, input).apply {
            clipData = ClipData.newRawUri(null, input)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
}

private fun photoUri(context: Context, file: File): Uri =
    FileProvider.getUriForFile(context, "${context.packageName}.composer-camera", file)

@Composable
internal fun rememberComposerCamera(viewModel: WorkspaceViewModel): () -> Unit {
    val context = LocalContext.current
    val directory = remember(context) { File(context.cacheDir, "composer-camera") }
    var pendingPhoto by rememberSaveable { mutableStateOf<String?>(null) }
    var targetSession by rememberSaveable { mutableStateOf("") }
    val launcher = rememberLauncherForActivityResult(takeComposerPicture) { saved ->
        val name = pendingPhoto ?: return@rememberLauncherForActivityResult
        val file = File(directory, name)
        pendingPhoto = null
        val uri = if (saved) runCatching { photoUri(context, file) }.getOrNull() else null
        viewModel.finishCameraAttachment(file, uri, targetSession)
        if (saved && uri == null) viewModel.showMessage("无法读取拍摄的照片", isError = true)
    }

    val openCamera = remember(directory, launcher, viewModel, context) {
        launch@{
            if (pendingPhoto != null) return@launch
            val time = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.ROOT).format(Date())
            val file = File(directory, "拍照_$time.jpg")
            var created = false
            try {
                directory.mkdirs()
                created = file.createNewFile()
                if (!created) throw IOException("Photo file already exists")
                val uri = photoUri(context, file)
                targetSession = viewModel.beginCameraAttachment()
                pendingPhoto = file.name
                launcher.launch(uri)
            } catch (error: Exception) {
                pendingPhoto = null
                if (created) viewModel.finishCameraAttachment(file, null, targetSession)
                viewModel.showMessage(
                    if (error is ActivityNotFoundException) "设备没有可用的相机应用" else "无法打开相机",
                    isError = true,
                )
            }
        }
    }
    val requestPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) openCamera()
        else viewModel.showMessage("请允许相机权限后再拍照", isError = true)
    }
    return remember(context, openCamera, requestPermission) {
        {
            if (context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                openCamera()
            } else {
                requestPermission.launch(Manifest.permission.CAMERA)
            }
        }
    }
}

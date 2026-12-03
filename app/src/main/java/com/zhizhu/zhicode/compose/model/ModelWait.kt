package com.zhizhu.zhicode.compose.model

private val modelWaitPhrases = listOf(
    "等待模型响应…",
    "等待首段输出…",
    "等候模型返回…",
    "等待模型开始作答…",
    "正在等候回复…",
)

internal fun WorkspaceUiState.waitingForModel(label: String = modelWaitLabel ?: modelWaitPhrases.random()): WorkspaceUiState =
    copy(modelWaitLabel = label, workingStatus = label)

internal fun WorkspaceUiState.modelWaitIndicator(): String? = when {
    transcriptHasNewer -> null
    stopping -> "正在停止…"
    permissionRequest != null || planApproval != null || choicePicker != null -> null
    composerBusy -> modelWaitLabel
    else -> null
}

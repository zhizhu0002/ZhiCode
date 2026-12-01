package com.zhizhu.zhicode.compose.runtime

internal enum class StartupPhase {
    Loading,
    Ready,
    Failed,
    OobeFade,
    OobeLoading,
    OobeReady,
    OobeFailed,
    OobeReveal,
    Idle,
}

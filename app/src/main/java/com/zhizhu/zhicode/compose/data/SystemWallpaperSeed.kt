package com.zhizhu.zhicode.compose.data

import android.content.Context
import android.os.Build

/** 系统按桌面壁纸算出的 Monet 主色。 */
object SystemWallpaperSeed {

    private var cached: Long? = null

    /** 读不到返回 null；成功的结果在会话内缓存。 */
    fun read(context: Context): Long? {
        cached?.let { return it }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        return runCatching { 0xFF000000L or context.getColor(android.R.color.system_accent1_500).toLong() }
            .getOrNull()?.also { cached = it }
    }
}

package com.zhizhu.zhicode.compose.ui.core

import com.termux.shared.termux.TermuxConstants

/** 面包屑的一节。 */
internal data class BreadcrumbCrumb(val path: String, val label: String)

/** 把文件路径切成面包屑；起点按 HOME / 共享存储 / 根目录归类。 */
internal fun breadcrumbCrumbs(filePath: String): List<BreadcrumbCrumb> {
    val normalized = filePath.trimEnd('/').ifEmpty { "/" }
    val appRoot = TermuxConstants.TERMUX_DATA_DIR_PATH.trimEnd('/')
    val sharedRoot = "/storage/emulated/0"
    val isSharedPath = normalized == sharedRoot || normalized.startsWith("$sharedRoot/")
    val start = when {
        normalized == appRoot || normalized.startsWith("$appRoot/") -> appRoot
        isSharedPath -> sharedRoot
        else -> "/"
    }
    val rest = if (normalized == start) "" else normalized.removePrefix(if (start == "/") "/" else "$start/")
    val startLabel = if (start == sharedRoot) "sdcard" else start.substringAfterLast('/').ifEmpty { "/" }
    val crumbs = mutableListOf(BreadcrumbCrumb(start, startLabel))
    var path = if (start == "/") "" else start
    rest.split('/').filter(String::isNotEmpty).forEach {
        path += "/$it"
        crumbs += BreadcrumbCrumb(path, it)
    }
    return crumbs
}

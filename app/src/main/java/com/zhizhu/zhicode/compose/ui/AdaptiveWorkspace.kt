package com.zhizhu.zhicode.compose.ui

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import kotlin.math.roundToInt

internal const val ExpandedSidebarDp = 264
internal const val SidebarRailDp = 56
private const val WideWidthDp = 560
private const val ChatMinDp = 400
private const val WorkspacePanelMinDp = 320
private const val WorkspaceDividersDp = 2

internal data class AdaptiveWorkspaceGeometry(val widthDp: Int, val landscape: Boolean) {
    val wide: Boolean get() = landscape && widthDp >= WideWidthDp
    val splitSettings: Boolean get() = wide
    val canPinSidebar: Boolean get() = wide && widthDp >= ExpandedSidebarDp + ChatMinDp + 1

    fun panelWidth(sidebarExpanded: Boolean): Int? {
        val sidebar = if (sidebarExpanded) ExpandedSidebarDp else SidebarRailDp
        val available = widthDp - sidebar - ChatMinDp - WorkspaceDividersDp
        if (!wide || available < WorkspacePanelMinDp) return null
        return (widthDp * .30f).toInt().coerceIn(WorkspacePanelMinDp, minOf(480, available))
    }

    fun panelPlacement(toolSelected: Boolean, sidebarExpanded: Boolean): WorkspacePanelPlacement = when {
        !toolSelected -> WorkspacePanelPlacement.Closed
        panelWidth(sidebarExpanded) != null -> WorkspacePanelPlacement.SideBySide
        else -> WorkspacePanelPlacement.InPlace
    }
}

internal enum class WorkspacePanelPlacement { Closed, SideBySide, InPlace }
internal enum class SidebarLaunch { Search, AddWorkspace }

internal fun centerLandscapeComposer(wide: Boolean, blank: Boolean, heightDp: Float, imeVisible: Boolean): Boolean =
    wide && blank && heightDp >= 256f && !imeVisible

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun rememberAdaptiveWorkspaceGeometry(): AdaptiveWorkspaceGeometry {
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    // 可用宽度与窗口裁剪方式保持一致：忽略刘海时不再扣掉挖孔区。
    val ignoreCutout = com.zhizhu.zhicode.compose.theme.LocalThemeSettings.current.ignoreDisplayCutout
    val insets = if (ignoreCutout) {
        WindowInsets.systemBarsIgnoringVisibility
    } else {
        WindowInsets.systemBarsIgnoringVisibility.union(WindowInsets.displayCutout)
    }
    val baseDensity = LocalContext.current.resources.displayMetrics.density
    val horizontalInsets = (insets.getLeft(density, direction) + insets.getRight(density, direction)) / baseDensity
    val width = (configuration.screenWidthDp - horizontalInsets).roundToInt().coerceAtLeast(0)
    return AdaptiveWorkspaceGeometry(width, configuration.screenWidthDp > configuration.screenHeightDp)
}

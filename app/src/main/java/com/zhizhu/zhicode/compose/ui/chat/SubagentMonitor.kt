package com.zhizhu.zhicode.compose.ui.chat

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.model.SubagentActivity
import com.zhizhu.zhicode.compose.theme.ZhiColors
import com.zhizhu.zhicode.compose.theme.ZhiRadius
import com.zhizhu.zhicode.compose.ui.Glass
import com.zhizhu.zhicode.compose.ui.ZhiIcons
import com.zhizhu.zhicode.compose.ui.ZhiMotion
import com.zhizhu.zhicode.compose.ui.effects.ZhiSquircle
import com.zhizhu.zhicode.compose.ui.floatingHorizontalInset
import com.zhizhu.zhicode.compose.ui.pages.LocalZhiPageSet
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal val SubagentMonitorInset = 54.dp

@Composable
internal fun SubagentMonitor(
    activities: Map<String, SubagentActivity>,
    wide: Boolean,
    glass: Glass,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val live = activities.values.filter { it.running }
    if (live.isEmpty()) return
    var expanded by remember { mutableStateOf(false) }
    BackHandler(enabled = expanded) { expanded = false }
    val expressive = LocalZhiPageSet.current.isM3e
    val material = MaterialTheme.colorScheme
    val miuix = MiuixTheme.colorScheme
    val surface = if (expressive) material.surfaceContainerHigh else miuix.surfaceContainerHigh
    val ink = if (expressive) material.onSurface else miuix.onSurface
    val muted = if (expressive) material.onSurfaceVariant else miuix.onSurfaceVariantSummary
    val accent = if (expressive) material.primary else miuix.primary
    val body = if (expressive) MaterialTheme.typography.bodyMedium else MiuixTheme.textStyles.body2
    val small = if (expressive) MaterialTheme.typography.bodySmall else MiuixTheme.textStyles.footnote1
    val border = if (glass.supported) glass.edgeHighlight() else muted.copy(alpha = 0.24f)
    val shape = ZhiSquircle(ZhiRadius.floating)
    val running = live.count { it.status == "running" }
    val queued = live.count { it.status == "queued" }
    val summary = listOfNotNull(
        "$running 运行中".takeIf { running > 0 },
        "$queued 排队".takeIf { queued > 0 },
    ).joinToString(" · ")
    Column(
        modifier = modifier
            .padding(horizontal = floatingHorizontalInset(wide), vertical = 5.dp)
            .widthIn(max = 500.dp)
            .fillMaxWidth()
            .shadow(4.dp, shape)
            .then(glass.blur(Modifier, shape))
            .background(glass.surfaceColor(surface), shape)
            .border(1.dp, border, shape)
            .clip(shape),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .semantics { stateDescription = if (expanded) "已展开" else "已折叠" }
                .clickable(role = Role.Button) { expanded = !expanded }
                .heightIn(min = 44.dp)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(ZhiIcons.mindMap, null, Modifier.size(17.dp), tint = accent)
            Text("子 Agent · ${live.size}", Modifier.weight(1f), color = ink, style = body, fontWeight = FontWeight.Medium)
            if (summary.isNotEmpty()) Text(summary, color = accent, style = small, maxLines = 1)
            val rotation = animateFloatAsState(
                targetValue = if (expanded) 180f else 0f,
                animationSpec = ZhiMotion.fadeInSpec,
                label = "subagentMonitorChevron",
            )
            Icon(ZhiIcons.collapse, null, Modifier.size(17.dp).graphicsLayer { rotationZ = rotation.value }, tint = muted)
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(animationSpec = ZhiMotion.sizeSpec, expandFrom = Alignment.Top) +
                fadeIn(ZhiMotion.fadeInSpec),
            exit = shrinkVertically(animationSpec = ZhiMotion.sizeSpec, shrinkTowards = Alignment.Top) +
                fadeOut(ZhiMotion.fadeOutSpec),
            label = "subagent-monitor-panel",
        ) {
            val entries = remember(live) { live.asReversed() }
            val maxHeight = (LocalConfiguration.current.screenHeightDp.dp * 0.36f).coerceAtMost(320.dp)
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = maxHeight)) {
                items(entries, key = { it.runId }) { activity ->
                    HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = muted.copy(alpha = 0.16f))
                    val detail = activity.progress.ifBlank { activity.output }
                    val statusColor = when (activity.status) {
                        "running", "queued" -> accent
                        "completed" -> ZhiColors.green()
                        "failed" -> ZhiColors.red()
                        else -> muted
                    }
                    Column(
                        Modifier.fillMaxWidth()
                            .clickable(enabled = activity.running, role = Role.Button) { onOpen(activity.runId) }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(activity.agent.ifBlank { "子 Agent" }, Modifier.weight(1f), color = ink,
                                style = body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(activity.statusLabel, color = statusColor, style = small)
                        }
                        SubagentMonitorDetail(activity.task, muted, small)
                        if (detail != activity.task) SubagentMonitorDetail(detail, ink, small)
                    }
                }
            }
        }
    }
}

@Composable
private fun SubagentMonitorDetail(text: String, color: Color, style: TextStyle) {
    if (text.isNotBlank()) {
        Text(text, color = color, style = style, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

package com.zhizhu.zhicode.compose.model

object TurnLayout {

    /** 分块所需的最小输入。 */
    data class Entry(val id: String, val isUser: Boolean)

    /** 对话流里的一块。 */
    sealed interface Block {
        /** 这块自己的 key（`LazyColumn` 的 item key 用它）。 */
        val key: String

        /** 不与他人成块：目前只有用户发言。 */
        data class Standalone(val id: String) : Block {
            override val key: String get() = id
        }

        data class Turn(
            val id: String,
            val ids: List<String>,
            /** 稳定 key。 */
            val stableKey: String = id,
        ) : Block {
            override val key: String get() = stableKey
        }
    }

    /** 把对话流切成块。 */
    fun blocks(entries: List<Entry>, pinnedKeys: Map<Int, String> = emptyMap()): List<Block> {
        if (entries.isEmpty()) return emptyList()
        val out = ArrayList<Block>(entries.size)
        var turnIds = ArrayList<String>()

        fun sealTurn() {
            if (turnIds.isEmpty()) return
            val index = out.size
            out += Block.Turn(
                id = turnIds.first(),
                ids = turnIds.toList(),
                stableKey = pinnedKeys[index] ?: turnIds.first(),
            )
            turnIds = ArrayList()
        }

        for (entry in entries) {
            if (entry.isUser) {
                sealTurn()
                out += Block.Standalone(entry.id)
            } else {
                turnIds.add(entry.id)
            }
        }
        sealTurn()
        return out
    }

    fun pinForPrepend(previous: List<Block>, next: List<Block>): Map<Int, String> {
        if (previous.isEmpty() || next.isEmpty()) return emptyMap()
        val out = HashMap<Int, String>()
        val shared = minOf(previous.size, next.size)
        for (back in 0 until shared) {
            val newIndex = next.size - 1 - back
            val old = previous[previous.size - 1 - back]
            val new = next[newIndex]
            if (old is Block.Turn && new is Block.Turn) {
                if (old.ids.any { it in new.ids }) out[newIndex] = old.key
            }
        }
        return out
    }

    /** 这一块里有没有这条消息。 */
    fun containsMessage(block: Block, id: String): Boolean = when (block) {
        is Block.Standalone -> block.id == id
        is Block.Turn -> block.ids.contains(id)
    }

    /** 助手回合时间线上的渲染节点（按事件发生顺序交错排列，相邻只读工具跨步自动归组）。 */
    sealed interface TimelineNode {
        val key: String

        data class Thinking(val itemId: String, val block: ChatBlock.Thinking) : TimelineNode {
            override val key: String get() = "${itemId}:${block.id}"
        }

        data class Text(val itemId: String, val block: ChatBlock.Text) : TimelineNode {
            override val key: String get() = "${itemId}:${block.id}"
        }

        data class SingleTool(val itemId: String, val block: ChatBlock.Tool) : TimelineNode {
            override val key: String get() = "${itemId}:${block.id}"
        }

        data class ToolGroup(
            val itemId: String,
            val group: ToolGrouping.Segment.Group,
            val tools: List<Pair<String, ChatBlock.Tool>>,
        ) : TimelineNode {
            override val key: String get() = "group:${group.key}"
        }

        data class Notice(val item: ChatItem) : TimelineNode {
            override val key: String get() = item.id
        }
    }

    /** 将一个助手回合内所有非用户条目按真实块序列展开，并把连续可折叠只读工具自动归并。 */
    fun timeline(members: List<ChatItem>): List<TimelineNode> {
        if (members.isEmpty()) return emptyList()
        val out = ArrayList<TimelineNode>(members.size * 2)
        val pendingTools = ArrayList<Pair<String, ChatBlock.Tool>>()

        fun flushTools() {
            if (pendingTools.isEmpty()) return
            val byId = pendingTools.associateBy { it.second.activity.id }
            val entries = pendingTools.map { (_, block) ->
                val a = block.activity
                ToolGrouping.Entry(
                    toolId = a.id,
                    name = a.toolName,
                    hint = a.hint,
                    readRequests = a.readRequests,
                    completed = a.completed,
                    failed = a.failed,
                )
            }
            for (seg in ToolGrouping.group(entries)) {
                when (seg) {
                    is ToolGrouping.Segment.Single -> {
                        val pair = byId[seg.entry.toolId]
                            ?: pendingTools.first { it.second.activity.id == seg.entry.toolId }
                        out += TimelineNode.SingleTool(pair.first, pair.second)
                    }
                    is ToolGrouping.Segment.Group -> {
                        val groupTools = seg.members.mapNotNull { m -> byId[m.toolId] }
                        val hostItemId = groupTools.firstOrNull()?.first ?: ""
                        out += TimelineNode.ToolGroup(hostItemId, seg, groupTools)
                    }
                }
            }
            pendingTools.clear()
        }

        for (item in members) {
            if (item.kind == ChatKind.ERROR || item.kind == ChatKind.INFO) {
                flushTools()
                out += TimelineNode.Notice(item)
                continue
            }
            for (block in item.effectiveBlocks()) {
                when (block) {
                    is ChatBlock.Thinking -> {
                        flushTools()
                        out += TimelineNode.Thinking(item.id, block)
                    }
                    is ChatBlock.Text -> {
                        flushTools()
                        out += TimelineNode.Text(item.id, block)
                    }
                    is ChatBlock.Tool -> pendingTools.add(item.id to block)
                }
            }
        }
        flushTools()
        return out
    }
}

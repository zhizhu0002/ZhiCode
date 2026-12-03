package com.zhizhu.zhicode.compose.model

internal fun ChatItem.keepCompletedModelSteps(blockCount: Int): ChatItem {
    val previous = blocks.take(blockCount)
    return copy(
        blocks = previous,
        body = previous.filterIsInstance<ChatBlock.Text>().joinToString("") { it.text },
        thinking = previous.filterIsInstance<ChatBlock.Thinking>().joinToString("") { it.text },
        processSteps = emptyList(),
    )
}

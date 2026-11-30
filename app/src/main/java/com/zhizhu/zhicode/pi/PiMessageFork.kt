package com.zhizhu.zhicode.pi

import org.json.JSONArray

internal fun findPiForkEntry(messages: JSONArray, storedPrompts: List<String>, index: Int): String? {
    val target = storedPrompts.getOrNull(index) ?: return null
    val selected = messages.optJSONObject(index) ?: return null
    val remotePrompts = (0 until messages.length()).map { messages.optJSONObject(it)?.optString("text")?.trim() }
    if (storedPrompts.take(index + 1) != remotePrompts.take(index + 1)) return null
    if (storedPrompts != remotePrompts &&
        (storedPrompts.count { it == target } != 1 || remotePrompts.count { it == target } != 1)
    ) return null
    return selected.optString("entryId").takeIf { it.isNotBlank() }
}

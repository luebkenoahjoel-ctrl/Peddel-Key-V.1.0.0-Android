package com.example.peddelkey

data class ClipEntry(
    val id: String,
    val text: String,
    val createdAtMs: Long,
    val pinned: Boolean = false
)

class ClipboardHistoryStore(
    private val retentionMs: Long = 10 * 60 * 1000L
) {
    private val entries = mutableListOf<ClipEntry>()

    fun add(text: String, nowMs: Long = System.currentTimeMillis()) {
        if (text.isBlank()) return
        entries.removeAll { it.text == text && !it.pinned }
        entries.add(0, ClipEntry("$nowMs-${text.hashCode()}", text, nowMs))
        prune(nowMs)
    }

    fun togglePin(id: String) {
        val index = entries.indexOfFirst { it.id == id }
        if (index >= 0) {
            val current = entries[index]
            entries[index] = current.copy(pinned = !current.pinned)
        }
    }

    fun visibleItems(nowMs: Long = System.currentTimeMillis()): List<ClipEntry> {
        prune(nowMs)
        return entries.sortedByDescending { it.pinned }
    }

    private fun prune(nowMs: Long) {
        entries.removeAll { !it.pinned && (nowMs - it.createdAtMs) > retentionMs }
    }
}

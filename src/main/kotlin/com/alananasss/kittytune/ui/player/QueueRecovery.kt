package com.alananasss.kittytune.ui.player

/** UI-thread owner: finishing an older request may not release a newer one. */
internal class QueueRadioOwner {
    private var generation = 0L
    private var active: Long? = null
    val busy get() = active != null

    fun begin(): Long = (++generation).also { active = it }
    fun invalidate() { generation++; active = null }
    fun owns(ticket: Long) = active == ticket
    fun finish(ticket: Long) { if (owns(ticket)) active = null }
}

/** Fixed Fisher–Yates order using java.util.Random's specified seeded nextInt sequence.
 * A compatible peer uses the seed to unshuffle; older peers simply play the transmitted order. */
internal fun remoteShuffleIndices(size: Int, seed: Long): List<Int> {
    val result = (0 until size).toMutableList()
    val random = java.util.Random(seed)
    for (i in result.lastIndex downTo 1) java.util.Collections.swap(result, i, random.nextInt(i + 1))
    return result
}

/** The next surviving entry starts at its own beginning, not the missing entry's timestamp. */
internal fun <T> historyPlaybackTarget(queue: List<T>, saved: Int, offset: Long, keep: (T) -> Boolean): Pair<Int, Long>? {
    val kept = queue.indices.filter { keep(queue[it]) }
    if (kept.isEmpty()) return null
    val exact = kept.indexOf(saved)
    if (exact >= 0) return exact to offset.coerceAtLeast(0)
    val successor = kept.indexOfFirst { it > saved }
    return (if (successor < 0) kept.lastIndex else successor) to 0L
}

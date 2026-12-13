package com.alananasss.kittytune.ui.library

/** Counts children once, preserving duplicate entries. Null denotes the root, not a folder. */
internal fun countLibraryChildren(parentIds: Sequence<Long?>): Map<Long, Int> {
    val counts = HashMap<Long, Int>()
    for (id in parentIds) if (id != null) counts[id] = (counts[id] ?: 0) + 1
    return counts
}

/** Keep equal elements in place; callers publish snapshot-list changes atomically. */
internal fun <T> reconcileLibraryList(target: MutableList<T>, next: List<T>) {
    applyLibraryListChanges(target, next, libraryListChanges(target, next))
}

/**
 * The indices, among those [current] and [next] share, where [next] holds a different element: the comparing half
 * of [reconcileLibraryList], which touches neither list and can run off the UI thread.
 *
 * When the repository rebuilds its list, every track is a new instance and is compared field by field, nested
 * lists and all: about 180 ms for a library of 4,767 likes in the native build, which on the UI thread stalled
 * whatever was moving on screen (a 150-190 ms frame in the full player's transition). The same instance is taken
 * as equal without asking it.
 */
internal fun <T> libraryListChanges(current: List<T>, next: List<T>): IntArray {
    val shared = minOf(current.size, next.size)
    var changes = IntArray(0)
    var count = 0
    for (index in 0 until shared) {
        val old = current[index]
        val new = next[index]
        if (old === new || old == new) continue
        if (count == changes.size) changes = changes.copyOf(maxOf(16, count * 2))
        changes[count++] = index
    }
    return changes.copyOf(count)
}

/** The writing half of [reconcileLibraryList]: [changes] as [libraryListChanges] found them for [target]. */
internal fun <T> applyLibraryListChanges(target: MutableList<T>, next: List<T>, changes: IntArray) {
    for (index in changes) target[index] = next[index]
    val shared = minOf(target.size, next.size)
    if (target.size > next.size) target.subList(next.size, target.size).clear()
    else if (next.size > shared) target.addAll(next.subList(shared, next.size))
}

package com.alananasss.kittytune.ui.player

/** Tracks the latest comment page load so stale async responses are discarded. */
internal class CommentPageRequests {
    private var latestRequestId = 0L
    private var inFlightId: Long? = null

    fun start(): Long {
        val next = ++latestRequestId
        inFlightId = next
        return next
    }

    fun isCurrent(requestId: Long): Boolean = requestId == latestRequestId

    fun finish(requestId: Long): Boolean {
        val matches = isCurrent(requestId)
        if (matches && inFlightId == requestId) {
            inFlightId = null
        }
        return matches
    }

    fun cancelAll() {
        ++latestRequestId
        inFlightId = null
    }
}

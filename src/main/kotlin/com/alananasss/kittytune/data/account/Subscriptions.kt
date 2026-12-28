package com.alananasss.kittytune.data.account

import com.alananasss.kittytune.ui.player.child
import com.alananasss.kittytune.ui.player.text
import com.google.gson.JsonObject

/** A plan the account pays for: one for listening, or one for [creator]s. [store] is where it is managed. */
internal data class Subscription(val name: String, val creator: Boolean, val store: String)

internal fun JsonObject.subscriptions(): List<Subscription> = listOf("creator_plan" to true, "plan" to false).mapNotNull { (key, creator) ->
    val plan = child(key) ?: return@mapNotNull null
    val id = (plan.text("plan_id") ?: plan.text("id"))?.lowercase()
    if (id.isNullOrBlank() || id == "none" || id == "free") return@mapNotNull null
    Subscription(
        plan.text("plan_name")?.ifBlank { null } ?: id, creator,
        if (plan.text("vendor") == "google_play") "https://play.google.com/store/account/subscriptions" else "https://soundcloud.com/you/subscriptions",
    )
}

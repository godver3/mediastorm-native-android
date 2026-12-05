package com.strmr.tv.api

import com.strmr.tv.app.Config
import kotlinx.serialization.Serializable

/**
 * The admin page's "Identify" button (`POST /api/clients/{id}/ping`) queues a ping the server
 * keeps for 30 s and hands out once. Settings polls this while open, as the Expo app did, and
 * shows a popup so the user can tell which device was identified.
 */
@Serializable
private data class PingCheck(val ping: Boolean = false)

/** Whether the admin page pinged this device; the server clears the ping on read. */
suspend fun ApiClient.checkIdentifyPing(): Boolean = runCatching {
    send<PingCheck>("GET", "/api/clients/${segment(Config.clientId)}/ping", promptOnLock = false, timeoutMs = 10_000)
}.getOrNull()?.ping ?: false

/** How often Settings checks for a ping. */
const val IDENTIFY_PING_POLL_MS = 3_000L

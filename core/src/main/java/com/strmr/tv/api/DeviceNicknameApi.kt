package com.strmr.tv.api

import com.strmr.tv.app.Config
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * This device's nickname on the server (`/api/clients/{id}`), which the admin device list and
 * Active Streams show in place of the device's own name. Settings › Device Name edits it on
 * the TV and phone apps, as on iOS and tvOS.
 */
@Serializable
private data class ClientRecord(val nickname: String? = null)

/** The nickname; null when none is set (or the server can't say). */
suspend fun ApiClient.deviceNickname(): String? = runCatching {
    send<ClientRecord>("GET", "/api/clients/${segment(Config.clientId)}", promptOnLock = false, timeoutMs = 10_000)
}.getOrNull()?.nickname?.ifBlank { null }

/** Sets (or, with a blank name, clears) the nickname; returns the saved one. */
suspend fun ApiClient.setDeviceNickname(name: String): String? =
    send<ClientRecord>("PUT", "/api/clients/${segment(Config.clientId)}", body = buildJsonObject { put("nickname", name.trim().take(64)) })
        .nickname?.ifBlank { null }

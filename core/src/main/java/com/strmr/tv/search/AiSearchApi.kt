package com.strmr.tv.search

import com.strmr.tv.api.ApiClient
import com.strmr.tv.api.ListedTitle
import com.strmr.tv.api.Title
import kotlinx.serialization.Serializable

@Serializable
private data class AiStatus(val available: Boolean = false)

@Serializable
private data class AiPicks(val items: List<ListedTitle>? = null, val total: Int? = null)

/** `GET /api/recommendations/status`: whether the server has an AI key for descriptive search. */
suspend fun ApiClient.aiSearchAvailable(): Boolean =
    send<AiStatus>("GET", "/api/recommendations/status", mapOf("userId" to profileId), promptOnLock = false, timeoutMs = 15_000).available

/**
 * `GET /api/recommendations/custom?q=`: the server's AI picks for a description ("80s sci-fi
 * with robots"), the same items as a trending list. Slow, so a long timeout.
 */
suspend fun ApiClient.aiSearch(prompt: String): List<Title> =
    send<AiPicks>("GET", "/api/recommendations/custom", mapOf("q" to prompt, "userId" to profileId), timeoutMs = 120_000)
        .items.orEmpty().map { it.title }

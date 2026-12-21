package com.strmr.tv.ui.settings

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.tv.material3.ListItem
import androidx.tv.material3.Text
import com.strmr.tv.adaptive.ThroughputSource
import com.strmr.tv.adaptive.ThroughputRules
import com.strmr.tv.adaptive.ThroughputStore
import com.strmr.tv.api.ApiClient
import com.strmr.tv.api.adaptivePlaybackEnabled
import com.strmr.tv.app.tr
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private fun time(at: Instant): String =
    at.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT))

fun LazyListScope.speedTestRows() {
    item {
        val status = SpeedTestState.status
        ListItem(
            selected = false, onClick = { SpeedTestState.run() },
            headlineContent = { Text(tr("Test Connection Speed")) },
            supportingContent = {
                Text(when (status) {
                    SpeedTestState.Status.Idle -> tr("Download from the server to measure this device's speed")
                    SpeedTestState.Status.Running -> tr("Testing…")
                    is SpeedTestState.Status.Done -> tr("Measured %s in %s s", time(status.at), "%.1f".format(status.elapsedMs / 1000.0))
                    is SpeedTestState.Status.Failed -> status.message
                })
            },
            trailingContent = { if (status is SpeedTestState.Status.Done) Text(tr("%s Mbps", "%.1f".format(status.mbps))) },
        )
    }
    item {
        LaunchedEffect(Unit) {
            SpeedTestState.adaptiveEnabled = runCatching { ApiClient.adaptivePlaybackEnabled() }.getOrNull()
        }
        val enabled = SpeedTestState.adaptiveEnabled
        @Suppress("UNUSED_VARIABLE") val revision = ThroughputStore.revision // re-read after a save
        val estimate = ThroughputStore.stored()
        val fresh = ThroughputRules.isFresh(estimate, System.currentTimeMillis())
        ListItem(
            selected = false, onClick = {},
            headlineContent = { Text(tr("Adaptive Playback Estimate")) },
            supportingContent = {
                Text(when {
                    enabled == false -> tr("Adaptive playback is off")
                    estimate == null -> tr("Not measured yet on this connection")
                    else -> (if (estimate.source == ThroughputSource.MANUAL) tr("Speed test") else tr("Automatic test")) +
                        " · ${time(Instant.ofEpochSecond(estimate.measuredAt))}" + if (fresh) "" else " · " + tr("expired, not sent")
                })
            },
            trailingContent = { estimate?.let { Text(tr("%s Mbps", ThroughputRules.headerValue(it.measuredMbps))) } },
        )
    }
}

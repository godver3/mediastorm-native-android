package com.strmr.tv.live

import com.strmr.tv.app.tr
import com.strmr.tv.app.trMark
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The Expo TV Recordings filters (`TVRecordings.tsx`), in its order. */
enum class RecordingFilter(private val english: String) {
    ALL(trMark("All")), UPCOMING(trMark("Upcoming")), RECORDING(trMark("Recording")), COMPLETED(trMark("Completed")), HISTORY(trMark("History"));

    val label: String get() = tr(english)

    fun matches(r: Recording): Boolean = when (this) {
        ALL -> true
        UPCOMING -> r.status == "pending"
        RECORDING -> r.status == "starting" || r.status == "running"
        COMPLETED -> r.status == "completed"
        HISTORY -> r.status == "failed" || r.status == "cancelled"
    }
}

/** What the Recordings page shows and offers for a recording, as Expo's TV page and confirmation modal do. */
object RecordingRules {
    fun statusLabel(status: String): String = when (status) {
        "pending" -> tr("Scheduled")
        "starting" -> tr("Starting")
        "running" -> tr("Recording")
        "completed" -> tr("Completed")
        "cancelled" -> tr("Cancelled")
        "failed" -> tr("Failed")
        else -> status.replaceFirstChar { it.uppercase() }
    }

    fun isRecording(r: Recording) = r.status == "running"

    /** A saved file that has started (finished, stopped, failed part way, or still growing). */
    fun canPlay(r: Recording) = !r.outputPath.isNullOrBlank() && r.status in setOf("completed", "running", "cancelled", "failed")

    fun canCancel(r: Recording) = r.status in setOf("pending", "starting", "running")

    /** A rule's upcoming recording is cancelled, not deleted (the rule would schedule it again). */
    fun canDelete(r: Recording) = !(!r.ruleId.isNullOrEmpty() && r.status == "pending")

    /** Rule housekeeping messages aren't failures the user needs to see. */
    fun visibleError(error: String?): String? =
        error?.takeIf { it.isNotBlank() && it != "recording rule paused" && !it.startsWith("cancelled because the recording rule") }

    private val filenameTitle = listOf(
        Regex("^.+ - \\d{4}-\\d{2}-\\d{2} \\d{4}-\\d{4} - (.+)$", RegexOption.IGNORE_CASE),
        Regex("^.+ - \\d{4}-\\d{2}-\\d{2} \\d{4} - (.+)$", RegexOption.IGNORE_CASE),
    )

    private fun clean(value: String?) = value.orEmpty().trim().replace('+', ' ').replace(Regex("\\s+"), " ").trim()

    /**
     * The programme's title; a recording titled after its channel falls back to the title in
     * its file name ("Channel - 2026-10-22 1900-2000 - Title.ts"), as Expo's `resolveRecordingTitle`.
     */
    fun title(r: Recording): String {
        val raw = clean(r.title)
        val noChannel = clean(r.channelName).isEmpty()
        val channel = clean(r.channelName).ifEmpty { trMark("Recording") }
        if (raw.isNotEmpty() && raw != channel) return raw
        val file = r.outputPath?.trim()?.substringAfterLast('/')?.replace(Regex("\\.[^.]+$"), "")?.trim().orEmpty()
        if (file.isNotEmpty()) {
            for (pattern in filenameTitle) {
                val derived = clean(pattern.find(file)?.groupValues?.get(1))
                if (derived.isNotEmpty() && derived != channel) return derived
            }
        }
        return raw.ifEmpty { if (noChannel) tr("Recording") else channel }
    }

    /** The server's times carry its zone offset ("…-06:00"), which older `Instant.parse` rejects. */
    fun instant(value: String?): Instant? = value?.takeIf { it.isNotBlank() }?.let {
        runCatching { OffsetDateTime.parse(it).toInstant() }.getOrNull() ?: runCatching { Instant.parse(it) }.getOrNull()
    }

    /** "Oct 22, 7:05 PM" in the device's zone (Expo's short month / day / time). */
    fun dateTime(value: String, zone: ZoneId = ZoneId.systemDefault()): String =
        instant(value)?.let { DateTimeFormatter.ofPattern(tr("MMM d, h:mm a"), Locale.getDefault()).format(it.atZone(zone)) } ?: value

    /** "45m", "1h", "1h 30m"; empty when the times are unusable. */
    fun duration(start: String, end: String): String {
        val s = instant(start) ?: return ""
        val e = instant(end) ?: return ""
        if (!e.isAfter(s)) return ""
        val minutes = Math.round((e.toEpochMilli() - s.toEpochMilli()) / 60_000.0)
        if (minutes < 60) return tr("%dm", minutes)
        val rest = minutes % 60
        return if (rest > 0) tr("%dh %dm", minutes / 60, rest) else tr("%dh", minutes / 60)
    }

    /** "812 MB", "1.4 GB"; null before anything is saved. */
    fun size(bytes: Long?): String? {
        val b = bytes?.takeIf { it > 0 } ?: return null
        val mb = b / 1_000_000.0
        return if (mb < 1000) tr("%d MB", Math.round(mb).coerceAtLeast(1)) else tr("%s GB", String.format(Locale.US, "%.1f", mb / 1000))
    }

    /** Expo's `RecordingConfirmationModal`: title, message and the confirming button. */
    data class Confirmation(val title: String, val message: String, val confirm: String)

    fun confirmation(r: Recording, delete: Boolean): Confirmation {
        val name = title(r)
        return when {
            delete -> Confirmation(tr("Delete recording?"), tr("Delete %s and its saved video? This cannot be undone.", name), tr("Delete Recording"))
            isRecording(r) -> Confirmation(tr("Stop recording?"), tr("Stop recording %s? Video captured so far will be kept.", name), tr("Stop Recording"))
            else -> Confirmation(tr("Cancel scheduled recording?"), tr("Cancel %s? This recording will not start.", name), tr("Cancel Recording"))
        }
    }
}

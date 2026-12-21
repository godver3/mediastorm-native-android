package com.strmr.tv.live

import com.strmr.tv.app.tr

/** Recording padding values and wording shared by the TV and phone apps. Pure. */
object RecordingPadding {
    /** The minute steps a D-pad stepper moves through (the server takes 0–60 min). */
    val STEPS = listOf(0, 1, 2, 3, 5, 10, 15, 20, 30, 45, 60)

    /** The next step up from [seconds] (whole minutes), capped at 60 min; reports seconds. */
    fun up(seconds: Int): Int = (STEPS.firstOrNull { it > seconds / 60 } ?: STEPS.last()) * 60

    /** The next step down from [seconds], floored at 0; reports seconds. */
    fun down(seconds: Int): Int {
        val minutes = (seconds + 59) / 60
        return (STEPS.lastOrNull { it < minutes } ?: 0) * 60
    }

    fun minutes(seconds: Int): String = tr("%d min", seconds / 60)

    /** "2 min before · 5 min after", or "None". */
    fun summary(before: Int, after: Int): String =
        if (before <= 0 && after <= 0) tr("None") else tr("%s before · %s after", minutes(before), minutes(after))

    /** A recording whose padding can still change: scheduled (both) or started (after only). */
    fun canAdjust(r: Recording): Boolean = r.status in setOf("pending", "starting", "running")

    /** Once a recording has started only its end can move. */
    fun beforeLocked(r: Recording): Boolean = r.status != "pending"
}

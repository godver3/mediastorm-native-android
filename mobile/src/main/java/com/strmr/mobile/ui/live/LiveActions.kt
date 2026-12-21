package com.strmr.mobile.ui.live

import com.strmr.tv.app.tr
import com.strmr.tv.live.EpgProgram
import com.strmr.tv.live.LiveCatchups
import com.strmr.tv.live.LiveChannel
import com.strmr.tv.live.Recording
import com.strmr.tv.live.SeriesRule

/** One action in a channel's or programme's menu and sheet, with its TV wording. */
sealed class LiveAction(val label: String) {
    /** Tunes the channel live. */
    class WatchLive(label: String, val program: EpgProgram?) : LiveAction(label)
    /** Plays [program] from the provider's catch-up (an ended one, or Start Over on air). */
    class Catchup(label: String, val program: EpgProgram) : LiveAction(label)
    class CancelRecording(label: String, val recording: Recording) : LiveAction(label)
    class Record(label: String, val program: EpgProgram) : LiveAction(label)
    /** Record once, choosing this recording's own padding first. */
    class RecordWithPadding(val program: EpgProgram) : LiveAction(tr("Record with Padding…"))
    class RecordSeries(label: String, val program: EpgProgram, val newOnly: Boolean) : LiveAction(label)
    class SwitchSeries(label: String, val rule: SeriesRule, val newOnly: Boolean) : LiveAction(label)
    class CancelSeries(label: String, val rule: SeriesRule) : LiveAction(label)
    class RecordBlock : LiveAction(tr("Record 2 Hour Block"))
    class ChooseSource : LiveAction(tr("Choose Source"))
    class Favorite(label: String) : LiveAction(label)
    class Hide(label: String) : LiveAction(label)
}

/**
 * The TV long-press menu's choices, split into the groups the phone sheet shows. Pure, so the
 * wording and conditions are tested without a store.
 */
object LiveActions {
    /**
     * Watch choices: an ended programme replays from catch-up (and the channel tunes live); one
     * on now (or nothing chosen) tunes live, with Start Over when the provider archives it.
     */
    fun watch(channel: LiveChannel, program: EpgProgram?, current: EpgProgram?, now: Long): List<LiveAction> {
        if (program != null && program.stopMs <= now) {
            return listOfNotNull(
                if (LiveCatchups.canReplay(channel, program, now)) LiveAction.Catchup(tr("Watch from Start"), program) else null,
                LiveAction.WatchLive(tr("Watch %s Live", channel.name), null),
            )
        }
        if (program != null && program.startMs > now) return listOf(LiveAction.WatchLive(tr("Watch %s Live", channel.name), current))
        val airing = program ?: current
        return listOfNotNull(
            LiveAction.WatchLive(tr("Watch Live"), airing),
            airing?.takeIf { LiveCatchups.canReplay(channel, it, now) }?.let { LiveAction.Catchup(tr("Start Over"), it) },
        )
    }

    /**
     * Recording choices, as the TV `ChannelMenu`: a [program] that hasn't ended leads with its
     * recording (Stop / Cancel the one covering it, else Record or Record Once), then its
     * series (switch or cancel an existing rule, else Record Series / New Episodes Only). Without
     * one, the same for what is on now ([target]), worded for the channel. [existing] is the
     * recording covering the target, [rule] the series rule recording it.
     */
    fun record(program: EpgProgram?, target: EpgProgram?, existing: Recording?, rule: SeriesRule?, now: Long): List<LiveAction> {
        val p = target ?: return listOf(LiveAction.RecordBlock())
        val asProgram = program != null && program.stopMs > now
        val single = if (existing != null) {
            listOf(LiveAction.CancelRecording(if (existing.status == "pending") tr("Cancel Scheduled Recording") else tr("Stop Recording"), existing))
        } else {
            listOf(
                LiveAction.Record(if (!asProgram) tr("Record Current Program") else if (p.isAiring(now)) tr("Record") else tr("Record Once"), p),
                LiveAction.RecordWithPadding(p),
            )
        }
        val series = if (rule != null) {
            listOf(
                if (rule.newOnly) LiveAction.SwitchSeries(tr("Record Every Airing Instead"), rule, newOnly = false)
                else LiveAction.SwitchSeries(tr("Record New Episodes Only Instead"), rule, newOnly = true),
                LiveAction.CancelSeries(if (rule.isRegex) tr("Delete Rule \"%s\"", rule.pattern) else tr("Cancel Series Recording"), rule),
            )
        } else {
            listOf(
                LiveAction.RecordSeries(if (asProgram) tr("Record Series") else tr("Record Every Airing"), p, newOnly = false),
                LiveAction.RecordSeries(tr("Record New Episodes Only"), p, newOnly = true),
            )
        }
        return single + series + LiveAction.RecordBlock()
    }

    /** The channel's own choices: Choose Source (Stremio channels), favorite and hide. */
    fun channel(channel: LiveChannel, favorite: Boolean, hidden: Boolean): List<LiveAction> = listOfNotNull(
        if (channel.hasStremioSources) LiveAction.ChooseSource() else null,
        LiveAction.Favorite(if (favorite) tr("Remove from Favorites") else tr("Add to Favorites")),
        LiveAction.Hide(if (hidden) tr("Show Channel") else tr("Hide Channel")),
    )
}

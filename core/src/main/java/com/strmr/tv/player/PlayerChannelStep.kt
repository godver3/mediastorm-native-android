package com.strmr.tv.player

import com.strmr.tv.app.AppLog
import com.strmr.tv.live.LiveLineup

/** Channel up / down: the Live page's neighbour of the playing channel, tuned in place ([PlayerController.switchChannel]). */
fun PlayerController.stepChannel(offset: Int) {
    val retune = liveRetune ?: return
    val current = retune.channel ?: session.liveChannel ?: return
    val (next, program) = LiveLineup.neighbour(current, offset) ?: return
    AppLog.i("Live", "channel ${if (offset > 0) "up" else "down"}: ${next.name}")
    switchChannel(next, program)
}

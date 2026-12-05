package com.strmr.tv.player

import com.strmr.tv.api.SkipSegment

/** The Skip pill: past the segment. Skipping the credits counts the item as watched. */
fun PlayerController.skip(segment: SkipSegment) {
    if (segment.type == "outro") progress.finishedByUser = true
    seekTo((segment.end * 1000).toLong())
}

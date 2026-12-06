package com.strmr.tv.live

/** One slot in a guide row: a programme, or a stretch without guide data. */
data class GuideCell(val id: Long, val program: EpgProgram?, val start: Long, val end: Long)

/** How a guide row's programmes become cells, shared by the TV guide and the phone guide. */
object GuideLayout {
    /** The id of the one gap that fills a row without guide data. */
    const val EMPTY_ROW = Long.MIN_VALUE

    /**
     * The window's programmes with gaps filled; gaps under five minutes fold into the next
     * programme so no sliver of a cell is left to focus or tap. `id` stays the same while the
     * window pages (the TV guide keys cells by it, so a held arrow key keeps focus): a programme's
     * own start; for a gap, one less than the start of the programme after it, the end of the one
     * before it, or [EMPTY_ROW] when the row has none.
     */
    fun cells(programs: List<EpgProgram>, from: Long, to: Long): List<GuideCell> {
        val cells = mutableListOf<GuideCell>()
        var cursor = from
        for (p in programs) {
            if (p.endMs <= cursor || p.startMs >= to) continue
            var start = maxOf(p.startMs, cursor)
            if (start - cursor >= 300_000) cells += GuideCell(p.startMs - 1, null, cursor, start) else start = cursor
            val end = minOf(p.endMs, to)
            cells += GuideCell(p.startMs, p, start, end)
            cursor = end
        }
        if (to - cursor >= 60_000 || cells.isEmpty()) {
            cells += GuideCell(if (cells.isEmpty()) EMPTY_ROW else cursor, null, cursor, to)
        } else {
            val last = cells.removeAt(cells.lastIndex)
            cells += last.copy(end = to)
        }
        return cells
    }
}

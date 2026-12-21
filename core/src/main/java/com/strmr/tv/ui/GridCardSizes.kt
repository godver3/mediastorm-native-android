package com.strmr.tv.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.strmr.tv.app.OverrideCodec
import com.strmr.tv.app.ServerUI
import com.strmr.tv.app.deviceOverride
import com.strmr.tv.app.serverEnum
import com.strmr.tv.app.tr
import com.strmr.tv.app.trMark

/**
 * How big the cards are on list grids (lists, streaming services, Watchlist, Continue Watching,
 * Hidden, a person's titles), as on tvOS. One size for every grid, so changing it on one list
 * changes them all.
 */
enum class GridCardSize(private val english: String, val scale: Float) {
    SMALL(trMark("Small"), 0.75f), MEDIUM(trMark("Medium"), 1f), LARGE(trMark("Large"), 1.3f), EXTRA_LARGE(trMark("Extra Large"), 1.7f);

    val label: String get() = tr(english)

    /** The narrowest a poster column gets: the grid fits as many as that allows. */
    val posterMinWidth: Dp get() = (136 * scale).dp
}

/** This device's grid card size over the profile's `clientUI.gridCardSize`; Medium when neither says. */
object GridCardSizeStore {
    val setting = deviceOverride("gridCardSize", OverrideCodec.enum<GridCardSize>(), server = { serverEnum<GridCardSize>(ServerUI.clientUI.gridCardSize) }) {
        GridCardSize.MEDIUM
    }

    val size: GridCardSize get() = setting.value

    /** Null follows the server. */
    fun choose(value: GridCardSize?) { setting.override = value }
}

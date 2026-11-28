package com.strmr.tv.live

import java.lang.ref.WeakReference

/**
 * The channels the live player steps through with channel up / down, as on tvOS: the Live
 * page's list as it stands (its filter, category, source and search, hidden channels left
 * out), read when the step happens. Its store is the Live page shown last ([register]), so a
 * channel tuned from elsewhere (Home's Favorite Channels, Sports) steps through that list too;
 * a channel that isn't in it steps to the list's first (up) or last (down) channel.
 */
object LiveLineup {
    private var active = WeakReference<LiveStore>(null)

    fun register(store: LiveStore) { active = WeakReference(store) }

    /** The Live page's store (the player's channel drawer lists it). */
    val store: LiveStore? get() = active.get()

    /** There is a list to step through. */
    val available: Boolean get() = active.get()?.visibleChannels?.isNotEmpty() == true

    /** The channel [offset] steps from [channel] (+1 is channel up), wrapping; null when there is none. */
    fun neighbour(channel: LiveChannel, offset: Int): Pair<LiveChannel, EpgProgram?>? {
        val store = active.get() ?: return null
        val next = step(store.visibleChannels, channel.id, offset) ?: return null
        // Keep the guide data coming for what follows, so the next step has its programme.
        store.needNowNext(next)
        return next to store.current(next)
    }

    internal fun step(channels: List<LiveChannel>, currentId: String, offset: Int): LiveChannel? {
        if (channels.isEmpty()) return null
        val index = channels.indexOfFirst { it.id == currentId }
        if (index < 0) return if (offset > 0) channels.first() else channels.last()
        if (channels.size < 2) return null
        val n = channels.size
        return channels[((index + offset) % n + n) % n]
    }
}

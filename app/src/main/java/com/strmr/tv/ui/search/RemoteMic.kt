package com.strmr.tv.ui.search

import android.view.KeyEvent

/**
 * The remote's mic / search key. Left unhandled it reaches Activity.onSearchRequested, which
 * does nothing here (no searchable is declared), so pressing it with the Search keyboard up did
 * nothing. While a voice prompt is on screen ([VoiceSearchButton] registers itself), the key
 * opens that prompt instead.
 */
object RemoteMic {
    @Volatile var handler: (() -> Unit)? = null

    fun isMicKey(keyCode: Int) = keyCode == KeyEvent.KEYCODE_SEARCH ||
        keyCode == KeyEvent.KEYCODE_VOICE_ASSIST || keyCode == KeyEvent.KEYCODE_ASSIST

    /** True when a voice prompt took the press. */
    fun trigger(): Boolean = handler?.let { it(); true } ?: false
}

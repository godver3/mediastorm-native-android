package com.strmr.tv

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.strmr.tv.app.AppSession
import com.strmr.tv.launcher.DeepLinkRouter
import com.strmr.tv.ui.RootScreen
import com.strmr.tv.ui.StrmrTheme
import com.strmr.tv.ui.home.RemotePresses
import com.strmr.tv.ui.search.RemoteMic
import com.strmr.tv.update.AppUpdater

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A home screen row's link, before startup so it can pick the row's profile. Not again
        // when the activity is recreated: that intent was already handled.
        if (savedInstanceState == null) DeepLinkRouter.open(intent?.dataString)
        // Debug builds: `adb shell am start -n com.strmr.tv/.MainActivity --ez autoSignIn true`.
        AppSession.start(autoSignIn = BuildConfig.DEBUG && intent.getBooleanExtra("autoSignIn", false))
        setContent { StrmrTheme { RootScreen() } }
    }

    /** Every remote press restarts the Top Carousel's 8 s. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) RemotePresses.count++
        // Remote mic on the Search page: our voice prompt, not a dead key. With the keyboard up
        // the key is left to the system, whose voice typing fills the focused field directly.
        if (RemoteMic.isMicKey(event.keyCode) && RemoteMic.handler != null && !keyboardShown()) {
            if (event.action == KeyEvent.ACTION_UP) RemoteMic.trigger()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    /** Search key that got past dispatchKeyEvent (e.g. delivered as a search request). */
    override fun onSearchRequested(): Boolean = (!keyboardShown() && RemoteMic.trigger()) || super.onSearchRequested()

    private fun keyboardShown(): Boolean =
        ViewCompat.getRootWindowInsets(window.decorView)?.isVisible(WindowInsetsCompat.Type.ime()) == true

    /** Already running (singleTask): a home screen row opened over whatever was showing. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        DeepLinkRouter.open(intent.dataString)
    }

    override fun onStart() {
        super.onStart()
        // The display can change while the app sleeps.
        AppSession.reportDisplayCapabilities()
        AppSession.wakes.value += 1
        AppSession.reconnectRemote()
    }

    override fun onResume() {
        super.onResume()
        AppUpdater.onForeground()
    }
}

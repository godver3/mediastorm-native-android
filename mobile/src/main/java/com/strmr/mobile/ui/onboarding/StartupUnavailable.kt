package com.strmr.mobile.ui.onboarding

import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.strmr.tv.app.AppSession
import com.strmr.tv.app.tr

/** A stored session couldn't be checked because the server didn't answer. */
@Composable
fun StartupUnavailable(message: String) {
    val server by AppSession.serverUrl.collectAsState()
    OnboardingScaffold(title = server?.host?.let { tr("Couldn't Connect to %s", it) } ?: tr("Couldn't Connect to the Server"), subtitle = message) {
        Button(onClick = { AppSession.retryStartup() }) { Text(tr("Try Again")) }
        OutlinedButton(onClick = { AppSession.changeServer() }) { Text(tr("Change Server")) }
    }
}

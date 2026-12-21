package com.strmr.mobile.ui.settings

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.strmr.tv.api.ApiClient
import com.strmr.tv.api.IDENTIFY_PING_POLL_MS
import com.strmr.tv.api.checkIdentifyPing
import com.strmr.tv.app.tr
import kotlinx.coroutines.delay

/** Polls for the admin page's Identify ping while Settings is open and shows a popup. */
@Composable
fun IdentifyPingPopup() {
    var received by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            if (ApiClient.checkIdentifyPing()) received = true
            delay(IDENTIFY_PING_POLL_MS)
        }
    }
    if (received) {
        AlertDialog(
            onDismissRequest = { received = false },
            confirmButton = { TextButton(onClick = { received = false }) { Text(tr("OK")) } },
            title = { Text(tr("Ping Received")) },
            text = { Text(tr("This is the device you identified from the admin page.")) },
        )
    }
}

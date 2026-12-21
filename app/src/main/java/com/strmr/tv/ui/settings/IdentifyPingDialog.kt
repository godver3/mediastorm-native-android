package com.strmr.tv.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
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
    if (!received) return
    val ok = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { ok.requestFocus() } }
    Dialog(onDismissRequest = { received = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
            Column(
                Modifier.width(520.dp).background(Color(0xFF1C1C1E), RoundedCornerShape(20.dp)).padding(28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(tr("Ping Received"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    tr("This is the device you identified from the admin page."),
                    style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.6f),
                )
                Button(onClick = { received = false }, modifier = Modifier.focusRequester(ok)) { Text(tr("OK")) }
            }
        }
    }
}

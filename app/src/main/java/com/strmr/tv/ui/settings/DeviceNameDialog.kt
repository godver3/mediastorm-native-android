package com.strmr.tv.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import com.strmr.tv.api.ApiClient
import com.strmr.tv.api.setDeviceNickname
import com.strmr.tv.app.Config
import com.strmr.tv.app.tr
import com.strmr.tv.ui.onboarding.FormField
import kotlinx.coroutines.launch

/**
 * Settings › Device Name: edits this device's nickname on the server. An empty name clears it,
 * so the server shows the device's own name again. [onSaved] gets the saved nickname.
 */
@Composable
fun DeviceNameDialog(current: String?, onSaved: (String?) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(current.orEmpty()) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val field = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { field.requestFocus() } }
    fun save() {
        if (saving) return
        saving = true
        error = null
        scope.launch {
            try {
                onSaved(ApiClient.setDeviceNickname(text))
                onDismiss()
            } catch (e: Exception) {
                error = e.message ?: tr("Couldn't save")
            } finally {
                saving = false
            }
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
            Column(
                Modifier.width(520.dp).background(Color(0xFF1C1C1E), RoundedCornerShape(20.dp)).padding(28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(tr("Device Name"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    tr("A recognizable name for device management. Leave it empty to show the device's own name (%s).", Config.deviceName),
                    style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.6f),
                )
                FormField(text, { text = it.take(64) }, label = tr("Device Name"), imeAction = ImeAction.Done, onSubmit = ::save,
                          modifier = Modifier.focusRequester(field))
                error?.let { Text(it, color = Color(0xFFFF6B6B)) }
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Button(onClick = ::save, enabled = !saving) { Text(if (saving) tr("Saving…") else tr("Save")) }
                    OutlinedButton(onClick = onDismiss) { Text(tr("Cancel")) }
                }
            }
        }
    }
}

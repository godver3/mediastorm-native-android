package com.strmr.mobile.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.strmr.tv.api.ApiClient
import com.strmr.tv.api.setDeviceNickname
import com.strmr.tv.app.Config
import com.strmr.tv.app.tr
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
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Device Name")) },
        text = {
            Column {
                OutlinedTextField(
                    text, { text = it.take(64) },
                    placeholder = { Text(Config.deviceName) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                    supportingText = { Text(error ?: tr("Leave it empty to show the device's own name.")) },
                    isError = error != null,
                )
            }
        },
        confirmButton = { TextButton(onClick = ::save, enabled = !saving) { Text(if (saving) tr("Saving…") else tr("Save")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}

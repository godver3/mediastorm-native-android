package com.strmr.mobile.ui.recordings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.strmr.tv.app.tr

/**
 * Before / After padding for one recording: scheduling with padding from the guide, or changing
 * a scheduled / in-progress one. [beforeLocked]: it has started, so only After can change.
 */
@Composable
fun PaddingDialog(
    title: String, message: String?, before: Int, after: Int, confirm: String, beforeLocked: Boolean = false,
    onConfirm: (before: Int, after: Int) -> Unit, onDismiss: () -> Unit,
) {
    var b by remember { mutableIntStateOf(before) }
    var a by remember { mutableIntStateOf(after) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                MinutesStepper(tr("Before"), b, enabled = !beforeLocked) { b = it }
                MinutesStepper(tr("After"), a) { a = it }
                if (beforeLocked) {
                    Text(tr("Recording has started, so only the end can move."), style = MaterialTheme.typography.bodySmall,
                         color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onDismiss(); onConfirm(b, a) }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}

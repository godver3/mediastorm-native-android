package com.strmr.mobile.ui.recordings

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.strmr.tv.app.tr
import com.strmr.tv.live.Recording
import com.strmr.tv.live.RecordingPadding
import com.strmr.tv.live.RecordingRules
import com.strmr.tv.player.PlaybackCoordinator
import com.strmr.tv.ui.recordings.RecordingsState

/**
 * Runs a recording action from the list or the detail page: Play at once, the rest after a
 * confirmation with the TV wording (the safe choice, "Keep Recording" / "Keep Series", as
 * dismiss). Main thread only.
 */
class RecordingConfirmations(private val state: RecordingsState) {
    var pending by mutableStateOf<Pair<Recording, RecordingActionKind>?>(null)
        private set
    /** Called after a confirmed delete (the detail page closes). */
    var onDeleted: () -> Unit = {}

    /** The recording whose padding is being changed (its own dialog, not a confirmation). */
    var paddingFor by mutableStateOf<Recording?>(null)

    fun run(r: Recording, kind: RecordingActionKind) {
        when (kind) {
            RecordingActionKind.PLAY -> PlaybackCoordinator.playRecording(r)
            RecordingActionKind.PADDING -> paddingFor = r
            else -> pending = r to kind
        }
    }

    fun adjustPadding(r: Recording, before: Int, after: Int) = state.adjustPadding(r, before, after)

    fun ruleFor(r: Recording) = state.ruleFor(r)

    fun dismiss() {
        pending = null
    }

    fun confirm() {
        val (r, kind) = pending ?: return
        pending = null
        when (kind) {
            RecordingActionKind.CANCEL -> state.cancel(r)
            RecordingActionKind.CANCEL_SERIES -> state.cancelSeries(r)
            RecordingActionKind.DELETE -> {
                state.delete(r)
                onDeleted()
            }
            RecordingActionKind.PLAY, RecordingActionKind.PADDING -> Unit
        }
    }
}

@Composable
fun RecordingConfirmationDialog(c: RecordingConfirmations) {
    c.paddingFor?.let { r ->
        PaddingDialog(
            title = tr("Recording padding"), message = RecordingRules.title(r),
            before = r.paddingBeforeSeconds, after = r.paddingAfterSeconds, confirm = tr("Save"),
            beforeLocked = RecordingPadding.beforeLocked(r),
            onConfirm = { b, a -> c.adjustPadding(r, b, a) }, onDismiss = { c.paddingFor = null },
        )
    }
    val (r, kind) = c.pending ?: return
    val title: String
    val message: String
    val confirm: String
    val keep: String
    if (kind == RecordingActionKind.CANCEL_SERIES) {
        val rule = c.ruleFor(r)
        title = tr("Cancel series recording?")
        message = tr("Stop recording %s? Its scheduled airings will not start; one recording now keeps going.", rule?.summary ?: RecordingRules.title(r))
        confirm = tr("Cancel Series")
        keep = tr("Keep Series")
    } else {
        val t = RecordingRules.confirmation(r, delete = kind == RecordingActionKind.DELETE)
        title = t.title
        message = t.message
        confirm = t.confirm
        keep = tr("Keep Recording")
    }
    AlertDialog(
        onDismissRequest = c::dismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = c::confirm) { Text(confirm, color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = c::dismiss) { Text(keep) } },
    )
}

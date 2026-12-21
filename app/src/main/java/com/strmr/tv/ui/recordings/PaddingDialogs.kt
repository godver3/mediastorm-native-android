package com.strmr.tv.ui.recordings

import com.strmr.tv.app.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Button
import androidx.tv.material3.Icon
import androidx.tv.material3.IconButton
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import com.strmr.tv.live.RecordingPadding
import com.strmr.tv.live.RecordingSettings
import com.strmr.tv.ui.ignoreHeldSelect

private val Muted = Color.White.copy(alpha = 0.65f)

/** The dialog card both padding dialogs share: dimmed backdrop, Back dismisses. */
@Composable
private fun PaddingCard(onDismiss: () -> Unit, width: Int, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().ignoreHeldSelect().background(Color.Black.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
            Column(
                Modifier.width(width.dp).heightIn(max = 620.dp).background(Color(0xFF1C1C1E), RoundedCornerShape(20.dp)).padding(28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) { content() }
        }
    }
}

/**
 * A D-pad stepper: label, −, the minutes, +. The buttons step through [RecordingPadding.STEPS]
 * (0–60 min) and report seconds; they stay enabled at the ends so focus never drops. [enabled] false shows the value only. [first] focuses −.
 */
@Composable
fun TvMinutesStepper(title: String, seconds: Int, enabled: Boolean = true, first: FocusRequester? = null, onChange: (Int) -> Unit) {
    // TV buttons stay focusable when disabled; a locked stepper must not take focus at all.
    val lock = Modifier.focusProperties { canFocus = enabled }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, modifier = Modifier.weight(1f), color = if (enabled) Color.White else Muted)
        IconButton(
            onClick = { onChange(RecordingPadding.down(seconds)) }, enabled = enabled,
            modifier = lock.then(first?.let { Modifier.focusRequester(it) } ?: Modifier),
        ) { Icon(Icons.Filled.Remove, contentDescription = tr("Less %s", title)) }
        Text(RecordingPadding.minutes(seconds), textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 72.dp),
             style = MaterialTheme.typography.titleMedium, color = if (enabled) Color.White else Muted)
        IconButton(onClick = { onChange(RecordingPadding.up(seconds)) }, enabled = enabled, modifier = lock) {
            Icon(Icons.Filled.Add, contentDescription = tr("More %s", title))
        }
    }
}

/**
 * Before / After padding for one recording: "Record with Padding…" from the guide, or Adjust
 * Padding on a scheduled / in-progress one. [beforeLocked]: it has started, only After moves.
 */
@Composable
fun PaddingDialog(
    title: String, message: String?, before: Int, after: Int, confirm: String, beforeLocked: Boolean = false,
    onConfirm: (before: Int, after: Int) -> Unit, onDismiss: () -> Unit,
) {
    var b by remember { mutableIntStateOf(before) }
    var a by remember { mutableIntStateOf(after) }
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }
    PaddingCard(onDismiss, 460) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        message?.let { Text(it, color = Muted, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        TvMinutesStepper(tr("Before"), b, enabled = !beforeLocked, first = if (beforeLocked) null else firstFocus) { b = it }
        TvMinutesStepper(tr("After"), a, first = if (beforeLocked) firstFocus else null) { a = it }
        if (beforeLocked) Text(tr("Recording has started, so only the end can move."), color = Muted, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.size(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { onDismiss(); onConfirm(b, a) }) { Text(confirm) }
            OutlinedButton(onClick = onDismiss) { Text(tr("Cancel")) }
        }
    }
}

/**
 * Recording Padding (the phone's Rules & Buffers, padding part): the profile's default padding
 * for new recordings, then each recurring rule's own padding. Each change saves at once.
 */
@Composable
fun RecordingPaddingSettingsDialog(onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val model = remember { RecordingRulesModel(scope) }
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { model.load() }
    LaunchedEffect(model.loading) { if (!model.loading) runCatching { firstFocus.requestFocus() } }
    PaddingCard(onDismiss, 620) {
        Text(tr("Recording Padding"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        model.error?.let { Text(it, color = RecordingRed) }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f, fill = false)) {
            item { Text(tr("Default for new recordings").uppercase(), color = Muted, style = MaterialTheme.typography.labelMedium) }
            item {
                val s = model.settings
                if (s == null) {
                    Text(if (model.loading) tr("Loading…") else tr("Unavailable"), color = Muted)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        TvMinutesStepper(tr("Before"), s.paddingBeforeSeconds, first = firstFocus) {
                            model.saveSettings(RecordingSettings(it, s.paddingAfterSeconds))
                        }
                        TvMinutesStepper(tr("After"), s.paddingAfterSeconds) { model.saveSettings(RecordingSettings(s.paddingBeforeSeconds, it)) }
                    }
                }
            }
            item {
                Text(tr("Recurring recordings").uppercase(), color = Muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 12.dp))
            }
            if (!model.loading && model.rules.isEmpty()) item { Text(tr("No recurring recordings yet."), color = Muted) }
            items(model.rules, key = { it.id }) { rule ->
                Column(
                    Modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.05f), RoundedCornerShape(12.dp)).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(rule.pattern, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(RecordingRulesModel.summary(rule), color = Muted, style = MaterialTheme.typography.bodySmall)
                    TvMinutesStepper(tr("Before"), rule.paddingBeforeSeconds) { model.setPadding(rule, before = it) }
                    TvMinutesStepper(tr("After"), rule.paddingAfterSeconds) { model.setPadding(rule, after = it) }
                }
            }
        }
        OutlinedButton(onClick = onDismiss) { Text(tr("Done")) }
    }
}

package com.strmr.tv.ui.details

import com.strmr.tv.app.tr
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Alignment
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.ListItem
import androidx.tv.material3.Text
import com.strmr.tv.ui.SidePanelDialog

/**
 * Quality: the presets the server offers for the title, in its order, the default marked and
 * the current one checked and focused. Picking one ranks Play and Choose Source with it, for
 * every title on this device until another is picked ([QualityPresetPicks]).
 */
@Composable
fun QualityPresetDialog(state: QualityPresetState, title: String, onDismiss: () -> Unit) {
    val presets = state.offered
    val active = state.activeId
    val focusIndex = presets.indexOfFirst { it.id == active }.coerceAtLeast(0)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { withFrameNanos { }; runCatching { focus.requestFocus() } }
    SidePanelDialog(tr("Quality"), title, onDismiss) {
        itemsIndexed(presets) { index, preset ->
            val selected = preset.id == active
            ListItem(
                selected = selected,
                onClick = { onDismiss(); state.pick(preset.id) },
                headlineContent = {
                    Text(if (preset.id == state.defaultId) tr("%s (default)", preset.name) else preset.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                trailingContent = if (selected) { { Icon(Icons.Filled.Check, contentDescription = tr("Selected")) } } else null,
                modifier = if (index == focusIndex) Modifier.focusRequester(focus) else Modifier,
            )
        }
        item {
            Text(tr("Used for every title on this device."),
                 fontSize = 13.sp, color = Color.White.copy(alpha = 0.6f), modifier = Modifier.padding(top = 12.dp))
        }
    }
}

/**
 * The Quality dropdown right of Play: names the device's preset; opens [QualityPresetDialog].
 * Customize Buttons can move it into More.
 */
@Composable
fun QualityDropdown(state: QualityPresetState, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.colors(containerColor = Color.White.copy(alpha = 0.12f), contentColor = Color.White),
        contentPadding = PaddingValues(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(state.activeName ?: tr("Quality"), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 180.dp))
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Filled.ArrowDropDown, contentDescription = state.label, modifier = Modifier.size(20.dp))
        }
    }
}

package com.strmr.tv.ui.details

import com.strmr.tv.app.tr
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ListItem
import androidx.tv.material3.Text
import com.strmr.tv.api.ApiClient
import com.strmr.tv.ui.SidePanelDialog

/**
 * Customize Buttons: one row per secondary action showing where it goes, In row or In More;
 * selecting it moves it to the other, with the panel left up.
 */
@Composable
fun DetailsButtonsDialog(hidden: Set<DetailsAction> = emptySet(), onDismiss: () -> Unit) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { withFrameNanos { }; runCatching { first.requestFocus() } }
    SidePanelDialog(tr("Customize Buttons"), tr("Where each button goes"), onDismiss) {
        itemsIndexed(DetailsAction.entries.filter { it !in hidden }) { index, action ->
            val shown = DetailsButtons.inRow(action)
            ListItem(
                selected = false,
                onClick = { DetailsButtons.setInRow(action, !shown) },
                headlineContent = { Text(action.title) },
                trailingContent = { Text(if (shown) tr("In row") else tr("In More")) },
                modifier = if (index == 0) Modifier.focusRequester(first) else Modifier,
            )
        }
        item {
            Text(
                tr("Select a button to move it between the row on the details page and the More menu. Play and More always stay in the row. Saved on this device for this profile."),
                fontSize = 13.sp, color = Color.White.copy(alpha = 0.6f), modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

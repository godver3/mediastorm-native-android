package com.strmr.tv.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text

/** The card size button beside a grid's controls; opens a side-panel picker. */
@Composable
fun GridCardSizeButton() {
    var picking by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { picking = true }) { Text("Size: ${GridCardSizeStore.size.label}") }
    if (picking) {
        PickerDialog(
            "Card Size", GridCardSize.entries.map { it.label }, GridCardSizeStore.size.ordinal,
            onPick = { GridCardSizeStore.choose(GridCardSize.entries[it]) }, onDismiss = { picking = false },
        )
    }
}

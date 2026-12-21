package com.strmr.tv.ui

import com.strmr.tv.app.tr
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
    OutlinedButton(onClick = { picking = true }) { Text(tr("Size: %s", GridCardSizeStore.size.label)) }
    if (picking) {
        // "Default (the profile's size)" first, then each size on this device.
        val setting = GridCardSizeStore.setting
        PickerDialog(
            tr("Card Size"), listOf(tr("Default (%s)", setting.serverValue.label)) + GridCardSize.entries.map { it.label },
            setting.override?.let { it.ordinal + 1 } ?: 0,
            onPick = { GridCardSizeStore.choose(if (it == 0) null else GridCardSize.entries[it - 1]) }, onDismiss = { picking = false },
        )
    }
}

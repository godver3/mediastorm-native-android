package com.strmr.tv.ui.settings

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.tv.material3.ListItem
import androidx.tv.material3.Text
import com.strmr.tv.app.AppLanguage
import com.strmr.tv.app.tr
import com.strmr.tv.ui.PickerDialog

/** Settings › This Device › Language. */
@Composable
internal fun LanguageRow() {
    val activity = LocalActivity.current
    val languages = AppLanguage.entries
    var picking by remember { mutableStateOf(false) }
    if (picking) {
        PickerDialog(tr("Language"), languages.map { it.label }, languages.indexOf(AppLanguage.current),
                     onPick = { i -> activity?.let { AppLanguage.choose(languages[i], it) } }, onDismiss = { picking = false })
    }
    ListItem(
        selected = false, onClick = { picking = true },
        headlineContent = { Text(tr("Language")) },
        supportingContent = { Text(tr("The app's menus and buttons, dates and numbers")) },
        trailingContent = { Text(AppLanguage.current.label) },
    )
}

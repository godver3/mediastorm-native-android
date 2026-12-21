package com.strmr.mobile.ui.settings

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import com.strmr.tv.app.AppLanguage
import com.strmr.tv.app.tr

/** Settings › This Device › Language. */
@Composable
internal fun LanguageRow() {
    val activity = LocalActivity.current
    val languages = AppLanguage.entries
    PickerRow(
        tr("Language"), languages.map { it.label }, languages.indexOf(AppLanguage.current),
        tr("The app's menus and buttons, dates and numbers"),
    ) { i -> activity?.let { AppLanguage.choose(languages[i], it) } }
}

package com.strmr.tv.ui.settings

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.tv.material3.ListItem
import androidx.tv.material3.Text
import com.strmr.tv.app.tr
import com.strmr.tv.player.TrackOverrides
import com.strmr.tv.ui.PickerDialog

/**
 * Settings › Playback: Subtitles, Subtitle Translation, Subtitle Language and Audio
 * Language, each Default (the server's value, shown) or this device's own choice, then Audio
 * Format (Default is the server's E-AC-3-first order; the profile has no such setting).
 */
fun LazyListScope.trackSettingRows() {
    item {
        val o = TrackOverrides
        val modes = TrackOverrides.modes
        ChoiceRow(
            tr("Subtitles"), tr("When subtitles show"),
            choices = modes.map { o.modeName(it) },
            selected = o.subtitleMode?.let { modes.indexOf(it) },
            defaultName = o.serverSubtitleMode?.let { o.modeName(it) },
        ) { i -> o.chooseSubtitleMode(i?.let { modes[it] }) }
    }
    item {
        val o = TrackOverrides
        val detail = tr("Translate English subtitles when none are in your language")
        if (o.serverTranslation == false) {
            // The server's switch is an admin kill switch: off there is off on every device.
            ListItem(
                selected = false, enabled = false, onClick = {},
                headlineContent = { Text(tr("Subtitle Translation")) },
                supportingContent = { Text(detail) },
                trailingContent = { Text(tr("Off (disabled on server)")) },
            )
        } else {
            ChoiceRow(
                tr("Subtitle Translation"), detail,
                choices = listOf(tr("Off"), tr("On")),
                selected = o.translation?.let { if (it) 1 else 0 },
                defaultName = o.serverTranslation?.let { if (it) tr("On") else tr("Off") },
            ) { i -> o.chooseTranslation(i?.let { it == 1 }) }
        }
    }
    item {
        val o = TrackOverrides
        LanguageRow(tr("Subtitle Language"), o.subtitleLanguage, o.serverSubtitleLanguage, o::chooseSubtitleLanguage)
    }
    item {
        val o = TrackOverrides
        LanguageRow(tr("Audio Language"), o.audioLanguage, o.serverAudioLanguage, o::chooseAudioLanguage, regional = true)
    }
    item {
        val o = TrackOverrides
        ChoiceRow(
            tr("Audio Format"), tr("Which audio track starts when a source has several in your language"),
            choices = listOf(tr("Lossless (TrueHD)")),
            selected = if (o.losslessAudio) 0 else null,
            defaultName = tr("Compatible, E-AC-3"),
        ) { i -> o.chooseLosslessAudio(i == 0) }
    }
}

/** With `regional`, each regional dub ("French (Canada)") follows its language. */
@Composable
private fun LanguageRow(title: String, value: String?, server: String?, set: (String?) -> Unit, regional: Boolean = false) {
    val options = LanguageChoices.options(regional)
    val selected = LanguageChoices.indexOf(options, value)
    ChoiceRow(
        title, null,
        choices = options.map { it.name },
        // An override outside the list still shows by name.
        selected = selected?.takeIf { it >= 0 },
        defaultName = server?.let { TrackOverrides.languageName(it) },
        currentName = value?.let { TrackOverrides.languageName(it) },
    ) { i -> set(i?.let { options[it].settingCode }) }
}

/**
 * A row whose picker offers "Default (server value)" and then `choices`; `selected` is the
 * index of the device's choice, null for Default.
 */
@Composable
internal fun ChoiceRow(
    title: String,
    detail: String?,
    choices: List<String>,
    selected: Int?,
    defaultName: String?,
    currentName: String? = null,
    onPick: (Int?) -> Unit,
) {
    var picking by remember { mutableStateOf(false) }
    val defaultLabel = defaultName?.let { tr("Default (%s)", it) } ?: tr("Default")
    if (picking) {
        PickerDialog(title, listOf(defaultLabel) + choices, selected?.let { it + 1 } ?: 0,
                     onPick = { onPick(if (it == 0) null else it - 1) }, onDismiss = { picking = false })
    }
    ListItem(
        selected = false, onClick = { picking = true },
        headlineContent = { Text(title) },
        supportingContent = detail?.let { { Text(it) } },
        trailingContent = { Text(selected?.let { choices[it] } ?: currentName ?: defaultLabel) },
    )
}

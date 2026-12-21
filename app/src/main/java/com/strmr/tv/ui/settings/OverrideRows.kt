package com.strmr.tv.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.tv.material3.ListItem
import androidx.tv.material3.Text
import com.strmr.tv.app.DeviceOverride
import com.strmr.tv.app.tr

/** What a [DeviceOverride] row shows: this device's choice, else "Default (the server's value)". */
internal fun <T : Any> DeviceOverride<T>.label(name: (T) -> String): String =
    override?.let(name) ?: tr("Default (%s)", name(serverValue))

/** Null (Default) → each of [all] → null: Select steps through a synced setting's choices. */
internal fun <T> nextOverride(current: T?, all: List<T>): T? {
    if (current == null) return all.first()
    val next = all.indexOf(current) + 1
    return if (next >= all.size) null else all[next]
}

internal fun onOffName(value: Boolean) = if (value) tr("On") else tr("Off")

/**
 * A synced on / off setting: Select steps Default (the server's value) → On → Off → Default,
 * as the Playback rows do. [set] is the store's setter (null follows the server).
 */
@Composable
internal fun OverrideToggleRow(
    title: String,
    detail: String?,
    setting: DeviceOverride<Boolean>,
    modifier: Modifier = Modifier,
    name: (Boolean) -> String = ::onOffName,
    set: (Boolean?) -> Unit = { setting.override = it },
) {
    ListItem(
        selected = false,
        onClick = { set(nextOverride(setting.override, listOf(true, false))) },
        headlineContent = { Text(title) },
        supportingContent = detail?.let { { Text(it) } },
        trailingContent = { Text(setting.label(name)) },
        modifier = modifier,
    )
}

/** A synced setting with a picker: "Default (the server's value)" first, then [options]. */
@Composable
internal fun <T : Any> OverridePickerRow(
    title: String,
    detail: String?,
    setting: DeviceOverride<T>,
    options: List<T>,
    name: (T) -> String,
    set: (T?) -> Unit = { setting.override = it },
) {
    ChoiceRow(
        title, detail,
        choices = options.map(name),
        selected = setting.override?.let { options.indexOf(it).takeIf { i -> i >= 0 } },
        defaultName = name(setting.serverValue),
    ) { i -> set(i?.let { options[it] }) }
}

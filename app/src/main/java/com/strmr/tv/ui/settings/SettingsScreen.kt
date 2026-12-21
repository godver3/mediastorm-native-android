package com.strmr.tv.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.strmr.tv.app.tr
import com.strmr.tv.ui.details.DetailsInfo
import com.strmr.tv.api.ApiClient
import com.strmr.tv.api.checkHealth
import com.strmr.tv.api.deviceNickname
import com.strmr.tv.api.playbackSettings
import com.strmr.tv.app.AppSession
import com.strmr.tv.app.Config
import com.strmr.tv.auth.ServerAddress
import com.strmr.tv.diagnostics.LogUploader
import com.strmr.tv.remote.IrohRoute
import com.strmr.tv.ui.LocalNavigator
import com.strmr.tv.ui.Page
import com.strmr.tv.ui.PageMargin
import com.strmr.tv.ui.clipVertically
import com.strmr.tv.ui.onboarding.BrandMark
import com.strmr.tv.ui.onboarding.ProfileAvatar
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.HttpUrl

/** Server, profile and account, and About. The rest of Settings is Tier 2. */
@Composable
fun SettingsScreen() {
    val session = AppSession
    val server by session.serverUrl.collectAsState()
    val remote by session.isRemote.collectAsState()
    val profile by session.profile.collectAsState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        val settings = ApiClient.playbackSettings()
        TrailerSettings.serverValue = settings.autoPlayTrailers
        CreditsDetectionSettings.serverValue = settings.creditsDetection
        MatchFrameRateSettings.serverValue = settings.matchFrameRate
    }
    LaunchedEffect(Unit) { loadTrackDefaults() }
    LaunchedEffect(Unit) { SpoilerSettings.refresh() }
    LaunchedEffect(Unit) { runCatching { DetailsInfo.refresh() } }
    LaunchedEffect(Unit) { BadgeSettings.refresh() }

    var health by remember { mutableStateOf<String?>(null) }
    fun checkConnection() {
        health = null
        scope.launch {
            health = try { ApiClient.checkHealth(ApiClient.baseUrl); tr("Connected") } catch (e: Exception) { e.message ?: tr("Unreachable") }
        }
    }
    LaunchedEffect(Unit) { checkConnection() }
    IdentifyPingPopup()

    // The tvOS layout: the brand and profile on the left, the settings list on the right.
    Row(Modifier.fillMaxSize().padding(top = 76.dp, start = PageMargin, end = PageMargin)) {
        Column(
            Modifier.weight(0.4f).fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            BrandMark(90.dp)
            Text(profile?.name ?: "", fontSize = 20.sp, color = Color.White.copy(alpha = 0.6f), modifier = Modifier.padding(top = 16.dp))
        }
        SettingsList(server, remote, health, ::checkConnection, Modifier.weight(0.6f))
    }
}

@Composable
private fun SettingsList(server: HttpUrl?, remote: Boolean, health: String?, checkConnection: () -> Unit, modifier: Modifier) {
    val session = AppSession
    val profile by session.profile.collectAsState()
    val version by session.serverVersion.collectAsState()
    val scope = rememberCoroutineScope()
    val navigator = LocalNavigator.current
    var route by remember { mutableStateOf(IrohRoute.Detecting) }
    LaunchedEffect(remote) {
        if (!remote) return@LaunchedEffect
        while (true) {
            route = IrohRoute.current()
            delay(IrohRoute.POLL_MS)
        }
    }
    var nickname by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { nickname = ApiClient.deviceNickname() }
    var editingName by remember { mutableStateOf(false) }
    if (editingName) DeviceNameDialog(nickname, onSaved = { nickname = it }, onDismiss = { editingName = false })
    var debugOpen by remember { mutableStateOf(false) }
    LazyColumn(
        // Clipped below the tab bar, so rows never scroll under it.
        modifier.fillMaxHeight().clipVertically(),
        contentPadding = PaddingValues(top = 8.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item { Header(tr("Server")) }
        item {
            ListItem(
                selected = false, onClick = {},
                headlineContent = { Text(tr("Address")) },
                trailingContent = {
                    Text(if (remote) tr("Remote access (iroh)") else server?.let { ServerAddress.display(it) } ?: tr("Not connected"))
                },
            )
        }
        if (remote) {
            item {
                ListItem(
                    selected = false, onClick = {},
                    headlineContent = { Text(tr("Route")) },
                    supportingContent = { Text(tr("Direct is a peer-to-peer link; Relay goes through an iroh relay server")) },
                    trailingContent = { Text(route.label) },
                )
            }
        }
        item {
            ListItem(
                selected = false, onClick = checkConnection,
                headlineContent = { Text(tr("Status")) },
                supportingContent = { Text(tr("Select to check the connection")) },
                trailingContent = { Text(health ?: tr("Checking…")) },
            )
        }
        speedTestRows()
        item {
            ListItem(
                selected = false, onClick = { session.changeServer() },
                headlineContent = { Text(tr("Change Server…")) },
            )
        }
        item { Header(tr("This Device")) }
        item {
            ListItem(
                selected = false, onClick = { editingName = true },
                headlineContent = { Text(tr("Device Name")) },
                supportingContent = { Text(tr("How this device appears in the server's device list and Active Streams")) },
                trailingContent = { Text(nickname ?: tr("Not Set")) },
            )
        }
        item { LanguageRow() }
        item { Header(tr("Profile")) }
        item {
            ListItem(
                selected = false, onClick = { scope.launch { session.switchProfile() } },
                headlineContent = { Text(profile?.name ?: "") },
                supportingContent = { Text(tr("Switch Profile")) },
                leadingContent = { profile?.let { ProfileAvatar(it, 32.dp) } },
            )
        }
        item {
            ListItem(
                selected = false, onClick = { navigator.open(Page.HiddenItems) },
                headlineContent = { Text(tr("Hidden Items")) },
                supportingContent = { Text(tr("Titles hidden from Continue Watching or from this profile")) },
            )
        }
        item { Header(tr("Home")) }
        item {
            ListItem(
                selected = false, onClick = { navigator.open(Page.HomeLayout) },
                headlineContent = { Text(tr("Home Layout")) },
                supportingContent = { Text(tr("Top carousel, focused title info, view switcher, card size and position, each row's style")) },
            )
        }
        item {
            ListItem(
                selected = false, onClick = { navigator.open(Page.TopMenu) },
                headlineContent = { Text(tr("Menu")) },
                supportingContent = { Text(tr("Top bar or side menu, and which entries show")) },
            )
        }
        item {
            OverridePickerRow(tr("Home Title Logo Size"), tr("Titles' logos in Home's hero and carousel"), LogoSettings.homeSetting,
                              LogoSettings.Scale.entries, { it.label }, LogoSettings::set)
        }
        item {
            OverridePickerRow(tr("Details Title Logo Size"), tr("Titles' logos on details pages"), LogoSettings.detailsSetting,
                              LogoSettings.Scale.entries, { it.label }, LogoSettings::setDetails)
        }
        item { Header(tr("Appearance")) }
        item {
            OverridePickerRow(tr("Background"), tr("Behind every page"), AppearanceSettings.setting,
                              AppearanceSettings.Background.entries, { it.label }, AppearanceSettings::choose)
        }
        item {
            OverrideToggleRow(tr("Background Blur"), tr("The last focused title's art, blurred, behind every page"), AppearanceSettings.blurSetting)
        }
        item {
            OverrideToggleRow(tr("Show Clock"), tr("The time at the top of Home and in the player"), ClockSettings.setting, set = ClockSettings::set)
        }
        item { Header(tr("Card Badges")) }
        badgeSettingRows()
        item { Header(tr("Spoilers")) }
        spoilerSettingRows()
        item { Header(tr("Details Page")) }
        detailsInfoSettingRows()
        item { Header(tr("Playback")) }
        item {
            ListItem(
                selected = false, onClick = { navigator.open(Page.SubtitleStyle) },
                headlineContent = { Text(tr("Subtitle Style")) },
                supportingContent = { Text(tr("Size, colour, edge, background and position")) },
            )
        }
        item {
            val override = TrailerSettings.override
            val server = TrailerSettings.serverValue
            ListItem(
                selected = false,
                // Default (follows the server) → On → Off → Default.
                onClick = { TrailerSettings.set(when (override) { null -> true; true -> false; false -> null }) },
                headlineContent = { Text(tr("Auto-play Trailers")) },
                supportingContent = {
                    Text(when (override) {
                        null -> server?.let { tr("Default (%s)", if (it) tr("On") else tr("Off")) } ?: tr("Default")
                        true -> tr("On")
                        false -> tr("Off")
                    })
                },
            )
        }
        item {
            val override = CreditsDetectionSettings.override
            val server = CreditsDetectionSettings.serverValue
            ListItem(
                selected = false,
                // Default (follows the server) → On → Off → Default.
                onClick = { CreditsDetectionSettings.set(when (override) { null -> true; true -> false; false -> null }) },
                headlineContent = { Text(tr("Credits Detection")) },
                supportingContent = {
                    Text(when (override) {
                        null -> server?.let { tr("Default (%s)", if (it) tr("On") else tr("Off")) } ?: tr("Default")
                        true -> tr("On")
                        false -> tr("Off")
                    } + " · " + tr("finds unknown end credits on screen for Next Episode"))
                },
            )
        }
        item {
            val on = LiveChannelKeysSettings.enabled
            ListItem(
                selected = false,
                onClick = { LiveChannelKeysSettings.set(!on) },
                headlineContent = { Text(tr("Up/Down Changes Channel")) },
                supportingContent = { Text((if (on) tr("On") else tr("Off")) + " · " + tr("on live TV, Up / Down with the controls hidden change channel")) },
            )
        }
        item {
            val override = MatchFrameRateSettings.override
            val server = MatchFrameRateSettings.serverValue
            ListItem(
                selected = false,
                // Default (follows the server) → On → Off → Default.
                onClick = { MatchFrameRateSettings.set(when (override) { null -> true; true -> false; false -> null }) },
                headlineContent = { Text(tr("Match Frame Rate")) },
                supportingContent = {
                    Text(when (override) {
                        null -> server?.let { tr("Default (%s)", if (it) tr("On") else tr("Off")) } ?: tr("Default")
                        true -> tr("On")
                        false -> tr("Off")
                    } + " · " + tr("switches the TV's refresh rate to the video's"))
                },
            )
        }
        item {
            ListItem(
                selected = false,
                onClick = { com.strmr.tv.app.SettingsSync.useServerDefaults() },
                headlineContent = { Text(tr("Use Server Defaults")) },
                supportingContent = { Text(tr("Clear this device's layout, menu, logo, clock, background and guide choices so they follow your profile")) },
            )
        }
        trackSettingRows()
        liveHlsResetRow()
        item { Header(tr("Updates")) }
        updateRows()
        item { Header(tr("Account")) }
        item {
            ListItem(
                selected = false, onClick = { scope.launch { session.signOut() } },
                headlineContent = { Text(tr("Sign Out")) },
                supportingContent = { Text(session.username ?: "") },
            )
        }
        item { Header(tr("About")) }
        item {
            ListItem(
                selected = false, onClick = {},
                headlineContent = { Text(tr("MediaStorm for Android TV")) },
                supportingContent = {
                    Text(tr("App %s", Config.fullVersion) + (version?.let { " · " + tr("Server %s", it.version) } ?: ""))
                },
            )
        }
        item {
            val status = LogUploader.status
            ListItem(
                selected = false, onClick = { LogUploader.uploadNow() },
                headlineContent = { Text(tr("Upload Logs")) },
                supportingContent = {
                    Text(when (status) {
                        LogUploader.Status.Idle -> tr("Send this device's log to the server for the admin UI's Logs page")
                        LogUploader.Status.Uploading -> tr("Uploading…")
                        is LogUploader.Status.Uploaded -> tr("Uploaded at %s", status.at.atZone(ZoneId.systemDefault())
                            .format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)))
                        is LogUploader.Status.Failed -> tr("Upload failed: %s", status.message)
                    })
                },
            )
        }
        if (PlaybackDebugFlags.ENABLED) {
            item { Header("Debug") }
            playbackDebugRows(debugOpen) { debugOpen = !debugOpen }
        }
    }
}

@Composable
private fun Header(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = Color.White.copy(alpha = 0.6f),
        modifier = Modifier.padding(top = 14.dp, bottom = 2.dp, start = 4.dp),
    )
}

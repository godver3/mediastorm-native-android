package com.strmr.tv.app

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.strmr.tv.api.ApiClient
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement

/**
 * The profile's `clientUI` settings (the server's defaults for UI choices the clients make). Every
 * field is optional: an absent one leaves the client's own default. Enum-ish strings are the
 * clients' own values; one this client doesn't know is ignored.
 */
@Serializable
data class ClientUISettings(
    val navigationTabOrder: List<String>? = null,
    val menuStyle: String? = null,
    val autoSwitchSources: Boolean? = null,
    val sportsSpoilerMode: String? = null,
    val homeLogoScale: Double? = null,
    val detailsLogoScale: Double? = null,
    val shelfStyles: Map<String, String>? = null,
    val styleCardSizes: Map<String, String>? = null,
    val cardText: String? = null,
    val heroTextSize: String? = null,
    val expandedCardInfo: Boolean? = null,
    val animateExpansion: Boolean? = null,
    val viewSwitcher: Boolean? = null,
    val focusedInfo: Boolean? = null,
    val shelfTransition: String? = null,
    val peekNextRow: Boolean? = null,
    val defaultHomeViewId: String? = null,
    val gridCardSize: String? = null,
    val detailsButtonsInMore: List<String>? = null,
    val detailsQualityToRow: Boolean? = null,
    val liveGuidePreview: String? = null,
    val liveGuideModeTV: String? = null,
    val liveGuideModeMobile: String? = null,
    val showClock: Boolean? = null,
    val downloadsDeleteWatched: Boolean? = null,
    val playerBackgroundAudio: Boolean? = null,
    val mobileListsKind: String? = null,
    val mobileFilmographySort: String? = null,
)

/** The server values other than `clientUI` that device settings layer over (`display.*`, `homeShelves.*`). */
@Serializable
data class ServerDisplayDefaults(
    /** `display.appearance.backgroundColor` (or `display.backgroundColor`), `#RRGGBB`. */
    val backgroundColor: String? = null,
    /** `display.appearance.accentColor`, `#RRGGBB`; null keeps the brand accent. */
    val accentColor: String? = null,
    val disableMobileTopCarousel: Boolean? = null,
    val mobileTopShelfMode: String? = null,
    val mobileTopShelfSourceId: String? = null,
    val tvTopShelfMode: String? = null,
    val tvTopShelfSourceId: String? = null,
    /** `liveTV.selectedCategories`: the Live tab's categories until this device chooses its own. */
    val liveCategories: List<String>? = null,
)

@Serializable private data class UILiveFields(val selectedCategories: List<String>? = null)

@Serializable private data class UIAppearanceFields(val backgroundColor: String? = null, val accentColor: String? = null)

@Serializable private data class UIDisplayFields(
    val backgroundColor: String? = null,
    val disableMobileTopCarousel: Boolean? = null,
    val appearance: UIAppearanceFields? = null,
)

@Serializable private data class UIShelfFields(
    val mobileTopShelfMode: String? = null,
    val mobileTopShelfSourceId: String? = null,
    val tvTopShelfMode: String? = null,
    val tvTopShelfSourceId: String? = null,
)

@Serializable private data class UISettingsFields(
    val clientUI: JsonObject? = null,
    val display: UIDisplayFields? = null,
    val appearance: UIAppearanceFields? = null,
    val homeShelves: UIShelfFields? = null,
    val liveTV: UILiveFields? = null,
)

/**
 * The server's UI defaults for the signed-in profile: its `clientUI` over the server's, and the
 * `display` / `homeShelves` values device settings override. Compose state; device stores read
 * it through [DeviceOverride]. The last values are kept per profile so the app opens with them.
 */
object ServerUI {
    private val prefs by lazy { App.context.getSharedPreferences("strmr.serverUI", Context.MODE_PRIVATE) }
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; isLenient = true; coerceInputValues = true }

    var clientUI by mutableStateOf(ClientUISettings())
        private set
    var display by mutableStateOf(ServerDisplayDefaults())
        private set

    private var profileId: String? = null

    /** Shows the profile's last loaded values, then reads its current ones. */
    suspend fun refresh(profileId: String) {
        if (profileId != this.profileId) {
            this.profileId = profileId
            clientUI = prefs.getString("clientUI.$profileId", null)?.let { decodeOrNull<ClientUISettings>(it) } ?: ClientUISettings()
            display = prefs.getString("display.$profileId", null)?.let { decodeOrNull<ServerDisplayDefaults>(it) } ?: ServerDisplayDefaults()
        }
        val (profile, server) = coroutineScope {
            val server = async { fetch("/api/settings") }
            fetch("${ApiClient.profilePath}/settings") to server.await()
        }
        if (profile == null && server == null) return
        apply(profileId, profile, server)
    }

    /** Applies settings read elsewhere (the profile's, then the server's). */
    fun apply(profileId: String, profile: JsonObject?, server: JsonObject?) {
        val p = profile?.let { decodeOrNull<UISettingsFields>(it) }
        val s = server?.let { decodeOrNull<UISettingsFields>(it) }
        val nextUI = mergeClientUI(p?.clientUI, s?.clientUI)?.let { runCatching { json.decodeFromJsonElement<ClientUISettings>(it) }.getOrNull() }
            ?: ClientUISettings()
        val nextDisplay = ServerDisplayDefaults(
            backgroundColor = listOf(
                p?.display?.appearance?.backgroundColor, p?.display?.backgroundColor,
                s?.display?.appearance?.backgroundColor, s?.display?.backgroundColor, s?.appearance?.backgroundColor,
            ).firstOrNull { !it.isNullOrEmpty() },
            accentColor = listOf(p?.display?.appearance?.accentColor, s?.display?.appearance?.accentColor, s?.appearance?.accentColor)
                .firstOrNull { !it.isNullOrBlank() },
            disableMobileTopCarousel = p?.display?.disableMobileTopCarousel ?: s?.display?.disableMobileTopCarousel,
            mobileTopShelfMode = (p?.homeShelves?.mobileTopShelfMode ?: s?.homeShelves?.mobileTopShelfMode)?.takeIf(String::isNotEmpty),
            mobileTopShelfSourceId = (p?.homeShelves?.mobileTopShelfSourceId ?: s?.homeShelves?.mobileTopShelfSourceId)?.takeIf(String::isNotEmpty),
            tvTopShelfMode = (p?.homeShelves?.tvTopShelfMode ?: s?.homeShelves?.tvTopShelfMode)?.takeIf(String::isNotEmpty),
            tvTopShelfSourceId = (p?.homeShelves?.tvTopShelfSourceId ?: s?.homeShelves?.tvTopShelfSourceId)?.takeIf(String::isNotEmpty),
            liveCategories = p?.liveTV?.selectedCategories ?: s?.liveTV?.selectedCategories,
        )
        if (nextUI != clientUI) clientUI = nextUI
        if (nextDisplay != display) display = nextDisplay
        if (profileId == this.profileId || this.profileId == null) {
            this.profileId = profileId
            prefs.edit()
                .putString("clientUI.$profileId", json.encodeToString(ClientUISettings.serializer(), nextUI))
                .putString("display.$profileId", json.encodeToString(ServerDisplayDefaults.serializer(), nextDisplay))
                .apply()
        }
    }

    /** For tests and previews. */
    fun setForTest(ui: ClientUISettings, display: ServerDisplayDefaults = ServerDisplayDefaults()) {
        clientUI = ui
        this.display = display
    }

    private suspend fun fetch(path: String): JsonObject? =
        runCatching { ApiClient.send<JsonObject>("GET", path, promptOnLock = false, timeoutMs = 10_000) }.getOrNull()

    private inline fun <reified T> decodeOrNull(text: String): T? = runCatching { json.decodeFromString<T>(text) }.getOrNull()
    private inline fun <reified T> decodeOrNull(obj: JsonObject): T? = runCatching { json.decodeFromJsonElement<T>(obj) }.getOrNull()

    /** The profile's keys over the server's (each key whole: a profile list replaces the server's). */
    internal fun mergeClientUI(profile: JsonObject?, server: JsonObject?): JsonObject? = when {
        profile == null -> server
        server == null -> profile
        else -> JsonObject(server + profile)
    }
}

/** Matches a server enum string to a client enum, ignoring case, `_`, `-` and spaces; unknown is null. */
inline fun <reified E : Enum<E>> serverEnum(raw: String?): E? {
    val key = raw?.normalizedEnumKey()?.takeIf { it.isNotEmpty() } ?: return null
    return enumValues<E>().firstOrNull { it.name.normalizedEnumKey() == key }
}

fun String.normalizedEnumKey() = filter { it.isLetterOrDigit() }.lowercase()

/** How a [DeviceOverride] keeps its value in preferences. */
interface OverrideCodec<T : Any> {
    fun read(prefs: SharedPreferences, key: String): T?
    fun write(editor: SharedPreferences.Editor, key: String, value: T)

    companion object {
        val bool = object : OverrideCodec<Boolean> {
            override fun read(prefs: SharedPreferences, key: String) = if (prefs.contains(key)) runCatching { prefs.getBoolean(key, false) }.getOrNull() else null
            override fun write(editor: SharedPreferences.Editor, key: String, value: Boolean) { editor.putBoolean(key, value) }
        }
        val string = object : OverrideCodec<String> {
            override fun read(prefs: SharedPreferences, key: String) = runCatching { prefs.getString(key, null) }.getOrNull()
            override fun write(editor: SharedPreferences.Editor, key: String, value: String) { editor.putString(key, value) }
        }
        val int = object : OverrideCodec<Int> {
            override fun read(prefs: SharedPreferences, key: String) = if (prefs.contains(key)) runCatching { prefs.getInt(key, 0) }.getOrNull() else null
            override fun write(editor: SharedPreferences.Editor, key: String, value: Int) { editor.putInt(key, value) }
        }
        /** An enum by name. */
        inline fun <reified E : Enum<E>> enum(): OverrideCodec<E> = object : OverrideCodec<E> {
            override fun read(prefs: SharedPreferences, key: String): E? =
                runCatching { prefs.getString(key, null) }.getOrNull()?.let { n -> enumValues<E>().firstOrNull { it.name == n } }
            override fun write(editor: SharedPreferences.Editor, key: String, value: E) { editor.putString(key, value.name) }
        }
        /** A list, as [DeviceOrder] saves one. */
        val list = object : OverrideCodec<List<String>> {
            override fun read(prefs: SharedPreferences, key: String) =
                runCatching { prefs.getString(key, null) }.getOrNull()?.let { DeviceOrder.decode(it) }
            override fun write(editor: SharedPreferences.Editor, key: String, value: List<String>) { editor.putString(key, DeviceOrder.encode(value)) }
        }
    }
}

/**
 * One device-local override of a server default: [value] is this device's choice, else the
 * server's ([server], already mapped to the client's type), else [default]. A null override (its
 * key removed) follows the server again. Compose state, so readers redraw as either side changes.
 * The settings stores share this rather than each keeping its own tri-state.
 */
class DeviceOverride<T : Any>(
    private val prefsName: String,
    private val key: String,
    private val codec: OverrideCodec<T>,
    private val server: () -> T?,
    private val default: () -> T,
) {
    private val prefs by lazy { App.context.getSharedPreferences(prefsName, Context.MODE_PRIVATE) }
    // Created already holding the saved value, so a first read inside a read-only snapshot
    // (derivedStateOf, snapshotFlow) never writes state.
    private val holder by lazy { mutableStateOf(codec.read(prefs, key)) }
    private var state: T?
        get() = holder.value
        set(v) { holder.value = v }

    /** This device's choice; null follows the server. */
    var override: T?
        get() = state
        set(v) {
            state = v
            prefs.edit().apply { if (v == null) remove(key) else codec.write(this, key, v) }.apply()
        }

    /** The server's value, else the built-in default: what Default means. */
    val serverValue: T get() = server() ?: default()

    val value: T get() = override ?: serverValue

    val isOverridden: Boolean get() = override != null

    fun clear() { override = null }

    companion object {
        /** Every override made through [register], for "Use Server Defaults". */
        private val registry = mutableListOf<DeviceOverride<*>>()

        fun <T : Any> register(o: DeviceOverride<T>): DeviceOverride<T> = o.also { synchronized(registry) { registry += it } }

        /** Clears every registered override, so each setting follows the server again. */
        fun clearAll(extra: () -> Unit = {}) {
            synchronized(registry) { registry.toList() }.forEach { it.clear() }
            extra()
        }
    }
}

/** Builds a registered [DeviceOverride] in the shared `strmr` preferences unless [prefs] says otherwise. */
fun <T : Any> deviceOverride(
    key: String, codec: OverrideCodec<T>, prefs: String = "strmr", server: () -> T? = { null }, default: () -> T,
) = DeviceOverride.register(DeviceOverride(prefs, key, codec, server, default))

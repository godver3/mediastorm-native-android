package com.strmr.tv.live

import android.content.Context
import android.content.SharedPreferences
import com.strmr.tv.app.App
import com.strmr.tv.app.OverrideCodec
import com.strmr.tv.app.ServerUI
import com.strmr.tv.app.deviceOverride
import com.strmr.tv.app.normalizedEnumKey
import com.strmr.tv.app.serverEnum

/**
 * The Live tab's category selection, kept on this device per profile: a device override over the
 * profile's `liveTV.selectedCategories`, which applies until this device chooses (as the Apple apps).
 */
object LivePrefs {
    private val prefs by lazy { App.context.getSharedPreferences("strmr.live", Context.MODE_PRIVATE) }

    fun categories(profileId: String): Set<String> =
        categoriesOverride(profileId) ?: ServerUI.display.liveCategories?.toSet() ?: emptySet()

    /** This device's own selection for [profileId]; null follows the profile. */
    fun categoriesOverride(profileId: String): Set<String>? = prefs.getStringSet("categories.$profileId", null)?.toSet()

    /** Drops every profile's selection on this device, so each follows its profile again. */
    fun clearCategories() {
        prefs.edit().apply { prefs.all.keys.filter { it.startsWith("categories.") }.forEach(::remove) }.apply()
    }

    fun saveCategories(profileId: String, names: Set<String>) =
        prefs.edit().putStringSet("categories.$profileId", names).apply()

    /** The guide's preview size: Off, or playing the focused channel at a size. */
    enum class GuidePreview { OFF, SMALL, LARGE, LARGEST }

    /** Reads the old three switches (preview, large, largest) as one size; writes the size and drops them. */
    private val previewCodec = object : OverrideCodec<GuidePreview> {
        override fun read(prefs: SharedPreferences, key: String): GuidePreview? {
            prefs.getString(key, null)?.let { n -> return GuidePreview.entries.firstOrNull { it.name == n } }
            if (!prefs.contains("guidePreview")) return null
            return when {
                !prefs.getBoolean("guidePreview", false) -> GuidePreview.OFF
                prefs.getBoolean("guidePreviewLargest", false) -> GuidePreview.LARGEST
                prefs.getBoolean("guidePreviewLarge", false) -> GuidePreview.LARGE
                else -> GuidePreview.SMALL
            }
        }
        override fun write(editor: SharedPreferences.Editor, key: String, value: GuidePreview) {
            editor.putString(key, value.name).remove("guidePreview").remove("guidePreviewLarge").remove("guidePreviewLargest")
        }
    }

    /** This device's preview over the profile's `clientUI.liveGuidePreview`; off when neither says. */
    val guidePreviewSetting = deviceOverride(
        "guidePreviewSize", previewCodec, prefs = "strmr.live", server = { serverEnum<GuidePreview>(ServerUI.clientUI.liveGuidePreview) },
    ) { GuidePreview.OFF }

    val guidePreviewSize: GuidePreview get() = guidePreviewSetting.value

    /** The guide plays the focused channel in its info panel ([LiveGuidePreview]). */
    var guidePreview: Boolean
        get() = guidePreviewSize != GuidePreview.OFF
        set(value) {
            guidePreviewSetting.override = if (!value) GuidePreview.OFF else guidePreviewSize.takeIf { it != GuidePreview.OFF } ?: GuidePreview.SMALL
        }

    /** Large: a bigger guide preview, with a taller info panel to hold it. */
    var guidePreviewLarge: Boolean
        get() = guidePreviewSize == GuidePreview.LARGE
        set(value) { guidePreviewSetting.override = if (value) GuidePreview.LARGE else GuidePreview.SMALL }

    /** Largest: bigger again than Large (wins over it), with the info panel taller still. */
    var guidePreviewLargest: Boolean
        get() = guidePreviewSize == GuidePreview.LARGEST
        set(value) { guidePreviewSetting.override = if (value) GuidePreview.LARGEST else GuidePreview.LARGE }

    /** "guide" / "grid" is the guide; "channels" / "list" the channel list. */
    fun guideFromServer(raw: String?): Boolean? = when (raw?.normalizedEnumKey()) {
        "guide", "grid", "epg", "true" -> true
        "channels", "list", "channel", "false" -> false
        else -> null
    }

    /** The TV Live tab opens on the guide (else the channel list): this device's choice over `clientUI.liveGuideModeTV`. */
    val tvGuideMode = deviceOverride("live.guide", OverrideCodec.bool, server = { guideFromServer(ServerUI.clientUI.liveGuideModeTV) }) { true }

    /** The phone Live tab's guide / list: this device's choice over `clientUI.liveGuideModeMobile`. */
    val mobileGuideMode = deviceOverride("live.mobile.guide", OverrideCodec.bool, server = { guideFromServer(ServerUI.clientUI.liveGuideModeMobile) }) { false }
}

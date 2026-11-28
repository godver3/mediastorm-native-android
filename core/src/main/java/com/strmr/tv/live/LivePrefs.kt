package com.strmr.tv.live

import android.content.Context
import com.strmr.tv.app.App

/** The Live tab's category selection, kept on this device per profile. */
object LivePrefs {
    private val prefs by lazy { App.context.getSharedPreferences("strmr.live", Context.MODE_PRIVATE) }

    fun categories(profileId: String): Set<String> = prefs.getStringSet("categories.$profileId", null)?.toSet() ?: emptySet()

    fun saveCategories(profileId: String, names: Set<String>) =
        prefs.edit().putStringSet("categories.$profileId", names).apply()

    private val guidePreviewState by lazy { androidx.compose.runtime.mutableStateOf(prefs.getBoolean("guidePreview", false)) }

    private val guidePreviewLargeState by lazy { androidx.compose.runtime.mutableStateOf(prefs.getBoolean("guidePreviewLarge", false)) }

    private val guidePreviewLargestState by lazy { androidx.compose.runtime.mutableStateOf(prefs.getBoolean("guidePreviewLargest", false)) }

    /** Largest: bigger again than Large (wins over it), with the info panel taller still. */
    var guidePreviewLargest: Boolean
        get() = guidePreviewLargestState.value
        set(value) {
            guidePreviewLargestState.value = value
            prefs.edit().putBoolean("guidePreviewLargest", value).apply()
        }

    /** Large: a bigger guide preview, with a taller info panel to hold it. */
    var guidePreviewLarge: Boolean
        get() = guidePreviewLargeState.value
        set(value) {
            guidePreviewLargeState.value = value
            prefs.edit().putBoolean("guidePreviewLarge", value).apply()
        }

    /** The guide plays the focused channel in its info panel ([LiveGuidePreview]); off by default, this device only. */
    var guidePreview: Boolean
        get() = guidePreviewState.value
        set(value) {
            guidePreviewState.value = value
            prefs.edit().putBoolean("guidePreview", value).apply()
        }
}

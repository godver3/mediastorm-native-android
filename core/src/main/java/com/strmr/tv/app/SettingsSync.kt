package com.strmr.tv.app

import com.strmr.tv.home.HomeLayoutStore
import com.strmr.tv.home.HomeViewStore
import com.strmr.tv.live.LivePrefs
import com.strmr.tv.ui.GridCardSizeStore
import com.strmr.tv.ui.details.DetailsButtons
import com.strmr.tv.ui.settings.AppearanceSettings
import com.strmr.tv.ui.settings.AutoSwitchSettings
import com.strmr.tv.ui.settings.ClockSettings
import com.strmr.tv.ui.settings.LogoSettings
import com.strmr.tv.ui.sports.SportsSpoilers

/** Device overrides of the profile's server settings, as a whole. */
object SettingsSync {
    /**
     * Clears this device's choice for every setting the server has a default for (Home layout,
     * menu style and order, logos, grids, details buttons, clock, background, live guide and categories, auto
     * switch, sports spoilers), so each follows the profile again. Device-only settings stay.
     */
    fun useServerDefaults() {
        // Touch the stores so their overrides are registered, then clear them all.
        listOf(
            AutoSwitchSettings.setting, ClockSettings.setting, AppearanceSettings.setting, LogoSettings.homeSetting,
            GridCardSizeStore.setting, MenuStyle.setting, MenuTabs.tabOrderSetting, LivePrefs.guidePreviewSetting,
            SportsSpoilers.setting,
        )
        HomeLayoutStore.clearAll()
        DeviceOverride.clearAll {
            DetailsButtons.clear()
            HomeViewStore.clearHome()
            LivePrefs.clearCategories()
        }
        AppLog.i("Settings", "device overrides cleared: following the server")
    }
}

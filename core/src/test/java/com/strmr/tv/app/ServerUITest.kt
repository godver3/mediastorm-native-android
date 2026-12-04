package com.strmr.tv.app

import com.strmr.tv.home.CardText
import com.strmr.tv.live.LivePrefs
import com.strmr.tv.ui.settings.AppearanceSettings
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ServerUITest {
    @Test fun serverEnumIgnoresCaseAndSeparators() {
        assertEquals(CardText.OVERLAY_WIDE, serverEnum<CardText>("overlayWide"))
        assertEquals(CardText.BELOW, serverEnum<CardText>("below"))
        assertEquals(LivePrefs.GuidePreview.LARGEST, serverEnum<LivePrefs.GuidePreview>("largest"))
        assertNull(serverEnum<CardText>("sideways"))
        assertNull(serverEnum<CardText>(""))
    }

    @Test fun profileKeysWinOverServer() {
        val merged = ServerUI.mergeClientUI(
            JsonObject(mapOf("cardText" to JsonPrimitive("none"))),
            JsonObject(mapOf("cardText" to JsonPrimitive("below"), "showClock" to JsonPrimitive(false))),
        )!!
        assertEquals(JsonPrimitive("none"), merged["cardText"])
        assertEquals(JsonPrimitive(false), merged["showClock"])
    }

    @Test fun backgroundHexMapsToNearest() {
        assertEquals(AppearanceSettings.Background.BLACK, AppearanceSettings.fromHex("#000000"))
        assertEquals(AppearanceSettings.Background.NAVY, AppearanceSettings.fromHex("#111a2c"))
        assertNull(AppearanceSettings.fromHex("nope"))
    }
}

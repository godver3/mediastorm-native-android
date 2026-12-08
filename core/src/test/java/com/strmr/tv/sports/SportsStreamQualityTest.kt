package com.strmr.tv.sports

import org.junit.Assert.assertEquals
import org.junit.Test

class SportsStreamQualityTest {
    @Test
    fun formatsVideoAndAudio() {
        val q = SportsProbedQuality(
            width = 1920, height = 1080, codec = "h264", frameRate = 59.94, bitrateBps = 8_500_000,
            audio = listOf(SportsProbedQuality.Audio(codec = "aac", layout = "stereo", language = "eng", bitrateBps = 128_000)),
        )
        assertEquals(
            listOf("Video · 1920 × 1080 · 59.94 fps · H264 · 8.5 Mbps", "Audio · AAC · stereo · eng · 128 kbps"),
            SportsQualityChecks.lines(q),
        )
    }

    @Test
    fun adaptiveAndEmpty() {
        assertEquals(
            listOf("Available video · 720p · 30 fps", "Adaptive stream · playback quality may vary"),
            SportsQualityChecks.lines(SportsProbedQuality(height = 720, frameRate = 30.0, adaptive = true)),
        )
        assertEquals(emptyList<String>(), SportsQualityChecks.lines(SportsProbedQuality(adaptive = true)))
    }
}

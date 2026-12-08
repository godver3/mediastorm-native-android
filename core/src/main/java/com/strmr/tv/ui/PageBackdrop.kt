package com.strmr.tv.ui

import android.graphics.Bitmap
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntSize
import com.strmr.tv.ui.ambient.AmbientArt
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import com.strmr.tv.ui.settings.AppearanceSettings
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * The page background behind every tab and page: the chosen colour (Settings › Appearance,
 * tvOS grey by default) under a fine grain (about ±2 levels, as measured off the tvOS app),
 * tiled from a small noise bitmap. With Background Blur on, the colour (at [BLUR_OVERLAY]) sits
 * over a tiny pre-blurred copy of the ambient art ([AmbientArt]) stretched to fill. Each part is
 * drawn into a cached offscreen layer, so a frame only composites them (full-screen fills
 * redrawn every frame cost the Fire TV's GPU); a cross-fade only changes a layer's alpha.
 */
fun Modifier.pageBackground(): Modifier = drawWithCache {
    // Read here, so a new choice or new art rebuilds the layers.
    val color = AppearanceSettings.background.color
    val blur = AppearanceSettings.blur
    val current = if (blur) AmbientArt.current else null
    val previous = if (blur) AmbientArt.previous else null
    fun artLayer(art: ImageBitmap?) = art?.let {
        obtainGraphicsLayer().apply {
            record {
                drawImage(it, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.Low)
            }
        }
    }
    val under = artLayer(previous)
    val over = artLayer(current)
    val wash = obtainGraphicsLayer().apply {
        compositingStrategy = CompositingStrategy.Offscreen
        record {
            drawRect(if (current != null) color.copy(alpha = BLUR_OVERLAY) else color)
            drawRect(GrainBrush)
        }
    }
    onDrawBehind {
        if (current != null) drawRect(Color.Black)
        under?.let { drawLayer(it) }
        over?.let {
            it.alpha = if (previous != null) AmbientArt.fade.value else 1f
            drawLayer(it)
        }
        drawLayer(wash)
    }
}

/** The colour's alpha over the blurred art. */
private const val BLUR_OVERLAY = 0.72f

private val GrainBrush: ShaderBrush by lazy {
    val size = 128
    val random = Random(7)
    val pixels = IntArray(size * size) {
        // A Gaussian-ish spread (sum of uniforms), as faint white or black specks.
        val v = (random.nextFloat() + random.nextFloat() + random.nextFloat() - 1.5f) * 1.6f
        val alpha = (abs(v) * 1.2f).roundToInt()
        (alpha shl 24) or if (v > 0) 0xFFFFFF else 0
    }
    val bitmap = Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    ShaderBrush(ImageShader(bitmap.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}

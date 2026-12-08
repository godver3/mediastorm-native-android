package com.strmr.tv.ui.ambient

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.strmr.tv.api.Artwork
import com.strmr.tv.ui.settings.AppearanceSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * The "ambient" artwork behind every page when Settings › Appearance › Background Blur is on:
 * the backdrop of the title last focused or shown (a shelf or grid card, Home's hero, an opened
 * details page). Pages without art keep the last one. Screens report art with [show]; the
 * [AmbientArtHost] turns it, once focus settles, into a tiny blurred bitmap that
 * `Modifier.pageBackground()` draws stretched under the colour overlay.
 */
object AmbientArt {
    /** The latest reported art (raw, as the API gives it). */
    var url by mutableStateOf<String?>(null)
        private set

    /** The blurred art showing, and the one it fades in over. */
    var current by mutableStateOf<ImageBitmap?>(null)
        private set
    var previous by mutableStateOf<ImageBitmap?>(null)
        private set

    /** [current]'s fade-in, 0→1; read in the draw phase only. */
    internal val fade = Animatable(1f)

    /** Reports a title's backdrop; null (no art) keeps the last one. */
    fun show(art: String?) {
        if (!art.isNullOrBlank()) url = art
    }

    internal suspend fun settle(context: Context, raw: String) {
        val full = Artwork.url(raw, "w300") ?: return
        val bitmap = cache[full] ?: load(context, full)?.also { cache[full] = it } ?: return
        if (bitmap === current) return
        previous = current
        fade.snapTo(0f)
        current = bitmap
        fade.animateTo(1f, tween(FADE_MS))
        previous = null
    }

    private suspend fun load(context: Context, full: String): ImageBitmap? {
        // Decoded straight at ~1/8 of 1080p, then blurred off the main thread.
        val request = ImageRequest.Builder(context).data(full).size(WIDTH, HEIGHT)
            .allowHardware(false).memoryCacheKey("ambient:$full").build()
        val result = context.imageLoader.execute(request) as? SuccessResult ?: return null
        val source = (result.drawable as? BitmapDrawable)?.bitmap ?: return null
        return withContext(Dispatchers.Default) {
            val small = Bitmap.createScaledBitmap(source, WIDTH, HEIGHT, true)
            BoxBlur.blur(if (small === source) source.copy(Bitmap.Config.ARGB_8888, true) else small, RADIUS).asImageBitmap()
        }
    }

    /** A few recent blurs (each 240×135, ~130 KB), so going back to a title costs nothing. */
    private val cache = object : LinkedHashMap<String, ImageBitmap>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>) = size > 6
    }

    private const val WIDTH = 240
    private const val HEIGHT = 135
    private const val RADIUS = 6
    private const val FADE_MS = 600
    internal const val SETTLE_MS = 300L
}

/** Runs the ambient art's decode and cross-fade; placed once at the root. Idle while blur is off. */
@Composable
fun AmbientArtHost() {
    val context = LocalContext.current
    val enabled = AppearanceSettings.blur
    val url = AmbientArt.url
    LaunchedEffect(enabled, url) {
        if (!enabled || url == null) return@LaunchedEffect
        // A fast sweep across cards decodes only where focus stops.
        delay(AmbientArt.SETTLE_MS)
        runCatching { AmbientArt.settle(context, url) }
    }
}

package com.strmr.tv.ui.ambient

import android.graphics.Bitmap

/**
 * A CPU blur for the ambient backdrop, run off the main thread on an already tiny bitmap (a
 * backdrop decoded at about 1/8 screen size): three passes of a separable box blur, close to a
 * Gaussian. Works on every API level (RenderEffect needs Android 12).
 */
internal object BoxBlur {
    fun blur(source: Bitmap, radius: Int, passes: Int = 3): Bitmap {
        val bitmap = if (source.config == Bitmap.Config.ARGB_8888 && source.isMutable) source
        else source.copy(Bitmap.Config.ARGB_8888, true)
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val scratch = IntArray(w * h)
        repeat(passes) {
            pass(pixels, scratch, w, h, radius, horizontal = true)
            pass(scratch, pixels, w, h, radius, horizontal = false)
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
        return bitmap
    }

    /** One running-sum box pass along rows (or columns), edges clamped. */
    private fun pass(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
        val lines = if (horizontal) h else w
        val length = if (horizontal) w else h
        val window = 2 * r + 1
        for (line in 0 until lines) {
            fun at(i: Int): Int {
                val c = i.coerceIn(0, length - 1)
                return src[if (horizontal) line * w + c else c * w + line]
            }
            var sr = 0; var sg = 0; var sb = 0
            for (i in -r..r) {
                val p = at(i)
                sr += (p shr 16) and 0xFF; sg += (p shr 8) and 0xFF; sb += p and 0xFF
            }
            for (i in 0 until length) {
                dst[if (horizontal) line * w + i else i * w + line] =
                    (0xFF shl 24) or ((sr / window) shl 16) or ((sg / window) shl 8) or (sb / window)
                val out = at(i - r)
                val inn = at(i + r + 1)
                sr += ((inn shr 16) and 0xFF) - ((out shr 16) and 0xFF)
                sg += ((inn shr 8) and 0xFF) - ((out shr 8) and 0xFF)
                sb += (inn and 0xFF) - (out and 0xFF)
            }
        }
    }
}

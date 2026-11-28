package com.nopethedev.riftsolo.desktop

import java.awt.image.BufferedImage
import java.net.HttpURLConnection
import java.net.URI
import javax.imageio.ImageIO

/** The colour Spotify-style panels are tinted with: the cover's most vivid common colour, darkened so white text reads. */
object CoverColor {
    fun fromUrl(url: String): Int? = runCatching {
        val c = URI(url).toURL().openConnection() as HttpURLConnection
        c.connectTimeout = 6000; c.readTimeout = 8000
        c.setRequestProperty("User-Agent", "Mozilla/5.0")
        c.inputStream.use { ImageIO.read(it) }?.let(::pick)
    }.getOrNull()

    fun pick(img: BufferedImage): Int {
        // Sample a grid, bucket by hue, keep the bucket with the most "vivid weight", average it.
        val n = 32
        val buckets = Array(12) { DoubleArray(4) } // weight, r, g, b
        val hsb = FloatArray(3)
        var grey = DoubleArray(4)
        for (y in 0 until n) for (x in 0 until n) {
            val rgb = img.getRGB(x * img.width / n, y * img.height / n)
            val r = rgb shr 16 and 255; val g = rgb shr 8 and 255; val b = rgb and 255
            java.awt.Color.RGBtoHSB(r, g, b, hsb)
            val w = hsb[1] * hsb[1] * (0.3 + hsb[2])
            if (hsb[1] < 0.15f || hsb[2] < 0.12f) { grey = doubleArrayOf(grey[0] + 1, grey[1] + r, grey[2] + g, grey[3] + b); continue }
            val k = buckets[((hsb[0] * 12).toInt()).coerceIn(0, 11)]
            k[0] += w; k[1] += r * w; k[2] += g * w; k[3] += b * w
        }
        val best = buckets.maxBy { it[0] }
        val (r, g, b) = if (best[0] > 2.0) Triple(best[1] / best[0], best[2] / best[0], best[3] / best[0])
            else if (grey[0] > 0) Triple(grey[1] / grey[0], grey[2] / grey[0], grey[3] / grey[0]) else Triple(80.0, 60.0, 140.0)
        java.awt.Color.RGBtoHSB(r.toInt(), g.toInt(), b.toInt(), hsb)
        val out = java.awt.Color.HSBtoRGB(hsb[0], hsb[1].coerceAtMost(0.75f), hsb[2].coerceIn(0.28f, 0.48f))
        return out or (0xFF shl 24)
    }
}

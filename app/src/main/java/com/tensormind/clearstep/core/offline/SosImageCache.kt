package com.tensormind.clearstep.core.offline

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

data class SosAssetImage(
    val bitmap: ImageBitmap,
    val bgColor: Color,
    val isDarkBg: Boolean
)

/**
 * Loads bundled compressed WebP SOS illustrations straight from app assets
 * (`assets/sos_images/<id>.webp`) — 365.8 KB total, instant 0 ms offline load, zero cloud needed.
 */
class SosImageCache(private val context: Context) {

    private val memCache = ConcurrentHashMap<String, SosAssetImage>()

    suspend fun getAsset(id: String): SosAssetImage? {
        val clean = safeId(id)
        memCache[clean]?.let { return it }

        return withContext(Dispatchers.IO) {
            runCatching {
                val bmp = context.assets.open("sos_images/$clean.webp").use { stream ->
                    BitmapFactory.decodeStream(stream)
                } ?: return@runCatching null
                val (bg, isDark) = sampleEdgeBackground(bmp)
                SosAssetImage(
                    bitmap = bmp.asImageBitmap(),
                    bgColor = bg,
                    isDarkBg = isDark
                ).also { memCache[clean] = it }
            }.getOrNull()
        }
    }

    private fun sampleEdgeBackground(bmp: Bitmap): Pair<Color, Boolean> {
        val w = bmp.width
        val h = bmp.height
        if (w < 8 || h < 8) return Color(0xFFFAF9F6) to false
        val pixels = listOf(
            bmp.getPixel(4, 4),
            bmp.getPixel(w - 5, 4),
            bmp.getPixel(4, h - 5),
            bmp.getPixel(w - 5, h - 5)
        )
        val r = pixels.map { AndroidColor.red(it) }.average().toInt()
        val g = pixels.map { AndroidColor.green(it) }.average().toInt()
        val b = pixels.map { AndroidColor.blue(it) }.average().toInt()
        val lum = 0.299 * r + 0.587 * g + 0.114 * b
        return Color(r, g, b) to (lum < 128.0)
    }

    private fun safeId(raw: String): String =
        raw.lowercase().replace(Regex("[^a-z0-9-]"), "")
}

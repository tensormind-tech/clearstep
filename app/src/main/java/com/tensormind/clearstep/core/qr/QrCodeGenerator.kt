package com.tensormind.clearstep.core.qr

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.tensormind.clearstep.core.model.TriageResponse

/**
 * Pure software offline QR generator via ZXing core.
 * Zero CAMERA/STORAGE permissions and zero server uploads — readable by any phone camera.
 */
object QrCodeGenerator {

    fun buildDoctorPrepPayload(query: String, report: TriageResponse): String {
        val compactQuery = query.trim().replace(Regex("\\s+"), " ").take(140)
        val affirmed = report.affirmedSymptoms.take(5).joinToString(",").ifEmpty { "none" }
        val negated = report.negatedSymptoms.take(5).joinToString(",").ifEmpty { "none" }
        val meds = report.genericRx.take(3).joinToString(",") {
            "${it.genericName}${it.rxcui?.let { id -> "($id)" } ?: ""}"
        }.ifEmpty { "none" }
        val sources = report.sources.take(4).joinToString(",") { "${it.id}:${it.organization}" }.ifEmpty { "local" }

        return buildString {
            appendLine("CLEARSTEP HANDOFF (NO PII)")
            appendLine("TIER: ${report.tier.name}")
            appendLine("NOTE: $compactQuery")
            appendLine("AFFIRMED: $affirmed")
            appendLine("NEGATED: $negated")
            appendLine("MEDS: $meds")
            appendLine("SOURCES: $sources")
            append("NON-DIAGNOSTIC PRE-VISIT SUMMARY")
        }.take(580)
    }

    fun generateBitmap(content: String, sizePx: Int = 560): Bitmap? = runCatching {
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 2,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val width = matrix.width
        val height = matrix.height
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val offset = y * width
            for (x in 0 until width) {
                pixels[offset + x] = if (matrix.get(x, y)) 0xFF152623.toInt() else Color.WHITE
            }
        }
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }
    }.getOrNull()
}

package com.tensormind.clearstep.core.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.graphics.ImageDecoder
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.suspendCancellableCoroutine

data class OcrLineInfo(
    val text: String,
    val heightPx: Int
)

data class OcrScanResult(
    val detectedLabel: String,
    val candidates: List<String>,
    val rawSnippet: String
)

/**
 * Improved 100% on-device Google ML Kit OCR helper for printed medicine boxes & blister strips.
 * - Upscales small images cleanly & respects EXIF rotation before OCR.
 * - Ranks lines by bounding-box FONT HEIGHT (biggest printed name wins!).
 * - Supports fuzzy Levenshtein matching (distance <= 1) for shiny-foil typos (e.g. lbuprofen / Paracetamo1).
 * - Returns top tappable candidates so users fix misreads in 1 tap instead of guessing blindly.
 * - Zero cloud uploads, zero API keys, zero CAMERA permission. Always deletes temp camera files.
 */
object MedicineOcrHelper {

    private val GENERIC_TERMS = listOf(
        "acetaminophen", "paracetamol", "ibuprofen", "naproxen", "aspirin", "diclofenac",
        "aceclofenac", "mefenamic acid", "cetirizine", "levocetirizine", "loratadine",
        "fexofenadine", "diphenhydramine", "doxylamine", "chlorpheniramine",
        "dextromethorphan", "guaifenesin", "phenylephrine", "pseudoephedrine",
        "ambroxol", "bromhexine", "omeprazole", "esomeprazole", "pantoprazole",
        "rabeprazole", "famotidine", "ranitidine", "ondansetron", "domperidone",
        "loperamide", "bismuth subsalicylate", "calcium carbonate", "montelukast",
        "metformin", "glimepiride", "sitagliptin", "atorvastatin", "rosuvastatin",
        "amlodipine", "losartan", "telmisartan", "atenolol", "metoprolol",
        "amoxicillin", "azithromycin", "ciprofloxacin", "ofloxacin", "metronidazole",
        "doxycycline", "cefixime", "cephalexin", "levothyroxine", "prednisone",
        "prednisolone", "dexamethasone", "hydrocortisone", "clotrimazole", "fluconazole",
        "acyclovir", "albuterol", "salbutamol", "budesonide", "fluticasone",
        "furosemide", "epinephrine", "lidocaine"
    ).distinct()

    private val BRAND_TERMS = listOf(
        "tylenol", "advil", "motrin", "aleve", "zyrtec", "claritin", "allegra",
        "benadryl", "prilosec", "pepcid", "imodium", "mucinex", "robitussin",
        "sudafed", "nyquil", "dayquil", "tums", "dolo", "crocin", "calpol",
        "panadol", "combiflam", "brufen", "disprin", "ecosprin", "saridon",
        "augmentin", "azithral", "pantocid", "omez", "cetzine", "shelcal",
        "meftal", "zerodol", "electral", "glycomet", "lasix", "volini"
    ).distinct()

    private val KNOWN_TERMS = (GENERIC_TERMS + BRAND_TERMS).distinct()
    private val GENERIC_TERM_SET = GENERIC_TERMS.toSet()

    private val STRENGTH_RE = Regex("""\b(\d+(?:\.\d+)?\s*(?:mg|mcg|g|ml|iu|%))\b""", RegexOption.IGNORE_CASE)

    private val BOILERPLATE_WORDS = setOf(
        "keep", "reach", "children", "store", "below", "room", "temperature", "protect",
        "moisture", "light", "batch", "mfg", "exp", "expiry", "mrp", "lot", "ndc",
        "inclusive", "taxes", "price", "manufactured", "marketed", "distributed",
        "pharmaceuticals", "pharma", "labs", "laboratories", "limited", "pvt", "ltd",
        "inc", "llc", "india", "usa", "warning", "warnings", "directions", "dosage",
        "composition", "each", "film", "coated", "uncoated", "tablet", "tablets",
        "capsule", "capsules", "oral", "solution", "suspension", "syrup", "drops",
        "contains", "equivalent", "colour", "color", "schedule", "caution", "prescription",
        "registered", "medical", "practitioner", "retail", "only", "www", "http", "com",
        "cipla", "lupin", "pfizer", "gsk", "novartis", "sanofi", "abbott", "mankind",
        "sun", "dr", "reddy", "alkem", "torrent", "zydus", "intas", "glenmark", "biocon",
        "lic", "road", "dist", "pin", "sector", "plot", "industrial", "estate", "customer",
        "care", "toll", "free", "email", "shake", "well", "swallow", "whole", "chew",
        "usp", "ip", "bp", "reliever", "reducer", "temporarily", "relieves", "minor",
        "aches", "pains", "due", "drug", "facts", "active", "inactive", "ingredients",
        "uses", "purpose", "questions", "comments", "strip", "pack", "blister", "box",
        "sterile", "external", "internal", "ophthalmic", "net", "qty", "quantity"
    )

    private val GARBAGE_LINE_RE = Regex("""^[0-9\s\-./:;,%()+#*]+$""")

    fun createTempScanFile(context: Context): Pair<File, Uri> {
        val dir = File(context.cacheDir, "med_scans").apply { mkdirs() }
        dir.listFiles()?.forEach { runCatching { it.delete() } }
        val file = File(dir, "scan_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return file to uri
    }

    private fun decodePreparedBitmap(context: Context, uri: Uri): Bitmap {
        val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                decoder.isMutableRequired = false
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            } ?: error("Cannot open image stream")
        }

        // Upscale small images so ML Kit reads blister-strip lettering sharply; cap very huge images for speed
        val longest = max(raw.width, raw.height)
        val scale = when {
            longest < 1000 -> 1400f / max(1, longest)
            longest > 2200 -> 1800f / longest
            else -> 1f
        }
        return if (abs(scale - 1f) > 0.08f) {
            Bitmap.createScaledBitmap(
                raw,
                max(1, (raw.width * scale).toInt()),
                max(1, (raw.height * scale).toInt()),
                true
            )
        } else {
            raw
        }
    }

    suspend fun recognizeLabel(
        context: Context,
        imageUri: Uri,
        tempFileToDelete: File? = null
    ): Result<OcrScanResult> {
        return try {
            val prepared = decodePreparedBitmap(context, imageUri)
            val inputImage = InputImage.fromBitmap(prepared, 0)
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val lineInfos = suspendCancellableCoroutine<List<OcrLineInfo>> { cont ->
                recognizer.process(inputImage)
                    .addOnSuccessListener { visionText ->
                        val collected = mutableListOf<OcrLineInfo>()
                        for (block in visionText.textBlocks) {
                            for (line in block.lines) {
                                val h = line.boundingBox?.height() ?: 0
                                val t = line.text.replace(Regex("""\s+"""), " ").trim()
                                if (t.length >= 2) collected += OcrLineInfo(t, h)
                            }
                        }
                        cont.resume(collected)
                        recognizer.close()
                    }
                    .addOnFailureListener { err ->
                        recognizer.close()
                        cont.resumeWithException(err)
                    }
            }
            val parsed = extractMedicineCandidates(lineInfos)
            Result.success(parsed)
        } catch (err: Exception) {
            Result.failure(err)
        } finally {
            tempFileToDelete?.let { runCatching { it.delete() } }
        }
    }

    /** Back-compat helper for plain-text unit tests (assigns uniform height). */
    internal fun extractMedicineCandidate(rawText: String): OcrScanResult {
        val lines = rawText.replace('\r', '\n')
            .lines()
            .map { it.replace(Regex("""\s+"""), " ").trim() }
            .filter { it.length >= 2 }
            .map { OcrLineInfo(it, 20) }
        return extractMedicineCandidates(lines)
    }

    private fun normalizeOcrWord(raw: String): String {
        return raw.lowercase()
            .replace('0', 'o')
            .replace('1', 'l')
            .replace("rn", "m")
            .replace(Regex("""[^a-z]"""), "")
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (abs(a.length - b.length) > 2) return 99
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..b.length) {
                val temp = dp[j]
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[j] = min(min(dp[j] + 1, dp[j - 1] + 1), prev + cost)
                prev = temp
            }
        }
        return dp[b.length]
    }

    private fun findKnownDrug(line: String): String? {
        val lower = line.lowercase()
        // 1. Exact whole-word match
        KNOWN_TERMS.firstOrNull { term ->
            Regex("""\b${Regex.escape(term)}\b""").containsMatchIn(lower)
        }?.let { return it }

        // 2. Fuzzy OCR typo match (distance <= 1 for tokens >= 6 chars, e.g. "lbuprofen", "Paracetamo1")
        val tokens = line.split(Regex("""[\s\-/,()]+""")).filter { it.length >= 6 }
        for (tok in tokens) {
            val norm = normalizeOcrWord(tok)
            if (norm.length < 6) continue
            for (term in KNOWN_TERMS) {
                if (term.contains(' ') || term.length < 6) continue
                if (levenshtein(norm, term) <= 1) return term
            }
        }
        return null
    }

    private fun cleanFallbackLine(raw: String): String? {
        val trimmed = raw.replace(Regex("""[®™*•]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (trimmed.length < 3 || trimmed.length > 38) return null
        if (GARBAGE_LINE_RE.matches(trimmed)) return null
        val words = trimmed.split(" ").filter { it.any(Char::isLetter) }
        if (words.isEmpty()) return null
        val meaningful = words.filter { w ->
            val low = w.lowercase().replace(Regex("""[^a-z]"""), "")
            low.length >= 3 && low !in BOILERPLATE_WORDS
        }
        if (meaningful.isEmpty()) return null
        // Reject lines dominated by boilerplate words (> 60% noise)
        if (meaningful.size.toFloat() / words.size < 0.45f) return null
        return trimmed.take(40)
    }

    internal fun extractMedicineCandidates(lineInfos: List<OcrLineInfo>): OcrScanResult {
        if (lineInfos.isEmpty()) return OcrScanResult("", emptyList(), "")

        val allText = lineInfos.joinToString("\n") { it.text }
        val sortedByFontSize = lineInfos.sortedByDescending { it.heightPx }
        val candidates = mutableListOf<String>()

        // Pass 1: Known medicine matches (prefer largest font height; break ties in favor of generic active salt!)
        val rankedHits = mutableListOf<Triple<String, Int, Boolean>>()
        for (info in sortedByFontSize) {
            val hit = findKnownDrug(info.text) ?: continue
            val strength = STRENGTH_RE.find(info.text)?.groupValues?.get(1)?.replace(Regex("""\s+"""), " ")
                ?: STRENGTH_RE.find(allText)?.groupValues?.get(1)?.replace(Regex("""\s+"""), " ")
            val display = hit.replaceFirstChar { it.uppercaseChar() } +
                (if (!strength.isNullOrBlank()) " $strength" else "")
            val isGeneric = hit in GENERIC_TERM_SET
            rankedHits += Triple(display.take(44), info.heightPx, isGeneric)
        }
        val orderedHits = rankedHits.sortedWith(
            compareByDescending<Triple<String, Int, Boolean>> { it.third && it.second >= (rankedHits.maxOfOrNull { h -> h.second } ?: 0) * 0.7 }
                .thenByDescending { it.second }
                .thenByDescending { it.third }
        )
        for ((display, _, _) in orderedHits) {
            if (candidates.none { it.equals(display, ignoreCase = true) }) {
                candidates += display
            }
        }

        // Pass 2: Prominent non-boilerplate packaging lines ranked by font size (largest first!)
        for (info in sortedByFontSize) {
            if (candidates.size >= 5) break
            val clean = cleanFallbackLine(info.text) ?: continue
            if (candidates.none { it.equals(clean, ignoreCase = true) }) {
                candidates += clean
            }
        }

        val best = candidates.firstOrNull().orEmpty()
        val snippet = sortedByFontSize.take(4).joinToString(" · ") { it.text }.take(150)
        return OcrScanResult(
            detectedLabel = best,
            candidates = candidates.take(4),
            rawSnippet = snippet
        )
    }
}

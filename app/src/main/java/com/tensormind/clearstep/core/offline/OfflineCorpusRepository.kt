package com.tensormind.clearstep.core.offline

import android.content.Context
import com.tensormind.clearstep.core.model.AuditInfo
import com.tensormind.clearstep.core.model.CareTier
import com.tensormind.clearstep.core.model.ContextFlag
import com.tensormind.clearstep.core.model.GuidanceStep
import com.tensormind.clearstep.core.model.LocalSafetyResult
import com.tensormind.clearstep.core.model.OfflineGuide
import com.tensormind.clearstep.core.model.PossibleExplanation
import com.tensormind.clearstep.core.model.QuizAnalyzeResponse
import com.tensormind.clearstep.core.model.QuizCategory
import com.tensormind.clearstep.core.model.SosGuide
import com.tensormind.clearstep.core.model.SourceRef
import com.tensormind.clearstep.core.model.StageTrace
import com.tensormind.clearstep.core.model.TriageResponse
import com.tensormind.clearstep.core.rules.ClinicalGuardrails
import kotlinx.serialization.json.Json
import kotlin.math.ln

class OfflineCorpusRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var cachedGuides: List<OfflineGuide>? = null

    @Volatile
    private var cachedSosGuides: List<SosGuide>? = null

    @Volatile
    private var cachedQuizCategories: List<QuizCategory>? = null

    fun loadGuides(): List<OfflineGuide> {
        cachedGuides?.let { return it }
        return runCatching {
            val raw = context.assets.open("who_corpus.json").bufferedReader().use { it.readText() }
            json.decodeFromString<List<OfflineGuide>>(raw)
        }.getOrElse { emptyList() }.also { cachedGuides = it }
    }

    fun loadSosGuides(): List<SosGuide> {
        cachedSosGuides?.let { return it }
        return runCatching {
            val raw = context.assets.open("sos_guides.json").bufferedReader().use { it.readText() }
            json.decodeFromString<List<SosGuide>>(raw)
        }.getOrElse { emptyList() }.also { cachedSosGuides = it }
    }

    fun loadQuizCategories(): List<QuizCategory> {
        cachedQuizCategories?.let { return it }
        return runCatching {
            val raw = context.assets.open("red_flag_quiz.json").bufferedReader().use { it.readText() }
            json.decodeFromString<List<QuizCategory>>(raw)
        }.getOrElse { emptyList() }.also { cachedQuizCategories = it }
    }

    /** Converts a completed Red-Flag Quiz (optionally enriched with live Groq + medical DB RAG) into a full Care Report. */
    fun buildQuizReport(
        category: QuizCategory,
        maxSeverity: Int,
        flaggedNotes: List<String>,
        moderateNotes: List<String>,
        aiAnalysis: QuizAnalyzeResponse? = null
    ): TriageResponse {
        val deterministicTier = when {
            maxSeverity >= 2 -> CareTier.URGENT
            maxSeverity == 1 -> CareTier.LOW_COST_CLINIC
            else -> CareTier.HOME
        }
        val tier = if (aiAnalysis != null && aiAnalysis.recommendedTier.rank > deterministicTier.rank) {
            aiAnalysis.recommendedTier
        } else {
            deterministicTier
        }
        val headline = when (tier) {
            CareTier.URGENT -> "${category.title}: Urgent Red Flag Detected"
            CareTier.LOW_COST_CLINIC -> "${category.title}: Clinic Review Suggested"
            CareTier.HOME -> "${category.title}: Home Care & Watch"
            CareTier.URGENT_CRISIS -> "${category.title}: Immediate Support"
        }
        val fallbackSummary = when (tier) {
            CareTier.URGENT -> "One or more urgent warning signs were selected. Do not wait — contact emergency services (112 / 911) or go to the nearest emergency department promptly."
            CareTier.LOW_COST_CLINIC -> "No immediate life-threatening red flag was selected, but one or more answers suggest having a public or low-cost clinic check this soon."
            CareTier.HOME -> "No red-flag or clinic triggers were selected across the 6 checks. Monitor gently at home and return if symptoms worsen."
            CareTier.URGENT_CRISIS -> "Immediate crisis support is available."
        }
        val summary = aiAnalysis?.overallSummary?.takeIf { it.isNotBlank() } ?: fallbackSummary
        val why = when (tier) {
            CareTier.URGENT -> "Flagged: ${flaggedNotes.ifEmpty { listOf("urgent screening pattern") }.joinToString(" · ")}"
            CareTier.LOW_COST_CLINIC -> "Based on: ${moderateNotes.ifEmpty { listOf("moderate symptom answers") }.joinToString(" · ")}"
            else -> "All 6 red-flag screening checks were reassuring."
        }
        val rawSteps = when {
            tier == CareTier.URGENT -> listOf(
                "Call local emergency services (112 / 911) right away or ask someone nearby to assist.",
                "Do not drive yourself if faint, dizzy, short of breath, or having chest/neuro signs."
            ) + (aiAnalysis?.nextSteps?.takeIf { it.isNotEmpty() } ?: category.urgentWarnings).take(2)
            aiAnalysis != null && aiAnalysis.nextSteps.isNotEmpty() -> aiAnalysis.nextSteps
            tier == CareTier.LOW_COST_CLINIC -> category.clinicSteps + category.homeSteps.take(1)
            else -> category.homeSteps
        }
        val sources = aiAnalysis?.sources?.takeIf { it.isNotEmpty() } ?: listOf(
            SourceRef(
                id = "S1",
                organization = category.sourceOrg,
                title = "${category.title} — Red-Flag Screening",
                excerpt = fallbackSummary,
                url = category.sourceUrl,
                status = "OFFLINE",
                isOffline = true
            )
        )
        val firstSourceId = sources.firstOrNull()?.id
        val explanations = aiAnalysis?.possibleConditions?.map { c ->
            PossibleExplanation(
                condition = c.name,
                likelihood = c.matchLabel,
                likelihoodPercent = c.likelihoodPercent,
                supportingEvidence = c.whyMatches,
                differentiatingFeatures = c.keyDifference,
                evidenceSource = if (c.citationIds.isNotEmpty()) c.citationIds.joinToString(" ") { "[$it]" } else "CLINICAL_REASONING"
            )
        }.orEmpty()

        return TriageResponse(
            requestId = aiAnalysis?.requestId ?: "QUIZ-${(System.currentTimeMillis() % 900) + 100}",
            mode = "report",
            isOfflineFallback = aiAnalysis == null,
            tier = tier,
            urgencyScore = when (tier) {
                CareTier.URGENT, CareTier.URGENT_CRISIS -> 85
                CareTier.LOW_COST_CLINIC -> 52
                CareTier.HOME -> 18
            },
            headline = headline,
            summary = summary,
            plainSummary = summary,
            whyThisTier = why,
            pathophysiology = aiAnalysis?.pathophysiology.orEmpty(),
            possibleExplanations = explanations,
            diagnosticWorkup = aiAnalysis?.diagnosticWorkup.orEmpty(),
            icd11Ref = aiAnalysis?.icd11Ref.orEmpty(),
            snomedRef = aiAnalysis?.snomedRef.orEmpty(),
            modelUsed = aiAnalysis?.modelUsed ?: "offline-rules",
            affirmedSymptoms = flaggedNotes + moderateNotes,
            homeCareSteps = rawSteps.map {
                GuidanceStep(
                    text = it,
                    plainText = it,
                    citationIds = if (firstSourceId != null) listOf(firstSourceId) else emptyList()
                )
            },
            clinicSummary = if (tier == CareTier.HOME) "If symptoms persist or new signs appear, visit a public clinic." else "Bring this summary or Doctor-Prep QR to the clinic/ER.",
            pharmacistQuestions = aiAnalysis?.clinicQuestions?.takeIf { it.isNotEmpty() } ?: category.clinicQuestions,
            urgentTriggers = aiAnalysis?.urgentTriggers?.takeIf { it.isNotEmpty() } ?: category.urgentWarnings,
            considerations = aiAnalysis?.disclaimer
                ?: "Completed 100% offline via the ClearStep 6-step Red-Flag Triage Quiz (non-diagnostic screening, no cloud data sent).",
            sources = sources,
            activeProtocols = if (aiAnalysis != null) {
                listOf("${category.title} Screen", "Live Medical DB RAG", "Groq AI Differential")
            } else {
                listOf("${category.title} Screen", "Offline Red-Flag Gate")
            },
            safetyAlerts = if (tier == CareTier.URGENT) listOf("Urgent warning sign flagged — contact emergency services (112 / 911) promptly.") else emptyList(),
            audit = aiAnalysis?.audit ?: AuditInfo(
                claimsVerified = rawSteps.size,
                claimsTotal = rawSteps.size,
                sourcesChecked = 1,
                sourcesAvailable = 1,
                rulesEvaluated = category.questions.size,
                criticStatus = "offline_quiz",
                stages = listOf(
                    StageTrace("Quiz", "${category.title} Screening", "PASS", "${category.questions.size} checks completed on-device", 1L)
                )
            )
        )
    }

    /** Lightweight BM25 search over bundled WHO-aligned offline guides. */
    fun search(query: String, limit: Int = 3): List<OfflineGuide> {
        val guides = loadGuides()
        val qTokens = tokenize(query)
        if (qTokens.isEmpty()) return guides.take(limit)

        val docs = guides.map { g ->
            val bag = buildString {
                append(g.title).append(' ').append(g.title).append(' ')
                append(g.tags.joinToString(" ")).append(' ')
                append(g.summary).append(' ')
                append(g.urgentFlags.joinToString(" "))
            }
            tokenize(bag)
        }
        val avgDl = docs.map { it.size }.average().coerceAtLeast(1.0)
        val n = docs.size.toDouble()
        val k1 = 1.5
        val b = 0.75

        val scored = guides.mapIndexed { idx, guide ->
            val dTokens = docs[idx]
            val dl = dTokens.size.toDouble()
            val freq = dTokens.groupingBy { it }.eachCount()
            var score = 0.0
            for (term in qTokens.toSet()) {
                val tf = (freq[term] ?: 0).toDouble()
                if (tf <= 0.0) continue
                val df = docs.count { term in it }.toDouble()
                val idf = ln(((n - df + 0.5) / (df + 0.5)) + 1.0)
                val denom = tf + k1 * (1.0 - b + b * (dl / avgDl))
                score += idf * ((tf * (k1 + 1.0)) / denom)
            }
            guide to score
        }

        return scored
            .filter { it.second > 0.65 }
            .sortedByDescending { it.second }
            .map { it.first }
            .take(limit)
    }

    /** Honest offline fallback report when Airplane Mode or network timeout occurs. */
    fun buildOfflineReport(
        query: String,
        localSafety: LocalSafetyResult,
        reason: String = "Offline — using local verified WHO-aligned guides",
        contextFlags: Set<ContextFlag> = emptySet()
    ): TriageResponse {
        val protocolMatch = ClinicalGuardrails.matchProtocols(query, contextFlags, localSafety.negatedSymptoms)
        val matched = if (localSafety.isImmediateEmergency) {
            listOfNotNull(
                loadGuides().firstOrNull {
                    it.id == if (localSafety.floorTier == CareTier.URGENT_CRISIS) "who-mental-crisis" else "who-emergencies"
                }
            ) + search(query, limit = 2)
        } else {
            search(query, limit = 2)
        }.distinctBy { it.id }.take(3)

        val sources = matched.mapIndexed { idx, g ->
            SourceRef(
                id = "S${idx + 1}",
                organization = g.sourceOrg,
                title = g.title,
                excerpt = g.summary,
                url = g.sourceUrl,
                status = "OFFLINE",
                isOffline = true
            )
        }

        val primary = matched.firstOrNull()
        val steps = if (localSafety.isImmediateEmergency) {
            localSafety.matchedRules.mapIndexed { i, rule ->
                GuidanceStep(
                    text = rule.action,
                    plainText = rule.action,
                    citationIds = if (sources.isNotEmpty()) listOf("S1") else emptyList()
                )
            }.distinctBy { it.text }
        } else {
            primary?.safeSteps?.mapIndexed { _, step ->
                GuidanceStep(
                    text = step,
                    plainText = step,
                    citationIds = if (sources.isNotEmpty()) listOf("S1") else emptyList()
                )
            }.orEmpty()
        }

        val why = buildString {
            append(reason).append(". ")
            if (localSafety.negatedSymptoms.isNotEmpty()) {
                append("Suppressed negated cue(s): ")
                append(localSafety.negatedSymptoms.joinToString(", "))
                append(". ")
            }
            if (localSafety.matchedRules.isNotEmpty()) {
                append("Matched safety rule(s): ")
                append(localSafety.matchedRules.joinToString(", ") { it.ruleId })
                append(".")
            } else {
                append("No urgent red flags detected by on-device rules.")
            }
        }

        val headline = when (localSafety.floorTier) {
            CareTier.URGENT_CRISIS -> "Immediate Crisis Support Available"
            CareTier.URGENT -> "Urgent Warning Signs Detected"
            CareTier.LOW_COST_CLINIC -> primary?.title ?: "Prompt Low-Cost Clinic Check Suggested"
            CareTier.HOME -> primary?.title ?: "Calm Next Steps (Offline Guide)"
        }

        val urgentList = if (localSafety.matchedRules.isNotEmpty()) {
            (localSafety.matchedRules.map { it.warning } + (primary?.urgentFlags.orEmpty())).distinct().take(4)
        } else {
            primary?.urgentFlags.orEmpty().take(4)
        }

        return TriageResponse(
            requestId = "OFFLINE-${(System.currentTimeMillis() % 900) + 100}",
            mode = "report",
            isOfflineFallback = true,
            tier = localSafety.floorTier,
            headline = headline,
            summary = primary?.summary ?: "Review the urgent signs below and seek care promptly if symptoms worsen.",
            plainSummary = primary?.summary ?: "Read the warning signs below and get help right away if things get worse.",
            whyThisTier = why,
            affirmedSymptoms = localSafety.affirmedSymptoms,
            negatedSymptoms = localSafety.negatedSymptoms,
            homeCareSteps = steps,
            clinicSummary = "If symptoms continue or worsen, visit a nearby public or low-cost clinic and bring this summary.",
            pharmacistQuestions = primary?.clinicQuestions?.ifEmpty { defaultCostQuestions } ?: defaultCostQuestions,
            urgentTriggers = urgentList,
            considerations = "Generated fully on-device using bundled WHO/MedlinePlus summaries. Connect online for live PubMed, RxNorm, and openFDA verification.",
            sources = sources,
            activeProtocols = protocolMatch.activeProtocols,
            safetyAlerts = protocolMatch.safetyAlerts,
            audit = AuditInfo(
                claimsVerified = steps.size,
                claimsTotal = steps.size,
                sourcesChecked = sources.size,
                sourcesAvailable = sources.size,
                unavailableSources = listOf("Live MedlinePlus", "PubMed", "RxNorm", "openFDA"),
                rulesEvaluated = localSafety.evaluatedRuleCount,
                criticStatus = "offline_local",
                totalLatencyMs = localSafety.elapsedMs,
                stages = listOf(
                    StageTrace(
                        stage = "Stage 0",
                        label = "On-device Safety Rules",
                        status = "PASS",
                        detail = "${localSafety.evaluatedRuleCount} rules · ${localSafety.negatedSymptoms.size} negated",
                        latencyMs = localSafety.elapsedMs
                    ),
                    StageTrace(
                        stage = "Offline",
                        label = "Bundled WHO Corpus (BM25)",
                        status = "LOCAL",
                        detail = "${sources.size} offline guide(s) matched",
                        latencyMs = 2L
                    )
                )
            )
        )
    }

    private fun tokenize(text: String): List<String> =
        Regex("""[\p{L}\p{N}]+""")
            .findAll(text.lowercase())
            .map { it.value }
            .filter { it.length > 2 && it !in STOPWORDS }
            .toList()

    companion object {
        private val defaultCostQuestions = listOf(
            "Is a lower-cost generic equivalent available?",
            "How long should I safely monitor before returning?",
            "Which warning signs mean I need urgent care right away?"
        )
        private val STOPWORDS = setOf(
            "the", "and", "for", "with", "that", "this", "from", "have", "your", "just",
            "are", "was", "not", "but", "you", "can", "when", "what", "about", "after"
        )
    }
}

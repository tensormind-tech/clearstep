package com.tensormind.clearstep.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class LanguageCode(
    val code: String,
    val nativeLabel: String,
    val shortLabel: String,
    val bcp47: String,
    val isRtl: Boolean = false
) {
    EN("en", "English", "EN", "en-US"),
    ES("es", "Español", "ES", "es-ES"),
    HI("hi", "हिन्दी", "HI", "hi-IN"),
    FR("fr", "Français", "FR", "fr-FR"),
    AR("ar", "العربية", "AR", "ar-SA", isRtl = true),
    SW("sw", "Kiswahili", "SW", "sw-KE");

    companion object {
        fun fromCode(code: String): LanguageCode =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: EN
    }
}

@Serializable
enum class CareTier(val rank: Int) {
    HOME(0),
    LOW_COST_CLINIC(1),
    URGENT(2),
    URGENT_CRISIS(3)
}

@Serializable
enum class ContextFlag(val id: String, val label: String) {
    ADULT("adult", "Adult"),
    CHILD("child", "Child"),
    PREGNANT("pregnant", "Pregnant"),
    TIGHT_BUDGET("tight_budget", "Tight budget"),
    LOW_DATA("low_data", "Low data")
}

@Serializable
data class SafetyRuleMatch(
    val ruleId: String,
    val category: String,
    val minTier: CareTier,
    val warning: String,
    val action: String
)

@Serializable
data class LocalSafetyResult(
    val floorTier: CareTier,
    val matchedRules: List<SafetyRuleMatch>,
    val affirmedSymptoms: List<String>,
    val negatedSymptoms: List<String>,
    val evaluatedRuleCount: Int,
    val elapsedMs: Long,
    val isImmediateEmergency: Boolean
)

@Serializable
data class SourceRef(
    val id: String,
    val organization: String,
    val title: String,
    val excerpt: String,
    val url: String,
    val status: String = "200 OK",
    val isOffline: Boolean = false
)

@Serializable
data class StageTrace(
    val stage: String,
    val label: String,
    val status: String,
    val detail: String,
    val latencyMs: Long
)

@Serializable
data class AuditInfo(
    val claimsVerified: Int = 0,
    val claimsTotal: Int = 0,
    val sourcesChecked: Int = 0,
    val sourcesAvailable: Int = 0,
    val unavailableSources: List<String> = emptyList(),
    val strippedCitations: Int = 0,
    val strippedUrls: Int = 0,
    val rulesEvaluated: Int = 22,
    val criticStatus: String = "passed",
    val totalLatencyMs: Long = 0,
    val stages: List<StageTrace> = emptyList()
)

@Serializable
data class SideEffectBar(
    val term: String,
    val count: Int = 0,
    val pct: Int = 0
)

@Serializable
data class OverviewSource(
    val title: String = "",
    val url: String = "",
    val host: String = ""
)

@Serializable
data class GenericRxItem(
    val queryName: String,
    val genericName: String,
    val rxcui: String? = null,
    val drugClass: String = "",
    val warnings: List<String> = emptyList(),
    val boxedWarning: String? = null,
    val labelVerified: Boolean = false,
    val sourceUrl: String = "https://www.nlm.nih.gov/research/umls/rxnorm/index.html",
    val status: String = "found",
    // Structured visual report fields (RxNorm/openFDA + verified medical reference summaries)
    val plainClass: String = "",
    val whatForChips: List<String> = emptyList(),
    val howItWorks: String = "",
    val effectStarts: String? = null,
    val sideEffectBars: List<SideEffectBar> = emptyList(),
    val commonSideEffects: List<String> = emptyList(),
    val keyWarnings: List<String> = emptyList(),
    val stopWarnings: List<String> = emptyList(),
    val isPlainCurated: Boolean = false,
    val purposeText: String = "",
    val overviewSource: String = "fda_rxnorm_template",
    val overviewSummary: String = "",
    val overviewSources: List<OverviewSource> = emptyList()
)

@Serializable
data class DuplicateIngredientWarning(
    val ingredient: String,
    val rxcui: String,
    val matchedQueries: List<String>,
    val message: String
)

@Serializable
data class MedicineCheckResponse(
    val items: List<GenericRxItem> = emptyList(),
    val duplicates: List<DuplicateIngredientWarning> = emptyList(),
    val pharmacistQuestions: List<String> = emptyList(),
    val sources: List<SourceRef> = emptyList(),
    val unavailableSources: List<String> = emptyList(),
    val attribution: String = "Source: RxNorm (NLM) & openFDA public domain drug labels."
)

@Serializable
data class RegionInfo(
    val countryCode: String = "GLOBAL",
    val countryName: String = "Global",
    val emergencyNumber: String = "112",
    val emergencyLabel: String = "Emergency Services",
    val altEmergencyNumber: String = "911",
    val altEmergencyLabel: String = "Alternative Emergency Line",
    val crisisNumber: String = "",
    val crisisLabel: String = "Confidential Crisis Directory: findahelpline.com"
)

@Serializable
data class UserProfile(
    val age: Int? = null,
    val gender: String = "",
    val countryCode: String = "",
    val countryName: String = "",
    val emergencyNumber: String = "112",
    val emergencyLabel: String = "Emergency Services",
    val altEmergencyNumber: String = "911",
    val altEmergencyLabel: String = "Alternative Emergency Line",
    val crisisNumber: String = "",
    val crisisLabel: String = "Confidential Crisis Directory: findahelpline.com",
    val countryAutoDetected: Boolean = false,
    val completed: Boolean = false
)

@Serializable
data class UrgentExplainRequest(
    val query: String,
    val category: String = "urgent",
    val isCrisis: Boolean = false,
    val countryCode: String? = null,
    val language: String = "en"
)

@Serializable
data class UrgentExplainResponse(
    val ok: Boolean = true,
    val headline: String = "",
    val explanation: String = "",
    val whyNoReport: String = "",
    val region: RegionInfo? = null
)

@Serializable
data class TriageRequest(
    val query: String,
    val language: String = "en",
    val contextFlags: List<String> = emptyList(),
    val plainReading: Boolean = false,
    val followupAnswers: Map<String, String> = emptyMap(),
    val skipFollowups: Boolean = false,
    val age: Int? = null,
    val gender: String? = null,
    val countryCode: String? = null,
    val countryName: String? = null
)

@Serializable
data class FollowupQuestion(
    val id: String,
    val question: String,
    val options: List<String>
)

@Serializable
data class GuidanceStep(
    val text: String,
    val plainText: String = text,
    val citationIds: List<String> = emptyList()
)

@Serializable
data class PossibleExplanation(
    val condition: String = "",
    val likelihood: String = "Possible", // "Likely" | "Possible" | "Less likely"
    val likelihoodPercent: Int? = null,
    val supportingEvidence: String = "",
    val differentiatingFeatures: String = "",
    val evidenceSource: String = "CLINICAL_REASONING"
)

@Serializable
data class TriageResponse(
    val requestId: String = "LOCAL",
    val mode: String = "report", // "followup" | "report" | "refused" | "abstained"
    val isOfflineFallback: Boolean = false,
    val tier: CareTier = CareTier.LOW_COST_CLINIC,
    val urgencyScore: Int = 0,
    val headline: String = "",
    val summary: String = "",
    val plainSummary: String = "",
    val whyThisTier: String = "",
    val subjective: String = "",
    val pathophysiology: String = "",
    val possibleExplanations: List<PossibleExplanation> = emptyList(),
    val diagnosticWorkup: List<String> = emptyList(),
    val prognosisTimeline: String = "",
    val icd11Ref: String = "",
    val snomedRef: String = "",
    val modelUsed: String = "",
    val affirmedSymptoms: List<String> = emptyList(),
    val negatedSymptoms: List<String> = emptyList(),
    val followups: List<FollowupQuestion> = emptyList(),
    val homeCareSteps: List<GuidanceStep> = emptyList(),
    val clinicSummary: String = "",
    val pharmacistQuestions: List<String> = emptyList(),
    val urgentTriggers: List<String> = emptyList(),
    val considerations: String = "",
    val sources: List<SourceRef> = emptyList(),
    val genericRx: List<GenericRxItem> = emptyList(),
    val serpapiMeta: SerpApiMeta? = null,
    val activeProtocols: List<String> = emptyList(),
    val safetyAlerts: List<String> = emptyList(),
    val audit: AuditInfo = AuditInfo(),
    val disclaimer: String = "Educational health-access guidance only — not a medical diagnosis or prescription."
)

@Serializable
data class OfflineGuide(
    val id: String,
    val category: String,
    val title: String,
    val subtitle: String,
    val tags: List<String>,
    val summary: String,
    val urgentFlags: List<String>,
    val safeSteps: List<String>,
    val clinicQuestions: List<String>,
    val sourceOrg: String,
    val sourceUrl: String,
    val lastVerifiedDate: String,
    val licenseNote: String
)

@Serializable
data class SosGuide(
    val id: String,
    val title: String,
    val severity: String, // "Critical" | "Moderate" | "Standard"
    val subtitle: String,
    val steps: List<String>,
    val dos: List<String>,
    val donts: List<String>,
    val aftercare: String,
    val sourceOrg: String,
    val sourceUrl: String
)

@Serializable
data class QuizOption(
    val label: String,
    val severity: Int, // 0 = home, 1 = clinic, 2 = urgent red flag
    val redFlagNote: String = ""
)

@Serializable
data class QuizQuestion(
    val text: String,
    val options: List<QuizOption>
)

@Serializable
data class QuizCategory(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: String,
    val accentHex: String,
    val sosId: String,
    val sourceOrg: String,
    val sourceUrl: String,
    val homeSteps: List<String>,
    val clinicSteps: List<String>,
    val clinicQuestions: List<String>,
    val urgentWarnings: List<String>,
    val questions: List<QuizQuestion>
)

@Serializable
data class QuizAnswerItem(
    val question: String,
    val selectedOption: String,
    val severity: Int,
    val redFlagNote: String = ""
)

@Serializable
data class QuizAnalyzeRequest(
    val categoryId: String,
    val categoryTitle: String,
    val sourceOrg: String = "WHO / MedlinePlus",
    val answers: List<QuizAnswerItem>,
    val maxSeverity: Int = 0,
    val language: String = "en",
    val age: Int? = null,
    val gender: String? = null,
    val countryCode: String? = null,
    val countryName: String? = null
)

@Serializable
data class QuizConditionMatch(
    val name: String = "",
    val likelihoodPercent: Int = 0,
    val matchLabel: String = "Possible",
    val severity: String = "LOW_COST_CLINIC",
    val whyMatches: String = "",
    val keyDifference: String = "",
    val citationIds: List<String> = emptyList()
)

@Serializable
data class QuizAnalyzeResponse(
    val requestId: String = "LOCAL",
    val categoryId: String = "",
    val recommendedTier: CareTier = CareTier.LOW_COST_CLINIC,
    val overallSummary: String = "",
    val pathophysiology: String = "",
    val possibleConditions: List<QuizConditionMatch> = emptyList(),
    val diagnosticWorkup: List<String> = emptyList(),
    val nextSteps: List<String> = emptyList(),
    val clinicQuestions: List<String> = emptyList(),
    val urgentTriggers: List<String> = emptyList(),
    val sources: List<SourceRef> = emptyList(),
    val serpapiMeta: SerpApiMeta? = null,
    val modelUsed: String = "",
    val icd11Ref: String = "",
    val snomedRef: String = "",
    val audit: AuditInfo = AuditInfo(),
    val disclaimer: String = "Relative educational match percentages based on your quiz answers and public medical registries — NOT a clinical diagnosis or confirmed probability."
)

@Serializable
data class TelemetryPingRequest(
    val section: String,
    val durationMs: Long
)

@Serializable
data class FollowupChatRequest(
    val question: String,
    val reportHeadline: String = "",
    val reportSummary: String = "",
    val reportTier: String = "LOW_COST_CLINIC",
    val sourceTitles: List<String> = emptyList(),
    val language: String = "en",
    val age: Int? = null,
    val gender: String? = null,
    val countryName: String? = null
)

@Serializable
data class FollowupChatResponse(
    val ok: Boolean = true,
    val refused: Boolean = false,
    val answer: String = ""
)

data class ChatTurn(
    val isUser: Boolean,
    val text: String
)

@Serializable
data class SerpApiMeta(
    val configured: Boolean = false,
    val allowed: Boolean = true,
    val reason: String = "ok",
    val usedLive: Boolean = false,
    val cacheHit: Boolean = false,
    val monthKey: String = "",
    val monthUsed: Int = 0,
    val monthLimit: Int = 30,
    val burstUsed: Int = 0,
    val burstLimit: Int = 5,
    val cooldownUntilMs: Long? = null,
    val retryAfterSec: Int = 0
)

@Serializable
data class NearbyPlace(
    val name: String = "",
    val type: String = "Clinic",
    val address: String = "",
    val rating: Double? = null,
    val reviews: Int? = null,
    val openState: String = "",
    val phone: String = "",
    val website: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val directionsUrl: String = "",
    val thumbnailUrl: String = "",
    val photos: List<String> = emptyList()
)

@Serializable
data class NearbyCareRequest(
    val query: String? = null,
    val area: String? = null
)

@Serializable
data class NearbyCareResponse(
    val ok: Boolean = false,
    val error: String = "",
    val reason: String = "",
    val retryAfterSec: Int = 0,
    val places: List<NearbyPlace> = emptyList(),
    val locationLabel: String = "",
    val cacheHit: Boolean = false,
    val serpapiMeta: SerpApiMeta? = null
)

@Serializable
data class VisualGuideImage(
    val title: String = "",
    val thumbnailUrl: String = "",
    val sourceHost: String = "",
    val sourceUrl: String = ""
)

@Serializable
data class VisualGuidesRequest(
    val topic: String
)

@Serializable
data class VisualGuidesResponse(
    val ok: Boolean = false,
    val error: String = "",
    val reason: String = "",
    val retryAfterSec: Int = 0,
    val images: List<VisualGuideImage> = emptyList(),
    val cacheHit: Boolean = false,
    val serpapiMeta: SerpApiMeta? = null,
    val attribution: String = "Educational reference diagrams — NOT a diagnosis."
)

@Serializable
data class AppStatusResponse(
    val ok: Boolean = true,
    val mode: String = "active", // "active" | "maintenance" | "temporarily_down" | "error_404"
    val title: String = "",
    val message: String = "",
    val eta: String = "",
    val allowOfflineGuides: Boolean = true,
    val checkedAt: String = ""
) {
    val isBlocking: Boolean
        get() = mode == "maintenance" || mode == "temporarily_down" || mode == "error_404"
}

package com.tensormind.clearstep.ui

import android.app.Application
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tensormind.clearstep.core.history.HistoryEntry
import com.tensormind.clearstep.core.history.LocalStorageRepository
import com.tensormind.clearstep.core.model.AppStatusResponse
import com.tensormind.clearstep.core.model.ChatTurn
import com.tensormind.clearstep.core.model.ContextFlag
import com.tensormind.clearstep.core.model.FollowupChatRequest
import com.tensormind.clearstep.core.model.FollowupQuestion
import com.tensormind.clearstep.core.model.LanguageCode
import com.tensormind.clearstep.core.model.MedicineCheckResponse
import com.tensormind.clearstep.core.model.NearbyCareRequest
import com.tensormind.clearstep.core.model.NearbyPlace
import com.tensormind.clearstep.core.model.OfflineGuide
import com.tensormind.clearstep.core.model.QuizAnalyzeRequest
import com.tensormind.clearstep.core.model.QuizAnalyzeResponse
import com.tensormind.clearstep.core.model.QuizAnswerItem
import com.tensormind.clearstep.core.model.QuizCategory
import com.tensormind.clearstep.core.model.QuizOption
import com.tensormind.clearstep.core.model.RegionDirectory
import com.tensormind.clearstep.core.model.SerpApiMeta
import com.tensormind.clearstep.core.model.SosGuide
import com.tensormind.clearstep.core.model.TriageRequest
import com.tensormind.clearstep.core.model.TriageResponse
import com.tensormind.clearstep.core.model.UrgentExplainRequest
import com.tensormind.clearstep.core.model.UserProfile
import com.tensormind.clearstep.core.model.VisualGuideImage
import com.tensormind.clearstep.core.model.VisualGuidesRequest
import com.tensormind.clearstep.core.network.ClearStepApiClient
import com.tensormind.clearstep.core.offline.OfflineCorpusRepository
import com.tensormind.clearstep.core.offline.SosImageCache
import com.tensormind.clearstep.core.rules.ClinicalGuardrails
import com.tensormind.clearstep.core.rules.InputGuardAction
import com.tensormind.clearstep.core.rules.SafetyRulesEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppScreen {
    SPLASH, CONSENT, LEGAL, ENTRY, HOME, CHECKING, REPORT, MEDICINES, OFFLINE, HISTORY, QUIZ, BLOCKED, URGENT_LOCK
}

enum class MedFlowStep { SCAN, CONFIRM, REPORT, SAFETY }

data class ClearStepUiState(
    val screen: AppScreen = AppScreen.SPLASH,
    val termsAccepted: Boolean = false,
    val legalInitialTab: Int = 0,
    val legalReturnScreen: AppScreen = AppScreen.CONSENT,
    val language: LanguageCode = LanguageCode.EN,
    val userProfile: UserProfile = UserProfile(),
    val regionDetecting: Boolean = false,
    val queryText: String = "",
    val selectedContext: Set<ContextFlag> = emptySet(),
    val plainReading: Boolean = false,
    // Off-topic / irrelevant input block with 10s cooldown & 30s triage rate limit
    val blockedReason: String = "",
    val blockedUntilMs: Long = 0L,
    val triageCooldownUntilMs: Long = 0L,
    // Serious / dangerous health safety pause with Groq explanation & 60s cooldown
    val urgentLockHeadline: String = "",
    val urgentLockExplanation: String = "",
    val urgentLockWhyNoReport: String = "",
    val urgentLockAiExplained: Boolean = false,
    val urgentLockLoading: Boolean = false,
    val urgentLockIsCrisis: Boolean = false,
    val urgentLockUntilMs: Long = 0L,
    val privacyShieldOn: Boolean = true,
    val saveHistoryEnabled: Boolean = true,
    val historyEntries: List<HistoryEntry> = emptyList(),
    val isOnline: Boolean = true,
    // Checking screen progress state
    val checkingStepIndex: Int = 0,
    val checkingProgress: Float = 0.25f,
    val checkingSafetySummary: String = "Running 22 on-device safety checks…",
    val checkingFollowups: List<FollowupQuestion> = emptyList(),
    val followupAnswers: Map<String, String> = emptyMap(),
    // Active report (in-memory RAM only; optional local History copy on-device)
    val activeReport: TriageResponse? = null,
    val reportReturnScreen: AppScreen = AppScreen.HOME,
    val followupTurns: List<ChatTurn> = emptyList(),
    val followupLoading: Boolean = false,
    // Medicines Label Scanner & 4-Step Visual Report (Zero-LLM, single medicine flow)
    val medStep: MedFlowStep = MedFlowStep.SCAN,
    val medScanning: Boolean = false,
    val medDetectedText: String = "",
    val medOcrCandidates: List<String> = emptyList(),
    val medDetectedSnippet: String = "",
    val medScanError: String? = null,
    val medPreviewBitmap: android.graphics.Bitmap? = null,
    val medLoading: Boolean = false,
    val medError: String? = null,
    val medItem: com.tensormind.clearstep.core.model.GenericRxItem? = null,
    // Offline guides, SOS first-aid & Red-Flag Quiz
    val offlineGuides: List<OfflineGuide> = emptyList(),
    val sosGuides: List<SosGuide> = emptyList(),
    val quizCategories: List<QuizCategory> = emptyList(),
    val quizAnalysisLoading: Boolean = false,
    val quizAnalysis: QuizAnalyzeResponse? = null,
    val quizAnalysisError: String? = null,
    // SerpApi extras (Nearby Care + Educational Visual Diagrams + quota status)
    val nearbyPlaces: List<NearbyPlace> = emptyList(),
    val nearbyLoading: Boolean = false,
    val nearbyError: String? = null,
    val nearbyLocationLabel: String = "",
    val visualImages: List<VisualGuideImage> = emptyList(),
    val visualLoading: Boolean = false,
    val visualError: String? = null,
    val serpapiMeta: SerpApiMeta? = null,
    // Remote Config app status overlay (active | maintenance | temporarily_down | error_404)
    val appStatus: AppStatusResponse? = null,
    val appStatusChecking: Boolean = false,
    val statusOfflineBypass: Boolean = false,
    val offlineTab: Int = 0, // 0 = SOS First-Aid, 1 = Health Guides
    val offlineSearch: String = "",
    val sosSeverityFilter: String = "All",
    val selectedSosGuide: SosGuide? = null,
    // Toast / feedback
    val snackMessage: String? = null
)

class ClearStepViewModel(application: Application) : AndroidViewModel(application) {

    private val offlineRepo = OfflineCorpusRepository(application)
    val sosImageCache = SosImageCache(application)
    private val localStore = LocalStorageRepository(application)
    private val apiClient = ClearStepApiClient()
    private var quizAnalysisJob: Job? = null

    private val initialSos = offlineRepo.loadSosGuides()
    private val initialQuiz = offlineRepo.loadQuizCategories()

    private val _state = MutableStateFlow(
        ClearStepUiState(
            screen = AppScreen.SPLASH,
            termsAccepted = localStore.hasAcceptedTerms(),
            userProfile = localStore.loadUserProfile(),
            saveHistoryEnabled = localStore.isSaveHistoryEnabled(),
            historyEntries = localStore.loadHistory(),
            offlineGuides = offlineRepo.loadGuides(),
            sosGuides = initialSos,
            quizCategories = initialQuiz,
            triageCooldownUntilMs = localStore.getTriageCooldownUntilMs(),
            isOnline = checkNetwork(application)
        )
    )
    val state: StateFlow<ClearStepUiState> = _state.asStateFlow()

    fun finishSplash() {
        _state.update { s ->
            s.copy(screen = if (s.termsAccepted) AppScreen.ENTRY else AppScreen.CONSENT)
        }
        checkAppStatus(forceRefresh = false)
        if (_state.value.userProfile.countryCode.isBlank()) {
            detectRegionFromIp()
        }
    }

    fun checkAppStatus(forceRefresh: Boolean = false) {
        if (_state.value.appStatusChecking) return
        if (!checkNetwork(getApplication()) || !apiClient.isConfigured) {
            if (forceRefresh) {
                showMessage("You're offline — connect to re-check service status.")
            }
            return
        }
        _state.update { it.copy(appStatusChecking = true) }
        viewModelScope.launch {
            apiClient.fetchAppStatus(forceRefresh)
                .onSuccess { status ->
                    _state.update { s ->
                        s.copy(
                            appStatus = status,
                            appStatusChecking = false,
                            statusOfflineBypass = if (!status.isBlocking) false else s.statusOfflineBypass
                        )
                    }
                    if (forceRefresh && status.isBlocking) {
                        showMessage("Still ${status.title.ifBlank { "unavailable" }} — please check again shortly.")
                    }
                }
                .onFailure {
                    _state.update { it.copy(appStatusChecking = false) }
                    if (forceRefresh) showMessage("Could not reach status server right now.")
                }
        }
    }

    fun openOfflineFromStatus() {
        _state.update {
            it.copy(
                statusOfflineBypass = true,
                offlineTab = 0,
                selectedSosGuide = null,
                screen = AppScreen.OFFLINE
            )
        }
    }

    fun returnToStatusOverlayIfBlocking() {
        _state.update { it.copy(statusOfflineBypass = false) }
    }

    fun acceptTermsAndContinue() {
        localStore.setTermsAccepted(true)
        _state.update { it.copy(termsAccepted = true, screen = AppScreen.ENTRY) }
        if (_state.value.userProfile.countryCode.isBlank()) {
            detectRegionFromIp()
        }
    }

    /** Auto-detects user country from Cloudflare edge IP metadata (zero 3rd-party API, IP never stored). */
    fun detectRegionFromIp(force: Boolean = false) {
        if (_state.value.regionDetecting) return
        if (!force && _state.value.userProfile.countryCode.isNotBlank()) return

        _state.update { it.copy(regionDetecting = true) }
        viewModelScope.launch {
            val online = checkNetwork(getApplication())
            if (online && apiClient.isConfigured) {
                apiClient.detectRegion()
                    .onSuccess { reg ->
                        val known = RegionDirectory.findByCode(reg.countryCode)
                        val updated = _state.value.userProfile.copy(
                            countryCode = reg.countryCode,
                            countryName = known?.name ?: reg.countryName,
                            emergencyNumber = reg.emergencyNumber.ifBlank { known?.emergencyNumber ?: "112" },
                            emergencyLabel = reg.emergencyLabel.ifBlank { known?.emergencyLabel ?: "Emergency Services" },
                            altEmergencyNumber = reg.altEmergencyNumber.ifBlank { known?.altEmergencyNumber ?: "911" },
                            altEmergencyLabel = reg.altEmergencyLabel.ifBlank { known?.altEmergencyLabel ?: "Alternative Emergency Line" },
                            crisisNumber = reg.crisisNumber.ifBlank { known?.crisisNumber.orEmpty() },
                            crisisLabel = reg.crisisLabel.ifBlank { known?.crisisLabel ?: "Confidential Crisis Directory: findahelpline.com" },
                            countryAutoDetected = true
                        )
                        localStore.saveUserProfile(updated)
                        _state.update { it.copy(userProfile = updated, regionDetecting = false) }
                        return@launch
                    }
            }
            // Offline / unreachable fallback: device region without claiming IP detection
            val fallback = RegionDirectory.fallbackFromLocale()
            val updated = _state.value.userProfile.copy(
                countryCode = fallback.code,
                countryName = fallback.name,
                emergencyNumber = fallback.emergencyNumber,
                emergencyLabel = fallback.emergencyLabel,
                altEmergencyNumber = fallback.altEmergencyNumber,
                altEmergencyLabel = fallback.altEmergencyLabel,
                crisisNumber = fallback.crisisNumber,
                crisisLabel = fallback.crisisLabel,
                countryAutoDetected = false
            )
            localStore.saveUserProfile(updated)
            _state.update { it.copy(userProfile = updated, regionDetecting = false) }
        }
    }

    fun updateUserCountry(
        code: String,
        name: String,
        emergencyNumber: String,
        altEmergencyNumber: String,
        emergencyLabel: String = "Emergency Services",
        altEmergencyLabel: String = "Alternative Emergency Line",
        crisisNumber: String = "",
        crisisLabel: String = "Confidential Crisis Directory: findahelpline.com"
    ) {
        val updated = _state.value.userProfile.copy(
            countryCode = code,
            countryName = name,
            emergencyNumber = emergencyNumber,
            emergencyLabel = emergencyLabel,
            altEmergencyNumber = altEmergencyNumber,
            altEmergencyLabel = altEmergencyLabel,
            crisisNumber = crisisNumber,
            crisisLabel = crisisLabel,
            countryAutoDetected = false
        )
        localStore.saveUserProfile(updated)
        _state.update { it.copy(userProfile = updated) }
    }

    fun saveOnboardingProfile(age: Int?, gender: String) {
        val cur = _state.value.userProfile
        val updated = cur.copy(
            age = age?.takeIf { it in 1..120 },
            gender = gender.trim(),
            completed = true
        )
        localStore.saveUserProfile(updated)
        _state.update { it.copy(userProfile = updated, screen = AppScreen.HOME) }
    }

    fun skipOnboardingProfile() {
        val cur = _state.value.userProfile
        val updated = cur.copy(completed = true)
        localStore.saveUserProfile(updated)
        _state.update { it.copy(userProfile = updated, screen = AppScreen.HOME) }
    }

    fun openLegal(tab: Int = 0, returnTo: AppScreen = _state.value.screen) {
        _state.update {
            it.copy(
                legalInitialTab = tab,
                legalReturnScreen = if (returnTo == AppScreen.LEGAL) AppScreen.HOME else returnTo,
                screen = AppScreen.LEGAL
            )
        }
    }

    fun closeLegal() {
        _state.update { it.copy(screen = it.legalReturnScreen) }
    }

    fun toggleSaveHistory(enabled: Boolean) {
        localStore.setSaveHistoryEnabled(enabled)
        _state.update { it.copy(saveHistoryEnabled = enabled) }
    }

    fun openHistoryEntry(entry: HistoryEntry) {
        _state.update {
            it.copy(
                queryText = entry.query,
                activeReport = entry.report,
                followupTurns = emptyList(),
                followupLoading = false,
                reportReturnScreen = AppScreen.HISTORY,
                screen = AppScreen.REPORT
            )
        }
    }

    fun deleteHistoryEntry(id: String) {
        val next = localStore.deleteEntry(id)
        _state.update { it.copy(historyEntries = next, snackMessage = "Deleted from local history.") }
    }

    fun clearAllHistory() {
        val next = localStore.clearHistory()
        _state.update { it.copy(historyEntries = next, snackMessage = "All local history cleared.") }
    }

    private fun recordHistoryIfEnabled(query: String, report: TriageResponse) {
        val updated = localStore.saveEntry(query, report)
        _state.update { it.copy(historyEntries = updated) }
    }

    fun reportSectionDwell(section: AppScreen, durationMs: Long) {
        if (durationMs < 1000L || !apiClient.isConfigured) return
        if (!checkNetwork(getApplication())) return
        viewModelScope.launch {
            apiClient.sendTelemetryPing(section.name, durationMs)
        }
    }

    fun refreshConnectivity() {
        _state.update { it.copy(isOnline = checkNetwork(getApplication())) }
    }

    fun navigate(screen: AppScreen) {
        refreshConnectivity()
        _state.update { it.copy(screen = screen) }
    }

    /** Clears the symptom composer after finishing/leaving a report so Home starts fresh. */
    fun leaveReport() {
        refreshConnectivity()
        _state.update { s ->
            s.copy(
                screen = s.reportReturnScreen,
                queryText = "",
                checkingFollowups = emptyList(),
                followupAnswers = emptyMap(),
                nearbyPlaces = emptyList(),
                nearbyError = null,
                nearbyLocationLabel = "",
                visualImages = emptyList(),
                visualError = null
            )
        }
    }

    fun setLanguage(lang: LanguageCode) {
        _state.update { it.copy(language = lang) }
    }

    fun updateQuery(text: String) {
        _state.update { it.copy(queryText = text.take(1200)) }
    }

    fun toggleContext(flag: ContextFlag) {
        _state.update { s ->
            val next = s.selectedContext.toMutableSet()
            if (flag == ContextFlag.ADULT && flag !in next) {
                next.remove(ContextFlag.CHILD)
                next.add(ContextFlag.ADULT)
            } else if (flag == ContextFlag.CHILD && flag !in next) {
                next.remove(ContextFlag.ADULT)
                next.add(ContextFlag.CHILD)
            } else if (flag in next) {
                next.remove(flag)
            } else {
                next.add(flag)
            }
            s.copy(selectedContext = next)
        }
    }

    fun setPlainReading(enabled: Boolean) {
        _state.update { it.copy(plainReading = enabled) }
    }

    fun togglePrivacyShield() {
        _state.update { s ->
            val next = !s.privacyShieldOn
            s.copy(
                privacyShieldOn = next,
                snackMessage = if (next) "Screen Privacy Shield ON" else "Screen Privacy Shield OFF (demo capture)"
            )
        }
    }

    fun clearSnack() {
        _state.update { it.copy(snackMessage = null) }
    }

    fun showMessage(msg: String) {
        _state.update { it.copy(snackMessage = msg) }
    }

    /** Start Stage 0 on-device safety gate -> optional Worker pipeline -> Care Report. */
    fun triggerInputBlock(reason: String) {
        _state.update {
            it.copy(
                queryText = "",
                checkingFollowups = emptyList(),
                followupAnswers = emptyMap(),
                blockedReason = reason,
                blockedUntilMs = System.currentTimeMillis() + 10_000L,
                screen = AppScreen.BLOCKED
            )
        }
    }

    fun dismissBlockScreen() {
        if (System.currentTimeMillis() < _state.value.blockedUntilMs) return
        _state.update { it.copy(screen = AppScreen.HOME, blockedReason = "", blockedUntilMs = 0L) }
    }

    /**
     * Opens the 60-second safety pause page IMMEDIATELY when dangerous/life-threatening input is
     * detected (zero AI delay), then fetches a calm Groq explanation in the background.
     * Never places a call, never saves the prompt to History, and never triggers any external action.
     */
    fun triggerUrgentSafetyLock(
        rawQuery: String,
        category: String,
        isCrisis: Boolean,
        fallbackWarning: String
    ) {
        val initialHeadline = if (isCrisis) {
            "Human Support Matters Right Now"
        } else {
            "We can't safely generate a report for this"
        }
        val initialExplanation = fallbackWarning.ifBlank {
            if (isCrisis) {
                "Because this involves personal safety, ClearStep has paused automated reports so you can review confidential human support options near you."
            } else {
                "What you described may involve a serious or time-sensitive health concern where an automated report cannot safely replace live medical evaluation."
            }
        }
        val initialWhy = if (isCrisis) {
            "Automated text cannot safely replace compassionate support from trained crisis professionals."
        } else {
            "Automated tools cannot examine you, monitor vitals, or safely rule out emergencies."
        }

        _state.update {
            it.copy(
                queryText = "",
                checkingFollowups = emptyList(),
                followupAnswers = emptyMap(),
                urgentLockHeadline = initialHeadline,
                urgentLockExplanation = initialExplanation,
                urgentLockWhyNoReport = initialWhy,
                urgentLockAiExplained = false,
                urgentLockLoading = checkNetwork(getApplication()) && apiClient.isConfigured,
                urgentLockIsCrisis = isCrisis,
                urgentLockUntilMs = System.currentTimeMillis() + 60_000L,
                screen = AppScreen.URGENT_LOCK
            )
        }

        val snapshot = _state.value
        if (checkNetwork(getApplication()) && apiClient.isConfigured) {
            viewModelScope.launch {
                val req = UrgentExplainRequest(
                    query = rawQuery.take(800),
                    category = category,
                    isCrisis = isCrisis,
                    countryCode = snapshot.userProfile.countryCode.takeIf { it.isNotBlank() },
                    language = snapshot.language.code
                )
                apiClient.explainUrgentSafety(req)
                    .onSuccess { res ->
                        val updatedProfile = res.region?.let { reg ->
                            val cur = _state.value.userProfile
                            if (cur.countryCode.isBlank()) {
                                val next = cur.copy(
                                    countryCode = reg.countryCode,
                                    countryName = reg.countryName,
                                    emergencyNumber = reg.emergencyNumber,
                                    emergencyLabel = reg.emergencyLabel,
                                    altEmergencyNumber = reg.altEmergencyNumber,
                                    altEmergencyLabel = reg.altEmergencyLabel,
                                    crisisNumber = reg.crisisNumber,
                                    crisisLabel = reg.crisisLabel,
                                    countryAutoDetected = true
                                )
                                localStore.saveUserProfile(next)
                                next
                            } else cur
                        } ?: _state.value.userProfile

                        _state.update { s ->
                            s.copy(
                                userProfile = updatedProfile,
                                urgentLockHeadline = res.headline.ifBlank { s.urgentLockHeadline },
                                urgentLockExplanation = res.explanation.ifBlank { s.urgentLockExplanation },
                                urgentLockWhyNoReport = res.whyNoReport.ifBlank { s.urgentLockWhyNoReport },
                                urgentLockAiExplained = res.explanation.isNotBlank(),
                                urgentLockLoading = false
                            )
                        }
                    }
                    .onFailure {
                        _state.update { it.copy(urgentLockLoading = false) }
                    }
            }
        }
    }

    fun dismissUrgentLock() {
        if (System.currentTimeMillis() < _state.value.urgentLockUntilMs) return
        _state.update {
            it.copy(
                screen = AppScreen.HOME,
                queryText = "",
                urgentLockLoading = false,
                urgentLockUntilMs = 0L
            )
        }
    }

    fun startCheck(skipFollowups: Boolean = false, overrideQuery: String? = null) {
        val currentQuery = (overrideQuery ?: _state.value.queryText).trim()
        if (currentQuery.isEmpty()) {
            showMessage("Describe your symptom or question first.")
            return
        }
        refreshConnectivity()
        val snapshot = _state.value

        // Pre-Stage deterministic input guardrail (prompt injection, off-topic/war/coding, exact-dose abstention)
        val guard = ClinicalGuardrails.checkInput(currentQuery)
        if (guard.action == InputGuardAction.REFUSE_SCOPE) {
            triggerInputBlock(guard.reason)
            return
        }
        if (guard.action == InputGuardAction.ABSTAIN_UNSAFE) {
            val guardedReport = TriageResponse(
                requestId = "GUARD-${(System.currentTimeMillis() % 900) + 100}",
                mode = "abstained",
                isOfflineFallback = true,
                tier = com.tensormind.clearstep.core.model.CareTier.LOW_COST_CLINIC,
                headline = "Licensed Clinician Required",
                summary = guard.reason,
                plainSummary = guard.reason,
                whyThisTier = "On-device deterministic safety guardrail (${guard.action.name}).",
                homeCareSteps = listOf(
                    com.tensormind.clearstep.core.model.GuidanceStep(
                        text = "Discuss personalized diagnoses, exact dosages, or stopping prescribed medicines with a licensed doctor or pharmacist.",
                        plainText = "Ask a doctor or pharmacist before changing any medicine or dose."
                    )
                ),
                clinicSummary = "A public clinic or licensed pharmacist can safely review personalized dosing and prescriptions.",
                pharmacistQuestions = listOf("What safe dose and duration fits my age and health history?"),
                urgentTriggers = listOf("Seek urgent care immediately for chest pressure, breathing trouble, severe bleeding, or confusion."),
                considerations = "Safety guardrail prevented unsupported medical diagnosis or dosing.",
                activeProtocols = listOf(if (guard.action == InputGuardAction.REFUSE_SCOPE) "Scope Gate" else "Conservative Abstention"),
                safetyAlerts = listOf(guard.reason)
            )
            _state.update {
                it.copy(
                    queryText = currentQuery,
                    activeReport = guardedReport,
                    reportReturnScreen = AppScreen.HOME,
                    screen = AppScreen.REPORT
                )
            }
            return
        }

        val freshFollowups = if (skipFollowups) snapshot.followupAnswers else emptyMap()
        val profile = snapshot.userProfile
        val effectiveContext = buildSet {
            addAll(snapshot.selectedContext)
            if (profile.age != null && profile.age < 18) add(ContextFlag.CHILD)
            if (profile.age != null && profile.age >= 18 && ContextFlag.CHILD !in this) add(ContextFlag.ADULT)
        }
        val preSafety = SafetyRulesEngine.evaluate(currentQuery, effectiveContext)
        // Enforce 30s cooldown on fresh non-emergency checks (emergencies & follow-up answers ALWAYS bypass!)
        if (!skipFollowups && !preSafety.isImmediateEmergency) {
            val remainingMs = localStore.getTriageCooldownUntilMs() - System.currentTimeMillis()
            if (remainingMs > 0L) {
                val secs = ((remainingMs + 999L) / 1000L).toInt()
                _state.update { it.copy(triageCooldownUntilMs = localStore.getTriageCooldownUntilMs()) }
                showMessage("Please wait ${secs}s before starting another check. Urgent symptoms bypass instantly.")
                return
            }
        }
        _state.update {
            it.copy(
                queryText = currentQuery,
                screen = AppScreen.CHECKING,
                checkingStepIndex = 0,
                checkingProgress = 0.25f,
                checkingFollowups = emptyList(),
                followupAnswers = freshFollowups,
                followupTurns = emptyList(),
                followupLoading = false,
                checkingSafetySummary = "Stage 0 · Running ${SafetyRulesEngine.ruleCount} on-device safety checks…"
            )
        }

        viewModelScope.launch {
            // Stage 0 runs immediately on-device (works even in Airplane Mode!)
            val localSafety = SafetyRulesEngine.evaluate(currentQuery, effectiveContext)

            if (localSafety.isImmediateEmergency) {
                val top = localSafety.matchedRules.firstOrNull()
                triggerUrgentSafetyLock(
                    rawQuery = currentQuery,
                    category = top?.category ?: "urgent",
                    isCrisis = localSafety.floorTier == com.tensormind.clearstep.core.model.CareTier.URGENT_CRISIS,
                    fallbackWarning = top?.warning.orEmpty()
                )
                return@launch
            }

            delay(320)
            val s0Summary = if (localSafety.negatedSymptoms.isNotEmpty()) {
                "No urgent flags (${localSafety.negatedSymptoms.joinToString(", ")} suppressed)"
            } else {
                "No urgent red flags detected"
            }
            _state.update {
                it.copy(
                    checkingStepIndex = 1,
                    checkingProgress = 0.56f,
                    checkingSafetySummary = s0Summary
                )
            }

            // Call Cloudflare Worker if online and configured; otherwise transparent offline report
            val online = checkNetwork(getApplication())
            if (online && apiClient.isConfigured) {
                val req = TriageRequest(
                    query = currentQuery,
                    language = snapshot.language.code,
                    contextFlags = effectiveContext.map { it.id },
                    plainReading = snapshot.plainReading,
                    followupAnswers = freshFollowups,
                    skipFollowups = skipFollowups,
                    age = profile.age,
                    gender = profile.gender.takeIf { it.isNotBlank() },
                    countryCode = profile.countryCode.takeIf { it.isNotBlank() },
                    countryName = profile.countryName.takeIf { it.isNotBlank() }
                )
                val result = apiClient.runTriage(req)
                result.onSuccess { resp ->
                    if (resp.mode == "refused") {
                        triggerInputBlock(
                            resp.summary.ifBlank {
                                "Irrelevant topic blocked. ClearStep only accepts genuine health, symptom, and medicine questions."
                            }
                        )
                        return@launch
                    }
                    if (resp.mode == "urgent_blocked" ||
                        resp.tier == com.tensormind.clearstep.core.model.CareTier.URGENT ||
                        resp.tier == com.tensormind.clearstep.core.model.CareTier.URGENT_CRISIS ||
                        resp.urgencyScore >= 75
                    ) {
                        triggerUrgentSafetyLock(
                            rawQuery = currentQuery,
                            category = if (resp.tier == com.tensormind.clearstep.core.model.CareTier.URGENT_CRISIS) "crisis" else "urgent",
                            isCrisis = resp.tier == com.tensormind.clearstep.core.model.CareTier.URGENT_CRISIS,
                            fallbackWarning = resp.summary
                        )
                        return@launch
                    }
                    if (resp.mode == "followup" && resp.followups.isNotEmpty() && !skipFollowups) {
                        _state.update {
                            it.copy(
                                checkingStepIndex = 2,
                                checkingProgress = 0.65f,
                                checkingFollowups = resp.followups
                            )
                        }
                        return@launch
                    }
                    recordHistoryIfEnabled(currentQuery, resp)
                    val cooldownUntil = if (resp.tier.rank < com.tensormind.clearstep.core.model.CareTier.URGENT.rank) {
                        localStore.startTriageCooldown(30_000L)
                    } else {
                        localStore.getTriageCooldownUntilMs()
                    }
                    _state.update {
                        it.copy(
                            checkingStepIndex = 3,
                            checkingProgress = 1f,
                            activeReport = resp,
                            serpapiMeta = resp.serpapiMeta ?: it.serpapiMeta,
                            triageCooldownUntilMs = cooldownUntil,
                            reportReturnScreen = AppScreen.HOME,
                            nearbyPlaces = emptyList(),
                            nearbyError = null,
                            visualImages = emptyList(),
                            visualError = null,
                            screen = AppScreen.REPORT
                        )
                    }
                    return@launch
                }.onFailure { err ->
                    // Never fabricate a misleading offline medical report when online; show a calm human message
                    val msg = err.message.orEmpty()
                    val friendly = when {
                        msg.contains("429") -> "Please wait a moment before starting another check."
                        msg.contains("timeout", ignoreCase = true) || msg.contains("SocketTimeout", ignoreCase = true) ->
                            "Connection timed out — please try again in a moment."
                        msg.contains("Unable to resolve", ignoreCase = true) || msg.contains("UnknownHost", ignoreCase = true) ->
                            "Internet connection looks unstable. Offline guides and SOS are still available."
                        else ->
                            "Live AI is temporarily busy. Please tap again to retry, or open Offline Guides."
                    }
                    _state.update {
                        it.copy(
                            screen = AppScreen.HOME,
                            checkingFollowups = emptyList(),
                            snackMessage = friendly
                        )
                    }
                    return@launch
                }
            }

            // Offline / pre-deploy local WHO-aligned fallback
            delay(460)
            _state.update { it.copy(checkingStepIndex = 2, checkingProgress = 0.84f) }
            delay(400)
            val offlineReport = offlineRepo.buildOfflineReport(
                query = currentQuery,
                localSafety = localSafety,
                reason = if (!online) {
                    "Airplane Mode / offline — using bundled WHO & MedlinePlus summaries"
                } else {
                    "Preview mode (Worker URL not deployed yet) — using verified local WHO corpus"
                },
                contextFlags = effectiveContext
            )
            recordHistoryIfEnabled(currentQuery, offlineReport)
            _state.update {
                it.copy(
                    checkingStepIndex = 3,
                    checkingProgress = 1f,
                    activeReport = offlineReport,
                    reportReturnScreen = AppScreen.HOME,
                    screen = AppScreen.REPORT
                )
            }
        }
    }

    fun answerFollowup(questionId: String, option: String) {
        _state.update { s ->
            s.copy(followupAnswers = s.followupAnswers + (questionId to option))
        }
    }

    fun submitFollowups() {
        startCheck(skipFollowups = true)
    }

    /** Grounded follow-up Q&A inside ReportScreen (runs via Cloudflare Worker + off-topic 10s block). */
    fun sendReportFollowup(rawQuestion: String) {
        val question = rawQuestion.trim()
        val report = _state.value.activeReport ?: return
        if (question.isEmpty() || _state.value.followupLoading) return

        val guard = ClinicalGuardrails.checkInput(question)
        if (guard.action == InputGuardAction.REFUSE_SCOPE) {
            triggerInputBlock(guard.reason)
            return
        }
        val followSafety = SafetyRulesEngine.evaluate(question, _state.value.selectedContext)
        if (followSafety.isImmediateEmergency) {
            val top = followSafety.matchedRules.firstOrNull()
            triggerUrgentSafetyLock(
                rawQuery = question,
                category = top?.category ?: "urgent",
                isCrisis = followSafety.floorTier == com.tensormind.clearstep.core.model.CareTier.URGENT_CRISIS,
                fallbackWarning = top?.warning.orEmpty()
            )
            return
        }
        if (guard.action == InputGuardAction.ABSTAIN_UNSAFE) {
            _state.update { s ->
                s.copy(
                    followupTurns = s.followupTurns +
                        ChatTurn(isUser = true, text = question) +
                        ChatTurn(isUser = false, text = guard.reason)
                )
            }
            return
        }

        _state.update { s ->
            s.copy(
                followupTurns = s.followupTurns + ChatTurn(isUser = true, text = question),
                followupLoading = true
            )
        }

        viewModelScope.launch {
            val profile = _state.value.userProfile
            val req = FollowupChatRequest(
                question = question,
                reportHeadline = report.headline,
                reportSummary = report.summary.take(550),
                reportTier = report.tier.name,
                sourceTitles = report.sources.map { "${it.id}: ${it.organization} — ${it.title}".take(120) },
                language = _state.value.language.code,
                age = profile.age,
                gender = profile.gender.takeIf { it.isNotBlank() },
                countryName = profile.countryName.takeIf { it.isNotBlank() }
            )
            apiClient.askFollowup(req)
                .onSuccess { res ->
                    if (res.refused) {
                        _state.update { it.copy(followupLoading = false) }
                        triggerInputBlock(res.answer)
                        return@onSuccess
                    }
                    _state.update { s ->
                        s.copy(
                            followupLoading = false,
                            followupTurns = s.followupTurns + ChatTurn(isUser = false, text = res.answer)
                        )
                    }
                }
                .onFailure {
                    val offlineReply = "Unable to reach live AI right now. Based on this report, keep watching for: ${report.urgentTriggers.take(2).joinToString("; ").ifBlank { "worsening pain, fever, or breathing trouble" }}."
                    _state.update { s ->
                        s.copy(
                            followupLoading = false,
                            followupTurns = s.followupTurns + ChatTurn(isUser = false, text = offlineReply)
                        )
                    }
                }
        }
    }

    fun openDemoUrgentCheck() {
        _state.update { it.copy(screen = AppScreen.QUIZ) }
    }

    fun openSosById(sosId: String) {
        val match = if (sosId.isBlank()) null else _state.value.sosGuides.firstOrNull { it.id == sosId }
        _state.update {
            it.copy(
                screen = AppScreen.OFFLINE,
                offlineTab = 0,
                offlineSearch = "",
                selectedSosGuide = match
            )
        }
    }

    fun clearQuizAnalysis() {
        quizAnalysisJob?.cancel()
        quizAnalysisJob = null
        _state.update {
            it.copy(
                quizAnalysisLoading = false,
                quizAnalysis = null,
                quizAnalysisError = null,
                nearbyPlaces = emptyList(),
                nearbyError = null,
                nearbyLocationLabel = "",
                visualImages = emptyList(),
                visualError = null
            )
        }
    }

    fun findNearbyCare(query: String, area: String) {
        if (_state.value.nearbyLoading) return
        val cleanArea = area.trim()
        if (cleanArea.length < 2) {
            _state.update { it.copy(nearbyError = "Please enter your city first to see the top-rated clinics and photos.") }
            return
        }
        refreshConnectivity()
        if (!_state.value.isOnline) {
            _state.update { it.copy(nearbyError = "Connect to the internet to search top-rated clinics and Google Maps photos.") }
            return
        }
        _state.update { it.copy(nearbyLoading = true, nearbyError = null) }
        viewModelScope.launch {
            apiClient.findNearbyCare(
                NearbyCareRequest(
                    query = query.ifBlank { "clinic hospital" }.take(60),
                    area = cleanArea
                )
            ).onSuccess { res ->
                _state.update {
                    it.copy(
                        nearbyLoading = false,
                        nearbyPlaces = if (res.ok) res.places else emptyList(),
                        nearbyLocationLabel = res.locationLabel,
                        nearbyError = if (res.ok) {
                            if (res.places.isEmpty()) "No matching clinics found for that area. Try adding your city name." else null
                        } else {
                            res.error.ifBlank { "Live nearby search limit reached." }
                        },
                        serpapiMeta = res.serpapiMeta ?: it.serpapiMeta
                    )
                }
            }.onFailure { err ->
                val raw = err.message.orEmpty()
                val friendly = when {
                    raw.contains("400") -> "Please enter your city name to load top-rated clinics and photos."
                    raw.contains("timeout", ignoreCase = true) -> "Search timed out — please retry in a moment."
                    else -> "Could not load nearby clinics right now. Please check your connection and retry."
                }
                _state.update {
                    it.copy(
                        nearbyLoading = false,
                        nearbyError = friendly
                    )
                }
            }
        }
    }

    fun loadVisualGuides(topic: String) {
        val cleanTopic = topic.trim().take(64)
        if (_state.value.visualLoading || cleanTopic.isBlank()) return
        refreshConnectivity()
        if (!_state.value.isOnline) {
            _state.update { it.copy(visualError = "Connect to the internet to load educational reference diagrams.") }
            return
        }
        _state.update { it.copy(visualLoading = true, visualError = null) }
        viewModelScope.launch {
            apiClient.fetchVisualGuides(VisualGuidesRequest(topic = cleanTopic))
                .onSuccess { res ->
                    _state.update {
                        it.copy(
                            visualLoading = false,
                            visualImages = if (res.ok) res.images else emptyList(),
                            visualError = if (res.ok) {
                                if (res.images.isEmpty()) "No vetted educational diagrams found for this topic." else null
                            } else {
                                res.error.ifBlank { "Visual search limit reached." }
                            },
                            serpapiMeta = res.serpapiMeta ?: it.serpapiMeta
                        )
                    }
                }.onFailure { err ->
                    val raw = err.message.orEmpty()
                    val friendly = when {
                        raw.contains("timeout", ignoreCase = true) -> "Loading timed out — please retry in a moment."
                        else -> "Could not load reference diagrams right now. Please retry shortly."
                    }
                    _state.update {
                        it.copy(
                            visualLoading = false,
                            visualError = friendly
                        )
                    }
                }
        }
    }

    /** Sends completed quiz answers to Worker /api/quiz-analyze for live medical DB RAG + Groq AI differential match %. */
    fun analyzeQuizAnswers(
        category: QuizCategory,
        answers: Map<Int, QuizOption>
    ) {
        quizAnalysisJob?.cancel()
        refreshConnectivity()
        val orderedItems = answers.entries
            .sortedBy { it.key }
            .mapNotNull { (idx, opt) ->
                val q = category.questions.getOrNull(idx) ?: return@mapNotNull null
                QuizAnswerItem(
                    question = q.text,
                    selectedOption = opt.label,
                    severity = opt.severity,
                    redFlagNote = opt.redFlagNote
                )
            }
        if (orderedItems.isEmpty()) return

        val online = checkNetwork(getApplication())
        if (!online || !apiClient.isConfigured) {
            _state.update {
                it.copy(
                    quizAnalysisLoading = false,
                    quizAnalysis = null,
                    quizAnalysisError = if (!online) {
                        "Offline — connect to internet for live Groq AI + MedlinePlus/PubMed differential matching."
                    } else {
                        "Live Worker endpoint not configured."
                    }
                )
            }
            return
        }

        _state.update {
            it.copy(
                quizAnalysisLoading = true,
                quizAnalysis = null,
                quizAnalysisError = null
            )
        }

        val snapshot = _state.value
        val maxSev = orderedItems.maxOfOrNull { it.severity } ?: 0
        val req = QuizAnalyzeRequest(
            categoryId = category.id,
            categoryTitle = category.title,
            sourceOrg = category.sourceOrg,
            answers = orderedItems,
            maxSeverity = maxSev,
            language = snapshot.language.code,
            age = snapshot.userProfile.age,
            gender = snapshot.userProfile.gender.takeIf { it.isNotBlank() },
            countryCode = snapshot.userProfile.countryCode.takeIf { it.isNotBlank() },
            countryName = snapshot.userProfile.countryName.takeIf { it.isNotBlank() }
        )

        quizAnalysisJob = viewModelScope.launch {
            apiClient.analyzeQuiz(req)
                .onSuccess { res ->
                    _state.update {
                        it.copy(
                            quizAnalysisLoading = false,
                            quizAnalysis = res,
                            serpapiMeta = res.serpapiMeta ?: it.serpapiMeta,
                            quizAnalysisError = null
                        )
                    }
                }
                .onFailure { err ->
                    val raw = err.message.orEmpty()
                    val friendly = when {
                        raw.contains("timeout", ignoreCase = true) -> "Live analysis timed out — your offline safety guidance is still shown below."
                        else -> "Live AI is briefly busy — your offline safety guidance is still shown below."
                    }
                    _state.update {
                        it.copy(
                            quizAnalysisLoading = false,
                            quizAnalysis = null,
                            quizAnalysisError = friendly
                        )
                    }
                }
        }
    }

    fun openQuizResultReport(
        category: QuizCategory,
        maxSeverity: Int,
        flaggedNotes: List<String>,
        moderateNotes: List<String>
    ) {
        val aiRes = _state.value.quizAnalysis?.takeIf { it.categoryId == category.id }
        val report = offlineRepo.buildQuizReport(category, maxSeverity, flaggedNotes, moderateNotes, aiRes)
        val summaryQuery = "${category.title} — 6-step red-flag check"
        recordHistoryIfEnabled(summaryQuery, report)
        _state.update {
            it.copy(
                queryText = summaryQuery,
                activeReport = report,
                reportReturnScreen = AppScreen.QUIZ,
                screen = AppScreen.REPORT
            )
        }
    }

    fun setOfflineTab(tab: Int) {
        _state.update { it.copy(offlineTab = tab) }
    }

    // ---------- Medicines 4-Step Label Scanner & Visual Report ----------
    fun startMedScan() {
        _state.update { it.copy(medScanning = true, medScanError = null, medError = null) }
    }

    fun openMedManualEntry() {
        _state.update {
            it.copy(
                medStep = MedFlowStep.CONFIRM,
                medDetectedText = "",
                medOcrCandidates = emptyList(),
                medDetectedSnippet = "",
                medPreviewBitmap = null,
                medScanError = null,
                medError = null
            )
        }
    }

    fun onMedScanSuccess(detected: String, candidates: List<String>, snippet: String, preview: android.graphics.Bitmap?) {
        _state.update {
            it.copy(
                medScanning = false,
                medStep = MedFlowStep.CONFIRM,
                medDetectedText = detected,
                medOcrCandidates = candidates,
                medDetectedSnippet = snippet,
                medPreviewBitmap = preview,
                medScanError = if (detected.isBlank()) "Could not read a medicine name clearly — pick a hint or type it below." else null
            )
        }
    }

    fun onMedScanError(message: String) {
        _state.update { it.copy(medScanning = false, medScanError = message) }
    }

    fun updateMedDetectedText(text: String) {
        _state.update { it.copy(medDetectedText = text) }
    }

    fun setMedStep(step: MedFlowStep) {
        _state.update {
            it.copy(
                medStep = step,
                medPreviewBitmap = if (step == MedFlowStep.SCAN) null else it.medPreviewBitmap,
                medError = if (step == MedFlowStep.SCAN) null else it.medError,
                medScanError = if (step == MedFlowStep.SCAN) null else it.medScanError
            )
        }
    }

    fun medBackPressed(): Boolean {
        return when (_state.value.medStep) {
            MedFlowStep.SAFETY -> {
                setMedStep(MedFlowStep.REPORT)
                true
            }
            MedFlowStep.REPORT -> {
                setMedStep(MedFlowStep.SCAN)
                true
            }
            MedFlowStep.CONFIRM -> {
                setMedStep(MedFlowStep.SCAN)
                true
            }
            MedFlowStep.SCAN -> false
        }
    }

    fun confirmMedAndLookup() {
        val name = _state.value.medDetectedText.trim().take(50)
        if (name.isEmpty()) {
            _state.update { it.copy(medScanError = "Enter the printed medicine name from the box or strip.") }
            return
        }
        refreshConnectivity()
        _state.update {
            it.copy(
                medStep = MedFlowStep.REPORT,
                medLoading = true,
                medError = null,
                medScanError = null,
                medItem = null
            )
        }

        viewModelScope.launch {
            if (_state.value.isOnline && apiClient.isConfigured) {
                apiClient.checkMedicines(listOf(name))
                    .onSuccess { res ->
                        val item = res.items.firstOrNull() ?: buildOfflineSingleMed(name)
                        _state.update { it.copy(medLoading = false, medItem = item) }
                    }
                    .onFailure {
                        _state.update {
                            it.copy(
                                medLoading = false,
                                medError = "Live FDA/RxNorm lookup unavailable — showing offline reference.",
                                medItem = buildOfflineSingleMed(name)
                            )
                        }
                    }
            } else {
                delay(240)
                _state.update {
                    it.copy(
                        medLoading = false,
                        medError = if (!_state.value.isOnline) "Offline — connect for live openFDA adverse-event reports." else null,
                        medItem = buildOfflineSingleMed(name)
                    )
                }
            }
        }
    }

    private fun buildOfflineSingleMed(name: String): com.tensormind.clearstep.core.model.GenericRxItem {
        val l = name.lowercase()
        return when {
            l.contains("advil") || l.contains("motrin") || l.contains("ibuprofen") || l.contains("brufen") || l.contains("combiflam") ->
                com.tensormind.clearstep.core.model.GenericRxItem(
                    queryName = name, genericName = "Ibuprofen", rxcui = "5640",
                    drugClass = "Pain & Fever Reliever · NSAID",
                    plainClass = "Pain & Fever Reliever",
                    whatForChips = listOf("Headache", "Body Pain", "Fever"),
                    howItWorks = "Blocks body signals that cause pain, swelling, and fever.",
                    effectStarts = "Usually 30–60 min · Lasts ~6 hrs",
                    keyWarnings = listOf(
                        "Take with food or water",
                        "Avoid with alcohol",
                        "No duplicate: Advil / Motrin"
                    ),
                    stopWarnings = listOf(
                        "Severe stomach pain",
                        "Swelling, rash, or trouble breathing"
                    ),
                    isPlainCurated = true,
                    labelVerified = true
                )
            l.contains("tylenol") || l.contains("acetaminophen") || l.contains("paracetamol") || l.contains("dolo") || l.contains("crocin") || l.contains("calpol") ->
                com.tensormind.clearstep.core.model.GenericRxItem(
                    queryName = name, genericName = "Acetaminophen", rxcui = "161",
                    drugClass = "Pain & Fever Reliever (Analgesic)",
                    plainClass = "Pain & Fever Reliever",
                    whatForChips = listOf("Fever", "Headache", "Mild Pain"),
                    howItWorks = "Lowers fever and eases pain signals in the brain — gentle on the stomach.",
                    effectStarts = "Usually 30–60 min · Lasts ~4–6 hrs",
                    keyWarnings = listOf(
                        "Check cold/flu boxes for hidden acetaminophen",
                        "Avoid alcohol — liver injury risk",
                        "Never exceed the daily limit on the box"
                    ),
                    stopWarnings = listOf(
                        "Yellow skin/eyes or dark urine",
                        "Severe stomach pain or fever > 3 days"
                    ),
                    isPlainCurated = true,
                    labelVerified = true
                )
            l.contains("prilosec") || l.contains("omeprazole") || l.contains("omez") ->
                com.tensormind.clearstep.core.model.GenericRxItem(
                    queryName = name, genericName = "Omeprazole", rxcui = "7646",
                    drugClass = "Acid Reducer (PPI)",
                    plainClass = "Acid Reducer",
                    whatForChips = listOf("Heartburn", "Acid Reflux", "Stomach Acid"),
                    howItWorks = "Turns down acid-producing pumps in the stomach lining.",
                    effectStarts = "Takes 1–4 days for full effect · Lasts ~24 hrs",
                    keyWarnings = listOf(
                        "Usually taken before a meal; swallow whole",
                        "Not for sudden chest pain"
                    ),
                    stopWarnings = listOf(
                        "Trouble swallowing or black stools",
                        "Unexplained weight loss or persistent vomiting"
                    ),
                    isPlainCurated = true,
                    labelVerified = true
                )
            l.contains("cetirizine") || l.contains("zyrtec") || l.contains("cetzine") ->
                com.tensormind.clearstep.core.model.GenericRxItem(
                    queryName = name, genericName = "Cetirizine", rxcui = "20610",
                    drugClass = "Allergy Reliever",
                    plainClass = "Allergy Reliever",
                    whatForChips = listOf("Sneezing", "Itchy Eyes", "Hives"),
                    howItWorks = "Blocks histamine — the chemical behind sneezing, itching, and runny nose.",
                    effectStarts = "Usually 30–60 min · Lasts ~24 hrs",
                    keyWarnings = listOf(
                        "May cause mild drowsiness",
                        "Avoid mixing with alcohol"
                    ),
                    stopWarnings = listOf(
                        "Swollen lips/tongue or trouble breathing",
                        "Severe dizziness or fast heartbeat"
                    ),
                    isPlainCurated = true,
                    labelVerified = true
                )
            else -> com.tensormind.clearstep.core.model.GenericRxItem(
                queryName = name, genericName = name, rxcui = null,
                drugClass = "Official Label Lookup",
                plainClass = "Official Label Lookup",
                howItWorks = "Connect to the internet to fetch verified RxNorm & openFDA details for this label.",
                keyWarnings = listOf("Always read the dosing & warnings printed on the box"),
                stopWarnings = listOf("Rash, swelling, or trouble breathing"),
                labelVerified = false,
                status = "offline"
            )
        }
    }

    // ---------- Offline Guides ----------
    fun updateOfflineSearch(text: String) {
        _state.update { it.copy(offlineSearch = text) }
    }

    fun setSosSeverityFilter(severity: String) {
        _state.update { it.copy(sosSeverityFilter = severity) }
    }

    fun selectSosGuide(guide: SosGuide?) {
        _state.update { it.copy(selectedSosGuide = guide) }
    }

    /** Instant Zero-Trace Memory Wipe for Quick Exit (keeps terms flag; history stays local & clearable in History). */
    fun wipeAllStateForQuickExit() {
        quizAnalysisJob?.cancel()
        quizAnalysisJob = null
        _state.value = ClearStepUiState(
            screen = AppScreen.ENTRY,
            termsAccepted = localStore.hasAcceptedTerms(),
            userProfile = localStore.loadUserProfile(),
            saveHistoryEnabled = localStore.isSaveHistoryEnabled(),
            historyEntries = localStore.loadHistory(),
            offlineGuides = offlineRepo.loadGuides(),
            sosGuides = initialSos,
            quizCategories = initialQuiz,
            triageCooldownUntilMs = localStore.getTriageCooldownUntilMs()
        )
    }

    private fun checkNetwork(app: Application): Boolean {
        val cm = app.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}

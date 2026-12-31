package com.tensormind.clearstep

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.print.PrintAttributes
import android.print.PrintManager
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.view.WindowManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.rememberCoroutineScope
import com.tensormind.clearstep.core.util.MedicineOcrHelper
import java.io.File
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import com.tensormind.clearstep.core.i18n.ClearStepStrings
import com.tensormind.clearstep.core.model.TriageResponse
import com.tensormind.clearstep.ui.AppScreen
import com.tensormind.clearstep.ui.ClearStepViewModel
import com.tensormind.clearstep.ui.screens.AppStatusScreen
import com.tensormind.clearstep.ui.screens.CheckingScreen
import com.tensormind.clearstep.ui.screens.ConsentGateScreen
import com.tensormind.clearstep.ui.screens.EntryScreen
import com.tensormind.clearstep.ui.screens.HistoryScreen
import com.tensormind.clearstep.ui.screens.HomeScreen
import com.tensormind.clearstep.ui.screens.InputBlockedScreen
import com.tensormind.clearstep.ui.screens.LegalScreen
import com.tensormind.clearstep.ui.screens.MedicinesScreen
import com.tensormind.clearstep.ui.screens.OfflineGuidesScreen
import com.tensormind.clearstep.ui.screens.RedFlagQuizScreen
import com.tensormind.clearstep.ui.screens.ReportScreen
import com.tensormind.clearstep.ui.screens.SplashScreen
import com.tensormind.clearstep.ui.screens.UrgentSafetyLockScreen
import com.tensormind.clearstep.ui.theme.ClearStepColors
import com.tensormind.clearstep.ui.theme.ClearStepTheme
import java.util.Locale

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {

    private val vm: ClearStepViewModel by viewModels()
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        tts = TextToSpeech(this, this)

        setContent {
            val state by vm.state.collectAsStateWithLifecycle()
            val strings = remember(state.language) { ClearStepStrings.get(state.language) }
            val layoutDir = if (state.language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
            val snackbarHostState = remember { SnackbarHostState() }
            val lifecycleOwner = LocalLifecycleOwner.current
            var trackedScreen by remember { mutableStateOf(state.screen) }
            var screenEnteredAtMs by remember { mutableStateOf(SystemClock.elapsedRealtime()) }

            // Silently record section dwell time on transitions (zero UI, zero Firebase SDK in APK)
            LaunchedEffect(state.screen) {
                val now = SystemClock.elapsedRealtime()
                val prev = trackedScreen
                if (prev != state.screen) {
                    vm.reportSectionDwell(prev, now - screenEnteredAtMs)
                    trackedScreen = state.screen
                    screenEnteredAtMs = now
                }
            }

            var isForeground by remember { mutableStateOf(true) }

            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_STOP -> {
                            isForeground = false
                            val now = SystemClock.elapsedRealtime()
                            vm.reportSectionDwell(trackedScreen, now - screenEnteredAtMs)
                            screenEnteredAtMs = now
                        }
                        Lifecycle.Event.ON_START -> {
                            isForeground = true
                            screenEnteredAtMs = SystemClock.elapsedRealtime()
                            vm.checkAppStatus(forceRefresh = false)
                        }
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            // Live Remote Config check every 4s while app is in foreground (stops when backgrounded)
            LaunchedEffect(isForeground) {
                while (isForeground && isActive) {
                    delay(4_000L)
                    if (isForeground) vm.checkAppStatus(forceRefresh = false)
                }
            }

            // Enforce FLAG_SECURE whenever privacy shield is ON
            LaunchedEffect(state.privacyShieldOn) {
                if (state.privacyShieldOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            LaunchedEffect(state.snackMessage) {
                state.snackMessage?.let {
                    snackbarHostState.showSnackbar(it)
                    vm.clearSnack()
                }
            }

            // Native Android Speech-to-Text launcher (zero paid voice API needed)
            val speechLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { result ->
                val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                val spoken = matches?.firstOrNull()
                if (!spoken.isNullOrBlank()) {
                    val existing = state.queryText.trim()
                    vm.updateQuery(if (existing.isEmpty()) spoken else "$existing $spoken")
                }
            }

            val launchSpeech: () -> Unit = {
                runCatching {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, state.language.bcp47)
                        putExtra(RecognizerIntent.EXTRA_PROMPT, strings.tapToSpeak)
                    }
                    speechLauncher.launch(intent)
                }.onFailure {
                    vm.showMessage("Voice input unavailable on this device.")
                }
            }

            val micPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted) launchSpeech() else vm.showMessage("Microphone permission declined — you can type privately.")
            }

            val onVoiceClick: () -> Unit = {
                val granted = ContextCompat.checkSelfPermission(
                    this@MainActivity,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) launchSpeech() else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }

            val onQuickExit: () -> Unit = {
                stopSpeech()
                vm.wipeAllStateForQuickExit()
                finishAndRemoveTask()
            }

            val onOpenUrl: (String) -> Unit = { rawUrl ->
                if (rawUrl.startsWith("https://")) {
                    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(rawUrl))) }
                }
            }

            val onDialNumber: (String) -> Unit = { number ->
                runCatching { startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number"))) }
            }

            val onShareText: (String) -> Unit = { text ->
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                }
                runCatching { startActivity(Intent.createChooser(sendIntent, "Share Doctor-Prep Summary")) }
            }

            ClearStepTheme {
                CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
                    Scaffold(
                        containerColor = ClearStepColors.Canvas,
                        snackbarHost = { SnackbarHost(snackbarHostState) }
                    ) { _ ->
                        Box(modifier = Modifier.fillMaxSize()) {
                            val remoteStatus = state.appStatus
                            if (remoteStatus != null &&
                                remoteStatus.isBlocking &&
                                !(state.statusOfflineBypass && state.screen == AppScreen.OFFLINE)
                            ) {
                                AppStatusScreen(
                                    status = remoteStatus,
                                    checking = state.appStatusChecking,
                                    emergencyNumber = state.userProfile.emergencyNumber.ifBlank { "112" },
                                    altEmergencyNumber = state.userProfile.altEmergencyNumber.ifBlank { "911" },
                                    countryLabel = state.userProfile.countryName.ifBlank { "Local" },
                                    onRetry = { vm.checkAppStatus(forceRefresh = true) },
                                    onOpenOfflineGuides = vm::openOfflineFromStatus,
                                    onDialNumber = onDialNumber
                                )
                            } else when (state.screen) {
                                AppScreen.SPLASH -> SplashScreen(
                                    onFinished = vm::finishSplash
                                )

                                AppScreen.CONSENT -> ConsentGateScreen(
                                    onOpenTerms = { vm.openLegal(0, AppScreen.CONSENT) },
                                    onOpenPrivacy = { vm.openLegal(1, AppScreen.CONSENT) },
                                    onAgreeAndContinue = vm::acceptTermsAndContinue
                                )

                                AppScreen.LEGAL -> LegalScreen(
                                    initialTab = state.legalInitialTab,
                                    quickExitLabel = strings.quickExit,
                                    onBack = vm::closeLegal,
                                    onQuickExit = onQuickExit
                                )

                                AppScreen.ENTRY -> EntryScreen(
                                    strings = strings,
                                    selectedLang = state.language,
                                    userProfile = state.userProfile,
                                    regionDetecting = state.regionDetecting,
                                    onSelectLanguage = vm::setLanguage,
                                    onDetectRegion = { vm.detectRegionFromIp(force = true) },
                                    onSelectCountry = { country ->
                                        vm.updateUserCountry(
                                            code = country.code,
                                            name = country.name,
                                            emergencyNumber = country.emergencyNumber,
                                            altEmergencyNumber = country.altEmergencyNumber,
                                            emergencyLabel = country.emergencyLabel,
                                            altEmergencyLabel = country.altEmergencyLabel,
                                            crisisNumber = country.crisisNumber,
                                            crisisLabel = country.crisisLabel
                                        )
                                    },
                                    onOpenLegal = { tab -> vm.openLegal(tab, AppScreen.ENTRY) },
                                    onSaveProfileAndEnter = { age, gender ->
                                        vm.saveOnboardingProfile(age, gender)
                                    },
                                    onSkipProfileAndEnter = vm::skipOnboardingProfile,
                                    onEnterExistingProfile = { vm.navigate(AppScreen.HOME) }
                                )

                                AppScreen.HOME -> HomeScreen(
                                    state = state,
                                    strings = strings,
                                    onQueryChange = vm::updateQuery,
                                    onPlainChange = vm::setPlainReading,
                                    onSelectLanguage = vm::setLanguage,
                                    onVoiceClick = onVoiceClick,
                                    onUrgentClick = vm::openDemoUrgentCheck,
                                    onOpenHistory = { vm.navigate(AppScreen.HISTORY) },
                                    onOpenMedicines = { vm.navigate(AppScreen.MEDICINES) },
                                    onOpenOffline = { vm.navigate(AppScreen.OFFLINE) },
                                    onOpenQrOrSample = {
                                        if (state.activeReport != null) {
                                            vm.navigate(AppScreen.REPORT)
                                        } else {
                                            vm.startCheck(
                                                skipFollowups = true,
                                                overrideQuery = "No chest pain, just mild sour burning after spicy meals for 2 days. Tight budget."
                                            )
                                        }
                                    },
                                    onSubmit = { vm.startCheck() },
                                    onQuickExit = onQuickExit
                                )

                                AppScreen.HISTORY -> HistoryScreen(
                                    entries = state.historyEntries,
                                    saveHistoryEnabled = state.saveHistoryEnabled,
                                    quickExitLabel = strings.quickExit,
                                    onBack = { vm.navigate(AppScreen.HOME) },
                                    onToggleSaveHistory = vm::toggleSaveHistory,
                                    onOpenEntry = vm::openHistoryEntry,
                                    onDeleteEntry = vm::deleteHistoryEntry,
                                    onClearAll = vm::clearAllHistory,
                                    onQuickExit = onQuickExit
                                )

                                AppScreen.QUIZ -> RedFlagQuizScreen(
                                    categories = state.quizCategories,
                                    isOnline = state.isOnline,
                                    analysisLoading = state.quizAnalysisLoading,
                                    analysisResult = state.quizAnalysis,
                                    analysisError = state.quizAnalysisError,
                                    nearbyPlaces = state.nearbyPlaces,
                                    nearbyLocationLabel = state.nearbyLocationLabel,
                                    nearbyLoading = state.nearbyLoading,
                                    nearbyError = state.nearbyError,
                                    visualImages = state.visualImages,
                                    visualLoading = state.visualLoading,
                                    visualError = state.visualError,
                                    serpapiMeta = state.serpapiMeta,
                                    onFindNearbyCare = vm::findNearbyCare,
                                    onLoadVisualGuides = vm::loadVisualGuides,
                                    quickExitLabel = strings.quickExit,
                                    onBack = {
                                        vm.clearQuizAnalysis()
                                        vm.navigate(AppScreen.HOME)
                                    },
                                    onAnalyzeQuiz = vm::analyzeQuizAnswers,
                                    onClearAnalysis = vm::clearQuizAnalysis,
                                    onOpenSosById = vm::openSosById,
                                    onOpenFullReport = vm::openQuizResultReport,
                                    onDialNumber = onDialNumber,
                                    onOpenUrl = onOpenUrl,
                                    onQuickExit = onQuickExit
                                )

                                AppScreen.BLOCKED -> InputBlockedScreen(
                                    reason = state.blockedReason,
                                    blockedUntilMs = state.blockedUntilMs,
                                    quickExitLabel = strings.quickExit,
                                    onContinue = vm::dismissBlockScreen,
                                    onQuickExit = onQuickExit
                                )

                                AppScreen.URGENT_LOCK -> UrgentSafetyLockScreen(
                                    headline = state.urgentLockHeadline,
                                    explanation = state.urgentLockExplanation,
                                    whyNoReport = state.urgentLockWhyNoReport,
                                    aiExplained = state.urgentLockAiExplained,
                                    loadingExplanation = state.urgentLockLoading,
                                    isCrisis = state.urgentLockIsCrisis,
                                    lockedUntilMs = state.urgentLockUntilMs,
                                    userProfile = state.userProfile,
                                    quickExitLabel = strings.quickExit,
                                    onContinue = vm::dismissUrgentLock,
                                    onQuickExit = onQuickExit
                                )

                                AppScreen.CHECKING -> CheckingScreen(
                                    state = state,
                                    strings = strings,
                                    onBack = { vm.navigate(AppScreen.HOME) },
                                    onAnswerFollowup = vm::answerFollowup,
                                    onSubmitFollowups = vm::submitFollowups,
                                    onSkipFollowups = { vm.startCheck(skipFollowups = true) },
                                    onQuickExit = onQuickExit
                                )

                                AppScreen.REPORT -> {
                                    val report = state.activeReport
                                    if (report != null) {
                                        ReportScreen(
                                            query = state.queryText,
                                            report = report,
                                            plainReading = state.plainReading,
                                            followupTurns = state.followupTurns,
                                            followupLoading = state.followupLoading,
                                            strings = strings,
                                            emergencyNumber = state.userProfile.emergencyNumber.ifBlank { "112" },
                                            altEmergencyNumber = state.userProfile.altEmergencyNumber.ifBlank { "911" },
                                            countryLabel = state.userProfile.countryName.ifBlank { "Local" },
                                            nearbyPlaces = state.nearbyPlaces,
                                            nearbyLocationLabel = state.nearbyLocationLabel,
                                            nearbyLoading = state.nearbyLoading,
                                            nearbyError = state.nearbyError,
                                            visualImages = state.visualImages,
                                            visualLoading = state.visualLoading,
                                            visualError = state.visualError,
                                            serpapiMeta = state.serpapiMeta,
                                            onFindNearbyCare = vm::findNearbyCare,
                                            onLoadVisualGuides = vm::loadVisualGuides,
                                            onBack = vm::leaveReport,
                                            onTogglePlain = { vm.setPlainReading(!state.plainReading) },
                                            onSpeakSummary = {
                                                val txt = "${report.headline}. ${if (state.plainReading) report.plainSummary else report.summary}"
                                                speakOut(txt, state.language.bcp47)
                                            },
                                            onShareText = onShareText,
                                            onPrintPdf = { printReportPdf(report) },
                                            onSendFollowup = vm::sendReportFollowup,
                                            onDialNumber = onDialNumber,
                                            onOpenUrl = onOpenUrl,
                                            onQuickExit = onQuickExit
                                        )
                                    } else {
                                        vm.navigate(AppScreen.HOME)
                                    }
                                }

                                AppScreen.MEDICINES -> {
                                    val scope = rememberCoroutineScope()
                                    var pendingCamFile by remember { mutableStateOf<File?>(null) }
                                    var pendingCamUri by remember { mutableStateOf<Uri?>(null) }

                                    fun decodePreview(uri: Uri): android.graphics.Bitmap? {
                                        return runCatching {
                                            contentResolver.openInputStream(uri)?.use { stream ->
                                                val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 }
                                                android.graphics.BitmapFactory.decodeStream(stream, null, opts)
                                            }
                                        }.getOrNull()
                                    }

                                    val cameraLauncher = rememberLauncherForActivityResult(
                                        contract = ActivityResultContracts.TakePicture()
                                    ) { saved ->
                                        val file = pendingCamFile
                                        val uri = pendingCamUri
                                        pendingCamFile = null
                                        pendingCamUri = null
                                        if (saved && uri != null) {
                                            val thumb = decodePreview(uri)
                                            vm.startMedScan()
                                            scope.launch {
                                                MedicineOcrHelper.recognizeLabel(this@MainActivity, uri, file)
                                                    .onSuccess { res -> vm.onMedScanSuccess(res.detectedLabel, res.candidates, res.rawSnippet, thumb) }
                                                    .onFailure { vm.onMedScanError("Could not read label text. Try brighter lighting or Type Name.") }
                                            }
                                        } else {
                                            file?.let { runCatching { it.delete() } }
                                        }
                                    }

                                    val galleryLauncher = rememberLauncherForActivityResult(
                                        contract = ActivityResultContracts.PickVisualMedia()
                                    ) { uri ->
                                        if (uri != null) {
                                            val thumb = decodePreview(uri)
                                            vm.startMedScan()
                                            scope.launch {
                                                MedicineOcrHelper.recognizeLabel(this@MainActivity, uri)
                                                    .onSuccess { res -> vm.onMedScanSuccess(res.detectedLabel, res.candidates, res.rawSnippet, thumb) }
                                                    .onFailure { vm.onMedScanError("Could not read image text. Try a sharper box photo or Type Name.") }
                                            }
                                        }
                                    }

                                    MedicinesScreen(
                                        state = state,
                                        onBack = {
                                            if (!vm.medBackPressed()) vm.navigate(AppScreen.HOME)
                                        },
                                        onTakePhoto = {
                                            runCatching {
                                                val (file, uri) = MedicineOcrHelper.createTempScanFile(this@MainActivity)
                                                pendingCamFile = file
                                                pendingCamUri = uri
                                                cameraLauncher.launch(uri)
                                            }.onFailure {
                                                vm.onMedScanError("Camera unavailable on this device — use Upload Photo or Type Name.")
                                            }
                                        },
                                        onUploadPhoto = {
                                            galleryLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        onTypeName = vm::openMedManualEntry,
                                        onDetectedChange = vm::updateMedDetectedText,
                                        onConfirmLookup = vm::confirmMedAndLookup,
                                        onOpenSafety = { vm.setMedStep(com.tensormind.clearstep.ui.MedFlowStep.SAFETY) },
                                        onScanAnother = { vm.setMedStep(com.tensormind.clearstep.ui.MedFlowStep.SCAN) },
                                        onQuickLookup = { sample ->
                                            vm.updateMedDetectedText(sample)
                                            vm.confirmMedAndLookup()
                                        }
                                    )
                                }

                                AppScreen.OFFLINE -> OfflineGuidesScreen(
                                    state = state,
                                    strings = strings,
                                    sosImageCache = vm.sosImageCache,
                                    onBack = {
                                        if (state.selectedSosGuide != null) {
                                            vm.selectSosGuide(null)
                                        } else if (state.statusOfflineBypass && state.appStatus?.isBlocking == true) {
                                            vm.returnToStatusOverlayIfBlocking()
                                        } else {
                                            vm.navigate(AppScreen.HOME)
                                        }
                                    },
                                    onSelectTab = vm::setOfflineTab,
                                    onSelectSeverity = vm::setSosSeverityFilter,
                                    onSelectSosGuide = vm::selectSosGuide,
                                    onSearchChange = vm::updateOfflineSearch,
                                    onTogglePrivacyShield = vm::togglePrivacyShield,
                                    onOpenLegal = { tab -> vm.openLegal(tab, AppScreen.OFFLINE) },
                                    onDialNumber = onDialNumber,
                                    onOpenUrl = onOpenUrl,
                                    onQuickExit = onQuickExit
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
    }

    private fun speakOut(text: String, bcp47: String) {
        val engine = tts ?: return
        if (!ttsReady) {
            vm.showMessage("Text-to-speech not ready on this device.")
            return
        }
        if (engine.isSpeaking) {
            engine.stop()
            return
        }
        engine.language = Locale.forLanguageTag(bcp47)
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "clearstep-summary")
    }

    private fun stopSpeech() {
        tts?.stop()
    }

    /** On-device PDF printing via PrintManager — zero server storage! */
    private fun printReportPdf(report: TriageResponse) {
        val esc = { s: String ->
            s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        }
        val html = buildString {
            append("<html><body style='font-family:sans-serif;padding:24px;color:#152623;'>")
            append("<h2 style='margin:0 0 4px;'>ClearStep — Doctor-Prep Summary</h2>")
            append("<p style='color:#64736F;font-size:12px;margin:0 0 16px;'>Tier: ${esc(report.tier.name)} · Urgency: ${report.urgencyScore}/100 · Zero PII · Non-diagnostic</p>")
            append("<h3>${esc(report.headline)}</h3>")
            append("<p>${esc(report.summary)}</p>")
            if (report.possibleExplanations.isNotEmpty()) {
                append("<h4>Possible Explanations (Reference Only)</h4><ul>")
                report.possibleExplanations.forEach {
                    append("<li><strong>${esc(it.condition)}</strong> (${esc(it.likelihood)}): ${esc(it.supportingEvidence)}</li>")
                }
                append("</ul>")
            }
            if (report.pathophysiology.isNotBlank()) {
                append("<h4>How This May Happen</h4><p>${esc(report.pathophysiology)}</p>")
            }
            append("<h4>Recommended Next Steps</h4><ul>")
            report.homeCareSteps.forEach { append("<li>${esc(it.text)}</li>") }
            append("</ul>")
            if (report.diagnosticWorkup.isNotEmpty()) {
                append("<h4>Checks a Clinician May Consider</h4><ul>")
                report.diagnosticWorkup.forEach { append("<li>${esc(it)}</li>") }
                append("</ul>")
            }
            append("<h4>Questions to Keep Costs Low</h4><ul>")
            report.pharmacistQuestions.forEach { append("<li>${esc(it)}</li>") }
            append("</ul>")
            append("<h4>Urgent Warning Signs</h4><ul>")
            report.urgentTriggers.forEach { append("<li>${esc(it)}</li>") }
            append("</ul>")
            if (report.prognosisTimeline.isNotBlank()) {
                append("<p><strong>Timeline:</strong> ${esc(report.prognosisTimeline)}</p>")
            }
            if (report.icd11Ref.isNotBlank() || report.snomedRef.isNotBlank()) {
                append("<p style='font-size:11px;color:#64736F;'>Ref Codes — ICD-11: ${esc(report.icd11Ref)} | SNOMED CT: ${esc(report.snomedRef)}</p>")
            }
            append("<p style='font-size:11px;color:#64736F;margin-top:24px;'>${esc(report.disclaimer)}</p>")
            append("<p style='font-size:12px;color:#B42318;font-weight:700;margin-top:6px;'>Avoid: making legal or medical decisions.</p>")
            append("</body></html>")
        }

        val webView = WebView(this).apply {
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String) {
                    val pm = getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
                    val adapter = view.createPrintDocumentAdapter("ClearStep-Summary")
                    pm.print("ClearStep-Summary", adapter, PrintAttributes.Builder().build())
                }
            }
            loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
        }
        // Keep reference until page finishes via view tag
        window.decorView.tag = webView
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}

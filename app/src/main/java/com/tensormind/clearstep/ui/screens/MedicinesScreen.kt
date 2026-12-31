package com.tensormind.clearstep.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.QuestionAnswer
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tensormind.clearstep.core.model.GenericRxItem
import com.tensormind.clearstep.core.model.SideEffectBar
import com.tensormind.clearstep.ui.ClearStepUiState
import com.tensormind.clearstep.ui.MedFlowStep
import java.util.Locale

// Warm ivory & calm clinical-teal palette matching the ClearStep Medicine Label Report mockup
private val PageBg = Color(0xFFF7F7F2)
private val CardBorder = Color(0xFFE1E8E6)
private val InkNavy = Color(0xFF0B2435)
private val InkBody = Color(0xFF344956)
private val InkMuted = Color(0xFF6B7D87)
private val WellGray = Color(0xFFF1F3F2)
private val WellBorder = Color(0xFFDCE3E1)

private val Teal = Color(0xFF0E8F83)
private val TealBar = Color(0xFF61B2BC)
private val TealTrack = Color(0xFFDDE6EA)
private val TealPillBg = Color(0xFFE1F1F0)
private val TealPillInk = Color(0xFF235A56)
private val TealTintBg = Color(0xFFEAF6F5)
private val TealTintBorder = Color(0xFFBDDEDC)
private val OutlineBtnBorder = Color(0xFFCBD6D4)

private val AmberCardBg = Color(0xFFFDF0CA)
private val AmberCardBorder = Color(0xFFEED388)
private val AmberTitle = Color(0xFF915709)
private val AmberBody = Color(0xFF4A330B)
private val AmberIcon = Color(0xFFC97B12)

private val RoseCardBg = Color(0xFFFCEBEB)
private val RoseCardBorder = Color(0xFFF1C3C3)
private val RoseTitle = Color(0xFFA02222)
private val RoseBody = Color(0xFF5D2020)
private val RoseIcon = Color(0xFFC93B3B)

private val GreenPillBg = Color(0xFFECF7F0)
private val GreenPillBorder = Color(0xFFC3E4CE)
private val GreenPillInk = Color(0xFF216E3F)

@Composable
fun MedicinesScreen(
    state: ClearStepUiState,
    onBack: () -> Unit,
    onTakePhoto: () -> Unit,
    onUploadPhoto: () -> Unit,
    onTypeName: () -> Unit,
    onDetectedChange: (String) -> Unit,
    onConfirmLookup: () -> Unit,
    onOpenSafety: () -> Unit,
    onScanAnother: () -> Unit,
    onQuickLookup: (String) -> Unit = {}
) {
    val context = LocalContext.current
    var ttsReady by remember { mutableStateOf(false) }
    var speaking by remember { mutableStateOf(false) }
    val tts = remember(context) {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                engine?.language = Locale.US
                ttsReady = true
            }
        }
        engine
    }
    DisposableEffect(tts) {
        onDispose {
            runCatching { tts.stop(); tts.shutdown() }
        }
    }

    val activeIdx = when (state.medStep) {
        MedFlowStep.SCAN -> 0
        MedFlowStep.CONFIRM -> 1
        MedFlowStep.REPORT -> 2
        MedFlowStep.SAFETY -> 3
    }
    val topTitle = when (state.medStep) {
        MedFlowStep.SCAN -> "Medicines"
        MedFlowStep.CONFIRM -> "Confirm Medicine"
        MedFlowStep.REPORT -> state.medItem?.genericName?.replaceFirstChar { it.uppercaseChar() }
            ?: "Medicine"
        MedFlowStep.SAFETY -> "Safety Report"
    }
    val med = state.medItem
    val canActOnReport = (state.medStep == MedFlowStep.REPORT || state.medStep == MedFlowStep.SAFETY) &&
        med != null && !state.medLoading && med.status != "unavailable"

    val buildShareText: (GenericRxItem) -> String = { m ->
        buildString {
            appendLine("${m.genericName.replaceFirstChar { it.uppercaseChar() }} (${m.plainClass.ifBlank { m.drugClass }})")
            if (!m.rxcui.isNullOrBlank()) appendLine("RxCUI: ${m.rxcui}")
            if (m.whatForChips.isNotEmpty()) appendLine("What it's for: ${m.whatForChips.joinToString(", ")}")
            if (m.howItWorks.isNotBlank()) appendLine("How it works: ${m.howItWorks}")
            if (!m.effectStarts.isNullOrBlank()) appendLine("Effect starts: ${m.effectStarts}")
            val effs = m.commonSideEffects.ifEmpty { m.sideEffectBars.map { it.term } }
            if (effs.isNotEmpty()) appendLine("Common side effects: ${effs.take(5).joinToString(", ")}")
            val warns = m.keyWarnings.ifEmpty { m.warnings.take(3) }
            if (warns.isNotEmpty()) appendLine("Key warnings:\n- ${warns.joinToString("\n- ")}")
            val stops = m.stopWarnings
            if (stops.isNotEmpty()) appendLine("Stop & see a doctor:\n- ${stops.joinToString("\n- ")}")
            append("\nEducational summary from ClearStep — verify with a pharmacist.")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PageBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Minimal seamless SaaS header with spacious circular action buttons & sleek top rail
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                if (speaking) {
                    runCatching { tts.stop() }
                    speaking = false
                }
                onBack()
            }) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = InkNavy,
                    modifier = Modifier.size(23.dp)
                )
            }
            Text(
                text = topTitle,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = InkNavy,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
            if (canActOnReport) {
                Surface(
                    shape = CircleShape,
                    color = Color.White,
                    border = BorderStroke(1.dp, CardBorder),
                    modifier = Modifier
                        .size(36.dp)
                        .clickable {
                            if (speaking) {
                                runCatching { tts.stop() }
                                speaking = false
                            } else if (ttsReady) {
                                val spoken = if (state.medStep == MedFlowStep.REPORT) {
                                    buildString {
                                        append("${med.genericName}. ")
                                        if (med.whatForChips.isNotEmpty()) append("Used for ${med.whatForChips.joinToString(", ")}. ")
                                        if (med.howItWorks.isNotBlank()) append("How it works: ${med.howItWorks}. ")
                                        if (!med.effectStarts.isNullOrBlank()) append("Effect starts: ${med.effectStarts}.")
                                    }
                                } else {
                                    buildString {
                                        val effs = med.commonSideEffects.ifEmpty { med.sideEffectBars.map { it.term } }
                                        if (effs.isNotEmpty()) append("Common side effects: ${effs.take(5).joinToString(", ")}. ")
                                        val warns = med.keyWarnings.ifEmpty { med.warnings.take(3) }
                                        if (warns.isNotEmpty()) append("Key warnings: ${warns.joinToString(". ")}. ")
                                        if (med.stopWarnings.isNotEmpty()) append("Stop and see a doctor for: ${med.stopWarnings.joinToString(". ")}.")
                                    }
                                }
                                runCatching {
                                    tts.speak(spoken, TextToSpeech.QUEUE_FLUSH, null, "med_readout")
                                    speaking = true
                                }
                            }
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            if (speaking) Icons.Rounded.StopCircle else Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = if (speaking) "Stop reading" else "Read aloud",
                            tint = if (speaking) RoseIcon else Teal,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = CircleShape,
                    color = Color.White,
                    border = BorderStroke(1.dp, CardBorder),
                    modifier = Modifier
                        .size(36.dp)
                        .clickable {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "ClearStep · ${med.genericName}")
                                putExtra(Intent.EXTRA_TEXT, buildShareText(med))
                            }
                            runCatching { context.startActivity(Intent.createChooser(send, "Share medicine summary")) }
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.Share,
                            contentDescription = "Share summary",
                            tint = InkNavy,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
            } else {
                Row(
                    modifier = Modifier.padding(end = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(4) { i ->
                        Box(
                            modifier = Modifier
                                .size(width = if (i == activeIdx) 14.dp else 6.dp, height = 6.dp)
                                .clip(CircleShape)
                                .background(if (i <= activeIdx) Teal else Color(0xFFD1DCDA))
                        )
                    }
                }
            }
        }
        // Razor-thin step progress rail underneath header (zero horizontal clutter!)
        if (canActOnReport) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xFFE3EAE8))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth((activeIdx + 1) / 4f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .background(Teal)
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        when (state.medStep) {
            MedFlowStep.SCAN -> ScanLabelView(
                scanning = state.medScanning,
                scanError = state.medScanError,
                onTakePhoto = onTakePhoto,
                onUploadPhoto = onUploadPhoto,
                onTypeName = onTypeName,
                onQuickLookup = onQuickLookup,
                modifier = Modifier.weight(1f)
            )

            MedFlowStep.CONFIRM -> ConfirmLabelView(
                detectedText = state.medDetectedText,
                candidates = state.medOcrCandidates,
                previewBitmap = state.medPreviewBitmap,
                scanError = state.medScanError,
                onDetectedChange = onDetectedChange,
                onRetake = onTakePhoto,
                onConfirm = onConfirmLookup,
                modifier = Modifier.weight(1f)
            )

            MedFlowStep.REPORT -> OverviewReportView(
                loading = state.medLoading,
                error = state.medError,
                item = state.medItem,
                onEditName = {
                    if (speaking) { runCatching { tts.stop() }; speaking = false }
                    onBack()
                },
                onScanAnother = {
                    if (speaking) { runCatching { tts.stop() }; speaking = false }
                    onScanAnother()
                },
                onOpenSafety = {
                    if (speaking) { runCatching { tts.stop() }; speaking = false }
                    onOpenSafety()
                },
                modifier = Modifier.weight(1f)
            )

            MedFlowStep.SAFETY -> SafetyWarningsView(
                item = state.medItem,
                onScanAnother = {
                    if (speaking) { runCatching { tts.stop() }; speaking = false }
                    onScanAnother()
                },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

// =====================================================================
// STEP 1 · SCAN LABEL
// =====================================================================
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScanLabelView(
    scanning: Boolean,
    scanError: String?,
    onTakePhoto: () -> Unit,
    onUploadPhoto: () -> Unit,
    onTypeName: () -> Unit,
    onQuickLookup: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Elevated pure-white scanner card matching the mockup
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            border = BorderStroke(1.dp, CardBorder),
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ScannerReticle(modifier = Modifier.size(48.dp), color = Teal)

                Text(
                    text = "Scan Box or Strip",
                    fontSize = 23.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = InkNavy,
                    textAlign = TextAlign.Center
                )

                // Minimalist rounded photo placeholder well
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(172.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(WellGray)
                        .clickable(enabled = !scanning, onClick = onTakePhoto),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawRoundRect(
                            color = WellBorder,
                            cornerRadius = CornerRadius(16.dp.toPx(), 16.dp.toPx()),
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }
                    if (scanning) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                color = Teal,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = "Reading label on-device…",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TealPillInk
                            )
                        }
                    } else {
                        Icon(
                            Icons.Outlined.CameraAlt,
                            contentDescription = "Camera frame",
                            tint = Color(0xFFB3BCB9),
                            modifier = Modifier.size(56.dp)
                        )
                    }
                }

                // Full-width solid teal pill CTA
                Button(
                    onClick = onTakePhoto,
                    enabled = !scanning,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Teal),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 1.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text("Take Photo", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }

                // Quiet photo tips for crisp OCR reads
                Text(
                    text = "Bright light · Flat strip · Main name centered",
                    fontSize = 11.4.sp,
                    color = InkMuted,
                    textAlign = TextAlign.Center
                )

                // Side-by-side white outlined pill actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onUploadPhoto,
                        enabled = !scanning,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.2.dp, OutlineBtnBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = Color.White,
                            contentColor = InkNavy
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                    ) {
                        Text("Upload Photo", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = onTypeName,
                        enabled = !scanning,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.2.dp, OutlineBtnBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = Color.White,
                            contentColor = InkNavy
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                    ) {
                        Text("Type Name", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
        }

        scanError?.let { msg ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = AmberCardBg,
                border = BorderStroke(1.dp, AmberCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Info, null, tint = AmberTitle, modifier = Modifier.size(18.dp))
                    Text(msg, fontSize = 12.4.sp, color = AmberBody, lineHeight = 17.sp)
                }
            }
        }

        // Single-line pink warning strip matching mockup
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = RoseCardBg,
            border = BorderStroke(1.dp, RoseCardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Warning, null, tint = RoseIcon, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Labels only — never loose pills",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = RoseTitle
                )
            }
        }

        // Bottom green privacy pill matching mockup
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = GreenPillBg,
            border = BorderStroke(1.dp, GreenPillBorder)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.Shield, null, tint = GreenPillInk, modifier = Modifier.size(15.dp))
                Text(
                    text = "100% On-Device · Never Uploaded",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = GreenPillInk
                )
            }
        }

        // Quick-try common medicines (1-tap preview without needing a box on hand)
        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Quick try a common medicine",
                fontSize = 11.8.sp,
                fontWeight = FontWeight.SemiBold,
                color = InkMuted
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                listOf("Ibuprofen", "Paracetamol", "Cetirizine", "Pantoprazole").forEach { sample ->
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, CardBorder),
                        modifier = Modifier.clickable(enabled = !scanning) { onQuickLookup(sample) }
                    ) {
                        Text(
                            text = sample,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TealPillInk,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))
    }
}

// =====================================================================
// STEP 2 · CONFIRM TEXT
// =====================================================================
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConfirmLabelView(
    detectedText: String,
    candidates: List<String>,
    previewBitmap: android.graphics.Bitmap?,
    scanError: String?,
    onDetectedChange: (String) -> Unit,
    onRetake: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusRequester = remember { FocusRequester() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Large clean preview / medicine box illustration card matching mockup
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFFEEF3F4),
            border = BorderStroke(1.dp, Color(0xFFDCE5E7)),
            shadowElevation = 1.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(222.dp)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (previewBitmap != null) {
                    Image(
                        bitmap = previewBitmap.asImageBitmap(),
                        contentDescription = "Scanned medicine label",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    ViewfinderFrame(modifier = Modifier.fillMaxSize().padding(14.dp))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White.copy(alpha = 0.92f),
                        border = BorderStroke(1.dp, CardBorder),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp)
                            .clickable(onClick = onRetake)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.CameraAlt, null, tint = Teal, modifier = Modifier.size(13.dp))
                            Text("Retake", fontSize = 11.4.sp, fontWeight = FontWeight.Bold, color = InkNavy)
                        }
                    }
                } else {
                    BoxIllustration(label = detectedText.ifBlank { "Medicine" }, modifier = Modifier.fillMaxSize())
                }
            }
        }

        // Crisp white edit & confirm card matching mockup
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color.White,
            border = BorderStroke(1.dp, CardBorder),
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "We Read From Label",
                    fontSize = 17.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = InkNavy
                )

                OutlinedTextField(
                    value = detectedText,
                    onValueChange = onDetectedChange,
                    placeholder = {
                        Text(
                            "e.g. Ibuprofen 200 mg",
                            fontSize = 15.sp,
                            color = Color(0xFF94A3B8)
                        )
                    },
                    singleLine = true,
                    trailingIcon = {
                        if (detectedText.isNotEmpty()) {
                            IconButton(onClick = { onDetectedChange("") }) {
                                Icon(Icons.Rounded.Close, "Clear text", tint = Color(0xFF7B8C95), modifier = Modifier.size(19.dp))
                            }
                        } else {
                            Icon(Icons.Rounded.Edit, "Edit", tint = Color(0xFF7B8C95), modifier = Modifier.size(20.dp))
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onConfirm() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Teal,
                        unfocusedBorderColor = OutlineBtnBorder,
                        focusedContainerColor = Color(0xFFFCFDFA),
                        unfocusedContainerColor = Color.White,
                        focusedTextColor = InkNavy,
                        unfocusedTextColor = InkNavy
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )

                if (candidates.size > 1) {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text(
                            text = "Detected on label (tap to switch):",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = InkMuted
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            candidates.forEach { cand ->
                                val selected = cand.equals(detectedText.trim(), ignoreCase = true)
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (selected) TealPillBg else WellGray,
                                    border = BorderStroke(1.dp, if (selected) Teal else WellBorder),
                                    modifier = Modifier.clickable { onDetectedChange(cand) }
                                ) {
                                    Text(
                                        text = cand,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) TealPillInk else InkNavy,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                scanError?.let { msg ->
                    Text(msg, fontSize = 12.2.sp, color = RoseIcon, fontWeight = FontWeight.SemiBold)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onConfirm,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Teal),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 1.dp),
                        modifier = Modifier
                            .weight(1.1f)
                            .height(48.dp)
                    ) {
                        Text("Confirm", fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }

                    OutlinedButton(
                        onClick = { runCatching { focusRequester.requestFocus() } },
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.2.dp, OutlineBtnBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = Color.White,
                            contentColor = InkNavy
                        ),
                        modifier = Modifier
                            .weight(0.9f)
                            .height(48.dp)
                    ) {
                        Text("Edit", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                Text(
                    text = "Fix typos if strip is shiny or blurry",
                    fontSize = 12.sp,
                    color = InkMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

// =====================================================================
// STEP 3 · WHAT & HOW IT WORKS (exact calm white + soft-teal mockup!)
// =====================================================================
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OverviewReportView(
    loading: Boolean,
    error: String?,
    item: GenericRxItem?,
    onEditName: () -> Unit,
    onScanAnother: () -> Unit,
    onOpenSafety: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (loading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 88.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, CardBorder),
                    shadowElevation = 2.dp
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 28.dp, vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = Teal, strokeWidth = 3.dp, modifier = Modifier.size(34.dp))
                        Text(
                            text = "Looking up medicine details…",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = InkNavy
                        )
                        Text(
                            text = "Organizing uses, side effects & warnings",
                            fontSize = 12.sp,
                            color = InkMuted
                        )
                    }
                }
            }
            return@Column
        }

        val med = item ?: return@Column
        val hasStructuredOverview = med.overviewSource == "structured_overview"
        val notMatched = med.status == "unavailable" ||
            (!med.labelVerified && med.rxcui == null && !med.isPlainCurated && !hasStructuredOverview)

        if (notMatched) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color.White,
                border = BorderStroke(1.dp, AmberCardBorder),
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(AmberCardBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.SearchOff, null, tint = AmberTitle, modifier = Modifier.size(28.dp))
                    }
                    Text(
                        text = "Couldn't Confidently Match",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = InkNavy,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "We won't guess a random medicine for \"${med.queryName}\". Check spelling or type the generic active ingredient printed on the box.",
                        fontSize = 13.4.sp,
                        color = InkBody,
                        textAlign = TextAlign.Center,
                        lineHeight = 19.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onEditName,
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Teal),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Edit Name", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onScanAnother,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.2.dp, OutlineBtnBorder),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Scan Again", color = InkNavy, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            return@Column
        }

        error?.let { msg ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = AmberCardBg,
                border = BorderStroke(1.dp, AmberCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(msg, fontSize = 12.sp, color = AmberBody, modifier = Modifier.padding(11.dp))
            }
        }

        val displayTitle = med.genericName.replaceFirstChar { it.uppercaseChar() }
        val classLine = med.plainClass.ifBlank { med.drugClass }.ifBlank { "Medicine Reference" }
        val badgeText = if (!med.rxcui.isNullOrBlank()) "$classLine · RxCUI ${med.rxcui}" else classLine

        // Card 1: Pure white hero drug card matching mockup
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
            border = BorderStroke(1.dp, CardBorder),
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = displayTitle,
                    fontSize = 31.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = InkNavy,
                    lineHeight = 35.sp
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = TealPillBg
                ) {
                    Text(
                        text = badgeText,
                        fontSize = 12.6.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TealPillInk,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }
        }

        // Card 2: Soft ice-teal "What It Is For" card with crisp white icon pills
        if (med.whatForChips.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = TealTintBg,
                border = BorderStroke(1.dp, TealTintBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "What It Is For",
                        fontSize = 16.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = InkNavy
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val chipIcons = listOf(
                            Triple(Color(0xFFFEF3C7), Color(0xFFD97706), Icons.Rounded.Bolt),
                            Triple(Color(0xFFE0F2FE), Color(0xFF0284C7), Icons.Rounded.LocalHospital),
                            Triple(Color(0xFFFEE2E2), Color(0xFFDC2626), Icons.Rounded.Thermostat)
                        )
                        med.whatForChips.forEachIndexed { idx, chip ->
                            val (bg, fg, icon) = chipIcons[idx % chipIcons.size]
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, Color(0xFFCEE3E1))
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 6.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(bg),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(icon, null, tint = fg, modifier = Modifier.size(13.dp))
                                    }
                                    Text(
                                        text = chip,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = InkNavy
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Card 3: Pure white "How It Works" card with clean teal gear icon
        if (med.howItWorks.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.White,
                border = BorderStroke(1.dp, CardBorder),
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        Icons.Outlined.Settings,
                        contentDescription = null,
                        tint = Teal,
                        modifier = Modifier.size(34.dp).padding(top = 2.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "How It Works",
                            fontSize = 16.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = InkNavy
                        )
                        Text(
                            text = med.howItWorks,
                            fontSize = 14.2.sp,
                            color = InkBody,
                            lineHeight = 20.5.sp
                        )
                    }
                }
            }
        }

        // Card 4: Pure white "Effect Starts" card with clean teal clock icon
        med.effectStarts?.takeIf { it.isNotBlank() }?.let { timing ->
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.White,
                border = BorderStroke(1.dp, CardBorder),
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Outlined.Schedule,
                        contentDescription = null,
                        tint = Teal,
                        modifier = Modifier.size(34.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "Effect Starts",
                            fontSize = 16.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = InkNavy
                        )
                        Text(
                            text = timing,
                            fontSize = 14.2.sp,
                            color = InkBody,
                            lineHeight = 20.sp
                        )
                    }
                }
            }
        }

        // Clickable verified reference links (zero mention of search engine provider)
        if (med.overviewSources.isNotEmpty()) {
            val uriHandler = LocalUriHandler.current
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.White,
                border = BorderStroke(1.dp, CardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Text(
                        text = "Sources Cited",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = InkMuted
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        med.overviewSources.forEach { src ->
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = TealTintBg,
                                border = BorderStroke(1.dp, TealTintBorder),
                                modifier = Modifier.clickable {
                                    if (src.url.startsWith("https://")) {
                                        runCatching { uriHandler.openUri(src.url) }
                                    }
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = src.host.ifBlank { "Reference" },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TealPillInk
                                    )
                                    Icon(
                                        Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = "Open source",
                                        tint = TealPillInk,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(2.dp))

        Button(
            onClick = onOpenSafety,
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Teal),
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 1.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Text("Side Effects & Key Warnings", fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Spacer(Modifier.width(8.dp))
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = Color.White, modifier = Modifier.size(19.dp))
        }

        Text(
            text = "Sources: RxNorm, openFDA & cited medical references",
            fontSize = 11.8.sp,
            color = InkMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
        )
    }
}

// =====================================================================
// STEP 4 · SAFETY REPORT (simplified, zero duplicates, ultra-scannable!)
// =====================================================================
private fun isUserFriendlyFdaTerm(term: String): Boolean {
    return !Regex(
        """\b(interaction|drug level|therapeutic|medication error|overdose|product|issue|schedule|misuse|off label|ineffective|hospitalisation|death|pregnancy)\b""",
        RegexOption.IGNORE_CASE
    ).containsMatchIn(term)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SafetyWarningsView(
    item: GenericRxItem?,
    onScanAnother: () -> Unit,
    modifier: Modifier = Modifier
) {
    val med = item ?: return
    val context = LocalContext.current
    val warningsList = med.keyWarnings.ifEmpty { med.warnings.take(3) }
    val stopList = buildList {
        med.boxedWarning?.let { add("Boxed warning. $it") }
        addAll(med.stopWarnings)
    }.take(3)
    // Client-side guard too so cached responses also stay 100% clean
    val cleanBars = med.sideEffectBars.filter { isUserFriendlyFdaTerm(it.term) }.take(4)
    val hasChips = med.commonSideEffects.isNotEmpty()
    var showFdaBars by remember(med.queryName) { mutableStateOf(!hasChips) }
    var copiedQuestions by remember { mutableStateOf(false) }

    val pharmacistQs = remember {
        listOf(
            "Does this overlap with any medicine I already take?",
            "Should I take this with food, water, or at a specific time?",
            "Is a lower-cost generic with the same ingredient available?"
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Card 1: Simplified Common Side Effects (NO duplicate bars when clean chips exist — optional expander!)
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color.White,
            border = BorderStroke(1.dp, Color(0xFFE6ECEA)),
            shadowElevation = 0.5.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Common Side Effects",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = InkNavy
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = TealTintBg
                    ) {
                        Text(
                            text = if (hasChips) "${med.commonSideEffects.size} listed" else "openFDA",
                            fontSize = 10.8.sp,
                            fontWeight = FontWeight.Bold,
                            color = TealPillInk,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }

                if (hasChips) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        med.commonSideEffects.forEach { eff ->
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color(0xFFF1F8F7),
                                border = BorderStroke(1.dp, Color(0xFFD2E6E4))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(Teal)
                                    )
                                    Text(
                                        text = eff,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = InkNavy
                                    )
                                }
                            }
                        }
                    }
                }

                // Expandable FDA counts toggle when chips are already shown (keeps screen 1 super clean!)
                if (hasChips && cleanBars.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showFdaBars = !showFdaBars }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (showFdaBars) "Hide FDA report counts" else "View FDA report counts (${cleanBars.size})",
                            fontSize = 12.2.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Teal
                        )
                        Icon(
                            if (showFdaBars) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = Teal,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                AnimatedVisibility(visible = showFdaBars && cleanBars.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        cleanBars.forEach { bar ->
                            MockupEffectBar(bar = bar)
                        }
                        Text(
                            text = "FDA event counts show association only — not proof of causation.",
                            fontSize = 10.6.sp,
                            color = InkMuted
                        )
                    }
                }

                if (!hasChips && cleanBars.isEmpty()) {
                    Text(
                        text = "No side-effect summary available for this item. Check your box leaflet or ask a pharmacist.",
                        fontSize = 13.sp,
                        color = InkMuted,
                        lineHeight = 18.sp
                    )
                }
            }
        }

        // Card 2: Soft butter-yellow Key Warnings card
        if (warningsList.isNotEmpty()) {
            SoftAlertCard(
                title = "Key Warnings",
                items = warningsList,
                bgColor = AmberCardBg,
                borderColor = AmberCardBorder,
                iconColor = AmberIcon,
                titleColor = AmberTitle,
                bodyColor = AmberBody,
                urgent = false
            )
        }

        // Card 3: Soft blush-rose Stop & See a Doctor card (bold lead-ins!)
        if (stopList.isNotEmpty()) {
            SoftAlertCard(
                title = "Stop & See a Doctor",
                items = stopList,
                bgColor = RoseCardBg,
                borderColor = RoseCardBorder,
                iconColor = RoseIcon,
                titleColor = RoseTitle,
                bodyColor = RoseBody,
                urgent = true
            )
        }

        // Card 4: Compact Ask Your Pharmacist card with 1-tap Copy button
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color.White,
            border = BorderStroke(1.dp, Color(0xFFE6ECEA)),
            shadowElevation = 0.5.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.QuestionAnswer, null, tint = Teal, modifier = Modifier.size(19.dp))
                        Text(
                            text = "Ask Your Pharmacist",
                            fontSize = 15.8.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = InkNavy
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (copiedQuestions) GreenPillBg else WellGray,
                        border = BorderStroke(1.dp, if (copiedQuestions) GreenPillBorder else WellBorder),
                        modifier = Modifier.clickable {
                            val text = "Questions for pharmacist (${med.genericName}):\n" +
                                pharmacistQs.joinToString("\n") { "• $it" }
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("Pharmacist questions", text))
                            copiedQuestions = true
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                if (copiedQuestions) Icons.Rounded.CheckCircle else Icons.Rounded.ContentCopy,
                                contentDescription = "Copy questions",
                                tint = if (copiedQuestions) GreenPillInk else InkMuted,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = if (copiedQuestions) "Copied" else "Copy",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (copiedQuestions) GreenPillInk else InkMuted
                            )
                        }
                    }
                }
                pharmacistQs.forEach { q ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 7.dp)
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(Teal)
                        )
                        Text(
                            text = q,
                            fontSize = 13.4.sp,
                            color = InkBody,
                            lineHeight = 18.5.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(2.dp))

        Button(
            onClick = onScanAnother,
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Teal),
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.5.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Icon(Icons.Rounded.CameraAlt, null, tint = Color.White, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Scan Another Medicine", fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }

        Surface(
            shape = RoundedCornerShape(999.dp),
            color = Color.White,
            border = BorderStroke(1.dp, Color(0xFFE6ECEA))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.CheckCircle, null, tint = Teal, modifier = Modifier.size(14.dp))
                Text(
                    text = "Structured Health Summary · Not a Diagnosis",
                    fontSize = 11.4.sp,
                    fontWeight = FontWeight.Medium,
                    color = InkMuted
                )
            }
        }

        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun SoftAlertCard(
    title: String,
    items: List<String>,
    bgColor: Color,
    borderColor: Color,
    iconColor: Color,
    titleColor: Color,
    bodyColor: Color,
    urgent: Boolean
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    if (urgent) Icons.Rounded.Error else Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(21.dp)
                )
                Text(
                    text = title,
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = titleColor
                )
            }
            items.forEach { rawLine ->
                // Cleanly split short "Title. Explanation..." or "Title: Explanation..." for instant scanning!
                val match = Regex("""^([^.:]{3,36})[.:]\s+(.+)$""").find(rawLine.trim())
                Row(
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(iconColor)
                    )
                    if (match != null) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = match.groupValues[1].trim(),
                                fontSize = 13.8.sp,
                                fontWeight = FontWeight.Bold,
                                color = titleColor
                            )
                            Text(
                                text = match.groupValues[2].trim(),
                                fontSize = 13.4.sp,
                                color = bodyColor,
                                lineHeight = 18.5.sp
                            )
                        }
                    } else {
                        Text(
                            text = rawLine,
                            fontSize = 13.6.sp,
                            color = bodyColor,
                            lineHeight = 19.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MockupEffectBar(bar: SideEffectBar) {
    val fraction = (bar.pct.coerceIn(10, 100)) / 100f
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = bar.term,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = InkBody,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (bar.count > 0) {
                Text(
                    text = "${bar.count}",
                    fontSize = 11.4.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = InkMuted
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(9.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(TealTrack)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(999.dp))
                    .background(TealBar)
            )
        }
    }
}

@Composable
private fun ScannerReticle(modifier: Modifier = Modifier, color: Color) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = w * 0.085f
        val arm = w * 0.25f
        val stroke = Stroke(width = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(sw, arm), Offset(sw, sw), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(sw, sw), Offset(arm, sw), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w - arm, sw), Offset(w - sw, sw), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w - sw, sw), Offset(w - sw, arm), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(sw, h - arm), Offset(sw, h - sw), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(sw, h - sw), Offset(arm, h - sw), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w - arm, h - sw), Offset(w - sw, h - sw), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w - sw, h - arm), Offset(w - sw, h - sw), strokeWidth = sw, cap = StrokeCap.Round)
        drawCircle(color, radius = w * 0.16f, center = Offset(w / 2f, h / 2f), style = stroke)
    }
}

@Composable
private fun ViewfinderFrame(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = 3.dp.toPx()
        val arm = 22.dp.toPx()
        val c = Teal.copy(alpha = 0.85f)
        drawLine(c, Offset(0f, arm), Offset(0f, 0f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(c, Offset(0f, 0f), Offset(arm, 0f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(c, Offset(w - arm, 0f), Offset(w, 0f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(c, Offset(w, 0f), Offset(w, arm), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(c, Offset(0f, h - arm), Offset(0f, h), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(c, Offset(0f, h), Offset(arm, h), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(c, Offset(w - arm, h), Offset(w, h), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(c, Offset(w, h - arm), Offset(w, h), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

@Composable
private fun BoxIllustration(label: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(width = 286.dp, height = 158.dp)) {
            // Silver foil blister card extending right
            drawRoundRect(
                color = Color(0xFFDCE4E8),
                topLeft = Offset(164.dp.toPx(), 20.dp.toPx()),
                size = Size(106.dp.toPx(), 118.dp.toPx()),
                cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
            )
            drawRoundRect(
                color = Color(0xFF9EB0BA),
                topLeft = Offset(164.dp.toPx(), 20.dp.toPx()),
                size = Size(106.dp.toPx(), 118.dp.toPx()),
                cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                style = Stroke(width = 1.6.dp.toPx())
            )
            for (row in 0..1) {
                for (col in 0..2) {
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.92f),
                        topLeft = Offset((180 + col * 27).dp.toPx(), (35 + row * 49).dp.toPx()),
                        size = Size(20.dp.toPx(), 36.dp.toPx()),
                        cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                    )
                    drawRoundRect(
                        color = Color(0xFFB3C3CB),
                        topLeft = Offset((180 + col * 27).dp.toPx(), (35 + row * 49).dp.toPx()),
                        size = Size(20.dp.toPx(), 36.dp.toPx()),
                        cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                        style = Stroke(width = 1.dp.toPx())
                    )
                }
            }
            // Main medicine carton box
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(18.dp.toPx(), 26.dp.toPx()),
                size = Size(150.dp.toPx(), 106.dp.toPx()),
                cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
            )
            drawRoundRect(
                color = Color(0xFFAAD8D4),
                topLeft = Offset(122.dp.toPx(), 26.dp.toPx()),
                size = Size(46.dp.toPx(), 106.dp.toPx()),
                cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
            )
            drawRoundRect(
                color = Color(0xFF498D87),
                topLeft = Offset(18.dp.toPx(), 26.dp.toPx()),
                size = Size(150.dp.toPx(), 106.dp.toPx()),
                cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                style = Stroke(width = 2.dp.toPx())
            )
            // Subtle teal label lines inside box front
            drawLine(
                color = Color(0xFFAAD8D4),
                start = Offset(32.dp.toPx(), 98.dp.toPx()),
                end = Offset(104.dp.toPx(), 98.dp.toPx()),
                strokeWidth = 5.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                color = Color(0xFFD5EBE9),
                start = Offset(32.dp.toPx(), 112.dp.toPx()),
                end = Offset(82.dp.toPx(), 112.dp.toPx()),
                strokeWidth = 4.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
        Text(
            text = label.take(16),
            fontSize = 15.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = InkNavy,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(end = 112.dp, bottom = 22.dp)
        )
    }
}

package com.tensormind.clearstep.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Biotech
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.MedicalInformation
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.tensormind.clearstep.R
import com.tensormind.clearstep.core.i18n.UiStrings
import com.tensormind.clearstep.core.model.CareTier
import com.tensormind.clearstep.core.model.ChatTurn
import com.tensormind.clearstep.core.model.NearbyPlace
import com.tensormind.clearstep.core.model.PossibleExplanation
import com.tensormind.clearstep.core.model.SerpApiMeta
import com.tensormind.clearstep.core.model.TriageResponse
import com.tensormind.clearstep.core.model.VisualGuideImage
import com.tensormind.clearstep.core.qr.QrCodeGenerator
import com.tensormind.clearstep.ui.components.GradientActionButton
import com.tensormind.clearstep.ui.components.MedicalAiBadgeCard
import com.tensormind.clearstep.ui.components.NearbyCareCard
import com.tensormind.clearstep.ui.components.SubpageTopBar
import com.tensormind.clearstep.ui.components.VerifiedSourcesCard
import com.tensormind.clearstep.ui.components.VisualGuidesCard
import com.tensormind.clearstep.ui.theme.ClearStepColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportScreen(
    query: String,
    report: TriageResponse,
    plainReading: Boolean,
    followupTurns: List<ChatTurn>,
    followupLoading: Boolean,
    strings: UiStrings,
    emergencyNumber: String = "112",
    altEmergencyNumber: String = "911",
    countryLabel: String = "Local",
    nearbyPlaces: List<NearbyPlace> = emptyList(),
    nearbyLocationLabel: String = "",
    nearbyLoading: Boolean = false,
    nearbyError: String? = null,
    visualImages: List<VisualGuideImage> = emptyList(),
    visualLoading: Boolean = false,
    visualError: String? = null,
    serpapiMeta: SerpApiMeta? = null,
    onFindNearbyCare: (query: String, area: String) -> Unit = { _, _ -> },
    onLoadVisualGuides: (topic: String) -> Unit = {},
    onBack: () -> Unit,
    onTogglePlain: () -> Unit,
    onSpeakSummary: () -> Unit,
    onShareText: (String) -> Unit,
    onPrintPdf: () -> Unit,
    onSendFollowup: (String) -> Unit,
    onDialNumber: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onQuickExit: () -> Unit
) {
    var showAuditSheet by remember { mutableStateOf(false) }
    var showQrSheet by remember { mutableStateOf(false) }
    var showWhyBody by remember { mutableStateOf(false) }
    var showDetails by remember { mutableStateOf(false) }
    var showExitNotice by remember { mutableStateOf(false) }
    var exitNoticeChecked by remember { mutableStateOf(false) }
    var pendingExitAction by remember { mutableStateOf<String?>(null) } // "back" | "quick_exit"
    var animateIn by remember { mutableStateOf(false) }
    var followupInput by remember { mutableStateOf("") }
    val checkedSteps = remember(report.requestId) { mutableStateMapOf<Int, Boolean>() }

    val requestExit: (String) -> Unit = { action ->
        exitNoticeChecked = false
        pendingExitAction = action
        showExitNotice = true
    }

    LaunchedEffect(report.requestId) {
        animateIn = true
    }

    BackHandler(enabled = !showExitNotice) {
        requestExit("back")
    }

    val qrPayload = remember(query, report) { QrCodeGenerator.buildDoctorPrepPayload(query, report) }
    val qrBitmap: Bitmap? = remember(qrPayload) { QrCodeGenerator.generateBitmap(qrPayload, 560) }

    val effectiveScore = remember(report.urgencyScore, report.tier) {
        if (report.urgencyScore > 0) report.urgencyScore.coerceIn(0, 100)
        else when (report.tier) {
            CareTier.HOME -> 25
            CareTier.LOW_COST_CLINIC -> 55
            CareTier.URGENT -> 82
            CareTier.URGENT_CRISIS -> 95
        }
    }

    val visual = when {
        report.tier == CareTier.URGENT_CRISIS -> TierVisual(
            color = ClearStepColors.Tier3Fg,
            bg = ClearStepColors.Tier3Bg,
            border = ClearStepColors.Tier3Border,
            badge = "IMMEDIATE SUPPORT",
            shortAction = "Reach out now",
            hint = "Free, confidential crisis support is available right now."
        )
        effectiveScore >= 75 || report.tier == CareTier.URGENT -> TierVisual(
            color = ClearStepColors.Tier3Fg,
            bg = ClearStepColors.Tier3Bg,
            border = ClearStepColors.Tier3Border,
            badge = "URGENT CARE",
            shortAction = "Get emergency care",
            hint = "Serious warning signs were noticed. Please get medical help right away."
        )
        effectiveScore >= 45 || report.tier == CareTier.LOW_COST_CLINIC -> TierVisual(
            color = ClearStepColors.Tier2Fg,
            bg = ClearStepColors.Tier2Bg,
            border = ClearStepColors.Tier2Border,
            badge = "VISIT A CLINIC",
            shortAction = "See a doctor soon",
            hint = "Not an immediate emergency, but a prompt clinic visit is recommended."
        )
        else -> TierVisual(
            color = ClearStepColors.Tier1Fg,
            bg = ClearStepColors.Tier1Bg,
            border = ClearStepColors.Tier1Border,
            badge = "HOME CARE",
            shortAction = "Rest & monitor",
            hint = "No urgent danger signs found. Rest and simple care at home look appropriate."
        )
    }

    val activeSteps = if (report.homeCareSteps.isNotEmpty()) {
        report.homeCareSteps.map { if (plainReading) it.plainText.ifBlank { it.text } else it.text }
    } else {
        listOf("Rest comfortably, drink clean fluids, and watch closely if symptoms get worse.")
    }
    val completedStepsCount = activeSteps.indices.count { checkedSteps[it] == true }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ClearStepColors.Canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        SubpageTopBar(
            title = "Your Care Guide",
            quickExitLabel = strings.quickExit,
            onBack = { requestExit("back") },
            onQuickExit = { requestExit("quick_exit") },
            trailingAction = {
                IconButton(onClick = onSpeakSummary) {
                    Icon(
                        Icons.AutoMirrored.Rounded.VolumeUp,
                        strings.listenAloud,
                        tint = ClearStepColors.Ink
                    )
                }
                IconButton(onClick = { onShareText(qrPayload) }) {
                    Icon(
                        Icons.Rounded.Share,
                        "Share summary",
                        tint = ClearStepColors.Ink
                    )
                }
            }
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Calm, Scannable Hero Verdict Card
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = ClearStepColors.Surface,
                border = BorderStroke(1.dp, ClearStepColors.Border),
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(visual.bg.copy(alpha = 0.65f), ClearStepColors.Surface)
                                )
                            )
                            .padding(horizontal = 18.dp, vertical = 16.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            // Top row: status badge + Simple toggle
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = visual.bg,
                                    border = BorderStroke(1.dp, visual.border)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(visual.color)
                                        )
                                        Text(
                                            text = visual.badge,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = visual.color,
                                            letterSpacing = 0.5.sp
                                        )
                                    }
                                }

                                Surface(
                                    onClick = onTogglePlain,
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (plainReading) ClearStepColors.TealSoft else ClearStepColors.Surface,
                                    border = BorderStroke(
                                        1.dp,
                                        if (plainReading) ClearStepColors.TealBorder else ClearStepColors.BorderStrong
                                    )
                                ) {
                                    Text(
                                        text = if (plainReading) "Simple words ✓" else "Simple words",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (plainReading) ClearStepColors.Teal else ClearStepColors.Body,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }

                            // Center row: urgency ring + headline & mascot
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                UrgencyRingGauge(
                                    score = if (animateIn) effectiveScore else 0,
                                    ringColor = visual.color
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = report.headline.ifBlank { "Your Care Summary" },
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ClearStepColors.Ink,
                                        lineHeight = 25.sp,
                                        letterSpacing = (-0.4).sp
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Image(
                                            painter = painterResource(R.drawable.mascot_certificate),
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(20.dp)
                                                .clip(CircleShape)
                                        )
                                        Text(
                                            text = if (report.isOfflineFallback) {
                                                "Offline guide"
                                            } else {
                                                "Educational guidance · Not a diagnosis"
                                            },
                                            fontSize = 11.5.sp,
                                            color = ClearStepColors.Muted,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }

                            // Plain, readable bottom-line summary
                            Text(
                                text = if (plainReading) {
                                    report.plainSummary.ifBlank { report.summary }
                                } else {
                                    report.summary
                                },
                                fontSize = 14.2.sp,
                                color = ClearStepColors.Body,
                                lineHeight = 21.sp
                            )

                            // Clear takeaway strip
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = visual.bg,
                                border = BorderStroke(1.dp, visual.border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (effectiveScore >= 60) Icons.Rounded.Warning else Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = visual.color,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = visual.hint,
                                        fontSize = 12.8.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = visual.color,
                                        lineHeight = 18.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Emergency Call Banner (high urgency)
            if (effectiveScore >= 60 || report.tier.rank >= CareTier.URGENT.rank) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = ClearStepColors.Tier3Bg,
                    border = BorderStroke(1.dp, ClearStepColors.Tier3Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Rounded.LocalHospital,
                                contentDescription = null,
                                tint = ClearStepColors.Tier3Fg,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Please get medical care soon",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = ClearStepColors.Tier3Fg
                            )
                        }
                        Text(
                            text = "Because the urgency level is $effectiveScore out of 100, speak with a doctor or emergency team instead of waiting at home.",
                            fontSize = 13.sp,
                            color = ClearStepColors.Body,
                            lineHeight = 19.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            EmergencyCallButton(
                                label = "Call $emergencyNumber ($countryLabel)",
                                onClick = { onDialNumber(emergencyNumber) },
                                modifier = Modifier.weight(1f)
                            )
                            val backup = if (altEmergencyNumber != emergencyNumber) altEmergencyNumber else "911"
                            EmergencyCallButton(
                                label = "Call $backup",
                                onClick = { onDialNumber(backup) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // 3. Groq AI + Open-Source Medical APIs transparency pill (no Google AI Overview)
            MedicalAiBadgeCard(sourcesCount = report.sources.size)

            // 3b. Safety Alerts (always visible upfront)
            if (report.safetyAlerts.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = ClearStepColors.WarnBg,
                    border = BorderStroke(1.dp, ClearStepColors.WarnBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = ClearStepColors.WarnFg,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Important Safety Notes",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = ClearStepColors.WarnFg
                            )
                        }
                        report.safetyAlerts.forEach { alert ->
                            BulletLine(text = alert, dotColor = ClearStepColors.WarnFg)
                        }
                    }
                }
            }

            // 4. Primary Action First: What You Should Do Now (interactive checklist)
            ReportSectionCard(
                icon = Icons.Rounded.Checklist,
                iconTint = visual.color,
                iconBg = visual.bg,
                title = "What to do next",
                subtitle = "Tap each step as you complete it",
                trailingText = if (completedStepsCount > 0) "$completedStepsCount/${activeSteps.size} done" else null
            ) {
                activeSteps.forEachIndexed { idx, step ->
                    val isDone = checkedSteps[idx] == true
                    val rowBg by animateColorAsState(
                        targetValue = if (isDone) ClearStepColors.Tier1Bg.copy(alpha = 0.7f) else ClearStepColors.Canvas,
                        animationSpec = tween(220),
                        label = "stepBg$idx"
                    )
                    Surface(
                        onClick = { checkedSteps[idx] = !isDone },
                        shape = RoundedCornerShape(14.dp),
                        color = rowBg,
                        border = BorderStroke(
                            1.dp,
                            if (isDone) ClearStepColors.Tier1Border else ClearStepColors.Border
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 1.dp)
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(if (isDone) ClearStepColors.Tier1Fg else visual.bg),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isDone) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = "Done",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                } else {
                                    Text(
                                        text = "${idx + 1}",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = visual.color
                                    )
                                }
                            }
                            Text(
                                text = step,
                                fontSize = 14.sp,
                                color = if (isDone) ClearStepColors.Muted else ClearStepColors.Ink,
                                lineHeight = 20.sp,
                                textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                if (report.prognosisTimeline.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ClearStepColors.TealSoft,
                        border = BorderStroke(1.dp, ClearStepColors.TealBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = ClearStepColors.Teal,
                                modifier = Modifier.padding(top = 2.dp).size(17.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Expected recovery",
                                    fontSize = 12.2.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ClearStepColors.Teal
                                )
                                Text(
                                    text = report.prognosisTimeline,
                                    fontSize = 13.sp,
                                    color = ClearStepColors.Body,
                                    lineHeight = 19.sp
                                )
                            }
                        }
                    }
                }
            }

            // 5. High-Visibility Red Flags Card
            if (report.urgentTriggers.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = ClearStepColors.Tier3Bg,
                    border = BorderStroke(1.dp, ClearStepColors.Tier3Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = ClearStepColors.Tier3Fg,
                                modifier = Modifier.size(19.dp)
                            )
                            Column {
                                Text(
                                    text = "Get urgent help if you notice",
                                    fontSize = 14.8.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ClearStepColors.Tier3Fg
                                )
                                Text(
                                    text = "Don't wait at home for these warning signs",
                                    fontSize = 11.8.sp,
                                    color = ClearStepColors.Body
                                )
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        report.urgentTriggers.take(5).forEach { flag ->
                            BulletLine(text = flag, dotColor = ClearStepColors.Tier3Fg)
                        }
                    }
                }
            }

            // 6. Plain-Language Possible Reasons (no S1/S2 chips!)
            if (report.possibleExplanations.isNotEmpty() || report.pathophysiology.isNotBlank()) {
                ReportSectionCard(
                    icon = Icons.Rounded.Lightbulb,
                    iconTint = ClearStepColors.Teal,
                    iconBg = ClearStepColors.TealSoft,
                    title = "Possible reasons",
                    subtitle = "Ideas to discuss with a doctor — not a confirmed diagnosis"
                ) {
                    report.possibleExplanations.forEach { exp ->
                        ExplanationCard(item = exp, animateIn = animateIn)
                    }

                    if (report.pathophysiology.isNotBlank()) {
                        Surface(
                            onClick = { showWhyBody = !showWhyBody },
                            shape = RoundedCornerShape(14.dp),
                            color = ClearStepColors.Canvas,
                            border = BorderStroke(1.dp, ClearStepColors.Border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Why this can happen in the body",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ClearStepColors.Ink
                                    )
                                    Icon(
                                        imageVector = if (showWhyBody) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = ClearStepColors.Muted,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                AnimatedVisibility(
                                    visible = showWhyBody,
                                    enter = expandVertically() + fadeIn(),
                                    exit = shrinkVertically() + fadeOut()
                                ) {
                                    Text(
                                        text = report.pathophysiology,
                                        fontSize = 13.2.sp,
                                        color = ClearStepColors.Body,
                                        lineHeight = 19.5.sp,
                                        modifier = Modifier.padding(top = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 7. What a Doctor May Check (only when present)
            if (report.diagnosticWorkup.isNotEmpty()) {
                ReportSectionCard(
                    icon = Icons.Rounded.Biotech,
                    iconTint = ClearStepColors.Teal,
                    iconBg = ClearStepColors.TealSoft,
                    title = "Tests a doctor may consider",
                    subtitle = "Simple checks that help confirm what is going on"
                ) {
                    report.diagnosticWorkup.forEach { w ->
                        BulletLine(text = w, dotColor = ClearStepColors.Teal)
                    }
                }
            }

            // 8. Helpful Questions to Ask
            if (report.pharmacistQuestions.isNotEmpty()) {
                ReportSectionCard(
                    icon = Icons.Rounded.CheckCircle,
                    iconTint = ClearStepColors.Tier1Fg,
                    iconBg = ClearStepColors.Tier1Bg,
                    title = "Questions to ask a clinic or pharmacy",
                    subtitle = "Save time and ask about affordable options"
                ) {
                    report.pharmacistQuestions.take(3).forEach { q ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = ClearStepColors.Teal,
                                modifier = Modifier.padding(top = 2.dp).size(16.dp)
                            )
                            Text(
                                text = q,
                                fontSize = 13.6.sp,
                                color = ClearStepColors.Body,
                                lineHeight = 19.5.sp,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // 8b. Live Verified Sources (WHO/CDC/NHS/Mayo/MedlinePlus/PubMed — clickable!)
            VerifiedSourcesCard(
                sources = report.sources,
                onOpenUrl = onOpenUrl
            )

            // 8c. Top-rated clinics & Google Maps Photos (only loads after user enters a city)
            NearbyCareCard(
                defaultQuery = when (report.tier) {
                    CareTier.URGENT, CareTier.URGENT_CRISIS -> "hospital emergency clinic"
                    CareTier.LOW_COST_CLINIC -> "clinic hospital"
                    CareTier.HOME -> "clinic pharmacy"
                },
                places = nearbyPlaces,
                locationLabel = nearbyLocationLabel,
                loading = nearbyLoading,
                error = nearbyError,
                serpapiMeta = serpapiMeta ?: report.serpapiMeta,
                onSearch = onFindNearbyCare,
                onDialNumber = onDialNumber,
                onOpenUrl = onOpenUrl
            )

            // 8d. Optional Educational Visual Reference Diagrams (WHO/CDC/NHS/DermNet)
            VisualGuidesCard(
                topic = report.possibleExplanations.firstOrNull()?.condition?.takeIf { it.isNotBlank() }
                    ?: report.headline.take(48),
                images = visualImages,
                loading = visualLoading,
                error = visualError,
                onLoad = onLoadVisualGuides,
                onOpenUrl = onOpenUrl
            )

            // 9. Doctor-Prep QR Card (Offline)
            Surface(
                onClick = { showQrSheet = true },
                shape = RoundedCornerShape(20.dp),
                color = ClearStepColors.Surface,
                border = BorderStroke(1.dp, ClearStepColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "Share at your clinic visit",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = ClearStepColors.Ink
                        )
                        Text(
                            text = "Tap to open a private offline QR code. No name, email, or phone number stored.",
                            fontSize = 12.6.sp,
                            color = ClearStepColors.Muted,
                            lineHeight = 18.sp
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, ClearStepColors.Border)
                    ) {
                        if (qrBitmap != null) {
                            Image(
                                bitmap = qrBitmap.asImageBitmap(),
                                contentDescription = "Doctor QR",
                                modifier = Modifier.size(56.dp).padding(4.dp)
                            )
                        } else {
                            Box(modifier = Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.QrCode2, null, tint = ClearStepColors.Ink, modifier = Modifier.size(34.dp))
                            }
                        }
                    }
                }
            }

            // 10. Ask a Follow-Up Question
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = ClearStepColors.Surface,
                border = BorderStroke(1.dp, ClearStepColors.TealBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(ClearStepColors.TealSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.ChatBubbleOutline,
                                contentDescription = null,
                                tint = ClearStepColors.Teal,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Still have a question?",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = ClearStepColors.Ink
                            )
                            Text(
                                text = "Ask anything about this care guide",
                                fontSize = 12.sp,
                                color = ClearStepColors.Muted
                            )
                        }
                    }

                    if (followupTurns.isEmpty()) {
                        val starters = listOf(
                            "When should I visit a clinic?",
                            "Affordable generic options?",
                            "What warning signs matter most?"
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            starters.forEach { prompt ->
                                Surface(
                                    onClick = { onSendFollowup(prompt) },
                                    shape = RoundedCornerShape(999.dp),
                                    color = ClearStepColors.TealSoft,
                                    border = BorderStroke(1.dp, ClearStepColors.TealBorder)
                                ) {
                                    Text(
                                        text = prompt,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ClearStepColors.Teal,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            followupTurns.forEach { turn ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = if (turn.isUser) Arrangement.End else Arrangement.Start
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(15.dp),
                                        color = if (turn.isUser) ClearStepColors.Teal else ClearStepColors.SurfaceSubtle,
                                        modifier = Modifier.fillMaxWidth(0.88f)
                                    ) {
                                        Text(
                                            text = turn.text,
                                            fontSize = 13.5.sp,
                                            color = if (turn.isUser) Color.White else ClearStepColors.Ink,
                                            lineHeight = 19.5.sp,
                                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (followupLoading) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = ClearStepColors.Teal,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Writing a clear answer…",
                                fontSize = 12.sp,
                                color = ClearStepColors.Muted
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = followupInput,
                            onValueChange = { followupInput = it.take(400) },
                            placeholder = { Text("Type a follow-up question…", fontSize = 13.2.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = ClearStepColors.Canvas,
                                unfocusedContainerColor = ClearStepColors.Canvas,
                                focusedBorderColor = ClearStepColors.Teal,
                                unfocusedBorderColor = ClearStepColors.BorderStrong
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            onClick = {
                                val q = followupInput.trim()
                                if (q.isNotEmpty() && !followupLoading) {
                                    followupInput = ""
                                    onSendFollowup(q)
                                }
                            },
                            shape = CircleShape,
                            color = if (followupInput.isNotBlank() && !followupLoading) {
                                ClearStepColors.Teal
                            } else {
                                ClearStepColors.BorderStrong
                            },
                            modifier = Modifier.size(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.Send,
                                    "Send follow-up",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 11. Collapsible "What you shared & technical details" (keeps main view effortless)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = ClearStepColors.Surface,
                border = BorderStroke(1.dp, ClearStepColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showDetails = !showDetails },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(ClearStepColors.SurfaceSubtle),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.VerifiedUser,
                                    contentDescription = null,
                                    tint = ClearStepColors.Body,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "Summary & doctor details",
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ClearStepColors.Ink
                                )
                                Text(
                                    text = "What you reported, safety checks & reference codes",
                                    fontSize = 11.8.sp,
                                    color = ClearStepColors.Muted
                                )
                            }
                        }
                        Icon(
                            imageVector = if (showDetails) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                            contentDescription = if (showDetails) "Collapse" else "Expand",
                            tint = ClearStepColors.Muted
                        )
                    }

                    AnimatedVisibility(
                        visible = showDetails,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(
                            modifier = Modifier.padding(top = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            HorizontalDivider(color = ClearStepColors.Border)

                            // What you told us
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "What you reported",
                                    fontSize = 12.8.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ClearStepColors.Ink
                                )
                                Text(
                                    text = report.subjective.ifBlank { query },
                                    fontSize = 13.sp,
                                    color = ClearStepColors.Body,
                                    lineHeight = 19.sp
                                )
                                if (report.affirmedSymptoms.isNotEmpty() || report.negatedSymptoms.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        report.affirmedSymptoms.take(5).forEach { s ->
                                            TinyTag(
                                                text = s.replace('_', ' '),
                                                bg = ClearStepColors.Tier2Bg,
                                                fg = ClearStepColors.Tier2Fg
                                            )
                                        }
                                        report.negatedSymptoms.take(5).forEach { s ->
                                            TinyTag(
                                                text = "No ${s.replace('_', ' ')}",
                                                bg = ClearStepColors.Tier1Bg,
                                                fg = ClearStepColors.Tier1Fg
                                            )
                                        }
                                    }
                                }
                            }

                            // Safety & check summary bars
                            SafetyChecksMiniCard(
                                report = report,
                                animateIn = showDetails,
                                onOpenAudit = { showAuditSheet = true }
                            )

                            // Clinical protocols
                            if (report.activeProtocols.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Medical protocols checked",
                                        fontSize = 12.4.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ClearStepColors.Ink
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        report.activeProtocols.forEach { proto ->
                                            TinyTag(
                                                text = proto,
                                                bg = ClearStepColors.TealSoft,
                                                fg = ClearStepColors.Teal
                                            )
                                        }
                                    }
                                }
                            }

                            // ICD-11 / SNOMED CT reference codes
                            if (report.icd11Ref.isNotBlank() || report.snomedRef.isNotBlank()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Reference codes (for doctors only)",
                                        fontSize = 12.4.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ClearStepColors.Ink
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (report.snomedRef.isNotBlank()) {
                                            CodeCard("SNOMED CT", report.snomedRef, Modifier.weight(1f))
                                        }
                                        if (report.icd11Ref.isNotBlank()) {
                                            CodeCard("ICD-11", report.icd11Ref, Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 12. Disclaimer + mandatory bold red warning
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = report.disclaimer,
                    fontSize = 11.sp,
                    color = ClearStepColors.Muted,
                    textAlign = TextAlign.Center,
                    lineHeight = 15.5.sp
                )
                Text(
                    text = "Avoid: making legal or medical decisions.",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = ClearStepColors.Tier3Fg,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(Modifier.height(6.dp))
        }

        // Fixed dual bottom CTA bar with subtle top divider
        Surface(
            color = ClearStepColors.Canvas,
            tonalElevation = 0.dp
        ) {
            Column {
                HorizontalDivider(color = ClearStepColors.Border)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onPrintPdf,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, ClearStepColors.BorderStrong),
                        modifier = Modifier
                            .weight(0.95f)
                            .height(52.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Print,
                            contentDescription = null,
                            tint = ClearStepColors.Ink,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = strings.printPdf,
                            color = ClearStepColors.Ink,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                    GradientActionButton(
                        text = strings.createQr,
                        leadingIcon = Icons.Rounded.QrCode2,
                        onClick = { showQrSheet = true },
                        modifier = Modifier.weight(1.2f)
                    )
                }
            }
        }
    }

    // Mandatory Serious Prototype Notice before leaving Report to Home or exiting app
    if (showExitNotice) {
        AlertDialog(
            onDismissRequest = { /* Mandatory checkbox confirmation — cannot dismiss outside/back */ },
            properties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false
            ),
            containerColor = ClearStepColors.Surface,
            shape = RoundedCornerShape(24.dp),
            icon = {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .background(ClearStepColors.Tier3Bg)
                        .padding(3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = ClearStepColors.Tier3Bg,
                        border = BorderStroke(1.5.dp, ClearStepColors.Tier3Border),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.Warning,
                                contentDescription = "Serious warning",
                                tint = ClearStepColors.Tier3Fg,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                }
            },
            title = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = ClearStepColors.Tier3Bg,
                        border = BorderStroke(1.dp, ClearStepColors.Tier3Border)
                    ) {
                        Text(
                            text = "IMPORTANT WARNING",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = ClearStepColors.Tier3Fg,
                            letterSpacing = 0.8.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = "Not Real Medical Advice",
                        fontSize = 19.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = ClearStepColors.Ink,
                        textAlign = TextAlign.Center
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ClearStepColors.Tier3Bg,
                        border = BorderStroke(1.dp, ClearStepColors.Tier3Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = ClearStepColors.Tier3Fg,
                                modifier = Modifier.padding(top = 1.dp).size(16.dp)
                            )
                            Text(
                                text = "Do not use this prototype to diagnose, treat, or delay seeing a qualified doctor or emergency services.",
                                fontSize = 12.6.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ClearStepColors.Tier3Fg,
                                lineHeight = 17.5.sp
                            )
                        }
                    }

                    Surface(
                        onClick = { exitNoticeChecked = !exitNoticeChecked },
                        shape = RoundedCornerShape(14.dp),
                        color = if (exitNoticeChecked) ClearStepColors.SurfaceSubtle else ClearStepColors.Canvas,
                        border = BorderStroke(
                            1.5.dp,
                            if (exitNoticeChecked) ClearStepColors.Ink else ClearStepColors.Tier3Border
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Checkbox(
                                checked = exitNoticeChecked,
                                onCheckedChange = { exitNoticeChecked = it },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = ClearStepColors.Tier3Fg,
                                    uncheckedColor = ClearStepColors.Tier3Fg
                                )
                            )
                            Text(
                                text = "I understand and agree that ClearStep is an educational hackathon prototype — not a real medical tool — and I will not rely on its advice for medical decisions.",
                                fontSize = 12.8.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ClearStepColors.Ink,
                                lineHeight = 18.sp,
                                modifier = Modifier.padding(top = 6.dp, end = 6.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val action = pendingExitAction
                        showExitNotice = false
                        exitNoticeChecked = false
                        pendingExitAction = null
                        if (action == "quick_exit") onQuickExit() else onBack()
                    },
                    enabled = exitNoticeChecked,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ClearStepColors.Tier3Fg,
                        contentColor = Color.White,
                        disabledContainerColor = ClearStepColors.BorderStrong,
                        disabledContentColor = ClearStepColors.Muted
                    )
                ) {
                    Text("I Understand & Exit", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showExitNotice = false
                        exitNoticeChecked = false
                        pendingExitAction = null
                    }
                ) {
                    Text("Stay on Report", color = ClearStepColors.Body, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    // Verification Audit Trace Sheet
    if (showAuditSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAuditSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = ClearStepColors.Surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Shield, null, tint = ClearStepColors.Teal)
                    Text(
                        "Safety & Quality Audit",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = ClearStepColors.Ink
                    )
                }
                if (report.modelUsed.isNotBlank()) {
                    Text(
                        "Model: ${report.modelUsed}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.5.sp,
                        color = ClearStepColors.Teal,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AuditMiniKpi("Verified", "${report.audit.claimsVerified}/${report.audit.claimsTotal}", Modifier.weight(1f))
                    AuditMiniKpi("Bad URLs", "${report.audit.strippedUrls}", Modifier.weight(1f))
                    AuditMiniKpi("Rules", "${report.audit.rulesEvaluated}", Modifier.weight(1f))
                    AuditMiniKpi("Time", "${report.audit.totalLatencyMs}ms", Modifier.weight(1f))
                }
                HorizontalDivider(color = ClearStepColors.Border)
                report.audit.stages.forEach { st ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${st.stage} · ${st.label}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ClearStepColors.Ink
                            )
                            Text(st.detail, fontSize = 11.5.sp, color = ClearStepColors.Muted)
                        }
                        Text(
                            "${st.status} · ${st.latencyMs}ms",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = ClearStepColors.Teal
                        )
                    }
                }
                if (report.audit.unavailableSources.isNotEmpty()) {
                    Text(
                        "Temporarily unavailable (not fabricated): ${report.audit.unavailableSources.joinToString(", ")}",
                        fontSize = 11.5.sp,
                        color = ClearStepColors.WarnFg
                    )
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }

    // Offline Doctor-Prep QR Sheet
    if (showQrSheet) {
        ModalBottomSheet(
            onDismissRequest = { showQrSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = ClearStepColors.Surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "Offline Doctor-Prep QR",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = ClearStepColors.Ink
                )
                Text(
                    "Any clinic phone camera can scan this offline — no name, email, or phone number stored.",
                    fontSize = 13.sp,
                    color = ClearStepColors.Muted,
                    textAlign = TextAlign.Center,
                    lineHeight = 19.sp
                )
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, ClearStepColors.BorderStrong),
                    shadowElevation = 2.dp
                ) {
                    if (qrBitmap != null) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "Scannable QR",
                            modifier = Modifier.size(220.dp).padding(14.dp)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ClearStepColors.Canvas,
                    border = BorderStroke(1.dp, ClearStepColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        qrPayload,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.5.sp,
                        color = ClearStepColors.Body,
                        lineHeight = 14.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { onShareText(qrPayload) },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("Share Text", color = ClearStepColors.Ink, fontWeight = FontWeight.SemiBold)
                    }
                    GradientActionButton(
                        text = strings.printPdf,
                        onClick = onPrintPdf,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    "Generated on-device · Zero bytes uploaded.",
                    fontSize = 11.sp,
                    color = ClearStepColors.Muted
                )
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

private data class TierVisual(
    val color: Color,
    val bg: Color,
    val border: Color,
    val badge: String,
    val shortAction: String,
    val hint: String
)

@Composable
private fun EmergencyCallButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = ClearStepColors.Tier3Fg,
        modifier = modifier.height(42.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Call, null, tint = Color.White, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, fontSize = 11.8.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
    }
}

@Composable
private fun UrgencyRingGauge(score: Int, ringColor: Color) {
    val sweepTarget = (score.coerceIn(0, 100) / 100f) * 360f
    val animSweep by animateFloatAsState(
        targetValue = sweepTarget,
        animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing),
        label = "urgencyRing"
    )
    Box(modifier = Modifier.size(84.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(84.dp)) {
            val stroke = 9.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = Color(0xFFE7E4DC),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            drawArc(
                color = ringColor,
                startAngle = -90f,
                sweepAngle = animSweep,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$score",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = ClearStepColors.Ink,
                lineHeight = 24.sp
            )
            Text(
                text = "OF 100",
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                color = ClearStepColors.Muted,
                letterSpacing = 0.5.sp
            )
        }
    }
}

@Composable
private fun ReportSectionCard(
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    title: String,
    subtitle: String? = null,
    trailingText: String? = null,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ClearStepColors.Surface,
        border = BorderStroke(1.dp, ClearStepColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(iconBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
                    }
                    Column {
                        Text(
                            text = title,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = ClearStepColors.Ink
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                fontSize = 11.8.sp,
                                color = ClearStepColors.Muted,
                                lineHeight = 15.sp
                            )
                        }
                    }
                }
                if (!trailingText.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = ClearStepColors.Tier1Bg
                    ) {
                        Text(
                            text = trailingText,
                            fontSize = 10.8.sp,
                            fontWeight = FontWeight.Bold,
                            color = ClearStepColors.Tier1Fg,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            content()
        }
    }
}

@Composable
private fun BulletLine(text: String, dotColor: Color) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .padding(top = 7.dp)
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = text,
            fontSize = 13.5.sp,
            color = ClearStepColors.Body,
            lineHeight = 19.5.sp,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ExplanationCard(
    item: PossibleExplanation,
    animateIn: Boolean
) {
    val (barColor, badgeBg, defaultFrac) = when (item.likelihood) {
        "Likely" -> Triple(ClearStepColors.Teal, ClearStepColors.TealSoft, 0.80f)
        "Less likely" -> Triple(ClearStepColors.Muted, ClearStepColors.SurfaceSubtle, 0.30f)
        else -> Triple(ClearStepColors.Tier2Fg, ClearStepColors.Tier2Bg, 0.55f)
    }
    val frac = item.likelihoodPercent?.let { (it.coerceIn(5, 85) / 100f) } ?: defaultFrac
    val animFrac by animateFloatAsState(
        targetValue = if (animateIn) frac else 0f,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = item.condition
    )

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ClearStepColors.Canvas,
        border = BorderStroke(1.dp, ClearStepColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.condition,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = ClearStepColors.Ink,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Surface(shape = RoundedCornerShape(999.dp), color = badgeBg) {
                    Text(
                        text = item.likelihoodPercent?.let { "$it% · ${item.likelihood}" } ?: item.likelihood,
                        fontSize = 10.8.sp,
                        fontWeight = FontWeight.Bold,
                        color = barColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xFFE7E4DC))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animFrac)
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(barColor)
                )
            }
            if (item.supportingEvidence.isNotBlank()) {
                Text(
                    text = item.supportingEvidence,
                    fontSize = 13.2.sp,
                    color = ClearStepColors.Body,
                    lineHeight = 19.sp
                )
            }
            if (item.differentiatingFeatures.isNotBlank()) {
                Text(
                    text = "How it differs: ${item.differentiatingFeatures}",
                    fontSize = 12.2.sp,
                    color = ClearStepColors.Muted,
                    lineHeight = 17.5.sp
                )
            }
        }
    }
}

@Composable
private fun CodeCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = ClearStepColors.Canvas,
        border = BorderStroke(1.dp, ClearStepColors.Border),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    Icons.Rounded.MedicalInformation,
                    null,
                    tint = ClearStepColors.Teal,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    label,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = ClearStepColors.Teal,
                    letterSpacing = 0.5.sp
                )
            }
            Text(
                value,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                color = ClearStepColors.Ink,
                lineHeight = 15.sp
            )
        }
    }
}

@Composable
private fun TinyTag(text: String, bg: Color, fg: Color) {
    Surface(shape = RoundedCornerShape(999.dp), color = bg) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun SafetyChecksMiniCard(
    report: TriageResponse,
    animateIn: Boolean,
    onOpenAudit: () -> Unit
) {
    val claimsTotal = report.audit.claimsTotal.coerceAtLeast(1)
    val claimsRatio = (report.audit.claimsVerified.toFloat() / claimsTotal.toFloat()).coerceIn(0f, 1f)
    val activeCount = report.affirmedSymptoms.size
    val negatedCount = report.negatedSymptoms.size
    val alertCount = report.safetyAlerts.size
    val signalTotal = (activeCount + negatedCount + alertCount).coerceAtLeast(1)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ClearStepColors.Canvas,
        border = BorderStroke(1.dp, ClearStepColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "How ClearStep checked this",
                    fontSize = 12.6.sp,
                    fontWeight = FontWeight.Bold,
                    color = ClearStepColors.Ink
                )
                Text(
                    "Full audit ›",
                    fontSize = 11.8.sp,
                    fontWeight = FontWeight.Bold,
                    color = ClearStepColors.Teal,
                    modifier = Modifier.clickable(onClick = onOpenAudit)
                )
            }
            MetricBarRow(
                label = "Safety rules reviewed",
                valueText = "${report.audit.rulesEvaluated} rules",
                fraction = if (animateIn) 1f else 0f,
                barColor = ClearStepColors.Tier1Fg
            )
            MetricBarRow(
                label = "Guidance verified",
                valueText = "${report.audit.claimsVerified}/${report.audit.claimsTotal}",
                fraction = if (animateIn) claimsRatio else 0f,
                barColor = ClearStepColors.Teal
            )
            if (activeCount + negatedCount + alertCount > 0) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp))
                ) {
                    var x = 0f
                    listOf(
                        activeCount to ClearStepColors.Tier2Fg,
                        negatedCount to ClearStepColors.Tier1Fg,
                        alertCount to ClearStepColors.Tier3Fg
                    ).forEach { (count, col) ->
                        if (count > 0) {
                            val w = (count.toFloat() / signalTotal.toFloat()) * size.width
                            drawRect(color = col, topLeft = Offset(x, 0f), size = Size(w, size.height))
                            x += w
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LegendDot(ClearStepColors.Tier2Fg, "Reported ($activeCount)")
                    LegendDot(ClearStepColors.Tier1Fg, "Ruled out ($negatedCount)")
                    if (alertCount > 0) LegendDot(ClearStepColors.Tier3Fg, "Alerts ($alertCount)")
                }
            }
            if (report.whyThisTier.isNotBlank()) {
                Text(
                    report.whyThisTier,
                    fontSize = 11.8.sp,
                    color = ClearStepColors.Muted,
                    lineHeight = 16.5.sp
                )
            }
        }
    }
}

@Composable
private fun MetricBarRow(label: String, valueText: String, fraction: Float, barColor: Color) {
    val animFrac by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = tween(650, easing = FastOutSlowInEasing),
        label = label
    )
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 12.sp, color = ClearStepColors.Body, fontWeight = FontWeight.Medium)
            Text(valueText, fontFamily = FontFamily.Monospace, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ClearStepColors.Ink)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(ClearStepColors.SurfaceSubtle)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animFrac)
                    .height(7.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(barColor)
            )
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = ClearStepColors.Body)
    }
}

@Composable
private fun AuditMiniKpi(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = ClearStepColors.Canvas,
        border = BorderStroke(1.dp, ClearStepColors.Border),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, fontFamily = FontFamily.Monospace, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = ClearStepColors.Ink)
            Text(label, fontSize = 10.sp, color = ClearStepColors.Muted)
        }
    }
}

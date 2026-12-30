package com.tensormind.clearstep.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tensormind.clearstep.R
import com.tensormind.clearstep.ui.components.GradientActionButton
import com.tensormind.clearstep.ui.components.SubpageTopBar
import com.tensormind.clearstep.ui.theme.ClearStepColors

/**
 * First-launch consent gate requiring explicit agreement before entering the main app.
 */
@Composable
fun ConsentGateScreen(
    onOpenTerms: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onAgreeAndContinue: () -> Unit
) {
    var agreed by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ClearStepColors.Canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "ClearStep · Before We Begin",
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = ClearStepColors.Ink
        )

        Spacer(Modifier.height(14.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(R.drawable.mascot_shield),
                contentDescription = "ClearStep privacy & safety shield",
                contentScale = ContentScale.Fit,
                modifier = Modifier.height(126.dp)
            )

            Spacer(Modifier.height(10.dp))

            Text(
                text = "Terms & Privacy",
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
                color = ClearStepColors.Ink
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Please review and accept these safety & privacy commitments before using ClearStep.",
                fontSize = 13.5.sp,
                color = ClearStepColors.Muted,
                textAlign = TextAlign.Center,
                lineHeight = 19.sp
            )

            Spacer(Modifier.height(18.dp))

            ConsentSummaryCard(
                icon = Icons.Rounded.Warning,
                iconTint = ClearStepColors.Tier3Fg,
                iconBg = ClearStepColors.Tier3Bg,
                title = "Educational Guidance, Not a Doctor",
                body = "ClearStep does not diagnose diseases, prescribe doses, or replace licensed clinicians. In an emergency, call local emergency services immediately."
            )
            Spacer(Modifier.height(10.dp))
            ConsentSummaryCard(
                icon = Icons.Rounded.Lock,
                iconTint = ClearStepColors.Teal,
                iconBg = ClearStepColors.TealSoft,
                title = "On-Device History · Zero Cloud Account",
                body = "No email, password, or ad tracking. Past checks are saved only inside private storage on this phone so you can revisit them — and you can delete or pause History anytime."
            )
            Spacer(Modifier.height(10.dp))
            ConsentSummaryCard(
                icon = Icons.Rounded.CheckCircle,
                iconTint = ClearStepColors.Tier1Fg,
                iconBg = ClearStepColors.Tier1Bg,
                title = "Verified Public Medical Sources",
                body = "Online lookups cite U.S. NLM (MedlinePlus, RxNorm, PubMed), openFDA public-domain labels, and WHO guidance. Offline mode uses bundled summaries."
            )

            Spacer(Modifier.height(14.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onOpenTerms) {
                    Icon(Icons.Rounded.Description, null, tint = ClearStepColors.Teal, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Read Terms",
                        color = ClearStepColors.Teal,
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = TextDecoration.Underline
                    )
                }
                Text("·", color = ClearStepColors.Muted)
                TextButton(onClick = onOpenPrivacy) {
                    Icon(Icons.Rounded.Lock, null, tint = ClearStepColors.Teal, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Read Privacy Policy",
                        color = ClearStepColors.Teal,
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = TextDecoration.Underline
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = ClearStepColors.Surface,
            border = BorderStroke(1.dp, if (agreed) ClearStepColors.TealBorder else ClearStepColors.BorderStrong),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { agreed = !agreed }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = agreed,
                    onCheckedChange = { agreed = it },
                    colors = CheckboxDefaults.colors(
                        checkedColor = ClearStepColors.Teal,
                        uncheckedColor = ClearStepColors.Muted,
                        checkmarkColor = Color.White
                    )
                )
                Text(
                    text = "I understand ClearStep is educational (not a diagnosis) and agree to the Terms of Use & Privacy Policy.",
                    fontSize = 12.2.sp,
                    color = ClearStepColors.Ink,
                    lineHeight = 16.5.sp,
                    modifier = Modifier.padding(end = 10.dp)
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        GradientActionButton(
            text = "Agree & Continue",
            trailingIcon = Icons.AutoMirrored.Rounded.ArrowForward,
            enabled = agreed,
            onClick = onAgreeAndContinue,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ConsentSummaryCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    iconBg: Color,
    title: String,
    body: String
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ClearStepColors.Surface,
        border = BorderStroke(1.dp, ClearStepColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = iconBg,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier
                        .padding(7.dp)
                        .size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontSize = 13.8.sp, fontWeight = FontWeight.Bold, color = ClearStepColors.Ink)
                Spacer(Modifier.height(3.dp))
                Text(body, fontSize = 12.2.sp, color = ClearStepColors.Body, lineHeight = 17.sp)
            }
        }
    }
}

/**
 * Full Terms of Use & Privacy Policy reader page (tabbed).
 */
@Composable
fun LegalScreen(
    initialTab: Int = 0, // 0 = Terms, 1 = Privacy
    quickExitLabel: String,
    onBack: () -> Unit,
    onQuickExit: () -> Unit
) {
    var activeTab by remember(initialTab) { mutableIntStateOf(initialTab) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ClearStepColors.Canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        SubpageTopBar(
            title = "Terms & Privacy",
            quickExitLabel = quickExitLabel,
            onBack = onBack,
            onQuickExit = onQuickExit
        )

        // Clean segmented tab bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 6.dp)
                .background(ClearStepColors.SurfaceSubtle, RoundedCornerShape(12.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            LegalTabButton(
                label = "Terms of Use",
                selected = activeTab == 0,
                onClick = { activeTab = 0 },
                modifier = Modifier.weight(1f)
            )
            LegalTabButton(
                label = "Privacy Policy",
                selected = activeTab == 1,
                onClick = { activeTab = 1 },
                modifier = Modifier.weight(1f)
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Effective Date: December 30, 2026 · Version 1.0",
                fontSize = 11.5.sp,
                color = ClearStepColors.Muted,
                fontWeight = FontWeight.Medium
            )

            if (activeTab == 0) {
                LegalBlock(
                    title = "1. Educational Purpose Only",
                    body = "ClearStep provides general health-access information, cost-aware next steps, and links to trusted public health sources. It is NOT a licensed healthcare provider, medical device, diagnosis tool, or prescription service."
                )
                LegalBlock(
                    title = "2. Emergency Care Disclaimer",
                    body = "If you believe you or someone else may be facing a medical or mental health emergency (such as crushing chest pain, stroke signs, severe breathing trouble, heavy bleeding, poisoning, or thoughts of self-harm), contact your local emergency services immediately. Free confidential crisis directory: findahelpline.com."
                )
                LegalBlock(
                    title = "3. No Medication Dosing",
                    body = "Generic ingredient lookups (via RxNorm & openFDA) help you discuss lower-cost options and duplicate ingredients with a licensed pharmacist or doctor. ClearStep never prescribes medications or dosages — never stop or change prescribed medicine without professional advice."
                )
                LegalBlock(
                    title = "4. Public Sources & Attribution",
                    body = "This product uses publicly available data from the U.S. National Library of Medicine (NLM), National Institutes of Health, Department of Health and Human Services; NLM is not responsible for the product and does not endorse or recommend this or any other product. Also cites openFDA public-domain labeling and WHO & World Bank (2025) resources."
                )
                LegalBlock(
                    title = "5. Acceptable Use",
                    body = "Use ClearStep responsibly for personal or family educational access. Do not attempt to abuse upstream public APIs, bypass safety checks, or rely on ClearStep as a replacement for professional clinical judgment."
                )
            } else {
                LegalBlock(
                    title = "1. Zero Accounts & Minimal Telemetry",
                    body = "ClearStep does not require an email address, phone number, password, or profile, and contains no advertising SDKs or third-party trackers. Our backend records minimal operational metadata strictly for reliability, security, and performance analytics. Symptom text, medicine names, and quiz answers are never saved in server databases or logs."
                )
                LegalBlock(
                    title = "2. On-Device History (Strictly Local)",
                    body = "Your past health checks are saved ONLY inside ClearStep's private internal app folder on your own device so you can reopen reports anytime. Cloud backup is disabled (allowBackup=false). You can delete individual items, clear all history, or turn off \"Save History Locally\" inside the History screen."
                )
                LegalBlock(
                    title = "3. Online Processing & Security",
                    body = "When online and connected to the ClearStep Cloudflare Worker proxy, your question is sent over HTTPS strictly to check public medical registries (MedlinePlus, PubMed, RxNorm, openFDA) and generate a verified summary. Symptom text and medicine names are never stored in Worker databases or written to server logs. Operational security metadata is stored strictly in locked backend-only Firebase storage with client access disabled."
                )
                LegalBlock(
                    title = "4. Shared-Device Safety Controls",
                    body = "• Screen Privacy Shield (FLAG_SECURE) blocks screenshots and hides screens in the Android Recents switcher (toggleable in Offline Guides).\n• Quick Exit clears active in-memory session state, stops speech playback, and closes the app task immediately."
                )
                LegalBlock(
                    title = "5. Offline QR Privacy",
                    body = "Doctor-Prep QR codes are generated 100% on-device using ZXing without uploading anything. QR payloads omit names, emails, and phone numbers — you choose if and when to show them to a clinician."
                )
                LegalBlock(
                    title = "6. Permissions Used",
                    body = "• Internet & Network State: optional online registry checks.\n• Microphone (optional, only if you tap Speak): native Android speech-to-text.\n• Zero camera, location, contacts, or external storage permissions."
                )
                LegalBlock(
                    title = "7. Security, Fraud Prevention & Rate Limiting",
                    body = "To protect service availability, prevent abuse/fraud, and enforce API rate limits, our backend records the request IP address (paired with a salted SHA-256 key and internal generated handle), basic device type (manufacturer, model, and OS version — never IMEI, serial number, phone number, or advertising ID), API route/status/latency, and approximate time spent per app section in locked backend-only storage. Symptom text, medicine names, and quiz answers are never persisted in these logs."
                )
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun LegalTabButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(9.dp),
        color = if (selected) ClearStepColors.Surface else Color.Transparent,
        shadowElevation = if (selected) 1.dp else 0.dp,
        modifier = modifier.height(38.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) ClearStepColors.Ink else ClearStepColors.Muted
            )
        }
    }
}

@Composable
private fun LegalBlock(title: String, body: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ClearStepColors.Surface,
        border = BorderStroke(1.dp, ClearStepColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(title, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = ClearStepColors.Ink)
            Text(body, fontSize = 13.sp, color = ClearStepColors.Body, lineHeight = 19.sp)
        }
    }
}

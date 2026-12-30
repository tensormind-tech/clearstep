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
                text = "Effective Date: December 30, 2026 · Version 2.0 · Hackathon Prototype Draft",
                fontSize = 11.5.sp,
                color = ClearStepColors.Muted,
                fontWeight = FontWeight.Medium
            )

            if (activeTab == 0) {
                LegalBlock(
                    title = "1. Acceptance, Eligibility & Age",
                    body = "By using ClearStep, you agree to these Terms of Use and the Privacy Policy. ClearStep is intended for users aged 13 and older. Any health lookup involving a child or minor under 18 must be performed and supervised by a parent or legal guardian, who remains solely responsible for seeking pediatric care. If you do not agree, do not use the app."
                )
                LegalBlock(
                    title = "2. Educational Hackathon Prototype — Not Medical Advice",
                    body = "ClearStep is an educational software prototype created for healthcare-access exploration and hackathon demonstration. It is NOT a licensed physician, nurse, pharmacist, hospital, telehealth provider, or regulated medical device (SaMD), and using it does NOT create a doctor-patient relationship."
                )
                LegalBlock(
                    title = "3. No Diagnosis, Prescribing, or Dosing",
                    body = "Care levels (Home Care, Visit a Clinic, Urgent), urgency gauges, possible reasons, and quiz match percentages are heuristic educational cues designed solely to help you prepare questions for a licensed clinician. They are NOT confirmed medical diagnoses, medical clearance, prescriptions, or dosing instructions. Never start, stop, delay, or alter prescribed treatment based on ClearStep."
                )
                LegalBlock(
                    title = "4. Emergency & Mental Health Crisis Disclaimer",
                    body = "If you or someone else may be experiencing a medical or mental health emergency — including chest pain or pressure, trouble breathing, stroke signs (face drooping, arm weakness, slurred speech), severe bleeding, loss of consciousness, poisoning, severe allergic reaction, high fever in an infant, or thoughts of self-harm — stop using this app and call your local emergency number (e.g., 112 / 911) immediately. Free confidential global crisis directory: findahelpline.com."
                )
                LegalBlock(
                    title = "5. AI Limitations, Errors & Hallucination Risk",
                    body = "Online summaries use large language models (Groq) grounded in public medical APIs. AI systems can still produce inaccurate, incomplete, outdated, biased, or illogical statements — and may miss atypical or life-threatening presentations that bypass automated safety rules. Always verify health information independently with a qualified healthcare professional."
                )
                LegalBlock(
                    title = "6. Medicine & Regional Brand Lookup Disclaimer",
                    body = "Medicine lookups (via RxNorm, openFDA, DailyMed, and optional web resolution for regional brand names) are for general educational reference only. Automated lookups may miss multi-ingredient combinations, regional formulation differences, allergies, pregnancy/pediatric contraindications, kidney/liver limits, or drug interactions. Always confirm exact active ingredients and safe dosing on the physical package and with a licensed pharmacist."
                )
                LegalBlock(
                    title = "7. Clinic Directories, Maps, Photos & External Links",
                    body = "Top-rated clinic listings, ratings, review counts, opening hours, phone numbers, directions, websites, and clinic photos come from third-party directory providers (Google Maps via SerpApi). ClearStep does not inspect, license, endorse, or verify any listed facility, clinician, rating, or current operating status. Always call ahead to confirm hours, cost, and emergency capability. External links are governed by those third parties' own terms and privacy policies."
                )
                LegalBlock(
                    title = "8. Educational Visual Reference Diagrams",
                    body = "Optional reference images fetched from public health and educational sources are shown strictly for general learning. Never attempt to self-diagnose rashes, burns, wounds, or other conditions by comparing photos online."
                )
                LegalBlock(
                    title = "9. Offline Guides & Currency of Information",
                    body = "Offline care guides and SOS first-aid checklists are static bundled summaries. Medical guidelines change over time, and ClearStep does not guarantee that offline or online summaries reflect the most recent clinical standard of care in your country."
                )
                LegalBlock(
                    title = "10. Acceptable Use & Rate Limits",
                    body = "You agree not to: (a) enter another person's sensitive personal identifiers without permission; (b) submit unlawful, abusive, or non-health spam content; (c) attempt to scrape, overload, reverse-engineer, spoof network headers, or bypass safety rules, cooldowns, or API quotas; or (d) deploy or represent ClearStep as a clinical diagnostic tool to real patients. ClearStep may throttle, suspend, or block abusive traffic at any time."
                )
                LegalBlock(
                    title = "11. Public Sources & Attribution",
                    body = "This product uses publicly available data from the U.S. National Library of Medicine (NLM), National Institutes of Health, Department of Health and Human Services (MedlinePlus, RxNorm, PubMed, DailyMed); NLM is not responsible for the product and does not endorse or recommend this or any other product. ClearStep also references openFDA public-domain labeling, HHS MyHealthfinder, EuropePMC, WHO & World Bank resources, and third-party educational sites linked directly in sources."
                )
                LegalBlock(
                    title = "12. Disclaimer of Warranties (\"As Is\")",
                    body = "TO THE MAXIMUM EXTENT PERMITTED BY APPLICABLE LAW, CLEARSTEP AND ITS CREATORS PROVIDE THE APP, BACKEND PROXY, AND ALL CONTENT \"AS IS\" AND \"AS AVAILABLE\", WITHOUT WARRANTIES OF ANY KIND — EXPRESS, IMPLIED, OR STATUTORY — INCLUDING ACCURACY, RELIABILITY, COMPLETENESS, CONTINUOUS AVAILABILITY, MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE, OR NON-INFRINGEMENT."
                )
                LegalBlock(
                    title = "13. Limitation of Liability & Assumption of Risk",
                    body = "You acknowledge that relying on an educational prototype for health decisions carries risk. TO THE MAXIMUM EXTENT PERMITTED BY APPLICABLE LAW, CLEARSTEP AND ITS CONTRIBUTORS SHALL NOT BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, CONSEQUENTIAL, OR PUNITIVE DAMAGES, INCLUDING PERSONAL INJURY, DELAYED OR MISSED CARE, MEDICATION ERRORS, DATA LOSS, OR THIRD-PARTY SERVICE OUTAGES, ARISING FROM YOUR USE OF OR INABILITY TO USE THE APP. Some jurisdictions do not allow certain exclusions (such as liability for death, bodily injury caused by negligence, or mandatory statutory consumer rights); in those jurisdictions, liability is limited to the minimum extent permitted by law."
                )
                LegalBlock(
                    title = "14. Updates, Discontinuation & Severability",
                    body = "ClearStep may update these Terms, modify features, change API limits, or discontinue prototype endpoints at any time. Continued use after updates constitutes acceptance. If any provision is held unenforceable, the remaining provisions stay in full effect. These Terms remain subject to mandatory laws of your jurisdiction; formal review by a licensed healthcare attorney is recommended prior to any public commercial release."
                )
            } else {
                LegalBlock(
                    title = "1. Zero Accounts & No Advertising SDKs",
                    body = "ClearStep requires no account, email, phone number, password, or cloud profile, and contains zero advertising SDKs, ad identifiers, or behavioral cross-app tracking. This Privacy Policy explains how both local on-device data and minimal online operational data are handled."
                )
                LegalBlock(
                    title = "2. Data You Provide & Transient Processing",
                    body = "• Symptom text, medicine names, follow-up answers, and quiz answers: processed transiently over HTTPS only to check public medical registries and produce your response. They are NOT saved in backend databases or server logs.\n• Optional profile (age, gender, country): stored locally on your phone and sent only during active online checks so safety rules and medical results exclude biologically irrelevant or age-inappropriate suggestions."
                )
                LegalBlock(
                    title = "3. On-Device History (Strictly Local)",
                    body = "Past health checks are stored ONLY inside ClearStep's private app storage on this device. Android cloud backup is disabled (allowBackup=false). You can delete individual items, wipe all history, or turn off \"Save History Locally\" inside the History screen anytime."
                )
                LegalBlock(
                    title = "4. Service Providers & Third-Party Processing",
                    body = "When online, ClearStep routes requests through its HTTPS Cloudflare Worker proxy to:\n• Cloudflare (edge routing, security headers, temporary key-free response caching).\n• Groq (transient LLM inference for intake, summarization, and quality checks).\n• Public medical APIs (U.S. NLM MedlinePlus/RxNorm/PubMed, DailyMed, HHS MyHealthfinder, EuropePMC, openFDA).\n• SerpApi (strictly when you use city-based clinic search/photos, visual reference diagrams, or fallback regional brand-ingredient lookup).\n• Google Firebase (locked backend-only storage for operational telemetry and API rate-limit state; zero direct client access).\nClearStep does NOT sell personal data to data brokers or advertisers."
                )
                LegalBlock(
                    title = "5. City Search & Location Privacy",
                    body = "ClearStep requests NO device GPS or precise location permission. Top-rated clinic and photo searches run ONLY when you manually enter a city or area and tap Search. For emergency-number defaults (e.g., 112 vs 911), approximate country/region may be inferred server-side from the network edge without accessing device GPS."
                )
                LegalBlock(
                    title = "6. QR Codes, PDF Print, Sharing & Speech",
                    body = "• Doctor-Prep QR codes are generated 100% on-device (ZXing) and omit names, emails, and phone numbers.\n• Share and Print PDF hand data to Android's system dialog only when you tap them.\n• Optional Voice input invokes native Android speech-to-text only while you speak; ClearStep never records background audio."
                )
                LegalBlock(
                    title = "7. Security, Fraud Prevention & Rate Limiting",
                    body = "To protect service availability, prevent abuse/fraud, and enforce API rate limits, our backend records the request IP address (paired with a salted SHA-256 key and internal generated handle), basic device type (manufacturer, model, and OS version — never IMEI, serial number, phone number, or advertising ID), API route/status/latency, live lookup quota counters, and approximate time spent per app section in locked backend-only storage with client reads/writes disabled. Symptom text, medicine names, and quiz answers are never persisted in these logs."
                )
                LegalBlock(
                    title = "8. Shared-Device Safety & Security Measures",
                    body = "• Screen Privacy Shield (FLAG_SECURE) blocks screenshots and hides screens in the Android Recents switcher (toggleable in Offline Guides).\n• Quick Exit clears active in-memory session state, stops speech playback, and closes the task.\n• All network traffic uses HTTPS/TLS; zero secret API keys are stored inside the APK."
                )
                LegalBlock(
                    title = "9. Retention, Deletion & Privacy Rights",
                    body = "• On-device data: remove individual entries in History, clear app storage in Android Settings, or uninstall the app to erase all local data immediately.\n• Backend operational logs: retained only as long as reasonably needed for security, abuse investigation, reliability metrics, and monthly quota resets.\n• Depending on your region (e.g., GDPR/UK GDPR, India's DPDP Act, CCPA/CPRA), you may have rights to access, correct, delete, or object to processing of personal data, and to lodge a complaint with your local data protection authority. Because ClearStep stores no email, name, or account ID, note that identifying specific backend operational records may require the approximate request date/time and public network details."
                )
                LegalBlock(
                    title = "10. Children's Privacy",
                    body = "ClearStep is not directed to children under 13 and does not knowingly collect personal accounts or contact information from children. Parents or legal guardians must supervise any health lookup concerning a minor under 18 and consult a qualified pediatrician for medical care."
                )
                LegalBlock(
                    title = "11. App Permissions & Policy Updates",
                    body = "• Used: Internet, Network State, and optional Microphone (only when tapping Speak).\n• NOT requested: Camera, GPS/Precise Location, Contacts, SMS, Call Log, or External Storage.\nWe may update this Privacy Policy as the prototype evolves. Please review this page periodically. Note: this policy is an educational prototype document and should be reviewed by qualified legal counsel before any commercial or public clinical launch."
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

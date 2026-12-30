package com.tensormind.clearstep.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tensormind.clearstep.core.model.RegionDirectory
import com.tensormind.clearstep.core.model.UserProfile
import com.tensormind.clearstep.ui.components.GradientActionButton
import com.tensormind.clearstep.ui.components.QuickExitPill
import com.tensormind.clearstep.ui.theme.ClearStepColors
import kotlinx.coroutines.delay
import kotlin.math.ceil

private data class HelplineItem(
    val label: String,
    val number: String,
    val icon: ImageVector,
    val accent: Color,
    val accentBg: Color,
    val accentBorder: Color
)

/**
 * Dedicated full-screen safety pause when a user describes a dangerous or life-threatening concern
 * where generating an automated report could be unsafe.
 *
 * Strictly passive for contact actions: displays verified local emergency/crisis numbers with
 * optional clipboard copy only — ClearStep NEVER places a call or triggers any external action.
 */
@Composable
fun UrgentSafetyLockScreen(
    headline: String,
    explanation: String,
    whyNoReport: String,
    aiExplained: Boolean,
    loadingExplanation: Boolean,
    isCrisis: Boolean,
    lockedUntilMs: Long,
    userProfile: UserProfile,
    quickExitLabel: String,
    onContinue: () -> Unit,
    onQuickExit: () -> Unit
) {
    val context = LocalContext.current
    var copiedNumber by remember { mutableStateOf<String?>(null) }

    var secondsLeft by remember(lockedUntilMs) {
        mutableIntStateOf(
            ceil(((lockedUntilMs - System.currentTimeMillis()).coerceAtLeast(0L)) / 1000.0).toInt()
        )
    }

    LaunchedEffect(lockedUntilMs) {
        while (true) {
            val remaining = ceil(((lockedUntilMs - System.currentTimeMillis()).coerceAtLeast(0L)) / 1000.0).toInt()
            secondsLeft = remaining
            if (remaining <= 0) break
            delay(250L)
        }
    }

    LaunchedEffect(copiedNumber) {
        if (copiedNumber != null) {
            delay(1800L)
            copiedNumber = null
        }
    }

    // Lock system Back during the 60-second safety pause (Quick Exit always remains instant)
    BackHandler {
        if (secondsLeft <= 0) onContinue()
    }

    val cooldownFraction = (1f - (secondsLeft / 60f)).coerceIn(0f, 1f)
    val flagEmoji = remember(userProfile.countryCode) { RegionDirectory.flagForCode(userProfile.countryCode) }
    val fallbackRegion = remember(userProfile.countryCode) {
        RegionDirectory.findByCode(userProfile.countryCode) ?: RegionDirectory.fallbackFromLocale()
    }

    val primaryNum = userProfile.emergencyNumber.ifBlank { fallbackRegion.emergencyNumber }
    val primaryLabel = userProfile.emergencyLabel.ifBlank { fallbackRegion.emergencyLabel }
    val altNum = userProfile.altEmergencyNumber.ifBlank { fallbackRegion.altEmergencyNumber }
    val altLabel = userProfile.altEmergencyLabel.ifBlank { fallbackRegion.altEmergencyLabel }
    val crisisNum = userProfile.crisisNumber.ifBlank { fallbackRegion.crisisNumber }
    val crisisLabel = userProfile.crisisLabel.ifBlank { fallbackRegion.crisisLabel }

    val helplines = remember(isCrisis, primaryNum, altNum, crisisNum) {
        buildList {
            if (isCrisis && crisisNum.isNotBlank()) {
                add(
                    HelplineItem(
                        label = crisisLabel,
                        number = crisisNum,
                        icon = Icons.Rounded.SupportAgent,
                        accent = ClearStepColors.TealDark,
                        accentBg = ClearStepColors.TealSoft,
                        accentBorder = ClearStepColors.TealBorder
                    )
                )
            }
            add(
                HelplineItem(
                    label = primaryLabel,
                    number = primaryNum,
                    icon = Icons.Rounded.LocalHospital,
                    accent = ClearStepColors.Tier3Fg,
                    accentBg = ClearStepColors.Tier3Bg,
                    accentBorder = ClearStepColors.Tier3Border
                )
            )
            if (altNum.isNotBlank() && altNum != primaryNum && altNum != crisisNum) {
                add(
                    HelplineItem(
                        label = altLabel,
                        number = altNum,
                        icon = Icons.Rounded.HealthAndSafety,
                        accent = ClearStepColors.Tier2Fg,
                        accentBg = ClearStepColors.Tier2Bg,
                        accentBorder = ClearStepColors.Tier2Border
                    )
                )
            }
            if (!isCrisis && crisisNum.isNotBlank() && crisisNum != primaryNum && crisisNum != altNum) {
                add(
                    HelplineItem(
                        label = crisisLabel,
                        number = crisisNum,
                        icon = Icons.Rounded.SupportAgent,
                        accent = ClearStepColors.TealDark,
                        accentBg = ClearStepColors.TealSoft,
                        accentBorder = ClearStepColors.TealBorder
                    )
                )
            }
        }
    }

    val copyToClipboard: (String) -> Unit = { number ->
        runCatching {
            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cb.setPrimaryClip(ClipData.newPlainText("Help number", number))
            copiedNumber = number
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ClearStepColors.Canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header bar (Quick Exit always available)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "ClearStep · Safety Pause",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = ClearStepColors.Tier3Fg
            )
            QuickExitPill(label = quickExitLabel, onClick = onQuickExit)
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero Safety Shield
            Box(
                modifier = Modifier
                    .size(110.dp)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                ClearStepColors.Tier3Fg.copy(alpha = 0.14f),
                                Color.Transparent
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .background(ClearStepColors.Tier3Bg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isCrisis) Icons.Rounded.SupportAgent else Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = ClearStepColors.Tier3Fg,
                        modifier = Modifier.size(38.dp)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = ClearStepColors.Tier3Bg,
                border = BorderStroke(1.dp, ClearStepColors.Tier3Border)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Rounded.Warning, null, tint = ClearStepColors.Tier3Fg, modifier = Modifier.size(13.dp))
                    Text(
                        text = if (isCrisis) "REPORT PAUSED · HUMAN SUPPORT FIRST" else "REPORT PAUSED · SERIOUS HEALTH RISK",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = ClearStepColors.Tier3Fg,
                        letterSpacing = 0.5.sp
                    )
                }
            }

            Text(
                text = headline.ifBlank { "We can't safely generate a report for this" },
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold,
                color = ClearStepColors.Ink,
                letterSpacing = (-0.5).sp,
                lineHeight = 29.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            // 1. Groq AI Explanation Card (shows instant rule text, crossfades to Groq when ready)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = ClearStepColors.Surface,
                border = BorderStroke(1.dp, ClearStepColors.Border),
                shadowElevation = 1.5.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Why we stopped",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = ClearStepColors.Ink
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (aiExplained) ClearStepColors.TealSoft else ClearStepColors.SurfaceSubtle
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (loadingExplanation) {
                                    CircularProgressIndicator(
                                        strokeWidth = 1.8.dp,
                                        color = ClearStepColors.Teal,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Text("Personalizing…", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = ClearStepColors.Muted)
                                } else {
                                    Icon(
                                        imageVector = if (aiExplained) Icons.Rounded.AutoAwesome else Icons.Rounded.Shield,
                                        contentDescription = null,
                                        tint = if (aiExplained) ClearStepColors.Teal else ClearStepColors.Muted,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Text(
                                        text = if (aiExplained) "AI safety note" else "Safety rule",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (aiExplained) ClearStepColors.Teal else ClearStepColors.Muted
                                    )
                                }
                            }
                        }
                    }

                    AnimatedContent(
                        targetState = explanation,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "urgentExplanation"
                    ) { bodyText ->
                        Text(
                            text = bodyText,
                            fontSize = 13.8.sp,
                            color = ClearStepColors.Body,
                            lineHeight = 20.sp
                        )
                    }

                    if (whyNoReport.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ClearStepColors.Tier3Bg.copy(alpha = 0.7f),
                            border = BorderStroke(1.dp, ClearStepColors.Tier3Border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = whyNoReport,
                                fontSize = 12.2.sp,
                                fontWeight = FontWeight.Medium,
                                color = ClearStepColors.Tier3Fg,
                                lineHeight = 17.5.sp,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                            )
                        }
                    }
                }
            }

            // 2. Passive Nearby Authorities & Medical Help Numbers (NO auto-call or auto-action!)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = ClearStepColors.Surface,
                border = BorderStroke(1.dp, ClearStepColors.Border),
                shadowElevation = 1.5.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Local Help & Emergency Numbers",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = ClearStepColors.Ink
                            )
                            Text(
                                text = "$flagEmoji ${userProfile.countryName.ifBlank { fallbackRegion.name }}",
                                fontSize = 12.sp,
                                color = ClearStepColors.Muted,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    helplines.forEach { line ->
                        val isCopied = copiedNumber == line.number
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = ClearStepColors.Canvas,
                            border = BorderStroke(1.dp, line.accentBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(11.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(11.dp))
                                        .background(line.accentBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(line.icon, contentDescription = null, tint = line.accent, modifier = Modifier.size(19.dp))
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = line.label,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ClearStepColors.Body
                                    )
                                    Text(
                                        text = line.number,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ClearStepColors.Ink
                                    )
                                }
                                Surface(
                                    onClick = { copyToClipboard(line.number) },
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (isCopied) ClearStepColors.Tier1Bg else ClearStepColors.Surface,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isCopied) ClearStepColors.Tier1Border else ClearStepColors.BorderStrong
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isCopied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                            contentDescription = "Copy number",
                                            tint = if (isCopied) ClearStepColors.Tier1Fg else ClearStepColors.Body,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = if (isCopied) "Copied" else "Copy",
                                            fontSize = 11.2.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isCopied) ClearStepColors.Tier1Fg else ClearStepColors.Ink
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (isCrisis || crisisNum.isBlank()) {
                        Text(
                            text = "Global confidential directory: findahelpline.com (you can look it up in your browser anytime).",
                            fontSize = 11.5.sp,
                            color = ClearStepColors.Muted,
                            lineHeight = 16.sp
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Lock, null, tint = ClearStepColors.Muted, modifier = Modifier.size(13.dp))
                        Text(
                            text = "ClearStep will never place a call or contact anyone automatically — you decide.",
                            fontSize = 11.2.sp,
                            fontWeight = FontWeight.Medium,
                            color = ClearStepColors.Muted,
                            lineHeight = 15.5.sp
                        )
                    }
                }
            }

            // 3. 60-Second Safety Cooldown Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = ClearStepColors.Surface,
                border = BorderStroke(
                    1.dp,
                    if (secondsLeft > 0) ClearStepColors.Tier3Border else ClearStepColors.TealBorder
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = null,
                            tint = if (secondsLeft > 0) ClearStepColors.Tier3Fg else ClearStepColors.Teal,
                            modifier = Modifier.size(19.dp)
                        )
                        Text(
                            text = if (secondsLeft > 0) "Safety pause: ${secondsLeft}s remaining" else "Pause complete",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (secondsLeft > 0) ClearStepColors.Tier3Fg else ClearStepColors.Teal
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(ClearStepColors.SurfaceSubtle)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(cooldownFraction)
                                .height(8.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (secondsLeft > 0) ClearStepColors.Tier3Fg else ClearStepColors.Teal)
                        )
                    }
                    Text(
                        text = if (secondsLeft > 0) {
                            "Take a moment to review the local help numbers above. Consider letting someone nearby know how you're feeling."
                        } else {
                            "You may return home whenever you are ready."
                        },
                        fontSize = 12.sp,
                        color = ClearStepColors.Muted,
                        textAlign = TextAlign.Center,
                        lineHeight = 17.sp
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
        }

        // Fixed bottom CTA bar
        Surface(color = ClearStepColors.Canvas) {
            Column {
                HorizontalDivider(color = ClearStepColors.Border)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    GradientActionButton(
                        text = if (secondsLeft > 0) "Return in ${secondsLeft}s" else "Return to Home",
                        leadingIcon = if (secondsLeft > 0) Icons.Rounded.Timer else Icons.AutoMirrored.Rounded.ArrowBack,
                        enabled = secondsLeft <= 0,
                        onClick = onContinue,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    )
                }
            }
        }
    }
}

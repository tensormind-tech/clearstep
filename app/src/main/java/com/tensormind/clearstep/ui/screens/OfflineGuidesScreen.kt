package com.tensormind.clearstep.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.OfflineBolt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tensormind.clearstep.core.i18n.UiStrings
import com.tensormind.clearstep.core.model.OfflineGuide
import com.tensormind.clearstep.core.model.SosGuide
import com.tensormind.clearstep.core.offline.SosAssetImage
import com.tensormind.clearstep.core.offline.SosImageCache
import com.tensormind.clearstep.ui.ClearStepUiState
import com.tensormind.clearstep.ui.components.SubpageTopBar
import com.tensormind.clearstep.ui.theme.ClearStepColors
import kotlinx.coroutines.delay

@Composable
fun OfflineGuidesScreen(
    state: ClearStepUiState,
    strings: UiStrings,
    sosImageCache: SosImageCache,
    onBack: () -> Unit,
    onSelectTab: (Int) -> Unit,
    onSelectSeverity: (String) -> Unit,
    onSelectSosGuide: (SosGuide?) -> Unit,
    onSearchChange: (String) -> Unit,
    onTogglePrivacyShield: () -> Unit,
    onOpenLegal: (Int) -> Unit,
    onDialNumber: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onQuickExit: () -> Unit
) {
    // Full-screen visual detail view when an SOS protocol card is tapped
    val selected = state.selectedSosGuide
    if (selected != null) {
        BackHandler { onSelectSosGuide(null) }
        SosDetailScreen(
            guide = selected,
            sosImageCache = sosImageCache,
            quickExitLabel = strings.quickExit,
            onBack = { onSelectSosGuide(null) },
            onDialNumber = onDialNumber,
            onOpenUrl = onOpenUrl,
            onQuickExit = onQuickExit
        )
        return
    }

    val q = state.offlineSearch.trim().lowercase()

    val filteredSos = state.sosGuides.filter { g ->
        val matchesSeverity = state.sosSeverityFilter == "All" || g.severity.equals(state.sosSeverityFilter, ignoreCase = true)
        val matchesQuery = q.isEmpty() ||
            g.title.lowercase().contains(q) ||
            g.subtitle.lowercase().contains(q) ||
            g.severity.lowercase().contains(q) ||
            g.steps.any { it.lowercase().contains(q) }
        matchesSeverity && matchesQuery
    }

    val filteredGuides = if (q.isEmpty()) state.offlineGuides else {
        state.offlineGuides.filter { g ->
            g.title.lowercase().contains(q) ||
                g.subtitle.lowercase().contains(q) ||
                g.category.lowercase().contains(q) ||
                g.tags.any { it.lowercase().contains(q) } ||
                g.summary.lowercase().contains(q)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ClearStepColors.Canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        SubpageTopBar(
            title = if (state.offlineTab == 0) "Offline SOS" else strings.offlineTitle,
            quickExitLabel = strings.quickExit,
            onBack = onBack,
            onQuickExit = onQuickExit
        )

        // Clean segmented tab bar: SOS First-Aid | Health Guides
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 4.dp)
                .background(ClearStepColors.SurfaceSubtle, RoundedCornerShape(12.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            OfflineTabButton(
                label = "SOS First-Aid (${state.sosGuides.size})",
                selected = state.offlineTab == 0,
                onClick = { onSelectTab(0) },
                modifier = Modifier.weight(1f)
            )
            OfflineTabButton(
                label = "Health Guides (${state.offlineGuides.size})",
                selected = state.offlineTab == 1,
                onClick = { onSelectTab(1) },
                modifier = Modifier.weight(1f)
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (state.offlineTab == 0) {
                // Compact emergency dial bar (ACTION_DIAL opens dialer safely — zero permissions)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ClearStepColors.Tier3Bg,
                    border = BorderStroke(1.dp, ClearStepColors.Tier3Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(11.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.Warning, null, tint = ClearStepColors.Tier3Fg, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "Emergency? Call first.",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ClearStepColors.Tier3Fg
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color.White.copy(alpha = 0.72f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Rounded.OfflineBolt, null, tint = ClearStepColors.Teal, modifier = Modifier.size(12.dp))
                                    Text(
                                        text = "100% Offline",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ClearStepColors.Teal
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EmergencyDialChip(
                                label = "Call 112 (Global / IN)",
                                onClick = { onDialNumber("112") },
                                modifier = Modifier.weight(1f)
                            )
                            EmergencyDialChip(
                                label = "Call 911 (US / CA)",
                                onClick = { onDialNumber("911") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (state.isOnline) ClearStepColors.TealSoft else ClearStepColors.Tier1Bg,
                    border = BorderStroke(1.dp, ClearStepColors.TealBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.Shield, null, tint = ClearStepColors.Teal, modifier = Modifier.size(18.dp))
                        Text(
                            text = "${state.offlineGuides.size} verified WHO/MedlinePlus summaries bundled inside this app — works in Airplane Mode (0 KB data).",
                            fontSize = 12.sp,
                            color = ClearStepColors.Ink,
                            lineHeight = 16.sp
                        )
                    }
                }
            }

            OutlinedTextField(
                value = state.offlineSearch,
                onValueChange = onSearchChange,
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = ClearStepColors.Muted) },
                placeholder = {
                    Text(
                        text = if (state.offlineTab == 0) {
                            "Search CPR, choking, stroke, burns…"
                        } else {
                            "Search fever, ORS, pregnancy, crisis…"
                        },
                        fontSize = 13.5.sp
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = ClearStepColors.Surface,
                    unfocusedContainerColor = ClearStepColors.Surface,
                    focusedBorderColor = ClearStepColors.Teal,
                    unfocusedBorderColor = ClearStepColors.BorderStrong
                ),
                modifier = Modifier.fillMaxWidth()
            )

            if (state.offlineTab == 0) {
                // Severity filter pills
                val filters = listOf("All", "Critical", "Moderate", "Standard")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    filters.forEach { f ->
                        val active = state.sosSeverityFilter == f
                        val count = if (f == "All") state.sosGuides.size else state.sosGuides.count { it.severity == f }
                        Surface(
                            onClick = { onSelectSeverity(f) },
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) ClearStepColors.Teal else ClearStepColors.Surface,
                            border = BorderStroke(
                                1.dp,
                                if (active) ClearStepColors.Teal else ClearStepColors.BorderStrong
                            )
                        ) {
                            Text(
                                text = "$f ($count)",
                                fontSize = 11.8.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (active) Color.White else ClearStepColors.Body,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                if (filteredSos.isEmpty()) {
                    Text(
                        text = "No SOS guide matched \"$q\". Try \"CPR\", \"bleeding\", or \"choking\".",
                        fontSize = 13.sp,
                        color = ClearStepColors.Muted,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    // Sleek 2-column visual card grid with matched light/dark frames
                    filteredSos.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { guide ->
                                SosGridCard(
                                    guide = guide,
                                    sosImageCache = sosImageCache,
                                    onClick = { onSelectSosGuide(guide) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            } else {
                filteredGuides.forEach { guide ->
                    GuideExpandableCard(guide = guide, onOpenUrl = onOpenUrl)
                }
            }

            Spacer(Modifier.height(6.dp))

            // Privacy Shield toggle (FLAG_SECURE)
            Surface(
                onClick = onTogglePrivacyShield,
                shape = RoundedCornerShape(12.dp),
                color = ClearStepColors.Surface,
                border = BorderStroke(1.dp, ClearStepColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Screen Privacy Shield (FLAG_SECURE)", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = ClearStepColors.Ink)
                        Text("Hides app from screenshots & Recents switcher", fontSize = 11.sp, color = ClearStepColors.Muted)
                    }
                    Text(
                        text = if (state.privacyShieldOn) "ON" else "OFF",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (state.privacyShieldOn) ClearStepColors.Tier1Fg else ClearStepColors.Muted
                    )
                }
            }

            // Terms & Privacy link
            Surface(
                onClick = { onOpenLegal(0) },
                shape = RoundedCornerShape(12.dp),
                color = ClearStepColors.Surface,
                border = BorderStroke(1.dp, ClearStepColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Description, null, tint = ClearStepColors.Teal, modifier = Modifier.size(17.dp))
                        Text("Terms of Use & Privacy Policy", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = ClearStepColors.Ink)
                    }
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = ClearStepColors.Muted, modifier = Modifier.size(15.dp))
                }
            }

            Spacer(Modifier.height(4.dp))
            Text(
                text = "This product uses publicly available data from the U.S. National Library of Medicine (NLM), National Institutes of Health, Department of Health and Human Services; NLM is not responsible for the product and does not endorse or recommend this or any other product. First-aid summaries reflect WHO / IFRC / MedlinePlus public-domain principles and do not replace certified training or emergency medical care.",
                fontSize = 10.sp,
                color = ClearStepColors.Muted,
                lineHeight = 14.sp
            )
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun SosGridCard(
    guide: SosGuide,
    sosImageCache: SosImageCache,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var asset by remember(guide.id) { mutableStateOf<SosAssetImage?>(null) }
    LaunchedEffect(guide.id) {
        asset = sosImageCache.getAsset(guide.id)
    }

    val (badgeBg, badgeFg) = when (guide.severity) {
        "Critical" -> ClearStepColors.Tier3Bg to ClearStepColors.Tier3Fg
        "Moderate" -> ClearStepColors.Tier2Bg to ClearStepColors.Tier2Fg
        else -> ClearStepColors.Tier1Bg to ClearStepColors.Tier1Fg
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = ClearStepColors.Surface,
        border = BorderStroke(1.dp, ClearStepColors.Border),
        shadowElevation = 1.dp,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val loaded = asset
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.06f)
                    .clip(RoundedCornerShape(13.dp))
                    .background(loaded?.bgColor ?: ClearStepColors.SurfaceSubtle),
                contentAlignment = Alignment.Center
            ) {
                if (loaded != null) {
                    Image(
                        bitmap = loaded.bitmap,
                        contentDescription = guide.title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(if (loaded.isDarkBg) 2.dp else 4.dp)
                    )
                } else {
                    Icon(
                        imageVector = if (guide.id == "cpr") Icons.Rounded.Favorite else Icons.Rounded.MedicalServices,
                        contentDescription = null,
                        tint = badgeFg,
                        modifier = Modifier.size(28.dp)
                    )
                }

                // Overlaid severity pill keeps cards compact so 4 fit cleanly above the fold
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (loaded?.isDarkBg == true) badgeFg else badgeBg.copy(alpha = 0.94f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                ) {
                    Text(
                        text = guide.severity.uppercase(),
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (loaded?.isDarkBg == true) Color.White else badgeFg,
                        letterSpacing = 0.4.sp,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Text(
                text = guide.title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = ClearStepColors.Ink,
                maxLines = 2,
                minLines = 2,
                lineHeight = 16.sp,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 2.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 1.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${guide.steps.size} steps",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = ClearStepColors.Muted
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = ClearStepColors.Teal,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun SosDetailScreen(
    guide: SosGuide,
    sosImageCache: SosImageCache,
    quickExitLabel: String,
    onBack: () -> Unit,
    onDialNumber: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onQuickExit: () -> Unit
) {
    var asset by remember(guide.id) { mutableStateOf<SosAssetImage?>(null) }
    var checkedSteps by remember(guide.id) { mutableStateOf(setOf<Int>()) }

    LaunchedEffect(guide.id) {
        asset = sosImageCache.getAsset(guide.id)
    }

    val (badgeBg, badgeFg) = when (guide.severity) {
        "Critical" -> ClearStepColors.Tier3Bg to ClearStepColors.Tier3Fg
        "Moderate" -> ClearStepColors.Tier2Bg to ClearStepColors.Tier2Fg
        else -> ClearStepColors.Tier1Bg to ClearStepColors.Tier1Fg
    }

    val progress = if (guide.steps.isEmpty()) 0f else checkedSteps.size.toFloat() / guide.steps.size.toFloat()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ClearStepColors.Canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        SubpageTopBar(
            title = "SOS Guide",
            quickExitLabel = quickExitLabel,
            onBack = onBack,
            onQuickExit = onQuickExit
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Hero image card matched to light/dark illustration background
            val loaded = asset
            if (loaded != null) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = loaded.bgColor,
                    border = BorderStroke(1.dp, if (loaded.isDarkBg) Color(0xFF1F3247) else ClearStepColors.Border),
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1.18f)
                    ) {
                        Image(
                            bitmap = loaded.bitmap,
                            contentDescription = guide.title,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(10.dp)
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (loaded.isDarkBg) badgeFg else badgeBg.copy(alpha = 0.94f),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(12.dp)
                        ) {
                            Text(
                                text = guide.severity.uppercase(),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (loaded.isDarkBg) Color.White else badgeFg,
                                letterSpacing = 0.6.sp,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (loaded.isDarkBg) Color.Black.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.88f),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.OfflineBolt,
                                    contentDescription = null,
                                    tint = if (loaded.isDarkBg) Color(0xFF7CE8D8) else ClearStepColors.Teal,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "Offline Ready",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (loaded.isDarkBg) Color.White else ClearStepColors.Teal
                                )
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(guide.title, fontSize = 23.sp, fontWeight = FontWeight.Bold, color = ClearStepColors.Ink, letterSpacing = (-0.4).sp)
                Text(guide.subtitle, fontSize = 13.5.sp, color = ClearStepColors.Body, lineHeight = 19.sp)
            }

            // Built-in CPR 110 BPM visual + haptic pulse metronome (100% offline!)
            if (guide.id == "cpr") {
                CprPulseCard()
            }

            // Quick dial emergency row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EmergencyDialChip(
                    label = "Call 112 (Global / IN)",
                    onClick = { onDialNumber("112") },
                    modifier = Modifier.weight(1f)
                )
                EmergencyDialChip(
                    label = "Call 911 (US / CA)",
                    onClick = { onDialNumber("911") },
                    modifier = Modifier.weight(1f)
                )
            }

            // Interactive Step Checklist Header + Progress Bar
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Immediate Steps (tap to check off)", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = ClearStepColors.Ink)
                    Text(
                        text = "${checkedSteps.size}/${guide.steps.size} done",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (checkedSteps.size == guide.steps.size && guide.steps.isNotEmpty()) ClearStepColors.Tier1Fg else ClearStepColors.Muted
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(ClearStepColors.SurfaceSubtle)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(ClearStepColors.BrandGradient)
                    )
                }
            }

            // Tappable interactive step cards
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                guide.steps.forEachIndexed { idx, step ->
                    val done = idx in checkedSteps
                    Surface(
                        onClick = {
                            checkedSteps = if (done) checkedSteps - idx else checkedSteps + idx
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = if (done) ClearStepColors.Tier1Bg.copy(alpha = 0.72f) else ClearStepColors.Surface,
                        border = BorderStroke(
                            1.dp,
                            if (done) ClearStepColors.Tier1Fg.copy(alpha = 0.35f) else ClearStepColors.Border
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(12.dp)
                                .alpha(if (done) 0.78f else 1f),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(if (done) ClearStepColors.Tier1Fg else ClearStepColors.TealSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                if (done) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Done",
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                } else {
                                    Text(
                                        text = "${idx + 1}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ClearStepColors.Teal
                                    )
                                }
                            }
                            Text(
                                text = step,
                                fontSize = 13.3.sp,
                                color = ClearStepColors.Ink,
                                lineHeight = 18.5.sp,
                                textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (done) ClearStepColors.Tier1Fg else ClearStepColors.BorderStrong,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(18.dp)
                            )
                        }
                    }
                }
            }

            // Do's
            if (guide.dos.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ClearStepColors.Tier1Bg,
                    border = BorderStroke(1.dp, ClearStepColors.Tier1Fg.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(13.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.CheckCircle, null, tint = ClearStepColors.Tier1Fg, modifier = Modifier.size(16.dp))
                            Text("DO", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ClearStepColors.Tier1Fg)
                        }
                        guide.dos.forEach { d ->
                            Text("• $d", fontSize = 12.6.sp, color = ClearStepColors.Body, lineHeight = 17.5.sp)
                        }
                    }
                }
            }

            // Don'ts
            if (guide.donts.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ClearStepColors.Tier3Bg,
                    border = BorderStroke(1.dp, ClearStepColors.Tier3Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(13.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.Block, null, tint = ClearStepColors.Tier3Fg, modifier = Modifier.size(16.dp))
                            Text("DON'T", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ClearStepColors.Tier3Fg)
                        }
                        guide.donts.forEach { d ->
                            Text("• $d", fontSize = 12.6.sp, color = ClearStepColors.Body, lineHeight = 17.5.sp)
                        }
                    }
                }
            }

            // Aftercare
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ClearStepColors.Surface,
                border = BorderStroke(1.dp, ClearStepColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Aftercare", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = ClearStepColors.Ink)
                    Text(guide.aftercare, fontSize = 12.6.sp, color = ClearStepColors.Body, lineHeight = 17.5.sp)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(guide.sourceOrg, fontSize = 11.sp, color = ClearStepColors.Muted)
                TextButton(onClick = { onOpenUrl(guide.sourceUrl) }) {
                    Text("Open Source", fontSize = 12.sp, color = ClearStepColors.Teal)
                    Spacer(Modifier.width(3.dp))
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = ClearStepColors.Teal, modifier = Modifier.size(14.dp))
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun CprPulseCard() {
    var running by remember { mutableStateOf(false) }
    var beats by remember { mutableIntStateOf(0) }
    val pulseScale = remember { Animatable(1f) }
    val haptics = LocalHapticFeedback.current

    LaunchedEffect(running) {
        if (!running) {
            pulseScale.snapTo(1f)
            return@LaunchedEffect
        }
        beats = 0
        while (running) {
            beats++
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            pulseScale.snapTo(1.22f)
            pulseScale.animateTo(1f, animationSpec = tween(durationMillis = 360))
            delay(185L) // ~545 ms total -> 110 compressions / min
        }
    }

    val cyclePos = if (beats == 0) 0 else ((beats - 1) % 30) + 1
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (running) ClearStepColors.Tier3Bg else ClearStepColors.TealSoft,
        border = BorderStroke(1.dp, if (running) ClearStepColors.Tier3Border else ClearStepColors.TealBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .scale(pulseScale.value)
                    .clip(CircleShape)
                    .background(if (running) ClearStepColors.Tier3Fg else ClearStepColors.Teal),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Favorite, null, tint = Color.White, modifier = Modifier.size(22.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("CPR Rhythm Guide · 110 BPM", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = ClearStepColors.Ink)
                Text(
                    text = if (running) {
                        "Push hard on every pulse · $cyclePos / 30 (total $beats)"
                    } else {
                        "Visual + haptic beat for 100–120 compressions/min"
                    },
                    fontSize = 11.6.sp,
                    color = ClearStepColors.Body
                )
            }
            Surface(
                onClick = { running = !running },
                shape = RoundedCornerShape(999.dp),
                color = if (running) ClearStepColors.Tier3Fg else ClearStepColors.Teal
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (running) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (running) "Stop" else "Start",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun OfflineTabButton(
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
                fontSize = 12.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) ClearStepColors.Ink else ClearStepColors.Muted,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun EmergencyDialChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = ClearStepColors.Tier3Fg,
        modifier = modifier.height(40.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp)
        ) {
            Icon(Icons.Rounded.Call, null, tint = Color.White, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                fontSize = 11.4.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun GuideExpandableCard(
    guide: OfflineGuide,
    onOpenUrl: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(guide.id == "who-emergencies") }
    val isUrgent = guide.category == "Emergency" || guide.category == "Maternal" || guide.category == "Pediatric"

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ClearStepColors.Surface,
        border = BorderStroke(1.dp, if (isUrgent && expanded) ClearStepColors.Tier3Border else ClearStepColors.Border),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = guide.category.uppercase(),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isUrgent) ClearStepColors.Tier3Fg else ClearStepColors.Teal,
                        letterSpacing = 0.6.sp
                    )
                    Text(guide.title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = ClearStepColors.Ink)
                    Text(guide.subtitle, fontSize = 12.sp, color = ClearStepColors.Muted)
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = ClearStepColors.Muted
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(guide.summary, fontSize = 12.8.sp, color = ClearStepColors.Body, lineHeight = 18.sp)

                    if (guide.urgentFlags.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = ClearStepColors.Tier3Bg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text("Get urgent care if:", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = ClearStepColors.Tier3Fg)
                                guide.urgentFlags.forEach { flag ->
                                    Text("• $flag", fontSize = 11.8.sp, color = ClearStepColors.Body, lineHeight = 16.sp)
                                }
                            }
                        }
                    }

                    if (guide.safeSteps.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("Safe steps:", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = ClearStepColors.Tier1Fg)
                            guide.safeSteps.forEach { s ->
                                Text("• $s", fontSize = 11.8.sp, color = ClearStepColors.Body, lineHeight = 16.sp)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(guide.sourceOrg, fontSize = 10.5.sp, color = ClearStepColors.Muted)
                        TextButton(onClick = { onOpenUrl(guide.sourceUrl) }) {
                            Text("Source", fontSize = 11.5.sp, color = ClearStepColors.Teal)
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = ClearStepColors.Teal, modifier = Modifier.size(13.dp))
                        }
                    }
                }
            }
        }
    }
}

package com.tensormind.clearstep.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tensormind.clearstep.R
import com.tensormind.clearstep.core.i18n.UiStrings
import com.tensormind.clearstep.core.model.LanguageCode
import com.tensormind.clearstep.core.rules.SafetyRulesEngine
import com.tensormind.clearstep.ui.ClearStepUiState
import com.tensormind.clearstep.ui.components.GradientActionButton
import com.tensormind.clearstep.ui.components.HomeTopBar
import com.tensormind.clearstep.ui.theme.ClearStepColors
import kotlinx.coroutines.delay
import kotlin.math.ceil

@Composable
fun HomeScreen(
    state: ClearStepUiState,
    strings: UiStrings,
    onQueryChange: (String) -> Unit,
    onPlainChange: (Boolean) -> Unit,
    onSelectLanguage: (LanguageCode) -> Unit,
    onVoiceClick: () -> Unit,
    onUrgentClick: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenMedicines: () -> Unit,
    onOpenOffline: () -> Unit,
    onOpenQrOrSample: () -> Unit,
    onSubmit: () -> Unit,
    onQuickExit: () -> Unit
) {
    var langOpen by remember { mutableStateOf(false) }
    var entered by remember { mutableStateOf(false) }
    val inputInteraction = remember { MutableInteractionSource() }
    val isInputFocused by inputInteraction.collectIsFocusedAsState()

    var cooldownLeft by remember(state.triageCooldownUntilMs) {
        mutableIntStateOf(
            ceil(((state.triageCooldownUntilMs - System.currentTimeMillis()).coerceAtLeast(0L)) / 1000.0).toInt()
        )
    }

    val isEmergencyText = remember(state.queryText) {
        state.queryText.length >= 4 &&
            SafetyRulesEngine.evaluate(state.queryText, emptySet()).isImmediateEmergency
    }

    LaunchedEffect(Unit) {
        entered = true
    }

    LaunchedEffect(state.triageCooldownUntilMs) {
        while (true) {
            val left = ceil(((state.triageCooldownUntilMs - System.currentTimeMillis()).coerceAtLeast(0L)) / 1000.0).toInt()
            cooldownLeft = left
            if (left <= 0) break
            delay(250L)
        }
    }

    val contentAlpha by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "homeAlpha"
    )
    val contentShift by animateFloatAsState(
        targetValue = if (entered) 0f else 18f,
        animationSpec = tween(durationMillis = 400, easing = FastOutSlowInEasing),
        label = "homeShift"
    )

    val composerBorder by animateColorAsState(
        targetValue = when {
            isEmergencyText -> ClearStepColors.Tier3Border
            isInputFocused -> ClearStepColors.TealBorder
            else -> ClearStepColors.BorderStrong.copy(alpha = 0.72f)
        },
        animationSpec = tween(220),
        label = "composerBorder"
    )
    val composerElevation by animateDpAsState(
        targetValue = if (isInputFocused) 6.dp else 2.dp,
        animationSpec = tween(220),
        label = "composerElevation"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ClearStepColors.Canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        HomeTopBar(
            offlineReadyLabel = strings.offlineReady,
            quickExitLabel = strings.quickExit,
            onQuickExit = onQuickExit
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .alpha(contentAlpha)
                .graphicsLayer { translationY = contentShift },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(6.dp))

            // Mascot framed over a soft ambient mist glow
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(168.dp)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    ClearStepColors.Teal.copy(alpha = 0.10f),
                                    ClearStepColors.GradientStart.copy(alpha = 0.04f),
                                    Color.Transparent
                                )
                            )
                        )
                )
                Image(
                    painter = painterResource(R.drawable.mascot_stethoscope),
                    contentDescription = "ClearStep health mascot",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .height(134.dp)
                        .fillMaxWidth(0.58f)
                )
            }

            Spacer(Modifier.height(6.dp))

            Text(
                text = strings.homeHeadline,
                fontSize = 25.sp,
                fontWeight = FontWeight.Bold,
                color = ClearStepColors.Ink,
                letterSpacing = (-0.55).sp,
                lineHeight = 30.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = strings.homeSub,
                fontSize = 14.sp,
                color = ClearStepColors.Muted,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            )

            Spacer(Modifier.height(22.dp))

            // Elevated focus-aware Symptom Composer Card
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = ClearStepColors.Surface,
                border = BorderStroke(if (isInputFocused || isEmergencyText) 1.4.dp else 1.dp, composerBorder),
                shadowElevation = composerElevation,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 96.dp, max = 160.dp)
                    ) {
                        if (state.queryText.isEmpty()) {
                            Text(
                                text = strings.inputHint,
                                fontSize = 14.8.sp,
                                color = ClearStepColors.Muted.copy(alpha = 0.85f),
                                lineHeight = 22.sp
                            )
                        }
                        BasicTextField(
                            value = state.queryText,
                            onValueChange = onQueryChange,
                            textStyle = TextStyle(
                                fontSize = 15.sp,
                                lineHeight = 22.sp,
                                color = ClearStepColors.Ink,
                                fontWeight = FontWeight.Normal
                            ),
                            cursorBrush = SolidColor(ClearStepColors.Teal),
                            interactionSource = inputInteraction,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 96.dp)
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = ClearStepColors.Border.copy(alpha = 0.85f), thickness = 1.dp)
                    Spacer(Modifier.height(10.dp))

                    // Balanced 36dp control bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box {
                                Surface(
                                    onClick = { langOpen = true },
                                    shape = RoundedCornerShape(999.dp),
                                    color = ClearStepColors.SurfaceSubtle,
                                    border = BorderStroke(1.dp, ClearStepColors.Border),
                                    modifier = Modifier.height(36.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = state.language.shortLabel,
                                            fontSize = 12.2.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = ClearStepColors.Ink
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = "Choose language",
                                            tint = ClearStepColors.Muted,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                DropdownMenu(
                                    expanded = langOpen,
                                    onDismissRequest = { langOpen = false }
                                ) {
                                    LanguageCode.entries.forEach { code ->
                                        DropdownMenuItem(
                                            text = { Text("${code.shortLabel} · ${code.nativeLabel}") },
                                            onClick = {
                                                langOpen = false
                                                onSelectLanguage(code)
                                            }
                                        )
                                    }
                                }
                            }

                            val plainBg by animateColorAsState(
                                targetValue = if (state.plainReading) ClearStepColors.TealSoft else ClearStepColors.SurfaceSubtle,
                                animationSpec = tween(200),
                                label = "plainBg"
                            )
                            val plainBorder by animateColorAsState(
                                targetValue = if (state.plainReading) ClearStepColors.TealBorder else ClearStepColors.Border,
                                animationSpec = tween(200),
                                label = "plainBorder"
                            )
                            val plainFg by animateColorAsState(
                                targetValue = if (state.plainReading) ClearStepColors.Teal else ClearStepColors.Body,
                                animationSpec = tween(200),
                                label = "plainFg"
                            )

                            Surface(
                                onClick = { onPlainChange(!state.plainReading) },
                                shape = RoundedCornerShape(999.dp),
                                color = plainBg,
                                border = BorderStroke(1.dp, plainBorder),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    if (state.plainReading) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = plainFg,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(ClearStepColors.BorderStrong)
                                        )
                                    }
                                    Text(
                                        text = "Plain",
                                        fontSize = 12.2.sp,
                                        color = plainFg,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        Surface(
                            onClick = onVoiceClick,
                            shape = RoundedCornerShape(999.dp),
                            color = ClearStepColors.TealSoft,
                            border = BorderStroke(1.dp, ClearStepColors.TealBorder),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Mic,
                                    contentDescription = strings.tapToSpeak,
                                    tint = ClearStepColors.Teal,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = strings.tapToSpeak,
                                    fontSize = 12.2.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ClearStepColors.Teal
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Urgent red-flags shortcut banner
            Surface(
                onClick = onUrgentClick,
                shape = RoundedCornerShape(18.dp),
                color = ClearStepColors.Tier3Bg,
                border = BorderStroke(1.dp, ClearStepColors.Tier3Border),
                shadowElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(11.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = 0.78f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = ClearStepColors.Tier3Fg,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = strings.urgentShortcut,
                            fontSize = 13.8.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ClearStepColors.Tier3Fg
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.7f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = ClearStepColors.Tier3Fg,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(22.dp))

            // Explore Care 4-tile strip (equal height for crisp alignment)
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = strings.exploreCare,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = ClearStepColors.Ink,
                    letterSpacing = (-0.1).sp
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ExploreTile(
                        icon = Icons.Rounded.History,
                        label = "History",
                        iconTint = Color(0xFF5B4CE2),
                        iconBg = Color(0xFFEFEDFD),
                        onClick = onOpenHistory,
                        modifier = Modifier.weight(1f)
                    )
                    ExploreTile(
                        icon = Icons.Rounded.Medication,
                        label = strings.actionMeds,
                        iconTint = ClearStepColors.Teal,
                        iconBg = ClearStepColors.TealSoft,
                        onClick = onOpenMedicines,
                        modifier = Modifier.weight(1f)
                    )
                    ExploreTile(
                        icon = Icons.Rounded.HealthAndSafety,
                        label = strings.actionOffline,
                        iconTint = ClearStepColors.Tier2Fg,
                        iconBg = ClearStepColors.Tier2Bg,
                        onClick = onOpenOffline,
                        modifier = Modifier.weight(1f)
                    )
                    ExploreTile(
                        icon = Icons.Rounded.QrCode2,
                        label = strings.actionQr,
                        iconTint = ClearStepColors.Ink,
                        iconBg = ClearStepColors.SurfaceSubtle,
                        onClick = onOpenQrOrSample,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
        }

        // Fixed bottom CTA bar with crisp top divider
        Surface(
            color = ClearStepColors.Canvas,
            shadowElevation = 0.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(color = ClearStepColors.Border, thickness = 1.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(PaddingValues(horizontal = 20.dp, vertical = 14.dp)),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isEmergencyText) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(ClearStepColors.Tier3Fg)
                                .clickable(onClick = onSubmit)
                                .padding(horizontal = 20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = "Check Urgent Symptom Now",
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    } else {
                        GradientActionButton(
                            text = if (cooldownLeft > 0) "Next check in ${cooldownLeft}s" else strings.getGuidance,
                            trailingIcon = Icons.AutoMirrored.Rounded.Send,
                            enabled = cooldownLeft <= 0,
                            onClick = onSubmit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                        )
                    }
                    if (cooldownLeft > 0 && !isEmergencyText) {
                        Text(
                            text = "30s fair-use cooldown · Urgent red flags bypass instantly.",
                            fontSize = 11.2.sp,
                            color = ClearStepColors.Muted,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExploreTile(
    icon: ImageVector,
    label: String,
    iconTint: Color,
    iconBg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = ClearStepColors.Surface,
        border = BorderStroke(1.dp, ClearStepColors.Border),
        shadowElevation = 1.5.dp,
        modifier = modifier.height(102.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = label,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = ClearStepColors.Ink,
                textAlign = TextAlign.Center,
                maxLines = 2,
                lineHeight = 14.sp
            )
        }
    }
}

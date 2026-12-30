package com.tensormind.clearstep.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tensormind.clearstep.R
import com.tensormind.clearstep.core.i18n.UiStrings
import com.tensormind.clearstep.core.model.FollowupQuestion
import com.tensormind.clearstep.ui.ClearStepUiState
import com.tensormind.clearstep.ui.components.GradientActionButton
import com.tensormind.clearstep.ui.components.SubpageTopBar
import com.tensormind.clearstep.ui.theme.ClearStepColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun CheckingScreen(
    state: ClearStepUiState,
    strings: UiStrings,
    onBack: () -> Unit,
    onAnswerFollowup: (String, String) -> Unit,
    onSubmitFollowups: () -> Unit,
    onSkipFollowups: () -> Unit,
    onQuickExit: () -> Unit
) {
    val animatedProgress by animateFloatAsState(
        targetValue = state.checkingProgress,
        animationSpec = tween(durationMillis = 360),
        label = "evidenceProgress"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ClearStepColors.Canvas)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            SubpageTopBar(
                title = strings.checkingTitle,
                quickExitLabel = strings.quickExit,
                onBack = onBack,
                onQuickExit = onQuickExit,
                trailingAction = {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Private check",
                        tint = ClearStepColors.Ink,
                        modifier = Modifier.size(18.dp)
                    )
                }
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(22.dp))

                Image(
                    painter = painterResource(R.drawable.mascot_research),
                    contentDescription = "ClearStep checking evidence mascot",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .height(168.dp)
                        .fillMaxWidth(0.68f)
                )

                Spacer(Modifier.height(14.dp))

                Text(
                    text = strings.checkingHeadline,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold,
                    color = ClearStepColors.Ink,
                    letterSpacing = (-0.4).sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = strings.checkingSub,
                    fontSize = 13.5.sp,
                    color = ClearStepColors.Muted,
                    textAlign = TextAlign.Center,
                    lineHeight = 19.sp
                )

                Spacer(Modifier.height(20.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CheckStepCard(
                        label = "Stage 0 Safety Check: ${state.checkingSafetySummary}",
                        done = state.checkingStepIndex >= 1,
                        active = state.checkingStepIndex == 0
                    )
                    CheckStepCard(
                        label = "Analyzing context & negations: ${state.queryText.take(36)}${if (state.queryText.length > 36) "…" else ""}",
                        done = state.checkingStepIndex >= 2,
                        active = state.checkingStepIndex == 1
                    )
                    CheckStepCard(
                        label = "Cross-referencing MedlinePlus, PubMed, EuropePMC & RxNorm…",
                        done = state.checkingStepIndex >= 3,
                        active = state.checkingStepIndex == 2
                    )
                }

                Spacer(Modifier.height(22.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(9.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(ClearStepColors.SurfaceSubtle)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animatedProgress.coerceIn(0.05f, 1f))
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(999.dp))
                            .background(ClearStepColors.BrandGradient)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Analyzing clinical references (${(animatedProgress * 100).toInt()}%)",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = ClearStepColors.Muted
                )
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ClearStepColors.SurfaceSubtle,
                border = BorderStroke(1.dp, ClearStepColors.Border),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 14.dp)
            ) {
                Text(
                    text = strings.verifiedFooter,
                    fontSize = 12.5.sp,
                    color = ClearStepColors.Muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 11.dp, horizontal = 12.dp)
                )
            }
        }

        // Premium SaaS-level centered floating follow-up modal wizard
        AnimatedVisibility(
            visible = state.checkingFollowups.isNotEmpty(),
            enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.94f, animationSpec = tween(260, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.95f, animationSpec = tween(180))
        ) {
            if (state.checkingFollowups.isNotEmpty()) {
                PremiumFollowupOverlay(
                    questions = state.checkingFollowups,
                    answers = state.followupAnswers,
                    onAnswer = onAnswerFollowup,
                    onSubmit = onSubmitFollowups,
                    onSkip = onSkipFollowups
                )
            }
        }
    }
}

@Composable
private fun PremiumFollowupOverlay(
    questions: List<FollowupQuestion>,
    answers: Map<String, String>,
    onAnswer: (String, String) -> Unit,
    onSubmit: () -> Unit,
    onSkip: () -> Unit
) {
    var stepIndex by remember(questions) { mutableIntStateOf(0) }
    val safeIndex = stepIndex.coerceIn(0, (questions.size - 1).coerceAtLeast(0))
    val currentQ = questions[safeIndex]
    val selectedOption = answers[currentQ.id]
    val isLastStep = safeIndex == questions.lastIndex
    val answeredCount = questions.count { answers.containsKey(it.id) }
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val maxCardHeight = (LocalConfiguration.current.screenHeightDp * 0.78f).dp

    BackHandler {
        if (safeIndex > 0) stepIndex = safeIndex - 1 else onSkip()
    }

    LaunchedEffect(questions) {
        stepIndex = 0
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E1D1A).copy(alpha = 0.56f))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 22.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = ClearStepColors.Surface,
            border = BorderStroke(1.dp, Color(0xFFE4E9E7)),
            shadowElevation = 18.dp,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxCardHeight)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Soft gradient top accent band for polished SaaS header feel
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0xFFF1F7F6), ClearStepColors.Surface)
                            )
                        )
                        .padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Top bar: Quick check pill + step count + dismiss
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = ClearStepColors.TealSoft,
                            border = BorderStroke(1.dp, ClearStepColors.TealBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = ClearStepColors.Teal,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "QUICK CLARIFICATION",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.7.sp,
                                    color = ClearStepColors.Teal
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${safeIndex + 1} / ${questions.size}",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = ClearStepColors.Muted
                            )
                            IconButton(
                                onClick = onSkip,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Skip questions",
                                    tint = ClearStepColors.Muted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // Segmented expanding progress pill indicators
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        questions.forEachIndexed { idx, q ->
                            val isActive = idx == safeIndex
                            val isDone = answers.containsKey(q.id) && idx != safeIndex
                            val pillHeight by animateDpAsState(targetValue = 5.dp, label = "h$idx")
                            Box(
                                modifier = Modifier
                                    .weight(if (isActive) 1.8f else 1f)
                                    .height(pillHeight)
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { stepIndex = idx }
                                    .background(
                                        when {
                                            isActive -> ClearStepColors.BrandGradient
                                            isDone -> Brush.horizontalGradient(listOf(ClearStepColors.Teal, ClearStepColors.Teal))
                                            else -> Brush.horizontalGradient(listOf(Color(0xFFE6E8E7), Color(0xFFE6E8E7)))
                                        }
                                    )
                            )
                        }
                    }

                    // Friendly micro-header with mascot
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Image(
                            painter = painterResource(R.drawable.mascot_stethoscope),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(38.dp)
                        )
                        Text(
                            text = "One quick tap helps us verify safer guidance for you.",
                            fontSize = 12.2.sp,
                            color = ClearStepColors.Body,
                            lineHeight = 16.5.sp
                        )
                    }
                }

                // Animated 1-question-at-a-time wizard body
                AnimatedContent(
                    targetState = safeIndex,
                    transitionSpec = {
                        if (targetState > initialState) {
                            (slideInHorizontally(tween(240)) { it / 4 } + fadeIn(tween(220))) togetherWith
                                (slideOutHorizontally(tween(200)) { -it / 4 } + fadeOut(tween(160)))
                        } else {
                            (slideInHorizontally(tween(240)) { -it / 4 } + fadeIn(tween(220))) togetherWith
                                (slideOutHorizontally(tween(200)) { it / 4 } + fadeOut(tween(160)))
                        }
                    },
                    label = "followupStepTransition",
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                ) { idx ->
                    val q = questions[idx]
                    val currentPick = answers[q.id]

                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = q.question,
                            fontSize = 19.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = ClearStepColors.Ink,
                            lineHeight = 25.sp,
                            letterSpacing = (-0.3).sp
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            val letters = listOf("A", "B", "C", "D")
                            q.options.take(4).forEachIndexed { oIdx, opt ->
                                val picked = currentPick == opt
                                val cardScale by animateFloatAsState(
                                    targetValue = if (picked) 1.015f else 1f,
                                    animationSpec = tween(160),
                                    label = "optScale$oIdx"
                                )

                                Surface(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onAnswer(q.id, opt)
                                        // Effortless SaaS auto-advance on intermediate steps
                                        if (idx < questions.lastIndex) {
                                            scope.launch {
                                                delay(180L)
                                                if (stepIndex == idx) stepIndex = idx + 1
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (picked) ClearStepColors.TealSoft else ClearStepColors.Canvas,
                                    border = BorderStroke(
                                        width = if (picked) 1.75.dp else 1.dp,
                                        color = if (picked) ClearStepColors.Teal else ClearStepColors.BorderStrong
                                    ),
                                    shadowElevation = if (picked) 2.dp else 0.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .scale(cardScale)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(if (picked) ClearStepColors.Teal else ClearStepColors.Surface),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (picked) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = "Selected",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            } else {
                                                Text(
                                                    text = letters.getOrElse(oIdx) { "•" },
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = ClearStepColors.Muted
                                                )
                                            }
                                        }
                                        Text(
                                            text = opt,
                                            fontSize = 14.sp,
                                            fontWeight = if (picked) FontWeight.Bold else FontWeight.Medium,
                                            color = ClearStepColors.Ink,
                                            lineHeight = 19.sp,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                HorizontalDivider(color = ClearStepColors.Border, thickness = 1.dp)

                // Crisp footer actions
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (safeIndex > 0) {
                            Surface(
                                onClick = { stepIndex = safeIndex - 1 },
                                shape = RoundedCornerShape(999.dp),
                                color = ClearStepColors.SurfaceSubtle,
                                border = BorderStroke(1.dp, ClearStepColors.Border),
                                modifier = Modifier.size(50.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Previous question",
                                        tint = ClearStepColors.Ink,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        GradientActionButton(
                            text = if (isLastStep) {
                                if (answeredCount > 0) "Generate Verified Report" else "Generate Report"
                            } else {
                                "Next Question"
                            },
                            trailingIcon = Icons.AutoMirrored.Rounded.ArrowForward,
                            enabled = selectedOption != null || isLastStep,
                            onClick = {
                                if (isLastStep) {
                                    onSubmit()
                                } else {
                                    stepIndex = safeIndex + 1
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.Lock, null, tint = ClearStepColors.Muted, modifier = Modifier.size(11.dp))
                            Text(
                                text = "Private · Never stored in cloud",
                                fontSize = 10.5.sp,
                                color = ClearStepColors.Muted
                            )
                        }
                        Text(
                            text = "Skip all",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ClearStepColors.Muted,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onSkip)
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckStepCard(
    label: String,
    done: Boolean,
    active: Boolean
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ClearStepColors.Surface,
        border = BorderStroke(
            1.dp,
            if (done) ClearStepColors.TealBorder else ClearStepColors.Border
        ),
        shadowElevation = if (active) 2.dp else 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (done) ClearStepColors.TealSoft else Color.Transparent),
                contentAlignment = Alignment.Center
            ) {
                when {
                    done -> Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Done",
                        tint = ClearStepColors.Teal,
                        modifier = Modifier.size(15.dp)
                    )
                    active -> CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = ClearStepColors.GradientStart,
                        modifier = Modifier.size(16.dp)
                    )
                    else -> Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(ClearStepColors.SurfaceSubtle)
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = if (done || active) FontWeight.Medium else FontWeight.Normal,
                color = if (done || active) ClearStepColors.Ink else ClearStepColors.Muted,
                maxLines = 2
            )
        }
    }
}

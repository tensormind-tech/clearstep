package com.tensormind.clearstep.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tensormind.clearstep.ui.components.GradientActionButton
import com.tensormind.clearstep.ui.components.QuickExitPill
import com.tensormind.clearstep.ui.theme.ClearStepColors
import kotlinx.coroutines.delay
import kotlin.math.ceil

@Composable
fun InputBlockedScreen(
    reason: String,
    blockedUntilMs: Long,
    quickExitLabel: String,
    onContinue: () -> Unit,
    onQuickExit: () -> Unit
) {
    var secondsLeft by remember(blockedUntilMs) {
        mutableIntStateOf(
            ceil(((blockedUntilMs - System.currentTimeMillis()).coerceAtLeast(0L)) / 1000.0).toInt()
        )
    }

    LaunchedEffect(blockedUntilMs) {
        while (true) {
            val remaining = ceil(((blockedUntilMs - System.currentTimeMillis()).coerceAtLeast(0L)) / 1000.0).toInt()
            secondsLeft = remaining
            if (remaining <= 0) break
            delay(200L)
        }
    }

    // Prevent skipping cooldown via hardware/gesture Back (Quick Exit remains available for safety)
    BackHandler {
        if (secondsLeft <= 0) onContinue()
    }

    val cooldownFraction = (1f - (secondsLeft / 10f)).coerceIn(0f, 1f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ClearStepColors.Canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "ClearStep · Input Guardrail",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = ClearStepColors.Tier3Fg
            )
            QuickExitPill(label = quickExitLabel, onClick = onQuickExit)
        }

        Spacer(Modifier.weight(1f))

        Box(
            modifier = Modifier
                .size(96.dp)
                .clip(CircleShape)
                .background(ClearStepColors.Tier3Bg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Block,
                contentDescription = "Input blocked",
                tint = ClearStepColors.Tier3Fg,
                modifier = Modifier.size(50.dp)
            )
        }

        Spacer(Modifier.height(18.dp))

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
                Icon(Icons.Rounded.Warning, null, tint = ClearStepColors.Tier3Fg, modifier = Modifier.size(14.dp))
                Text(
                    text = "OUT OF SCOPE · BLOCKED",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = ClearStepColors.Tier3Fg,
                    letterSpacing = 0.6.sp
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        Text(
            text = "Health Questions Only",
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            color = ClearStepColors.Ink,
            letterSpacing = (-0.5).sp,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(8.dp))

        Text(
            text = reason.ifBlank {
                "ClearStep only answers genuine health, symptom, medicine, and care-access questions — not coding, wars, politics, or general chat."
            },
            fontSize = 14.sp,
            color = ClearStepColors.Body,
            textAlign = TextAlign.Center,
            lineHeight = 20.sp
        )

        Spacer(Modifier.height(22.dp))

        // Live 10-second cooldown card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = ClearStepColors.Surface,
            border = BorderStroke(1.dp, if (secondsLeft > 0) ClearStepColors.Tier3Border else ClearStepColors.TealBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = null,
                        tint = if (secondsLeft > 0) ClearStepColors.Tier3Fg else ClearStepColors.Teal,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (secondsLeft > 0) "Cooldown active: ${secondsLeft}s" else "Cooldown complete",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 16.sp,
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
                        "Please wait before starting another check. Repeated off-topic requests slow access for people seeking urgent health help."
                    } else {
                        "You can now return and enter a health symptom or medicine question."
                    },
                    fontSize = 12.2.sp,
                    color = ClearStepColors.Muted,
                    textAlign = TextAlign.Center,
                    lineHeight = 17.sp
                )
            }
        }

        Spacer(Modifier.weight(1f))

        GradientActionButton(
            text = if (secondsLeft > 0) "Return in ${secondsLeft}s" else "Return to Health Check",
            leadingIcon = if (secondsLeft > 0) Icons.Rounded.Timer else Icons.AutoMirrored.Rounded.ArrowBack,
            enabled = secondsLeft <= 0,
            onClick = onContinue,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(6.dp))
    }
}

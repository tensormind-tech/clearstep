package com.tensormind.clearstep.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tensormind.clearstep.R
import com.tensormind.clearstep.ui.theme.ClearStepColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SplashScreen(onFinished: () -> Unit) {
    val scale = remember { Animatable(0.86f) }
    val alpha = remember { Animatable(0f) }
    val barProgress = remember { Animatable(0.08f) }

    LaunchedEffect(Unit) {
        launch { scale.animateTo(1f, animationSpec = tween(520, easing = FastOutSlowInEasing)) }
        launch { alpha.animateTo(1f, animationSpec = tween(420)) }
        launch { barProgress.animateTo(1f, animationSpec = tween(1250, easing = FastOutSlowInEasing)) }
        delay(1350)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ClearStepColors.Canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .alpha(alpha.value)
                .scale(scale.value)
        ) {
            Image(
                painter = painterResource(R.drawable.mascot_shield),
                contentDescription = "ClearStep",
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(164.dp)
            )

            Spacer(Modifier.height(14.dp))

            Text(
                text = "ClearStep",
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.8).sp,
                color = ClearStepColors.Ink
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Private · Verified Health Access",
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = ClearStepColors.Muted
            )

            Spacer(Modifier.height(26.dp))

            Box(
                modifier = Modifier
                    .width(148.dp)
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(ClearStepColors.SurfaceSubtle)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(barProgress.value)
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(ClearStepColors.BrandGradient)
                )
            }
        }

        Text(
            text = "On-device safety · Trusted public sources",
            fontSize = 11.5.sp,
            color = ClearStepColors.Muted,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp)
        )
    }
}

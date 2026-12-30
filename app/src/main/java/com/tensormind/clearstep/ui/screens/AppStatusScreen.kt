package com.tensormind.clearstep.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tensormind.clearstep.core.model.AppStatusResponse
import com.tensormind.clearstep.ui.theme.ClearStepColors

@Composable
fun AppStatusScreen(
    status: AppStatusResponse,
    checking: Boolean,
    emergencyNumber: String,
    altEmergencyNumber: String,
    countryLabel: String,
    onRetry: () -> Unit,
    onOpenOfflineGuides: () -> Unit,
    onDialNumber: (String) -> Unit
) {
    val isMaintenance = status.mode == "maintenance"
    val is404 = status.mode == "error_404"

    val accent = when {
        isMaintenance -> ClearStepColors.Tier2Fg
        is404 -> ClearStepColors.Ink
        else -> ClearStepColors.Tier3Fg
    }
    val accentBg = when {
        isMaintenance -> ClearStepColors.Tier2Bg
        is404 -> ClearStepColors.SurfaceSubtle
        else -> ClearStepColors.Tier3Bg
    }
    val accentBorder = when {
        isMaintenance -> ClearStepColors.Tier2Border
        is404 -> ClearStepColors.BorderStrong
        else -> ClearStepColors.Tier3Border
    }
    val pillLabel = when {
        isMaintenance -> "SCHEDULED MAINTENANCE"
        is404 -> "ERROR 404"
        else -> "TEMPORARILY UNAVAILABLE"
    }
    val fallbackTitle = when {
        isMaintenance -> "Under Maintenance"
        is404 -> "Service Not Found (404)"
        else -> "Temporarily Down"
    }
    val fallbackMessage = when {
        isMaintenance -> "We're updating ClearStep to improve reliability and safety. Please check back shortly."
        is404 -> "This ClearStep screen or service is currently unavailable. Please check back later."
        else -> "ClearStep online services are temporarily paused right now. Please try again in a little while."
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ClearStepColors.Canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "ClearStep",
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = ClearStepColors.Ink,
            modifier = Modifier.padding(top = 6.dp)
        )

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(92.dp)
                    .clip(CircleShape)
                    .background(accentBg),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = accentBg,
                    border = BorderStroke(1.5.dp, accentBorder),
                    modifier = Modifier.size(86.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        when {
                            is404 -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "404",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = accent
                                )
                                Icon(
                                    Icons.Rounded.SearchOff,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            isMaintenance -> Icon(
                                Icons.Rounded.Build,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(38.dp)
                            )
                            else -> Icon(
                                Icons.Rounded.CloudOff,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = accentBg,
                border = BorderStroke(1.dp, accentBorder)
            ) {
                Text(
                    text = pillLabel,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = accent,
                    letterSpacing = 0.7.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }

            Text(
                text = status.title.ifBlank { fallbackTitle },
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                color = ClearStepColors.Ink,
                textAlign = TextAlign.Center,
                letterSpacing = (-0.4).sp
            )

            Text(
                text = status.message.ifBlank { fallbackMessage },
                fontSize = 14.5.sp,
                color = ClearStepColors.Body,
                textAlign = TextAlign.Center,
                lineHeight = 21.sp,
                modifier = Modifier.padding(horizontal = 8.dp)
            )

            if (status.eta.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ClearStepColors.Surface,
                    border = BorderStroke(1.dp, ClearStepColors.Border)
                ) {
                    Text(
                        text = status.eta,
                        fontSize = 12.8.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ClearStepColors.Ink,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            Button(
                onClick = onRetry,
                enabled = !checking,
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ClearStepColors.Teal,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                if (checking) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Checking status…", fontWeight = FontWeight.Bold)
                } else {
                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (is404) "Try Again" else "Check Again", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }

            if (status.allowOfflineGuides) {
                OutlinedButton(
                    onClick = onOpenOfflineGuides,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, ClearStepColors.TealBorder),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ClearStepColors.Teal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.Rounded.Shield, null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Open Offline SOS & Guides", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Always keep emergency phone access visible for safety
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = ClearStepColors.Tier3Bg,
            border = BorderStroke(1.dp, ClearStepColors.Tier3Border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Medical emergency? Don't wait — call local services now.",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ClearStepColors.Tier3Fg,
                    textAlign = TextAlign.Center
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onDialNumber(emergencyNumber) },
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, ClearStepColors.Tier3Border),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ClearStepColors.Tier3Fg),
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                    ) {
                        Icon(Icons.Rounded.Call, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Call $emergencyNumber ($countryLabel)", fontSize = 11.8.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    if (altEmergencyNumber != emergencyNumber) {
                        OutlinedButton(
                            onClick = { onDialNumber(altEmergencyNumber) },
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, ClearStepColors.Tier3Border),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ClearStepColors.Tier3Fg),
                            modifier = Modifier.height(38.dp)
                        ) {
                            Text("Call $altEmergencyNumber", fontSize = 11.8.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

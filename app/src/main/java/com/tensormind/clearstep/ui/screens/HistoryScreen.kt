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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tensormind.clearstep.R
import com.tensormind.clearstep.core.history.HistoryEntry
import com.tensormind.clearstep.core.model.CareTier
import com.tensormind.clearstep.ui.components.SubpageTopBar
import com.tensormind.clearstep.ui.theme.ClearStepColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    entries: List<HistoryEntry>,
    saveHistoryEnabled: Boolean,
    quickExitLabel: String,
    onBack: () -> Unit,
    onToggleSaveHistory: (Boolean) -> Unit,
    onOpenEntry: (HistoryEntry) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onClearAll: () -> Unit,
    onQuickExit: () -> Unit
) {
    var confirmClear by remember { mutableStateOf(false) }
    val formatter = remember { SimpleDateFormat("MMM d · h:mm a", Locale.getDefault()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ClearStepColors.Canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        SubpageTopBar(
            title = "History",
            quickExitLabel = quickExitLabel,
            onBack = onBack,
            onQuickExit = onQuickExit,
            trailingAction = {
                if (entries.isNotEmpty()) {
                    TextButton(onClick = { confirmClear = true }) {
                        Text("Clear", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = ClearStepColors.Tier3Fg)
                    }
                }
            }
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Local-only privacy toggle banner
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ClearStepColors.Surface,
                border = BorderStroke(1.dp, ClearStepColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.Lock, null, tint = ClearStepColors.Teal, modifier = Modifier.size(18.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Save chats on this device", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = ClearStepColors.Ink)
                        Text("Private internal storage only · Zero cloud sync", fontSize = 11.sp, color = ClearStepColors.Muted)
                    }
                    Switch(
                        checked = saveHistoryEnabled,
                        onCheckedChange = onToggleSaveHistory,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = ClearStepColors.Teal
                        )
                    )
                }
            }

            if (entries.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 48.dp, bottom = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Image(
                        painter = painterResource(R.drawable.mascot_research),
                        contentDescription = "No saved history yet",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.height(132.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "No saved checks yet",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = ClearStepColors.Ink
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (saveHistoryEnabled) {
                            "Every verified check you run will appear here privately on this phone."
                        } else {
                            "Local saving is paused for extra privacy on shared devices."
                        },
                        fontSize = 13.sp,
                        color = ClearStepColors.Muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                }
            } else {
                Text(
                    text = "${entries.size} saved check${if (entries.size == 1) "" else "s"}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ClearStepColors.Muted,
                    modifier = Modifier.padding(start = 2.dp, top = 4.dp)
                )

                entries.forEach { entry ->
                    val (bg, fg, label) = when (entry.report.tier) {
                        CareTier.HOME -> Triple(ClearStepColors.Tier1Bg, ClearStepColors.Tier1Fg, "Tier 1 · Home")
                        CareTier.LOW_COST_CLINIC -> Triple(ClearStepColors.Tier2Bg, ClearStepColors.Tier2Fg, "Tier 2 · Clinic")
                        CareTier.URGENT -> Triple(ClearStepColors.Tier3Bg, ClearStepColors.Tier3Fg, "Tier 3 · Urgent")
                        CareTier.URGENT_CRISIS -> Triple(ClearStepColors.Tier3Bg, ClearStepColors.Tier3Fg, "Crisis Support")
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ClearStepColors.Surface,
                        border = BorderStroke(1.dp, ClearStepColors.Border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenEntry(entry) }
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = bg
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = fg,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = formatter.format(Date(entry.timestampMs)),
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.5.sp,
                                        color = ClearStepColors.Muted
                                    )
                                    IconButton(
                                        onClick = { onDeleteEntry(entry.id) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete check",
                                            tint = ClearStepColors.Muted,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }

                            Text(
                                text = entry.report.headline.ifBlank { "Verified Guidance" },
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = ClearStepColors.Ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "\"${entry.query}\"",
                                fontSize = 12.5.sp,
                                color = ClearStepColors.Body,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                lineHeight = 17.sp
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = ClearStepColors.Surface,
            title = { Text("Clear all saved history?", fontWeight = FontWeight.Bold, color = ClearStepColors.Ink) },
            text = { Text("This permanently deletes all ${entries.size} locally stored checks from this device.", color = ClearStepColors.Body) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    onClearAll()
                }) {
                    Text("Delete all", color = ClearStepColors.Tier3Fg, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    Text("Cancel", color = ClearStepColors.Muted)
                }
            }
        )
    }
}

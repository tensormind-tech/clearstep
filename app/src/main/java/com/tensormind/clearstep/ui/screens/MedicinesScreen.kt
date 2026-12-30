package com.tensormind.clearstep.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tensormind.clearstep.core.i18n.UiStrings
import com.tensormind.clearstep.ui.ClearStepUiState
import com.tensormind.clearstep.ui.components.GradientActionButton
import com.tensormind.clearstep.ui.components.SubpageTopBar
import com.tensormind.clearstep.ui.theme.ClearStepColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MedicinesScreen(
    state: ClearStepUiState,
    strings: UiStrings,
    onBack: () -> Unit,
    onInputChange: (String) -> Unit,
    onAddChip: (String) -> Unit,
    onRemoveChip: (String) -> Unit,
    onCheck: () -> Unit,
    onQuickExit: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ClearStepColors.Canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        SubpageTopBar(
            title = strings.medicinesTitle,
            quickExitLabel = strings.quickExit,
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
            Text(
                text = "Check brand → generic equivalents and catch hidden duplicate active ingredients (up to 5 items).",
                fontSize = 13.5.sp,
                color = ClearStepColors.Muted,
                lineHeight = 19.sp
            )

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = ClearStepColors.Surface,
                border = BorderStroke(1.dp, ClearStepColors.BorderStrong),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = state.medInput,
                            onValueChange = onInputChange,
                            placeholder = { Text("Add brand or generic (e.g. Pepcid)", fontSize = 13.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { onAddChip(state.medInput) }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ClearStepColors.Teal,
                                unfocusedBorderColor = ClearStepColors.Border
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        IconButton(onClick = { onAddChip(state.medInput) }) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add medicine", tint = ClearStepColors.Teal)
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        state.medChips.forEach { med ->
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = ClearStepColors.TealSoft,
                                border = BorderStroke(1.dp, ClearStepColors.TealBorder)
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(med, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = ClearStepColors.Ink)
                                    IconButton(
                                        onClick = { onRemoveChip(med) },
                                        modifier = Modifier.size(22.dp)
                                    ) {
                                        Icon(Icons.Rounded.Close, "Remove $med", tint = ClearStepColors.Muted, modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                        }
                    }

                    GradientActionButton(
                        text = if (state.medLoading) "Checking RxNorm…" else "Check Generic & Overlap",
                        onClick = onCheck,
                        enabled = !state.medLoading,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (state.medLoading) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(color = ClearStepColors.Teal, strokeWidth = 2.5.dp, modifier = Modifier.size(24.dp))
                }
            }

            state.medError?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ClearStepColors.WarnBg,
                    border = BorderStroke(1.dp, ClearStepColors.WarnBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(msg, fontSize = 12.sp, color = ClearStepColors.WarnFg, modifier = Modifier.padding(11.dp))
                }
            }

            state.medResult?.let { res ->
                res.duplicates.forEach { dup ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ClearStepColors.WarnBg,
                        border = BorderStroke(1.5.dp, ClearStepColors.WarnFg),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(Icons.Rounded.Warning, null, tint = ClearStepColors.WarnFg, modifier = Modifier.size(22.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = "Duplicate Active Ingredient Detected",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ClearStepColors.WarnFg
                                )
                                Text(
                                    text = dup.message,
                                    fontSize = 12.5.sp,
                                    color = ClearStepColors.Body,
                                    lineHeight = 18.sp
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "Generic Equivalents",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = ClearStepColors.Ink
                )

                res.items.forEach { item ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ClearStepColors.Surface,
                        border = BorderStroke(1.dp, ClearStepColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${item.queryName} → ${item.genericName}",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ClearStepColors.Ink,
                                    modifier = Modifier.weight(1f)
                                )
                                item.rxcui?.let { code ->
                                    Text(
                                        text = "RxCUI $code",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ClearStepColors.Teal
                                    )
                                }
                            }
                            Text(item.drugClass, fontSize = 12.sp, color = ClearStepColors.Muted)
                            item.boxedWarning?.let { bw ->
                                Text("Boxed warning: $bw", fontSize = 11.5.sp, color = ClearStepColors.Tier3Fg)
                            }
                            item.warnings.take(1).forEach { w ->
                                Text(w, fontSize = 11.5.sp, color = ClearStepColors.Body)
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (item.labelVerified) ClearStepColors.Tier1Bg else ClearStepColors.SurfaceSubtle
                            ) {
                                Text(
                                    text = if (item.labelVerified) "openFDA / RxNorm checked" else "Offline — check online for label",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (item.labelVerified) ClearStepColors.Tier1Fg else ClearStepColors.Muted,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ClearStepColors.Surface,
                    border = BorderStroke(1.dp, ClearStepColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text("3 Questions for Your Pharmacist", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = ClearStepColors.Ink)
                        res.pharmacistQuestions.forEachIndexed { idx, q ->
                            Text("${idx + 1}. $q", fontSize = 12.3.sp, color = ClearStepColors.Body, lineHeight = 17.sp)
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = "Source: RxNorm (U.S. NLM) & openFDA public-domain labels. No doses prescribed; confirm changes with a licensed pharmacist.",
                fontSize = 10.5.sp,
                color = ClearStepColors.Muted,
                lineHeight = 14.sp
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

package com.tensormind.clearstep.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Female
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Male
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Transgender
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tensormind.clearstep.R
import com.tensormind.clearstep.core.i18n.UiStrings
import com.tensormind.clearstep.core.model.CountryOption
import com.tensormind.clearstep.core.model.LanguageCode
import com.tensormind.clearstep.core.model.RegionDirectory
import com.tensormind.clearstep.core.model.UserProfile
import com.tensormind.clearstep.ui.components.GradientActionButton
import com.tensormind.clearstep.ui.components.TrustBadgePill
import com.tensormind.clearstep.ui.theme.ClearStepColors

private data class GenderChoice(
    val id: String,
    val label: String,
    val icon: ImageVector
)

private val GENDER_CHOICES = listOf(
    GenderChoice("Female", "Female", Icons.Rounded.Female),
    GenderChoice("Male", "Male", Icons.Rounded.Male),
    GenderChoice("Non-binary", "Non-binary", Icons.Rounded.Transgender),
    GenderChoice("Prefer not to say", "Prefer not to say", Icons.Rounded.VisibilityOff)
)

private val AGE_PRESETS = listOf(
    "< 12" to 8,
    "12–17" to 15,
    "18–39" to 26,
    "40–64" to 50,
    "65+" to 68
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryScreen(
    strings: UiStrings,
    selectedLang: LanguageCode,
    userProfile: UserProfile,
    regionDetecting: Boolean,
    onSelectLanguage: (LanguageCode) -> Unit,
    onDetectRegion: () -> Unit,
    onSelectCountry: (CountryOption) -> Unit,
    onOpenLegal: (Int) -> Unit,
    onSaveProfileAndEnter: (age: Int?, gender: String) -> Unit,
    onSkipProfileAndEnter: () -> Unit,
    onEnterExistingProfile: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    var step by remember { mutableIntStateOf(0) }
    var langExpanded by remember { mutableStateOf(false) }
    var showCountrySheet by remember { mutableStateOf(false) }
    var countrySearch by remember { mutableStateOf("") }

    var ageText by remember(userProfile.age) {
        mutableStateOf(userProfile.age?.toString().orEmpty())
    }
    var selectedGender by remember(userProfile.gender) {
        mutableStateOf(userProfile.gender)
    }

    LaunchedEffect(Unit) {
        if (userProfile.countryCode.isBlank()) {
            onDetectRegion()
        }
    }

    BackHandler(enabled = step == 1) {
        step = 0
    }

    val parsedAge = ageText.toIntOrNull()?.takeIf { it in 1..120 }
    val hasSavedProfile = userProfile.completed && (userProfile.age != null || userProfile.gender.isNotBlank() || userProfile.countryName.isNotBlank())
    val flagEmoji = remember(userProfile.countryCode) { RegionDirectory.flagForCode(userProfile.countryCode) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ClearStepColors.Canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Minimal top header with expanding 2-step indicator
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = strings.secureEntrance,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = ClearStepColors.Ink
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(2) { idx ->
                    val isActive = idx == step
                    val w by animateDpAsState(
                        targetValue = if (isActive) 28.dp else 8.dp,
                        animationSpec = tween(260, easing = FastOutSlowInEasing),
                        label = "onboardPill$idx"
                    )
                    Box(
                        modifier = Modifier
                            .height(6.dp)
                            .width(w)
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                if (isActive) ClearStepColors.BrandGradient
                                else Brush.horizontalGradient(
                                    listOf(ClearStepColors.BorderStrong, ClearStepColors.BorderStrong)
                                )
                            )
                    )
                }
            }
        }

        AnimatedContent(
            targetState = step,
            transitionSpec = {
                if (targetState > initialState) {
                    (slideInHorizontally(tween(300, easing = FastOutSlowInEasing)) { it / 3 } + fadeIn(tween(260))) togetherWith
                        (slideOutHorizontally(tween(240, easing = FastOutSlowInEasing)) { -it / 4 } + fadeOut(tween(180)))
                } else {
                    (slideInHorizontally(tween(300, easing = FastOutSlowInEasing)) { -it / 3 } + fadeIn(tween(260))) togetherWith
                        (slideOutHorizontally(tween(240, easing = FastOutSlowInEasing)) { it / 4 } + fadeOut(tween(180)))
                }
            },
            modifier = Modifier.weight(1f),
            label = "onboardingSteps"
        ) { currentStep ->
            if (currentStep == 0) {
                WelcomeStep(
                    strings = strings,
                    selectedLang = selectedLang,
                    langExpanded = langExpanded,
                    onToggleLangMenu = { langExpanded = it },
                    onSelectLanguage = onSelectLanguage,
                    hasSavedProfile = hasSavedProfile,
                    userProfile = userProfile,
                    flagEmoji = flagEmoji,
                    onEditProfile = { step = 1 },
                    onOpenLegal = onOpenLegal,
                    onPrimaryClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (hasSavedProfile) onEnterExistingProfile() else step = 1
                    }
                )
            } else {
                ProfileStep(
                    ageText = ageText,
                    parsedAge = parsedAge,
                    selectedGender = selectedGender,
                    userProfile = userProfile,
                    flagEmoji = flagEmoji,
                    regionDetecting = regionDetecting,
                    onAgeChange = { raw ->
                        ageText = raw.filter { it.isDigit() }.take(3)
                    },
                    onSelectAgePreset = { presetAge ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        ageText = presetAge.toString()
                    },
                    onSelectGender = { g ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedGender = if (selectedGender == g) "" else g
                    },
                    onOpenCountryPicker = {
                        countrySearch = ""
                        showCountrySheet = true
                    },
                    onBack = { step = 0 },
                    onSkip = onSkipProfileAndEnter,
                    onSave = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSaveProfileAndEnter(parsedAge, selectedGender)
                    }
                )
            }
        }
    }

    // Searchable Country Picker Sheet
    if (showCountrySheet) {
        val filteredCountries = remember(countrySearch) {
            val q = countrySearch.trim().lowercase()
            if (q.isEmpty()) RegionDirectory.countries
            else RegionDirectory.countries.filter {
                it.name.lowercase().contains(q) || it.code.lowercase().contains(q)
            }
        }

        ModalBottomSheet(
            onDismissRequest = { showCountrySheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = ClearStepColors.Surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Select Country / Region",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = ClearStepColors.Ink
                    )
                    Surface(
                        onClick = {
                            onDetectRegion()
                            showCountrySheet = false
                        },
                        shape = RoundedCornerShape(999.dp),
                        color = ClearStepColors.TealSoft,
                        border = BorderStroke(1.dp, ClearStepColors.TealBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.MyLocation, null, tint = ClearStepColors.Teal, modifier = Modifier.size(13.dp))
                            Text("Auto-detect", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = ClearStepColors.Teal)
                        }
                    }
                }

                OutlinedTextField(
                    value = countrySearch,
                    onValueChange = { countrySearch = it },
                    placeholder = { Text("Search country…", fontSize = 13.5.sp) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = ClearStepColors.Muted, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = ClearStepColors.Canvas,
                        unfocusedContainerColor = ClearStepColors.Canvas,
                        focusedBorderColor = ClearStepColors.Teal,
                        unfocusedBorderColor = ClearStepColors.Border
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(filteredCountries, key = { it.code }) { item ->
                        val isSelected = item.code.equals(userProfile.countryCode, ignoreCase = true)
                        Surface(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectCountry(item)
                                showCountrySheet = false
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) ClearStepColors.TealSoft else Color.Transparent,
                            border = if (isSelected) BorderStroke(1.dp, ClearStepColors.TealBorder) else null,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(item.flag, fontSize = 20.sp)
                                    Column {
                                        Text(
                                            item.name,
                                            fontSize = 14.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = ClearStepColors.Ink
                                        )
                                        Text(
                                            "Emergency: ${item.emergencyNumber}",
                                            fontSize = 11.5.sp,
                                            color = ClearStepColors.Muted
                                        )
                                    }
                                }
                                if (isSelected) {
                                    Icon(Icons.Rounded.Check, null, tint = ClearStepColors.Teal, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun WelcomeStep(
    strings: UiStrings,
    selectedLang: LanguageCode,
    langExpanded: Boolean,
    onToggleLangMenu: (Boolean) -> Unit,
    onSelectLanguage: (LanguageCode) -> Unit,
    hasSavedProfile: Boolean,
    userProfile: UserProfile,
    flagEmoji: String,
    onEditProfile: () -> Unit,
    onOpenLegal: (Int) -> Unit,
    onPrimaryClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(10.dp))

        Surface(
            shape = RoundedCornerShape(999.dp),
            color = ClearStepColors.Surface,
            border = BorderStroke(1.dp, ClearStepColors.Border),
            shadowElevation = 1.dp
        ) {
            Text(
                text = strings.askClearStep,
                fontSize = 12.2.sp,
                fontWeight = FontWeight.SemiBold,
                color = ClearStepColors.Ink,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }

        Spacer(Modifier.height(14.dp))

        Text(
            text = strings.entryHeadline,
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            color = ClearStepColors.Ink,
            letterSpacing = (-0.6).sp,
            lineHeight = 35.sp,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(8.dp))

        Text(
            text = strings.entrySub,
            fontSize = 14.sp,
            color = ClearStepColors.Body,
            textAlign = TextAlign.Center,
            lineHeight = 20.sp,
            modifier = Modifier.padding(horizontal = 8.dp)
        )

        Spacer(Modifier.height(14.dp))

        // Mascot over soft radial glow
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(200.dp)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                ClearStepColors.Teal.copy(alpha = 0.10f),
                                ClearStepColors.GradientStart.copy(alpha = 0.05f),
                                Color.Transparent
                            )
                        )
                    )
            )
            Image(
                painter = painterResource(R.drawable.mascot_shield),
                contentDescription = "ClearStep privacy cloud mascot",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth(0.68f)
                    .height(178.dp)
            )
        }

        Spacer(Modifier.height(10.dp))

        Column(
            verticalArrangement = Arrangement.spacedBy(9.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            TrustBadgePill(
                icon = Icons.Rounded.Lock,
                label = strings.privateSession,
                tint = ClearStepColors.Ink
            )
            TrustBadgePill(
                icon = Icons.Rounded.DoNotDisturbOn,
                label = strings.zeroDisk,
                tint = ClearStepColors.Tier3Fg
            )
            TrustBadgePill(
                icon = Icons.Rounded.AirplanemodeActive,
                label = strings.worksOffline,
                tint = ClearStepColors.Ink
            )
        }

        Spacer(Modifier.weight(1f, fill = true))
        Spacer(Modifier.height(18.dp))

        if (hasSavedProfile) {
            val parts = buildList {
                userProfile.age?.let { add("$it yrs") }
                if (userProfile.gender.isNotBlank()) add(userProfile.gender)
                if (userProfile.countryName.isNotBlank()) add("$flagEmoji ${userProfile.countryName}")
            }
            Surface(
                onClick = onEditProfile,
                shape = RoundedCornerShape(16.dp),
                color = ClearStepColors.TealSoft,
                border = BorderStroke(1.dp, ClearStepColors.TealBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = parts.joinToString(" · "),
                        fontSize = 12.6.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ClearStepColors.TealDark,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Edit",
                        fontSize = 12.2.sp,
                        fontWeight = FontWeight.Bold,
                        color = ClearStepColors.Teal
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        Box(modifier = Modifier.fillMaxWidth()) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = ClearStepColors.Surface,
                border = BorderStroke(1.dp, ClearStepColors.Border),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleLangMenu(true) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = strings.language,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = ClearStepColors.Muted
                        )
                        Text(
                            text = "${selectedLang.nativeLabel}  ·  Español · हिन्दी · +3",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ClearStepColors.Ink
                        )
                    }
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Choose language",
                        tint = ClearStepColors.Muted
                    )
                }
            }

            DropdownMenu(
                expanded = langExpanded,
                onDismissRequest = { onToggleLangMenu(false) }
            ) {
                LanguageCode.entries.forEach { code ->
                    DropdownMenuItem(
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(code.shortLabel, fontWeight = FontWeight.Bold, color = ClearStepColors.Teal)
                                Text(code.nativeLabel)
                            }
                        },
                        onClick = {
                            onToggleLangMenu(false)
                            onSelectLanguage(code)
                        }
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        GradientActionButton(
            text = if (hasSavedProfile) strings.enterSecurely else "Continue",
            leadingIcon = if (hasSavedProfile) Icons.Rounded.Lock else null,
            trailingIcon = Icons.AutoMirrored.Rounded.ArrowForward,
            onClick = onPrimaryClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
        )

        Spacer(Modifier.height(10.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Terms of Use",
                fontSize = 12.sp,
                color = ClearStepColors.Muted,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.clickable { onOpenLegal(0) }
            )
            Text("·", fontSize = 12.sp, color = ClearStepColors.Muted)
            Text(
                text = "Privacy Policy",
                fontSize = 12.sp,
                color = ClearStepColors.Muted,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.clickable { onOpenLegal(1) }
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun ProfileStep(
    ageText: String,
    parsedAge: Int?,
    selectedGender: String,
    userProfile: UserProfile,
    flagEmoji: String,
    regionDetecting: Boolean,
    onAgeChange: (String) -> Unit,
    onSelectAgePreset: (Int) -> Unit,
    onSelectGender: (String) -> Unit,
    onOpenCountryPicker: () -> Unit,
    onBack: () -> Unit,
    onSkip: () -> Unit,
    onSave: () -> Unit
) {
    val ageTag = when {
        parsedAge == null -> null
        parsedAge < 18 -> "Child safety checks ON" to ClearStepColors.Tier2Fg
        parsedAge >= 65 -> "Senior atypical checks ON" to ClearStepColors.Teal
        else -> "Adult guidance" to ClearStepColors.Muted
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = ClearStepColors.TealSoft,
                    border = BorderStroke(1.dp, ClearStepColors.TealBorder)
                ) {
                    Text(
                        text = "OPTIONAL · ON-DEVICE ONLY",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = ClearStepColors.Teal,
                        letterSpacing = 0.6.sp,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = "Personalize your guidance",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = ClearStepColors.Ink,
                    letterSpacing = (-0.5).sp,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Helps tailor safer age, health & local clinic advice. Stored only on this phone.",
                    fontSize = 13.3.sp,
                    color = ClearStepColors.Muted,
                    lineHeight = 19.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 6.dp)
                )
            }

            // Card 1: Age
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = ClearStepColors.Surface,
                border = BorderStroke(1.dp, ClearStepColors.Border),
                shadowElevation = 1.5.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            IconBadge(Icons.Rounded.Cake, ClearStepColors.Teal, ClearStepColors.TealSoft)
                            Text("Your age", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = ClearStepColors.Ink)
                        }
                        if (ageTag != null) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (parsedAge != null && (parsedAge < 18 || parsedAge >= 65)) ClearStepColors.TealSoft else ClearStepColors.SurfaceSubtle
                            ) {
                                Text(
                                    text = ageTag.first,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ageTag.second,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = ageText,
                        onValueChange = onAgeChange,
                        placeholder = {
                            Text("Enter age (e.g. 26)", fontSize = 14.sp, color = ClearStepColors.Muted)
                        },
                        suffix = {
                            Text("years", fontSize = 13.sp, color = ClearStepColors.Muted, fontWeight = FontWeight.Medium)
                        },
                        textStyle = TextStyle(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = ClearStepColors.Ink
                        ),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = ClearStepColors.Canvas,
                            unfocusedContainerColor = ClearStepColors.Canvas,
                            focusedBorderColor = ClearStepColors.Teal,
                            unfocusedBorderColor = ClearStepColors.BorderStrong.copy(alpha = 0.7f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        AGE_PRESETS.forEach { (label, valAge) ->
                            val isSelected = parsedAge == valAge
                            Surface(
                                onClick = { onSelectAgePreset(valAge) },
                                shape = RoundedCornerShape(999.dp),
                                color = if (isSelected) ClearStepColors.TealSoft else ClearStepColors.SurfaceSubtle,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) ClearStepColors.TealBorder else ClearStepColors.Border
                                )
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isSelected) ClearStepColors.Teal else ClearStepColors.Body,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Card 2: Gender (2×2 tactile grid)
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = ClearStepColors.Surface,
                border = BorderStroke(1.dp, ClearStepColors.Border),
                shadowElevation = 1.5.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            IconBadge(Icons.Rounded.Person, Color(0xFF5B4CE2), Color(0xFFEFEDFD))
                            Text("Gender", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = ClearStepColors.Ink)
                        }
                        Text("Optional", fontSize = 11.5.sp, color = ClearStepColors.Muted, fontWeight = FontWeight.Medium)
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        GENDER_CHOICES.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pair.forEach { choice ->
                                    val isSelected = selectedGender == choice.id
                                    val bg by animateColorAsState(
                                        targetValue = if (isSelected) ClearStepColors.TealSoft else ClearStepColors.Canvas,
                                        animationSpec = tween(180),
                                        label = "genderBg${choice.id}"
                                    )
                                    val border by animateColorAsState(
                                        targetValue = if (isSelected) ClearStepColors.Teal else ClearStepColors.Border,
                                        animationSpec = tween(180),
                                        label = "genderBorder${choice.id}"
                                    )
                                    Surface(
                                        onClick = { onSelectGender(choice.id) },
                                        shape = RoundedCornerShape(14.dp),
                                        color = bg,
                                        border = BorderStroke(if (isSelected) 1.4.dp else 1.dp, border),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = choice.icon,
                                                contentDescription = null,
                                                tint = if (isSelected) ClearStepColors.Teal else ClearStepColors.Muted,
                                                modifier = Modifier.size(17.dp)
                                            )
                                            Text(
                                                text = choice.label,
                                                fontSize = 12.2.sp,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isSelected) ClearStepColors.TealDark else ClearStepColors.Ink,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Card 3: Country / Region (Auto-detected via IP)
            Surface(
                shape = RoundedCornerShape(22.dp),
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            IconBadge(Icons.Rounded.Public, ClearStepColors.Tier2Fg, ClearStepColors.Tier2Bg)
                            Text("Country / Region", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = ClearStepColors.Ink)
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = when {
                                regionDetecting -> ClearStepColors.SurfaceSubtle
                                userProfile.countryAutoDetected -> ClearStepColors.Tier1Bg
                                else -> ClearStepColors.SurfaceSubtle
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (regionDetecting) {
                                    CircularProgressIndicator(
                                        strokeWidth = 1.8.dp,
                                        color = ClearStepColors.Teal,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Text("Detecting…", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = ClearStepColors.Muted)
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(if (userProfile.countryAutoDetected) ClearStepColors.Tier1Fg else ClearStepColors.Muted)
                                    )
                                    Text(
                                        text = if (userProfile.countryAutoDetected) "Auto-detected" else "Tap to set",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (userProfile.countryAutoDetected) ClearStepColors.Tier1Fg else ClearStepColors.Muted
                                    )
                                }
                            }
                        }
                    }

                    Surface(
                        onClick = onOpenCountryPicker,
                        shape = RoundedCornerShape(14.dp),
                        color = ClearStepColors.Canvas,
                        border = BorderStroke(1.dp, ClearStepColors.BorderStrong.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(flagEmoji, fontSize = 22.sp)
                                Column {
                                    Text(
                                        text = userProfile.countryName.ifBlank { "Detecting location…" },
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ClearStepColors.Ink
                                    )
                                    Text(
                                        text = "Emergency line: ${userProfile.emergencyNumber}",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        color = ClearStepColors.Muted
                                    )
                                }
                            }
                            Text(
                                text = "Change",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = ClearStepColors.Teal
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(Icons.Rounded.Lock, null, tint = ClearStepColors.Muted, modifier = Modifier.size(12.dp))
                        Text(
                            text = "Detected from network region · Your IP address is never saved.",
                            fontSize = 11.sp,
                            color = ClearStepColors.Muted
                        )
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
        }

        // Fixed bottom CTA bar
        Surface(color = ClearStepColors.Canvas) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(color = ClearStepColors.Border)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = onBack,
                            shape = CircleShape,
                            color = ClearStepColors.Surface,
                            border = BorderStroke(1.dp, ClearStepColors.BorderStrong),
                            modifier = Modifier.size(52.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                    tint = ClearStepColors.Ink,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        GradientActionButton(
                            text = "Enter ClearStep",
                            trailingIcon = Icons.AutoMirrored.Rounded.ArrowForward,
                            onClick = onSave,
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                        )
                    }
                    Text(
                        text = "Skip for now",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ClearStepColors.Muted,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onSkip)
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun IconBadge(icon: ImageVector, tint: Color, bg: Color) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
    }
}

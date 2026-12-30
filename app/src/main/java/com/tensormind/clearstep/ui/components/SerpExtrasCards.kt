package com.tensormind.clearstep.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tensormind.clearstep.core.model.NearbyPlace
import com.tensormind.clearstep.core.model.SerpApiMeta
import com.tensormind.clearstep.core.model.SourceRef
import com.tensormind.clearstep.core.model.VisualGuideImage
import com.tensormind.clearstep.ui.theme.ClearStepColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URL

private object RemoteThumbCache {
    private val cache = object : LruCache<String, Bitmap>(32) {}
    fun get(url: String): Bitmap? = cache.get(url)
    fun put(url: String, bmp: Bitmap) {
        cache.put(url, bmp)
    }
}

private data class RemoteBitmapState(
    val bitmap: Bitmap? = null,
    val loading: Boolean = true
)

@Composable
private fun rememberRemoteBitmapState(url: String): RemoteBitmapState {
    val cached = remember(url) { RemoteThumbCache.get(url) }
    var state by remember(url) {
        mutableStateOf(
            if (cached != null) RemoteBitmapState(cached, false)
            else RemoteBitmapState(null, url.startsWith("https://"))
        )
    }
    LaunchedEffect(url) {
        if (cached != null || !url.startsWith("https://")) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val conn = URL(url).openConnection().apply {
                    connectTimeout = 5000
                    readTimeout = 7000
                }
                conn.getInputStream().use { stream ->
                    BitmapFactory.decodeStream(stream, null, BitmapFactory.Options().apply { inSampleSize = 1 })
                }
            }.getOrNull()
        }
        if (loaded != null) {
            RemoteThumbCache.put(url, loaded)
        }
        state = RemoteBitmapState(loaded, false)
    }
    return state
}

private fun formatQuotaLine(meta: SerpApiMeta?): String? {
    if (meta == null || !meta.configured) return null
    return when {
        meta.reason == "loop_guard" ->
            "Temporarily paused for safety — retry shortly"
        meta.reason == "monthly_limit" ->
            "Monthly clinic/visual limit (${meta.monthUsed}/${meta.monthLimit}) reached"
        meta.cooldownUntilMs != null && meta.cooldownUntilMs > System.currentTimeMillis() -> {
            val remSec = ((meta.cooldownUntilMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(1L)
            val h = remSec / 3600L
            val m = ((remSec % 3600L) / 60L).coerceAtLeast(1L)
            val wait = if (h > 0) "${h}h ${m}m" else "${m}m"
            "${meta.burstUsed}/${meta.burstLimit} · Cooldown $wait"
        }
        meta.monthLimit >= 9999 ->
            "Unlimited live lookup access active"
        meta.burstLimit >= 999 ->
            "No cooldown · ${meta.monthUsed}/${meta.monthLimit} mo"
        else ->
            "${meta.burstUsed}/${meta.burstLimit} before cooldown · ${meta.monthUsed}/${meta.monthLimit} mo"
    }
}

/** Transparent badge showing Groq synthesis grounded strictly in open-source medical databases. */
@Composable
fun MedicalAiBadgeCard(
    sourcesCount: Int,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ClearStepColors.SurfaceSubtle,
        border = BorderStroke(1.dp, ClearStepColors.Border),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = ClearStepColors.Teal,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = if (sourcesCount > 0) {
                    "Groq AI · Grounded in $sourcesCount live medical database source(s) (NLM, PubMed, openFDA)"
                } else {
                    "Groq AI · Grounded in open-source medical databases"
                },
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = ClearStepColors.Body,
                lineHeight = 16.5.sp
            )
        }
    }
}

/** Collapsible dropdown card for verified medical & web citations (collapsed by default). */
@Composable
fun VerifiedSourcesCard(
    sources: List<SourceRef>,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (sources.isEmpty()) return
    var expanded by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ClearStepColors.Surface,
        border = BorderStroke(1.dp, ClearStepColors.Border),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(ClearStepColors.TealSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Public,
                            contentDescription = null,
                            tint = ClearStepColors.Teal,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Verified sources (${sources.size})",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = ClearStepColors.Ink
                        )
                        Text(
                            text = if (expanded) "Tap any source to open the original health page" else "Tap to view trusted health pages",
                            fontSize = 11.6.sp,
                            color = ClearStepColors.Muted
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = if (expanded) "Hide sources" else "Show sources",
                    tint = ClearStepColors.Muted
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    sources.take(6).forEach { src ->
                        val canOpen = src.url.startsWith("https://")
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = ClearStepColors.Canvas,
                            border = BorderStroke(1.dp, ClearStepColors.Border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = canOpen) { onOpenUrl(src.url) }
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = src.organization,
                                        fontSize = 11.4.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ClearStepColors.Teal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (canOpen) {
                                        Icon(
                                            Icons.AutoMirrored.Rounded.OpenInNew,
                                            contentDescription = "Open source",
                                            tint = ClearStepColors.Teal,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = src.title,
                                    fontSize = 13.4.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ClearStepColors.Ink,
                                    lineHeight = 18.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (src.excerpt.isNotBlank()) {
                                    Text(
                                        text = src.excerpt,
                                        fontSize = 12.sp,
                                        color = ClearStepColors.Body,
                                        lineHeight = 17.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NearbyCareCard(
    defaultQuery: String,
    places: List<NearbyPlace>,
    locationLabel: String,
    loading: Boolean,
    error: String?,
    serpapiMeta: SerpApiMeta?,
    onSearch: (query: String, area: String) -> Unit,
    onDialNumber: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var areaInput by remember { mutableStateOf("") }
    var cityError by remember { mutableStateOf<String?>(null) }
    val quotaText = remember(serpapiMeta) { formatQuotaLine(serpapiMeta) }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ClearStepColors.Surface,
        border = BorderStroke(1.dp, ClearStepColors.Border),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(ClearStepColors.Tier1Bg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.LocationOn,
                        contentDescription = null,
                        tint = ClearStepColors.Tier1Fg,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Top-rated clinics & photos",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = ClearStepColors.Ink
                    )
                    Text(
                        text = "Enter your city to load Google Maps listings & photos",
                        fontSize = 11.8.sp,
                        color = ClearStepColors.Muted
                    )
                }
            }

            if (quotaText != null) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (serpapiMeta?.allowed == false) ClearStepColors.Tier2Bg else ClearStepColors.TealSoft
                ) {
                    Text(
                        text = quotaText,
                        fontSize = 11.2.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (serpapiMeta?.allowed == false) ClearStepColors.Tier2Fg else ClearStepColors.Teal,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = areaInput,
                    onValueChange = {
                        areaInput = it.take(60)
                        if (cityError != null) cityError = null
                    },
                    placeholder = { Text("Enter your city (e.g. Delhi, New York)", fontSize = 12.8.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = ClearStepColors.Canvas,
                        unfocusedContainerColor = ClearStepColors.Canvas,
                        focusedBorderColor = ClearStepColors.Teal,
                        unfocusedBorderColor = ClearStepColors.BorderStrong
                    ),
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = {
                        val trimmed = areaInput.trim()
                        if (trimmed.length < 2) {
                            cityError = "Please enter your city first to show the top-rated clinics and photos."
                        } else {
                            cityError = null
                            onSearch(defaultQuery, trimmed)
                        }
                    },
                    enabled = !loading,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ClearStepColors.TealBorder),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ClearStepColors.Teal)
                ) {
                    if (loading) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = ClearStepColors.Teal,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Text(if (places.isEmpty()) "Search" else "Refresh", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                }
            }

            val shownError = cityError ?: error
            if (!shownError.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ClearStepColors.Tier2Bg,
                    border = BorderStroke(1.dp, ClearStepColors.Tier2Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = shownError,
                        fontSize = 12.5.sp,
                        color = ClearStepColors.Tier2Fg,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(11.dp)
                    )
                }
            }

            if (places.isNotEmpty()) {
                Text(
                    text = "Best rated in ${locationLabel.ifBlank { areaInput.trim() }}",
                    fontSize = 11.8.sp,
                    color = ClearStepColors.Muted,
                    fontWeight = FontWeight.Medium
                )
                places.take(3).forEachIndexed { idx, place ->
                    TopClinicCard(
                        rank = idx + 1,
                        place = place,
                        onDialNumber = onDialNumber,
                        onOpenUrl = onOpenUrl
                    )
                }
            }
        }
    }
}

@Composable
private fun TopClinicCard(
    rank: Int,
    place: NearbyPlace,
    onDialNumber: (String) -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val allPhotos = remember(place.photos, place.thumbnailUrl) {
        (place.photos + listOfNotNull(place.thumbnailUrl.takeIf { it.startsWith("https://") }))
            .distinct()
            .take(3)
    }
    val heroPhoto = allPhotos.firstOrNull()
    val heroImgState = if (heroPhoto != null) rememberRemoteBitmapState(heroPhoto) else RemoteBitmapState(null, false)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ClearStepColors.Canvas,
        border = BorderStroke(1.dp, ClearStepColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            if (heroPhoto != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(148.dp)
                        .background(ClearStepColors.SurfaceSubtle)
                        .clickable {
                            if (place.directionsUrl.startsWith("https://")) onOpenUrl(place.directionsUrl)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = heroImgState.bitmap
                    when {
                        bmp != null -> Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = place.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        heroImgState.loading -> CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = ClearStepColors.Teal,
                            modifier = Modifier.size(20.dp)
                        )
                        else -> Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Rounded.LocalHospital,
                                contentDescription = null,
                                tint = ClearStepColors.Muted,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = "Photo unavailable · Tap for Maps",
                                fontSize = 11.sp,
                                color = ClearStepColors.Muted
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = ClearStepColors.Ink.copy(alpha = 0.78f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = "#$rank Top Rated",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = ClearStepColors.Surface,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (allPhotos.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    allPhotos.drop(1).forEach { pUrl ->
                        val pState = rememberRemoteBitmapState(pUrl)
                        Box(
                            modifier = Modifier
                                .size(width = 96.dp, height = 64.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(ClearStepColors.SurfaceSubtle)
                                .clickable {
                                    if (place.directionsUrl.startsWith("https://")) onOpenUrl(place.directionsUrl)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            val bmp = pState.bitmap
                            when {
                                bmp != null -> Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "${place.name} photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                pState.loading -> CircularProgressIndicator(
                                    strokeWidth = 1.6.dp,
                                    color = ClearStepColors.Teal,
                                    modifier = Modifier.size(14.dp)
                                )
                                else -> Icon(Icons.Rounded.ImageSearch, null, tint = ClearStepColors.Muted, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = place.name,
                        fontSize = 14.2.sp,
                        fontWeight = FontWeight.Bold,
                        color = ClearStepColors.Ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (place.rating != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.padding(start = 8.dp)
                        ) {
                            Icon(Icons.Rounded.Star, null, tint = ClearStepColors.Tier2Fg, modifier = Modifier.size(15.dp))
                            Text(
                                text = if (place.reviews != null) "${place.rating} (${place.reviews})" else "${place.rating}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = ClearStepColors.Ink
                            )
                        }
                    }
                }

                if (place.type.isNotBlank()) {
                    Text(text = place.type, fontSize = 11.4.sp, color = ClearStepColors.Teal, fontWeight = FontWeight.SemiBold)
                }
                if (place.address.isNotBlank()) {
                    Text(text = place.address, fontSize = 12.sp, color = ClearStepColors.Body, lineHeight = 17.sp)
                }
                if (place.openState.isNotBlank()) {
                    Text(
                        text = place.openState,
                        fontSize = 11.6.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (place.openState.contains("Open", ignoreCase = true)) ClearStepColors.Tier1Fg else ClearStepColors.Muted
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .horizontalScroll(rememberScrollState())
                ) {
                    if (place.phone.isNotBlank()) {
                        OutlinedButton(
                            onClick = { onDialNumber(place.phone) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(Icons.Rounded.Call, null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Call", fontSize = 12.sp)
                        }
                    }
                    if (place.directionsUrl.startsWith("https://")) {
                        OutlinedButton(
                            onClick = { onOpenUrl(place.directionsUrl) },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, ClearStepColors.TealBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ClearStepColors.Teal),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(Icons.Rounded.Directions, null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Directions", fontSize = 12.sp)
                        }
                    }
                    if (place.website.startsWith("https://")) {
                        OutlinedButton(
                            onClick = { onOpenUrl(place.website) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(Icons.Rounded.Language, null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Website", fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VisualGuidesCard(
    topic: String,
    images: List<VisualGuideImage>,
    loading: Boolean,
    error: String?,
    onLoad: (topic: String) -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ClearStepColors.Surface,
        border = BorderStroke(1.dp, ClearStepColors.Border),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(ClearStepColors.TealSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.ImageSearch,
                            contentDescription = null,
                            tint = ClearStepColors.Teal,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Educational visual references",
                            fontSize = 14.8.sp,
                            fontWeight = FontWeight.Bold,
                            color = ClearStepColors.Ink
                        )
                        Text(
                            text = "Verified public diagrams — not a diagnosis",
                            fontSize = 11.8.sp,
                            color = ClearStepColors.Muted
                        )
                    }
                }
                OutlinedButton(
                    onClick = { onLoad(topic) },
                    enabled = !loading && topic.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ClearStepColors.TealBorder),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ClearStepColors.Teal)
                ) {
                    if (loading) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = ClearStepColors.Teal,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Text(if (images.isEmpty()) "View" else "Reload", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (!error.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ClearStepColors.Tier2Bg,
                    border = BorderStroke(1.dp, ClearStepColors.Tier2Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = error,
                        fontSize = 12.4.sp,
                        color = ClearStepColors.Tier2Fg,
                        lineHeight = 17.5.sp,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (images.isNotEmpty()) {
                val rows = images.take(4).chunked(2)
                rows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        row.forEach { item ->
                            VisualThumbCard(
                                item = item,
                                onClick = { if (item.sourceUrl.startsWith("https://")) onOpenUrl(item.sourceUrl) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                Text(
                    text = "Educational diagrams from WHO, CDC, NHS, MedlinePlus, Mayo Clinic & DermNet. Do not self-diagnose from images.",
                    fontSize = 11.2.sp,
                    color = ClearStepColors.Muted,
                    lineHeight = 15.sp
                )
            }
        }
    }
}

@Composable
private fun VisualThumbCard(
    item: VisualGuideImage,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val imgState = rememberRemoteBitmapState(item.thumbnailUrl)
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ClearStepColors.Canvas,
        border = BorderStroke(1.dp, ClearStepColors.Border),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.3f)
                    .background(ClearStepColors.SurfaceSubtle),
                contentAlignment = Alignment.Center
            ) {
                val image = imgState.bitmap
                when {
                    image != null -> Image(
                        bitmap = image.asImageBitmap(),
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    imgState.loading -> CircularProgressIndicator(
                        strokeWidth = 1.8.dp,
                        color = ClearStepColors.Teal,
                        modifier = Modifier.size(18.dp)
                    )
                    else -> Icon(
                        Icons.Rounded.ImageSearch,
                        contentDescription = null,
                        tint = ClearStepColors.Muted,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = item.title,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ClearStepColors.Ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 14.5.sp
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = item.sourceHost,
                        fontSize = 10.5.sp,
                        color = ClearStepColors.Teal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Icon(
                        Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = ClearStepColors.Teal,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
        }
    }
}

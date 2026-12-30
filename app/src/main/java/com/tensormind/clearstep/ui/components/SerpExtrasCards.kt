package com.tensormind.clearstep.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.OpenInNew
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
import com.tensormind.clearstep.core.model.VisualGuideImage
import com.tensormind.clearstep.ui.theme.ClearStepColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URL

private object VisualThumbCache {
    private val cache = object : LruCache<String, Bitmap>(24) {}
    fun get(url: String): Bitmap? = cache.get(url)
    fun put(url: String, bmp: Bitmap) {
        cache.put(url, bmp)
    }
}

private fun formatQuotaLine(meta: SerpApiMeta?): String? {
    if (meta == null || !meta.configured) return null
    return if (meta.reason == "monthly_limit") {
        "Monthly live lookup limit (${meta.monthUsed}/${meta.monthLimit}) reached"
    } else if (meta.cooldownUntilMs != null && meta.cooldownUntilMs > System.currentTimeMillis()) {
        val remSec = ((meta.cooldownUntilMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(1L)
        val h = remSec / 3600L
        val m = ((remSec % 3600L) / 60L).coerceAtLeast(1L)
        val wait = if (h > 0) "${h}h ${m}m" else "${m}m"
        "5/5 uses · Cooldown $wait · ${meta.monthUsed}/${meta.monthLimit} mo"
    } else {
        "${meta.burstUsed}/${meta.burstLimit} before cooldown · ${meta.monthUsed}/${meta.monthLimit} mo"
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
                        text = "Find nearby care",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = ClearStepColors.Ink
                    )
                    Text(
                        text = "Clinics, hospitals & pharmacies via live search",
                        fontSize = 12.sp,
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
                    onValueChange = { areaInput = it.take(60) },
                    placeholder = { Text("City or area (optional)", fontSize = 13.sp) },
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
                    onClick = { onSearch(defaultQuery, areaInput.trim()) },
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
                        Text(if (places.isEmpty()) "Find" else "Refresh", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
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
                        fontSize = 12.6.sp,
                        color = ClearStepColors.Tier2Fg,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(11.dp)
                    )
                }
            }

            if (places.isNotEmpty()) {
                Text(
                    text = "Showing results for ${locationLabel.ifBlank { "your area" }}",
                    fontSize = 11.8.sp,
                    color = ClearStepColors.Muted,
                    fontWeight = FontWeight.Medium
                )
                places.take(4).forEach { place ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ClearStepColors.Canvas,
                        border = BorderStroke(1.dp, ClearStepColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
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
                                    fontSize = 13.8.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ClearStepColors.Ink,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (place.rating != null) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                        modifier = Modifier.padding(start = 8.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Star,
                                            contentDescription = null,
                                            tint = ClearStepColors.Tier2Fg,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "${place.rating}",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = ClearStepColors.Ink
                                        )
                                    }
                                }
                            }

                            if (place.address.isNotBlank()) {
                                Text(
                                    text = place.address,
                                    fontSize = 12.sp,
                                    color = ClearStepColors.Body,
                                    lineHeight = 17.sp
                                )
                            }
                            if (place.openState.isNotBlank()) {
                                Text(
                                    text = place.openState,
                                    fontSize = 11.6.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (place.openState.contains("Open", ignoreCase = true)) {
                                        ClearStepColors.Tier1Fg
                                    } else {
                                        ClearStepColors.Muted
                                    }
                                )
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(top = 3.dp)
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
                            }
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
                    text = "Educational diagrams from WHO, CDC, NHS, MedlinePlus, DermNet & Wikimedia. Do not self-diagnose from images.",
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
    var bmp by remember(item.thumbnailUrl) { mutableStateOf(VisualThumbCache.get(item.thumbnailUrl)) }
    LaunchedEffect(item.thumbnailUrl) {
        if (bmp != null || !item.thumbnailUrl.startsWith("https://")) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val conn = URL(item.thumbnailUrl).openConnection().apply {
                    connectTimeout = 5000
                    readTimeout = 6000
                }
                conn.getInputStream().use { stream ->
                    val opts = BitmapFactory.Options().apply { inSampleSize = 1 }
                    BitmapFactory.decodeStream(stream, null, opts)
                }
            }.getOrNull()
        }
        if (loaded != null) {
            VisualThumbCache.put(item.thumbnailUrl, loaded)
            bmp = loaded
        }
    }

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
                val image = bmp
                if (image != null) {
                    Image(
                        bitmap = image.asImageBitmap(),
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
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
                        Icons.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = ClearStepColors.Teal,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
        }
    }
}

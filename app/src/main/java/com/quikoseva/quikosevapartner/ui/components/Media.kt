package com.quikoseva.quikosevapartner.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import coil.compose.SubcomposeAsyncImage

// ---------------------------------------------------------------------------------------------
// Brand
// ---------------------------------------------------------------------------------------------

/** QuikoSeva mark: a rounded tile with a ring ("Q") and an orange handle. Same artwork as the customer app. */
@Composable
fun BrandMark(
    size: Dp = 56.dp,
    modifier: Modifier = Modifier,
    tile: Color = MaterialTheme.colorScheme.primary,
    ring: Color = MaterialTheme.colorScheme.onPrimary,
) {
    val handleColor = MaterialTheme.colorScheme.secondary
    Canvas(modifier.size(size).semantics { contentDescription = "QuikoSeva logo" }) {
        val s = this.size.minDimension
        drawRoundRect(tile, size = Size(s, s), cornerRadius = CornerRadius(s * 0.28f))
        val stroke = s * 0.11f
        val r = s * 0.25f
        val c = Offset(s * 0.47f, s * 0.47f)
        drawCircle(ring, radius = r, center = c, style = Stroke(stroke))
        drawLine(
            handleColor,
            Offset(s * 0.60f, s * 0.60f),
            Offset(s * 0.78f, s * 0.78f),
            strokeWidth = stroke * 1.15f,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
fun BrandLogo(modifier: Modifier = Modifier, markSize: Dp = 48.dp) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        BrandMark(size = markSize)
        Spacer(Modifier.width(10.dp))
        Column {
            Text("QuikoSeva", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
            Text("Partner", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Images
// ---------------------------------------------------------------------------------------------

@Composable
private fun ImagePlaceholder(modifier: Modifier = Modifier) {
    Box(
        modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.Image,
            contentDescription = null,
            modifier = Modifier.size(32.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Image from a content or network URI, with a neutral placeholder so containers never look broken. */
@Composable
fun AppImage(
    model: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    if (model.isNullOrBlank()) {
        ImagePlaceholder(modifier)
        return
    }
    SubcomposeAsyncImage(
        model = model,
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = contentScale,
        loading = { ImagePlaceholder(Modifier.fillMaxSize()) },
        error = { ImagePlaceholder(Modifier.fillMaxSize()) },
    )
}

/**
 * Photo row. Uses the Android Photo Picker, so no storage permission is requested. New photos are appended
 * after the current ones, up to [max].
 */
@Composable
fun AppImagePicker(
    uris: List<String>,
    onChange: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
    max: Int = 6,
) {
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(max.coerceAtLeast(2)),
    ) { picked: List<Uri> ->
        val room = (max - uris.size).coerceAtLeast(0)
        val added = picked.map { it.toString() }.filterNot { it in uris }.take(room)
        if (added.isNotEmpty()) onChange(uris + added)
    }
    LazyRow(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (uris.size < max) {
            item("add") {
                Column(
                    Modifier
                        .size(88.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
                        .clickable(onClickLabel = "Add photos") {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        if (uris.isEmpty()) Icons.Rounded.AddAPhoto else Icons.Rounded.PhotoLibrary,
                        null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text("Add photo", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        items(uris, key = { it }) { uri ->
            Box(Modifier.size(88.dp)) {
                AppImage(uri, "Selected photo", Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)))
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color(0xAA000000))
                        .clickable(onClickLabel = "Remove photo") { onChange(uris - uri) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Close, "Remove photo", Modifier.size(14.dp), tint = Color.White)
                }
            }
        }
    }
}

/** Full-width swipeable gallery with a page indicator. */
@Composable
fun AppImageGallery(images: List<String>, modifier: Modifier = Modifier, height: Dp = 240.dp) {
    if (images.isEmpty()) {
        ImagePlaceholder(modifier.fillMaxWidth().height(height))
        return
    }
    val pager = rememberPagerState(pageCount = { images.size })
    Box(modifier.fillMaxWidth().height(height)) {
        HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
            AppImage(images[page], "Image ${page + 1} of ${images.size}", Modifier.fillMaxSize())
        }
        if (images.size > 1) {
            Row(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                repeat(images.size) { index ->
                    Box(
                        Modifier
                            .height(7.dp)
                            .width(if (index == pager.currentPage) 22.dp else 7.dp)
                            .clip(CircleShape)
                            .background(if (index == pager.currentPage) Color.White else Color.White.copy(alpha = 0.5f)),
                    )
                }
            }
        }
    }
}

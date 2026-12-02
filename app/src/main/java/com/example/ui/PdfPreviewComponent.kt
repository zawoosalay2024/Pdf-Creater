package com.example.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.NavigateBefore
import androidx.compose.material.icons.filled.NavigateNext
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class PdfPagePreview(
    val pageIndex: Int,
    val displayIndex: Int,
    val totalPages: Int,
    val bitmap: Bitmap,
    val width: Int,
    val height: Int,
    val sourceUri: Uri
)

enum class PreviewLayoutMode {
    GRID, CAROUSEL
}

@Composable
fun PdfPreviewComponent(
    uris: List<Uri>,
    modifier: Modifier = Modifier,
    title: String = "Document Page Preview"
) {
    val context = LocalContext.current
    var pagePreviews by remember { mutableStateOf<List<PdfPagePreview>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var layoutMode by remember { mutableStateOf(PreviewLayoutMode.GRID) }
    var selectedFullscreenPage by remember { mutableStateOf<PdfPagePreview?>(null) }

    LaunchedEffect(uris) {
        if (uris.isEmpty()) {
            pagePreviews = emptyList()
            isLoading = false
            return@LaunchedEffect
        }

        isLoading = true
        errorMessage = null

        try {
            val pages = withContext(Dispatchers.IO) {
                val result = mutableListOf<PdfPagePreview>()
                var overallIndex = 1

                for (uri in uris) {
                    try {
                        val contentResolver = context.contentResolver
                        val scheme = uri.scheme
                        val isImage = if (scheme == "file") {
                            val path = uri.path?.lowercase() ?: ""
                            path.endsWith(".png") || path.endsWith(".jpg") || path.endsWith(".jpeg")
                        } else {
                            val type = contentResolver.getType(uri) ?: ""
                            type.contains("image")
                        }

                        if (isImage) {
                            val isStream = contentResolver.openInputStream(uri)
                            if (isStream != null) {
                                val bmp = BitmapFactory.decodeStream(isStream)
                                isStream.close()
                                if (bmp != null) {
                                    result.add(
                                        PdfPagePreview(
                                            pageIndex = 0,
                                            displayIndex = overallIndex++,
                                            totalPages = 1,
                                            bitmap = bmp,
                                            width = bmp.width,
                                            height = bmp.height,
                                            sourceUri = uri
                                        )
                                    )
                                }
                            }
                        } else {
                            val pfd: ParcelFileDescriptor? = try {
                                contentResolver.openFileDescriptor(uri, "r")
                            } catch (e: Exception) {
                                null
                            }

                            if (pfd != null) {
                                val renderer = PdfRenderer(pfd)
                                val count = renderer.pageCount
                                for (i in 0 until count) {
                                    val page = renderer.openPage(i)
                                    val targetW = 500
                                    val targetH = Math.max((500f * page.height / page.width).toInt(), 100)
                                    val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                    page.close()

                                    result.add(
                                        PdfPagePreview(
                                            pageIndex = i,
                                            displayIndex = overallIndex++,
                                            totalPages = count,
                                            bitmap = bitmap,
                                            width = targetW,
                                            height = targetH,
                                            sourceUri = uri
                                        )
                                    )
                                }
                                renderer.close()
                                pfd.close()
                            }
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
                result
            }

            pagePreviews = pages
            if (pages.isEmpty() && uris.isNotEmpty()) {
                errorMessage = "Could not render preview for selected file(s)."
            }
        } catch (e: Exception) {
            errorMessage = "Preview error: ${e.localizedMessage}"
        } finally {
            isLoading = false
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                    if (pagePreviews.isNotEmpty()) {
                        Text(
                            text = "${pagePreviews.size} page(s) ready for preview",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        )
                    }
                }

                if (pagePreviews.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = {
                                layoutMode = if (layoutMode == PreviewLayoutMode.GRID) {
                                    PreviewLayoutMode.CAROUSEL
                                } else {
                                    PreviewLayoutMode.GRID
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (layoutMode == PreviewLayoutMode.GRID) Icons.Default.ViewCarousel else Icons.Default.GridView,
                                contentDescription = "Toggle Preview Layout",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Body Content
            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.5.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Generating PDF Page Previews...",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }
            } else if (errorMessage != null) {
                Text(
                    text = errorMessage ?: "Unable to load preview",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else if (pagePreviews.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(80.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No PDF pages loaded for preview",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                }
            } else {
                when (layoutMode) {
                    PreviewLayoutMode.GRID -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 280.dp)
                        ) {
                            itemsIndexed(pagePreviews) { _, item ->
                                PdfPageCard(
                                    page = item,
                                    onClick = { selectedFullscreenPage = item }
                                )
                            }
                        }
                    }
                    PreviewLayoutMode.CAROUSEL -> {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            itemsIndexed(pagePreviews) { _, item ->
                                Box(modifier = Modifier.width(160.dp)) {
                                    PdfPageCard(
                                        page = item,
                                        onClick = { selectedFullscreenPage = item }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Full Screen Zoom Dialog
    selectedFullscreenPage?.let { page ->
        Dialog(
            onDismissRequest = { selectedFullscreenPage = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = Color.Black.copy(alpha = 0.92f)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Top Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                            .align(Alignment.TopCenter),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.2f)
                        ) {
                            Text(
                                text = "Page ${page.displayIndex} of ${pagePreviews.size}",
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        IconButton(
                            onClick = { selectedFullscreenPage = null }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close Preview",
                                tint = Color.White
                            )
                        }
                    }

                    // Main Image Preview
                    Image(
                        bitmap = page.bitmap.asImageBitmap(),
                        contentDescription = "Page ${page.displayIndex} Preview",
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(vertical = 70.dp, horizontal = 16.dp),
                        contentScale = ContentScale.Fit
                    )

                    // Navigation Footer Controls
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp)
                            .align(Alignment.BottomCenter),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val currentIndex = pagePreviews.indexOf(page)
                        FilledTonalIconButton(
                            enabled = currentIndex > 0,
                            onClick = {
                                if (currentIndex > 0) {
                                    selectedFullscreenPage = pagePreviews[currentIndex - 1]
                                }
                            }
                        ) {
                            Icon(Icons.Default.NavigateBefore, contentDescription = "Previous Page")
                        }

                        Text(
                            text = "Tap image to inspect",
                            color = Color.White.copy(alpha = 0.7f),
                            style = MaterialTheme.typography.bodySmall
                        )

                        FilledTonalIconButton(
                            enabled = currentIndex < pagePreviews.size - 1,
                            onClick = {
                                if (currentIndex < pagePreviews.size - 1) {
                                    selectedFullscreenPage = pagePreviews[currentIndex + 1]
                                }
                            }
                        ) {
                            Icon(Icons.Default.NavigateNext, contentDescription = "Next Page")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PdfPageCard(
    page: PdfPagePreview,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .background(Color(0xFFF3EDF7)),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = page.bitmap.asImageBitmap(),
                    contentDescription = "Preview Page ${page.displayIndex}",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )

                // Zoom Icon Overlay
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.4f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.ZoomIn,
                        contentDescription = "Zoom Page",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Text(
                text = "Page ${page.displayIndex}",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp
                ),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(vertical = 6.dp)
            )
        }
    }
}

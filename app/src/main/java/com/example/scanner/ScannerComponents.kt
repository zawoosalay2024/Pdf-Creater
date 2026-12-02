package com.example.scanner

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.PdfEngine
import java.io.File
import kotlin.math.hypot
import kotlin.math.min

fun ScanDocumentType.icon(): ImageVector = when (this) {
    ScanDocumentType.PAPER -> Icons.Default.Description
    ScanDocumentType.HANDWRITING -> Icons.Default.EditNote
    ScanDocumentType.ID_CARD -> Icons.Default.Badge
    ScanDocumentType.DRIVER_LICENSE -> Icons.Default.DirectionsCar
    ScanDocumentType.PASSPORT -> Icons.AutoMirrored.Filled.MenuBook
    ScanDocumentType.RECEIPT -> Icons.AutoMirrored.Filled.ReceiptLong
}

@Composable
fun DocumentTypeSelectorStrip(
    selectedType: ScanDocumentType,
    onSelectType: (ScanDocumentType) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ScanDocumentType.entries.forEach { type ->
            val isSelected = type == selectedType
            Surface(
                onClick = { onSelectType(type) },
                shape = RoundedCornerShape(20.dp),
                color = if (isSelected) Color(0xFF6750A4) else Color.White.copy(alpha = 0.14f),
                border = if (isSelected) null else BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                modifier = Modifier
                    .defaultMinSize(minHeight = 40.dp)
                    .semantics(mergeDescendants = true) {}
                    .testTag("scan_type_${type.name.lowercase()}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = type.icon(),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = type.shortLabel,
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun ScannerGuideOverlay(
    documentType: ScanDocumentType,
    activeTwoSidedSlot: Int,
    modifier: Modifier = Modifier
) {
    val animatedAspect by animateFloatAsState(
        targetValue = documentType.guideAspectRatio,
        animationSpec = tween(durationMillis = 260),
        label = "guide_aspect"
    )

    val instruction = when {
        documentType.isTwoSided -> {
            val sideName = if (activeTwoSidedSlot == 0) "Front Side" else "Back Side"
            "Align $sideName of ${documentType.shortLabel} inside frame"
        }
        else -> "Align ${documentType.shortLabel} inside frame"
    }

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        ) {
            val padX = size.width * 0.08f
            val padY = size.height * 0.12f
            val maxW = size.width - padX * 2f
            val maxH = size.height - padY * 2f

            val frameW: Float
            val frameH: Float
            if (maxW / maxH > animatedAspect) {
                frameH = maxH
                frameW = frameH * animatedAspect
            } else {
                frameW = maxW
                frameH = frameW / animatedAspect
            }

            val left = (size.width - frameW) / 2f
            val top = (size.height - frameH) / 2f

            // Dim outside viewfinder
            drawRect(color = Color.Black.copy(alpha = 0.52f))

            // Cut out transparent guide window
            drawRoundRect(
                color = Color.Transparent,
                topLeft = Offset(left, top),
                size = Size(frameW, frameH),
                cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
                blendMode = BlendMode.Clear
            )

            // Subtle border
            drawRoundRect(
                color = Color.White.copy(alpha = 0.45f),
                topLeft = Offset(left, top),
                size = Size(frameW, frameH),
                cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
                style = Stroke(width = 1.5.dp.toPx())
            )

            // Corner L-Brackets
            val bracketLen = min(frameW, frameH) * 0.14f
            val bracketStroke = 4.dp.toPx()
            val bracketColor = Color(0xFFD0BCFF)

            val corners = listOf(
                // Top-left
                Path().apply {
                    moveTo(left, top + bracketLen)
                    lineTo(left, top)
                    lineTo(left + bracketLen, top)
                },
                // Top-right
                Path().apply {
                    moveTo(left + frameW - bracketLen, top)
                    lineTo(left + frameW, top)
                    lineTo(left + frameW, top + bracketLen)
                },
                // Bottom-left
                Path().apply {
                    moveTo(left, top + frameH - bracketLen)
                    lineTo(left, top + frameH)
                    lineTo(left + bracketLen, top + frameH)
                },
                // Bottom-right
                Path().apply {
                    moveTo(left + frameW - bracketLen, top + frameH)
                    lineTo(left + frameW, top + frameH)
                    lineTo(left + frameW, top + frameH - bracketLen)
                }
            )
            corners.forEach { path ->
                drawPath(
                    path = path,
                    color = bracketColor,
                    style = Stroke(width = bracketStroke, cap = StrokeCap.Round)
                )
            }
        }

        // Instructional floating pill at top of viewfinder
        Surface(
            color = Color.Black.copy(alpha = 0.68f),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 14.dp, start = 16.dp, end = 16.dp)
        ) {
            Text(
                text = instruction,
                color = Color.White,
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
    }
}

private enum class CropCorner {
    TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT
}

@Composable
fun InteractiveCropCanvas(
    bitmap: android.graphics.Bitmap,
    cropRect: NormalizedCropRect,
    onCropChanged: (NormalizedCropRect) -> Unit,
    modifier: Modifier = Modifier
) {
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var activeCorner by remember { mutableStateOf<CropCorner?>(null) }
    val latestCrop by rememberUpdatedState(cropRect)

    // Compute exact displayed image rectangle inside the container (ContentScale.Fit)
    val imageBounds = remember(containerSize, bitmap.width, bitmap.height) {
        if (containerSize.width == 0 || containerSize.height == 0) {
            Rect.Zero
        } else {
            val cw = containerSize.width.toFloat()
            val ch = containerSize.height.toFloat()
            val scale = min(cw / bitmap.width.toFloat(), ch / bitmap.height.toFloat())
            val drawW = bitmap.width * scale
            val drawH = bitmap.height * scale
            val left = (cw - drawW) / 2f
            val top = (ch - drawH) / 2f
            Rect(left, top, left + drawW, top + drawH)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
    ) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "Crop preview",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )

        if (imageBounds.width > 10f && imageBounds.height > 10f) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(imageBounds) {
                        detectDragGestures(
                            onDragStart = { startOffset ->
                                val c = latestCrop
                                val corners = mapOf(
                                    CropCorner.TOP_LEFT to Offset(
                                        imageBounds.left + c.left * imageBounds.width,
                                        imageBounds.top + c.top * imageBounds.height
                                    ),
                                    CropCorner.TOP_RIGHT to Offset(
                                        imageBounds.left + c.right * imageBounds.width,
                                        imageBounds.top + c.top * imageBounds.height
                                    ),
                                    CropCorner.BOTTOM_LEFT to Offset(
                                        imageBounds.left + c.left * imageBounds.width,
                                        imageBounds.top + c.bottom * imageBounds.height
                                    ),
                                    CropCorner.BOTTOM_RIGHT to Offset(
                                        imageBounds.left + c.right * imageBounds.width,
                                        imageBounds.top + c.bottom * imageBounds.height
                                    )
                                )
                                activeCorner = corners.minByOrNull { (_, pos) ->
                                    hypot(startOffset.x - pos.x, startOffset.y - pos.y)
                                }?.takeIf { (_, pos) ->
                                    hypot(startOffset.x - pos.x, startOffset.y - pos.y) < 120f
                                }?.key
                            },
                            onDragEnd = { activeCorner = null },
                            onDragCancel = { activeCorner = null },
                            onDrag = { change, dragAmount ->
                                val corner = activeCorner ?: return@detectDragGestures
                                change.consume()
                                val dx = dragAmount.x / imageBounds.width
                                val dy = dragAmount.y / imageBounds.height
                                val cur = latestCrop
                                val minSpan = 0.14f
                                val updated = when (corner) {
                                    CropCorner.TOP_LEFT -> cur.copy(
                                        left = (cur.left + dx).coerceIn(0f, cur.right - minSpan),
                                        top = (cur.top + dy).coerceIn(0f, cur.bottom - minSpan)
                                    )
                                    CropCorner.TOP_RIGHT -> cur.copy(
                                        right = (cur.right + dx).coerceIn(cur.left + minSpan, 1f),
                                        top = (cur.top + dy).coerceIn(0f, cur.bottom - minSpan)
                                    )
                                    CropCorner.BOTTOM_LEFT -> cur.copy(
                                        left = (cur.left + dx).coerceIn(0f, cur.right - minSpan),
                                        bottom = (cur.bottom + dy).coerceIn(cur.top + minSpan, 1f)
                                    )
                                    CropCorner.BOTTOM_RIGHT -> cur.copy(
                                        right = (cur.right + dx).coerceIn(cur.left + minSpan, 1f),
                                        bottom = (cur.bottom + dy).coerceIn(cur.top + minSpan, 1f)
                                    )
                                }
                                onCropChanged(updated.clamped())
                            }
                        )
                    }
            ) {
                val c = cropRect.clamped()
                val cropL = imageBounds.left + c.left * imageBounds.width
                val cropT = imageBounds.top + c.top * imageBounds.height
                val cropR = imageBounds.left + c.right * imageBounds.width
                val cropB = imageBounds.top + c.bottom * imageBounds.height
                val cropW = cropR - cropL
                val cropH = cropB - cropT

                // Semi-transparent mask outside crop box
                drawRect(
                    color = Color.Black.copy(alpha = 0.45f),
                    topLeft = imageBounds.topLeft,
                    size = Size(imageBounds.width, cropT - imageBounds.top)
                )
                drawRect(
                    color = Color.Black.copy(alpha = 0.45f),
                    topLeft = Offset(imageBounds.left, cropB),
                    size = Size(imageBounds.width, imageBounds.bottom - cropB)
                )
                drawRect(
                    color = Color.Black.copy(alpha = 0.45f),
                    topLeft = Offset(imageBounds.left, cropT),
                    size = Size(cropL - imageBounds.left, cropH)
                )
                drawRect(
                    color = Color.Black.copy(alpha = 0.45f),
                    topLeft = Offset(cropR, cropT),
                    size = Size(imageBounds.right - cropR, cropH)
                )

                // Crop Rectangle & Rule-of-thirds grid
                drawRect(
                    color = Color(0xFFD0BCFF),
                    topLeft = Offset(cropL, cropT),
                    size = Size(cropW, cropH),
                    style = Stroke(width = 2.dp.toPx())
                )

                val gridColor = Color.White.copy(alpha = 0.35f)
                drawLine(gridColor, Offset(cropL + cropW / 3f, cropT), Offset(cropL + cropW / 3f, cropB), 1.dp.toPx())
                drawLine(gridColor, Offset(cropL + 2f * cropW / 3f, cropT), Offset(cropL + 2f * cropW / 3f, cropB), 1.dp.toPx())
                drawLine(gridColor, Offset(cropL, cropT + cropH / 3f), Offset(cropR, cropT + cropH / 3f), 1.dp.toPx())
                drawLine(gridColor, Offset(cropL, cropT + 2f * cropH / 3f), Offset(cropR, cropT + 2f * cropH / 3f), 1.dp.toPx())

                // Corner Handles
                val handleRadius = 11.dp.toPx()
                listOf(
                    Offset(cropL, cropT),
                    Offset(cropR, cropT),
                    Offset(cropL, cropB),
                    Offset(cropR, cropB)
                ).forEach { center ->
                    drawCircle(color = Color(0xFF6750A4), radius = handleRadius, center = center)
                    drawCircle(color = Color.White, radius = handleRadius - 3.dp.toPx(), center = center)
                }
            }
        }
    }
}

@Composable
fun FilterSelectorRow(
    selectedFilter: ScanFilterMode,
    showApplyAll: Boolean,
    onSelectFilter: (ScanFilterMode) -> Unit,
    onApplyToAll: (ScanFilterMode) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Scan Enhancement",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            if (showApplyAll) {
                TextButton(
                    onClick = { onApplyToAll(selectedFilter) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text("Apply to All", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ScanFilterMode.entries.forEach { mode ->
                FilterChip(
                    selected = mode == selectedFilter,
                    onClick = { onSelectFilter(mode) },
                    label = { Text(mode.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = if (mode == selectedFilter) {
                        {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    } else null,
                    modifier = Modifier.testTag("filter_chip_${mode.name.lowercase()}")
                )
            }
        }
    }
}

@Composable
fun SavedScanResultView(
    savedFile: File,
    docType: ScanDocumentType,
    pageCount: Int,
    onViewPdf: () -> Unit,
    onRunOcr: () -> Unit,
    onConvertHandwritingToTyped: (() -> Unit)? = null,
    onSharePdf: () -> Unit,
    onScanAnother: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        Box(
            modifier = Modifier
                .size(80.dp)
                .clip(CircleShape)
                .background(Color(0xFFE8F5E9)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = "Scan Saved",
                tint = Color(0xFF2E7D32),
                modifier = Modifier.size(48.dp)
            )
        }

        Text(
            text = "${docType.shortLabel} PDF Ready!",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFF3EDF7))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF6750A4),
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.PictureAsPdf,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = savedFile.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFF1D1B20),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "$pageCount page${if (pageCount == 1) "" else "s"} • ${PdfEngine.formatFileSize(savedFile.length())}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF49454F)
                    )
                }
            }
        }

        Button(
            onClick = onViewPdf,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("scanner_view_pdf_button"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6750A4))
        ) {
            Icon(Icons.Default.Visibility, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("View Scanned PDF", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }

        if (onConvertHandwritingToTyped != null) {
            FilledTonalButton(
                onClick = onConvertHandwritingToTyped,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = Color(0xFFEADDFF),
                    contentColor = Color(0xFF21005D)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("scanner_handwriting_to_typed_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.EditNote, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Convert Handwriting to Typed Doc", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        OutlinedButton(
            onClick = onRunOcr,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("scanner_ocr_button"),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(Icons.Default.AutoFixHigh, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Extract Text (Gemini OCR)", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = onSharePdf,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("scanner_share_pdf_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Share")
            }

            FilledTonalButton(
                onClick = onScanAnother,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("scanner_scan_another_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("New Scan")
            }
        }
    }
}

package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.scanner.DocumentTypeSelectorStrip
import com.example.scanner.FilterSelectorRow
import com.example.scanner.InteractiveCropCanvas
import com.example.scanner.SavedScanResultView
import com.example.scanner.ScanDocumentType
import com.example.scanner.ScanPageSize
import com.example.scanner.ScannerGuideOverlay
import com.example.scanner.ScannerStage
import com.example.scanner.ScannerUiState
import com.example.scanner.ScannerViewModel
import com.example.ui.theme.MyApplicationTheme
import java.io.File
import java.util.concurrent.TimeUnit

class DocumentScannerActivity : ComponentActivity() {

    private val viewModel: ScannerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val initialTypeName = intent.getStringExtra("SCAN_DOC_TYPE")
        if (initialTypeName != null) {
            ScanDocumentType.entries.firstOrNull { it.name == initialTypeName }?.let {
                viewModel.selectDocumentType(it)
            }
        }

        setContent {
            MyApplicationTheme(darkTheme = false, dynamicColor = false) {
                DocumentScannerScreen(
                    viewModel = viewModel,
                    onClose = { finish() },
                    onOpenPdfViewer = { file ->
                        val intent = Intent(this, PdfViewerActivity::class.java).apply {
                            putExtra("FILE_PATH", file.absolutePath)
                        }
                        startActivity(intent)
                    },
                    onOpenOcrTool = { file ->
                        val uri = FileProvider.getUriForFile(
                            this,
                            "$packageName.fileprovider",
                            file
                        )
                        val intent = Intent(this, ToolActivity::class.java).apply {
                            putExtra("TOOL_ID", "OCR")
                            putExtra("TOOL_TITLE", "OCR Text Extract")
                            putExtra("TOOL_DESC", "Scan image-based PDFs with Gemini AI into searchable & editable text")
                            putExtra("EXTRA_FILE_URI", uri.toString())
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startActivity(intent)
                    },
                    onOpenHandwritingTyped = { uris ->
                        val intent = Intent(this, HandwritingToTypedActivity::class.java).apply {
                            putStringArrayListExtra(
                                "EXTRA_IMAGE_URIS",
                                ArrayList(uris.map { it.toString() })
                            )
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startActivity(intent)
                    },
                    onSharePdf = { file ->
                        val uri = FileProvider.getUriForFile(
                            this,
                            "$packageName.fileprovider",
                            file
                        )
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "application/pdf"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startActivity(Intent.createChooser(shareIntent, "Share Scanned PDF"))
                    }
                )
            }
        }
    }
}

@Composable
private fun DocumentScannerScreen(
    viewModel: ScannerViewModel,
    onClose: () -> Unit,
    onOpenPdfViewer: (File) -> Unit,
    onOpenOcrTool: (File) -> Unit,
    onOpenHandwritingTyped: (List<Uri>) -> Unit,
    onSharePdf: (File) -> Unit
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val multiPhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.onGalleryImagesImported(uris)
        }
    }

    val singlePhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.onGalleryImagesImported(listOf(uri))
        }
    }

    fun launchGalleryPicker() {
        val request = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        if (uiState.documentType.isTwoSided) {
            singlePhotoPickerLauncher.launch(request)
        } else {
            multiPhotoPickerLauncher.launch(request)
        }
    }

    BackHandler(enabled = uiState.stage != ScannerStage.CAPTURE) {
        when (uiState.stage) {
            ScannerStage.REVIEW -> {
                if (uiState.isCropMode) {
                    viewModel.toggleCropMode()
                } else {
                    viewModel.returnToCaptureForMore()
                }
            }
            ScannerStage.SAVED -> viewModel.startNewScan()
            ScannerStage.CAPTURE -> onClose()
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearError()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (uiState.stage) {
                ScannerStage.CAPTURE -> {
                    CaptureStageView(
                        uiState = uiState,
                        hasCameraPermission = hasCameraPermission,
                        onRequestCameraPermission = {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        },
                        onSelectDocType = viewModel::selectDocumentType,
                        onSelectTwoSidedSlot = viewModel::setTwoSidedSlot,
                        onToggleFlash = viewModel::toggleFlash,
                        onCaptureStarted = { viewModel.setCapturing(true) },
                        onPhotoCaptured = viewModel::onCameraPhotoCaptured,
                        onCaptureError = viewModel::showError,
                        onImportFromGallery = ::launchGalleryPicker,
                        onOpenReview = viewModel::openReviewStage,
                        onClose = onClose
                    )
                }

                ScannerStage.REVIEW -> {
                    ReviewEnhanceStageView(
                        uiState = uiState,
                        onBackToCamera = { viewModel.returnToCaptureForMore() },
                        onSelectPage = viewModel::selectPage,
                        onTapTwoSidedSlot = { slot ->
                            val targetTag = if (slot == 0) "Front Side" else "Back Side"
                            val existingIdx = uiState.pages.indexOfFirst { it.sideTag == targetTag }
                            if (existingIdx >= 0) {
                                viewModel.selectPage(existingIdx)
                            } else {
                                viewModel.returnToCaptureForMore(twoSidedSlotOverride = slot)
                            }
                        },
                        onRescanSlot = { slot -> viewModel.returnToCaptureForMore(twoSidedSlotOverride = slot) },
                        onAddFromCamera = { viewModel.returnToCaptureForMore() },
                        onAddFromGallery = ::launchGalleryPicker,
                        onRemovePage = viewModel::removePage,
                        onRotateLeft = { viewModel.rotateSelectedPage(-90) },
                        onRotateRight = { viewModel.rotateSelectedPage(90) },
                        onToggleCropMode = viewModel::toggleCropMode,
                        onCropChanged = viewModel::updateSelectedPageCrop,
                        onApplyCrop = viewModel::applyCropAndExitCropMode,
                        onResetCrop = viewModel::resetCropToFullFrame,
                        onSelectFilter = viewModel::setSelectedPageFilter,
                        onApplyFilterToAll = viewModel::applyFilterToAllPages,
                        onCombineChange = viewModel::setCombineIdSidesOnOnePage,
                        onPageSizeChange = viewModel::setPageSize,
                        onFileNameChange = viewModel::updateOutputFileName,
                        onSavePdf = viewModel::exportToPdf,
                        onConvertHandwritingToTyped = {
                            onOpenHandwritingTyped(uiState.pages.map { it.sourceUri })
                        }
                    )
                }

                ScannerStage.SAVED -> {
                    val file = uiState.savedPdfFile
                    if (file != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFFFDF7FF))
                        ) {
                            Surface(
                                color = Color(0xFF6750A4),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(56.dp)
                                        .padding(horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(onClick = onClose) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "Back to Home",
                                            tint = Color.White
                                        )
                                    }
                                    Text(
                                        text = "Scan Complete",
                                        color = Color.White,
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                            }
                            SavedScanResultView(
                                savedFile = file,
                                docType = uiState.documentType,
                                pageCount = uiState.savedPageCount,
                                onViewPdf = { onOpenPdfViewer(file) },
                                onRunOcr = { onOpenOcrTool(file) },
                                onConvertHandwritingToTyped = if (
                                    uiState.documentType == ScanDocumentType.HANDWRITING ||
                                    uiState.documentType == ScanDocumentType.PAPER
                                ) {
                                    { onOpenHandwritingTyped(uiState.pages.map { it.sourceUri }) }
                                } else null,
                                onSharePdf = { onSharePdf(file) },
                                onScanAnother = viewModel::startNewScan
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CaptureStageView(
    uiState: ScannerUiState,
    hasCameraPermission: Boolean,
    onRequestCameraPermission: () -> Unit,
    onSelectDocType: (ScanDocumentType) -> Unit,
    onSelectTwoSidedSlot: (Int) -> Unit,
    onToggleFlash: () -> Unit,
    onCaptureStarted: () -> Unit,
    onPhotoCaptured: (Uri) -> Unit,
    onCaptureError: (String) -> Unit,
    onImportFromGallery: () -> Unit,
    onOpenReview: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var cameraBindError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(uiState.flashEnabled, boundCamera) {
        try {
            boundCamera?.cameraControl?.enableTorch(uiState.flashEnabled)
        } catch (_: Exception) {
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF100E14))
    ) {
        // Top Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("scanner_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Scanner",
                        tint = Color.White
                    )
                }
                Column {
                    Text(
                        text = "Document & ID Scanner",
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = uiState.documentType.subtitle,
                        color = Color.White.copy(alpha = 0.72f),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (hasCameraPermission && cameraBindError == null) {
                IconButton(
                    onClick = onToggleFlash,
                    modifier = Modifier.testTag("scanner_flash_button")
                ) {
                    Icon(
                        imageVector = if (uiState.flashEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                        contentDescription = if (uiState.flashEnabled) "Turn Flash Off" else "Turn Flash On",
                        tint = if (uiState.flashEnabled) Color(0xFFFFD54F) else Color.White
                    )
                }
            }
        }

        // Document Mode Preset Strip: Paper, ID Card, Driver's License, Passport, Receipt
        DocumentTypeSelectorStrip(
            selectedType = uiState.documentType,
            onSelectType = onSelectDocType
        )

        // Two-sided Front / Back indicator when ID Card or Driver's License is selected
        if (uiState.documentType.isTwoSided) {
            val hasFront = uiState.pages.any { it.sideTag == "Front Side" }
            val hasBack = uiState.pages.any { it.sideTag == "Back Side" }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TwoSidedSlotChip(
                    label = "1. Front Side",
                    captured = hasFront,
                    selected = uiState.activeTwoSidedSlot == 0,
                    onClick = { onSelectTwoSidedSlot(0) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("slot_front_chip")
                )
                TwoSidedSlotChip(
                    label = "2. Back Side",
                    captured = hasBack,
                    selected = uiState.activeTwoSidedSlot == 1,
                    onClick = { onSelectTwoSidedSlot(1) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("slot_back_chip")
                )
            }
        }

        // Viewfinder Center Area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF1C1922)),
            contentAlignment = Alignment.Center
        ) {
            if (!hasCameraPermission) {
                PermissionOrFallbackCard(
                    title = "Camera Access Needed",
                    description = "Enable your camera to scan paper documents, ID cards, driver's licenses, and receipts, or import a photo from your gallery.",
                    primaryButtonText = "Enable Camera",
                    onPrimaryClick = onRequestCameraPermission,
                    onGalleryClick = onImportFromGallery
                )
            } else if (cameraBindError != null) {
                PermissionOrFallbackCard(
                    title = "Camera Unavailable",
                    description = "Could not open device camera ($cameraBindError). You can still import photos of papers, IDs, or driver's licenses from your gallery.",
                    primaryButtonText = "Import Photo from Gallery",
                    onPrimaryClick = onImportFromGallery,
                    onGalleryClick = null
                )
            } else {
                val previewView = remember {
                    PreviewView(context).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }
                }

                DisposableEffect(lifecycleOwner, previewView) {
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                    val mainExecutor = ContextCompat.getMainExecutor(context)

                    val listener = Runnable {
                        try {
                            val cameraProvider = cameraProviderFuture.get()
                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }
                            val capture = ImageCapture.Builder()
                                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                                .build()

                            cameraProvider.unbindAll()
                            val camera = cameraProvider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                capture
                            )
                            imageCapture = capture
                            boundCamera = camera
                            cameraBindError = null

                            previewView.setOnTouchListener { v, event ->
                                if (event.action == MotionEvent.ACTION_UP) {
                                    val point = previewView.meteringPointFactory.createPoint(event.x, event.y)
                                    val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF)
                                        .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                        .build()
                                    camera.cameraControl.startFocusAndMetering(action)
                                    v.performClick()
                                }
                                true
                            }
                        } catch (e: Exception) {
                            cameraBindError = e.localizedMessage ?: "No back camera detected"
                        }
                    }

                    cameraProviderFuture.addListener(listener, mainExecutor)

                    onDispose {
                        try {
                            if (cameraProviderFuture.isDone) {
                                cameraProviderFuture.get().unbindAll()
                            }
                        } catch (_: Exception) {
                        }
                    }
                }

                AndroidView(
                    factory = { previewView },
                    modifier = Modifier.fillMaxSize()
                )

                ScannerGuideOverlay(
                    documentType = uiState.documentType,
                    activeTwoSidedSlot = uiState.activeTwoSidedSlot
                )

                uiState.statusBanner?.let { banner ->
                    Surface(
                        color = Color(0xFF2E7D32).copy(alpha = 0.92f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(14.dp)
                    ) {
                        Text(
                            text = banner,
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        // Bottom Capture Deck
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Gallery Import (Zero-Permission Photo Picker)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onImportFromGallery() }
                    .padding(8.dp)
                    .defaultMinSize(minWidth = 56.dp, minHeight = 48.dp)
                    .testTag("scanner_gallery_button")
            ) {
                Icon(
                    imageVector = Icons.Default.PhotoLibrary,
                    contentDescription = "Import from Gallery",
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Gallery",
                    color = Color.White.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.labelSmall
                )
            }

            // Shutter Capture Button
            val canCapture = hasCameraPermission && cameraBindError == null && imageCapture != null && !uiState.isCapturing
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .border(3.5.dp, Color.White, CircleShape)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(if (canCapture) Color.White else Color.White.copy(alpha = 0.35f))
                    .clickable(enabled = canCapture) {
                        val captureUseCase = imageCapture ?: return@clickable
                        onCaptureStarted()
                        val photoFile = File(context.cacheDir, "scan_cap_${System.currentTimeMillis()}.jpg")
                        val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile).build()
                        captureUseCase.takePicture(
                            outputOptions,
                            ContextCompat.getMainExecutor(context),
                            object : ImageCapture.OnImageSavedCallback {
                                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                    onPhotoCaptured(Uri.fromFile(photoFile))
                                }

                                override fun onError(exception: ImageCaptureException) {
                                    onCaptureError(exception.localizedMessage ?: "Capture failed")
                                }
                            }
                        )
                    }
                    .testTag("scanner_capture_button"),
                contentAlignment = Alignment.Center
            ) {
                if (uiState.isCapturing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        color = Color(0xFF6750A4),
                        strokeWidth = 3.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = "Capture Scan",
                        tint = Color(0xFF21005D),
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            // Review / Done Tray Button
            if (uiState.pages.isNotEmpty()) {
                FilledTonalButton(
                    onClick = onOpenReview,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = Color(0xFF6750A4),
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("scanner_review_button")
                ) {
                    Text(
                        text = "Review (${uiState.pages.size})",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(72.dp))
            }
        }
    }
}

@Composable
private fun TwoSidedSlotChip(
    label: String,
    captured: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = when {
            selected -> Color(0xFF6750A4)
            captured -> Color(0xFF1B5E20).copy(alpha = 0.7f)
            else -> Color.White.copy(alpha = 0.12f)
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) Color(0xFFD0BCFF) else Color.White.copy(alpha = 0.25f)
        ),
        modifier = modifier.defaultMinSize(minHeight = 40.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (captured) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = Color(0xFFA5D6A7),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = label,
                color = Color.White,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
            )
        }
    }
}

@Composable
private fun PermissionOrFallbackCard(
    title: String,
    description: String,
    primaryButtonText: String,
    onPrimaryClick: () -> Unit,
    onGalleryClick: (() -> Unit)?
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = Color(0xFF6750A4).copy(alpha = 0.24f),
            modifier = Modifier.size(64.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.CameraAlt,
                    contentDescription = null,
                    tint = Color(0xFFD0BCFF),
                    modifier = Modifier.size(32.dp)
                )
            }
        }
        Text(
            text = title,
            color = Color.White,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            textAlign = TextAlign.Center
        )
        Text(
            text = description,
            color = Color.White.copy(alpha = 0.78f),
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center
        )
        Button(
            onClick = onPrimaryClick,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6750A4)),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .defaultMinSize(minHeight = 48.dp)
                .testTag("scanner_permission_primary_button")
        ) {
            Text(primaryButtonText)
        }
        if (onGalleryClick != null) {
            OutlinedButton(
                onClick = onGalleryClick,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("scanner_fallback_gallery_button")
            ) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Import Photo from Gallery")
            }
        }
    }
}

@Composable
private fun ReviewEnhanceStageView(
    uiState: ScannerUiState,
    onBackToCamera: () -> Unit,
    onSelectPage: (Int) -> Unit,
    onTapTwoSidedSlot: (Int) -> Unit,
    onRescanSlot: (Int) -> Unit,
    onAddFromCamera: () -> Unit,
    onAddFromGallery: () -> Unit,
    onRemovePage: (Int) -> Unit,
    onRotateLeft: () -> Unit,
    onRotateRight: () -> Unit,
    onToggleCropMode: () -> Unit,
    onCropChanged: (com.example.scanner.NormalizedCropRect) -> Unit,
    onApplyCrop: () -> Unit,
    onResetCrop: () -> Unit,
    onSelectFilter: (com.example.scanner.ScanFilterMode) -> Unit,
    onApplyFilterToAll: (com.example.scanner.ScanFilterMode) -> Unit,
    onCombineChange: (Boolean) -> Unit,
    onPageSizeChange: (ScanPageSize) -> Unit,
    onFileNameChange: (String) -> Unit,
    onSavePdf: () -> Unit,
    onConvertHandwritingToTyped: () -> Unit
) {
    val activePage = uiState.pages.getOrNull(uiState.selectedPageIndex)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFFDF7FF))
    ) {
        // Purple Top App Bar matching app aesthetic
        Surface(color = Color(0xFF6750A4), modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBackToCamera) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Camera",
                            tint = Color.White
                        )
                    }
                    Column {
                        Text(
                            text = "Review ${uiState.documentType.shortLabel}",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "${uiState.pages.size} scan${if (uiState.pages.size == 1) "" else "s"} ready",
                            color = Color.White.copy(alpha = 0.82f),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }

                if (uiState.isCropMode) {
                    TextButton(
                        onClick = onApplyCrop,
                        colors = ButtonDefaults.textButtonColors(contentColor = Color.White)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Apply Crop", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Main Preview / Crop Workspace
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(310.dp)
                    .background(Color(0xFF1D1B20))
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                if (uiState.isPreviewLoading && uiState.previewBitmap == null) {
                    CircularProgressIndicator(color = Color(0xFFD0BCFF))
                } else if (uiState.isCropMode && uiState.uncroppedRotatedBitmap != null && activePage != null) {
                    InteractiveCropCanvas(
                        bitmap = uiState.uncroppedRotatedBitmap,
                        cropRect = activePage.cropRect,
                        onCropChanged = onCropChanged
                    )
                } else if (uiState.previewBitmap != null) {
                    Image(
                        bitmap = uiState.previewBitmap.asImageBitmap(),
                        contentDescription = "Enhanced scan preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                if (activePage != null) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(4.dp)
                    ) {
                        Text(
                            text = activePage.sideTag ?: activePage.label,
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Quick Edit Toolbar: Rotate, Crop, Delete
            if (activePage != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = onRotateLeft,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.RotateLeft, contentDescription = "Rotate Left", modifier = Modifier.size(18.dp))
                    }
                    FilledTonalButton(
                        onClick = onRotateRight,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "Rotate Right", modifier = Modifier.size(18.dp))
                    }
                    FilledTonalButton(
                        onClick = if (uiState.isCropMode) onResetCrop else onToggleCropMode,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (uiState.isCropMode) Color(0xFF6750A4) else Color(0xFFE8DEF8),
                            contentColor = if (uiState.isCropMode) Color.White else Color(0xFF21005D)
                        ),
                        modifier = Modifier
                            .weight(1.6f)
                            .testTag("scanner_crop_button"),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.Crop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (uiState.isCropMode) "Reset Full" else "Crop", maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = { onRemovePage(uiState.selectedPageIndex) },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color(0xFFFFEBEE),
                            contentColor = Color(0xFFC62828)
                        ),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Remove Page", modifier = Modifier.size(18.dp))
                    }
                }
            }

            // Pages / Front & Back Slots Strip
            if (uiState.documentType.isTwoSided) {
                val frontIdx = uiState.pages.indexOfFirst { it.sideTag == "Front Side" }
                val backIdx = uiState.pages.indexOfFirst { it.sideTag == "Back Side" }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TwoSidedReviewCard(
                        title = "Front Side",
                        hasImage = frontIdx >= 0,
                        isSelected = frontIdx >= 0 && uiState.selectedPageIndex == frontIdx,
                        onSelectOrScan = { onTapTwoSidedSlot(0) },
                        onRescan = { onRescanSlot(0) },
                        modifier = Modifier.weight(1f)
                    )
                    TwoSidedReviewCard(
                        title = "Back Side",
                        hasImage = backIdx >= 0,
                        isSelected = backIdx >= 0 && uiState.selectedPageIndex == backIdx,
                        onSelectOrScan = { onTapTwoSidedSlot(1) },
                        onRescan = { onRescanSlot(1) },
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    uiState.pages.forEachIndexed { idx, page ->
                        val isSelected = idx == uiState.selectedPageIndex
                        FilterChip(
                            selected = isSelected,
                            onClick = { onSelectPage(idx) },
                            label = { Text(page.label) }
                        )
                    }
                    OutlinedButton(
                        onClick = onAddFromCamera,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.AddAPhoto, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Camera")
                    }
                    OutlinedButton(
                        onClick = onAddFromGallery,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Gallery")
                    }
                }
            }

            // Scan Enhancement Filters
            if (activePage != null) {
                FilterSelectorRow(
                    selectedFilter = activePage.filterMode,
                    showApplyAll = uiState.pages.size > 1,
                    onSelectFilter = onSelectFilter,
                    onApplyToAll = onApplyFilterToAll
                )
            }

            // PDF Export Configuration Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color(0xFFE6E0E9))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = uiState.outputFileName,
                        onValueChange = onFileNameChange,
                        label = { Text("PDF File Name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("scanner_filename_input")
                    )

                    if (uiState.documentType.isTwoSided && uiState.pages.size >= 2) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Combine Front & Back on 1 Page",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color(0xFF1D1B20)
                                )
                                Text(
                                    text = "Ideal photocopy layout for IDs & driver's licenses",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF49454F)
                                )
                            }
                            Switch(
                                checked = uiState.combineIdSidesOnOnePage,
                                onCheckedChange = onCombineChange,
                                modifier = Modifier.testTag("scanner_combine_id_switch")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Page Size:",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFF49454F)
                        )
                        ScanPageSize.entries.forEach { size ->
                            FilterChip(
                                selected = uiState.pageSize == size,
                                onClick = { onPageSizeChange(size) },
                                label = { Text(size.label, fontSize = 12.sp) }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
        }

        // Bottom Sticky Save Action
        Surface(
            color = Color.White,
            shadowElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (uiState.documentType == ScanDocumentType.HANDWRITING || uiState.documentType == ScanDocumentType.PAPER) {
                    FilledTonalButton(
                        onClick = onConvertHandwritingToTyped,
                        enabled = uiState.pages.isNotEmpty() && !uiState.isExporting,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color(0xFFEADDFF),
                            contentColor = Color(0xFF21005D)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("scanner_review_handwriting_to_typed_button")
                    ) {
                        Text("Convert Handwriting → Computer-Typed Doc", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Button(
                    onClick = onSavePdf,
                    enabled = uiState.pages.isNotEmpty() && !uiState.isExporting,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6750A4)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("scanner_save_pdf_button")
                ) {
                    if (uiState.isExporting) {
                        CircularProgressIndicator(
                            color = Color.White,
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.5.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Generating PDF...")
                    } else {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Save Scanned PDF", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun TwoSidedReviewCard(
    title: String,
    hasImage: Boolean,
    isSelected: Boolean,
    onSelectOrScan: () -> Unit,
    onRescan: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onSelectOrScan,
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) Color(0xFFEADDFF) else Color.White,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) Color(0xFF6750A4) else Color(0xFFCAC4D0)
        ),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color(0xFF1D1B20)
                )
                Text(
                    text = if (hasImage) "Captured • Tap to edit" else "Tap to scan",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (hasImage) Color(0xFF2E7D32) else Color(0xFF6750A4)
                )
            }
            if (hasImage) {
                IconButton(
                    onClick = onRescan,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AddAPhoto,
                        contentDescription = "Retake $title",
                        tint = Color(0xFF6750A4),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

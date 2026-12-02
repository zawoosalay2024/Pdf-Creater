package com.example

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.view.MotionEvent
import android.widget.Toast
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
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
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
import androidx.compose.ui.text.font.FontFamily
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
import com.example.scanner.HandwritingLanguage
import com.example.scanner.HandwritingPageThumb
import com.example.scanner.HandwritingStyle
import com.example.scanner.HandwritingUiState
import com.example.scanner.HandwritingViewModel
import com.example.scanner.ScanDocumentType
import com.example.scanner.ScannerGuideOverlay
import com.example.scanner.TypedBlock
import com.example.scanner.TypedDocumentRenderer
import com.example.scanner.TypedFontStyle
import com.example.scanner.TypedTextSize
import com.example.ui.theme.MyApplicationTheme
import java.io.File
import java.util.concurrent.TimeUnit

class HandwritingToTypedActivity : ComponentActivity() {

    private val viewModel: HandwritingViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val passedUris = intent.getStringArrayListExtra("EXTRA_IMAGE_URIS")
            ?.mapNotNull { runCatching { Uri.parse(it) }.getOrNull() }
            .orEmpty()
        if (passedUris.isNotEmpty()) {
            viewModel.addImageUris(passedUris, autoConvertIfEmpty = true)
        }

        setContent {
            MyApplicationTheme(darkTheme = false, dynamicColor = false) {
                HandwritingToTypedScreen(
                    viewModel = viewModel,
                    onClose = { finish() },
                    onViewPdf = { file ->
                        val intent = Intent(this, PdfViewerActivity::class.java).apply {
                            putExtra("FILE_PATH", file.absolutePath)
                        }
                        startActivity(intent)
                    },
                    onShareFile = { file ->
                        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
                        val name = file.name.lowercase()
                        val mimeType = when {
                            name.endsWith(".doc") -> "application/msword"
                            name.endsWith(".txt") -> "text/plain"
                            else -> "application/pdf"
                        }
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = mimeType
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startActivity(Intent.createChooser(shareIntent, "Share Typed Document"))
                    }
                )
            }
        }
    }
}

@Composable
private fun HandwritingToTypedScreen(
    viewModel: HandwritingViewModel,
    onClose: () -> Unit,
    onViewPdf: (File) -> Unit,
    onShareFile: (File) -> Unit
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (granted) {
            viewModel.openCamera()
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addImageUris(uris)
        }
    }

    fun launchGallery() {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    fun openScannerCamera() {
        if (hasCameraPermission) {
            viewModel.openCamera()
        } else {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    BackHandler(enabled = uiState.isCameraOpen) {
        viewModel.closeCamera()
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Long)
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
                .background(Color(0xFFFDF7FF))
        ) {
            if (uiState.isCameraOpen) {
                HandwritingCameraCaptureOverlay(
                    flashEnabled = uiState.flashEnabled,
                    isCapturing = uiState.isCapturing,
                    onToggleFlash = viewModel::toggleFlash,
                    onCaptureStarted = { viewModel.setCapturing(true) },
                    onPhotoCaptured = { uri -> viewModel.addImageUris(listOf(uri)) },
                    onCaptureError = viewModel::showError,
                    onPickGallery = {
                        viewModel.closeCamera()
                        launchGallery()
                    },
                    onClose = viewModel::closeCamera
                )
            } else {
                HandwritingWorkspaceContent(
                    uiState = uiState,
                    onBack = onClose,
                    onOpenCamera = ::openScannerCamera,
                    onOpenGallery = ::launchGallery,
                    onRemovePage = viewModel::removePage,
                    onSelectStyle = viewModel::setStyle,
                    onSelectLanguage = viewModel::setLanguage,
                    onToggleFixSpelling = viewModel::setFixSpelling,
                    onConvert = viewModel::convertHandwriting,
                    onSelectTab = viewModel::setActiveTab,
                    onSelectFontStyle = viewModel::setFontStyle,
                    onSelectTextSize = viewModel::setTextSize,
                    onUpdateTitle = viewModel::updateDocumentTitle,
                    onUpdateText = viewModel::updateTranscribedText,
                    onCopyText = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("Typed Document", uiState.transcribedText))
                        Toast.makeText(context, "Copied typed text to clipboard", Toast.LENGTH_SHORT).show()
                    },
                    onExportPdf = viewModel::exportAsTypedPdf,
                    onExportWord = viewModel::exportAsWordDoc,
                    onExportTxt = viewModel::exportAsTextFile,
                    onViewPdf = onViewPdf,
                    onShareFile = onShareFile
                )
            }
        }
    }
}

@Composable
private fun HandwritingWorkspaceContent(
    uiState: HandwritingUiState,
    onBack: () -> Unit,
    onOpenCamera: () -> Unit,
    onOpenGallery: () -> Unit,
    onRemovePage: (Int) -> Unit,
    onSelectStyle: (HandwritingStyle) -> Unit,
    onSelectLanguage: (HandwritingLanguage) -> Unit,
    onToggleFixSpelling: (Boolean) -> Unit,
    onConvert: () -> Unit,
    onSelectTab: (Int) -> Unit,
    onSelectFontStyle: (TypedFontStyle) -> Unit,
    onSelectTextSize: (TypedTextSize) -> Unit,
    onUpdateTitle: (String) -> Unit,
    onUpdateText: (String) -> Unit,
    onCopyText: () -> Unit,
    onExportPdf: () -> Unit,
    onExportWord: () -> Unit,
    onExportTxt: () -> Unit,
    onViewPdf: (File) -> Unit,
    onShareFile: (File) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        // App Bar
        Surface(color = Color(0xFF6750A4), modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("handwriting_back_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                    Column {
                        Text(
                            text = "Handwriting to Typed Doc",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "Scan handwritten paper into computer-typed PDF & Word",
                            color = Color.White.copy(alpha = 0.82f),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Handwritten Source Pages Card
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color(0xFFE6E0E9)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Handwritten Pages (${uiState.pages.size})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFF1D1B20)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilledTonalButton(
                                onClick = onOpenCamera,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("handwriting_scan_camera_button")
                            ) {
                                Icon(Icons.Default.AddAPhoto, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Scan", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = onOpenGallery,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("handwriting_pick_gallery_button")
                            ) {
                                Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Gallery", fontSize = 12.sp)
                            }
                        }
                    }

                    if (uiState.pages.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFF3EDF7),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenCamera() }
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CameraAlt,
                                    contentDescription = null,
                                    tint = Color(0xFF6750A4),
                                    modifier = Modifier.size(34.dp)
                                )
                                Text(
                                    text = "Scan Handwritten Paper or Pick Photos",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = Color(0xFF21005D),
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "Take a photo of handwritten notes, letters, or forms and convert them into clean computer-typed formatting.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF49454F),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            uiState.pages.forEachIndexed { idx, page ->
                                HandwrittenThumbItem(
                                    page = page,
                                    pageNumber = idx + 1,
                                    onRemove = { onRemovePage(idx) }
                                )
                            }
                        }
                    }
                }
            }

            // 2. Digitization Options & Convert Button
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color(0xFFE6E0E9)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Typed Formatting Style",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFF1D1B20)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HandwritingStyle.entries.forEach { style ->
                            FilterChip(
                                selected = uiState.style == style,
                                onClick = { onSelectStyle(style) },
                                label = { Text(style.label) },
                                leadingIcon = if (uiState.style == style) {
                                    { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else null
                            )
                        }
                    }

                    Text(
                        text = "Handwriting Language",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFF1D1B20)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HandwritingLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = uiState.language == lang,
                                onClick = { onSelectLanguage(lang) },
                                label = { Text(lang.label) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto-fix spelling & punctuation",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = Color(0xFF1D1B20)
                            )
                            Text(
                                text = "Cleans up handwritten abbreviations & line breaks",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF49454F)
                            )
                        }
                        Switch(
                            checked = uiState.fixSpelling,
                            onCheckedChange = onToggleFixSpelling
                        )
                    }

                    Button(
                        onClick = onConvert,
                        enabled = uiState.pages.isNotEmpty() && !uiState.isTranscribing,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6750A4)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("handwriting_convert_button")
                    ) {
                        if (uiState.isTranscribing) {
                            CircularProgressIndicator(
                                color = Color.White,
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.5.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = uiState.progressMessage.ifBlank { "Converting handwriting..." },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Icon(Icons.Default.AutoFixHigh, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (uiState.transcribedText.isBlank()) {
                                    "Convert to Computer-Typed Doc"
                                } else {
                                    "Re-Convert Handwriting"
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // 3. Computer-Typed Preview & Edit Studio
            if (uiState.transcribedText.isNotBlank() || uiState.activeTab == 1) {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE6E0E9)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Computer-Typed Output",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = Color(0xFF1D1B20)
                                )
                                Text(
                                    text = "${uiState.wordCount} words • Formatted & editable",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF49454F)
                                )
                            }
                            IconButton(
                                onClick = onCopyText,
                                modifier = Modifier.testTag("handwriting_copy_button")
                            ) {
                                Icon(
                                    Icons.Default.ContentCopy,
                                    contentDescription = "Copy Text",
                                    tint = Color(0xFF6750A4)
                                )
                            }
                        }

                        // Preview vs Edit Tabs
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = { onSelectTab(0) },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = if (uiState.activeTab == 0) Color(0xFF6750A4) else Color(0xFFF3EDF7),
                                    contentColor = if (uiState.activeTab == 0) Color.White else Color(0xFF21005D)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("handwriting_tab_preview")
                            ) {
                                Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Typed Preview")
                            }
                            FilledTonalButton(
                                onClick = { onSelectTab(1) },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = if (uiState.activeTab == 1) Color(0xFF6750A4) else Color(0xFFF3EDF7),
                                    contentColor = if (uiState.activeTab == 1) Color.White else Color(0xFF21005D)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("handwriting_tab_edit")
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Edit Text")
                            }
                        }

                        if (uiState.activeTab == 0) {
                            // Font & Text Size Strip
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TypedFontStyle.entries.forEach { font ->
                                    FilterChip(
                                        selected = uiState.fontStyle == font,
                                        onClick = { onSelectFontStyle(font) },
                                        label = { Text(font.label, fontSize = 12.sp) }
                                    )
                                }
                                TypedTextSize.entries.forEach { sz ->
                                    FilterChip(
                                        selected = uiState.textSize == sz,
                                        onClick = { onSelectTextSize(sz) },
                                        label = { Text(sz.label, fontSize = 12.sp) }
                                    )
                                }
                            }

                            // Authentic Computer-Typed Paper Sheet Card
                            TypedPaperPreviewSheet(
                                formattedText = uiState.transcribedText,
                                fontStyle = uiState.fontStyle,
                                textSize = uiState.textSize
                            )
                        } else {
                            OutlinedTextField(
                                value = uiState.documentTitle,
                                onValueChange = onUpdateTitle,
                                label = { Text("Document File Name / Header") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = uiState.transcribedText,
                                onValueChange = onUpdateText,
                                label = { Text("Typed Content (Supports # Title, ## Heading, - Bullet)") },
                                minLines = 8,
                                maxLines = 18,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("handwriting_editor_field")
                            )
                        }
                    }
                }

                // 4. Export Buttons
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE6E0E9)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = uiState.documentTitle,
                            onValueChange = onUpdateTitle,
                            label = { Text("Save As File Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Button(
                            onClick = onExportPdf,
                            enabled = uiState.transcribedText.isNotBlank() && !uiState.isExporting,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6750A4)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("handwriting_save_pdf_button")
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Save as Computer-Typed PDF", fontWeight = FontWeight.Bold)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onExportWord,
                                enabled = uiState.transcribedText.isNotBlank() && !uiState.isExporting,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("handwriting_save_word_button")
                            ) {
                                Text("Word (.doc)", fontSize = 13.sp, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onExportTxt,
                                enabled = uiState.transcribedText.isNotBlank() && !uiState.isExporting,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("handwriting_save_txt_button")
                            ) {
                                Text("Text (.txt)", fontSize = 13.sp, maxLines = 1)
                            }
                        }
                    }
                }
            } else {
                // Allow manual typing/editing even before API scan if desired
                TextButton(
                    onClick = { onSelectTab(1) },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text("Or open text editor manually")
                }
            }

            // 5. Saved File Result Banner
            uiState.savedFile?.let { file ->
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFE8F5E9)),
                    border = BorderStroke(1.dp, Color(0xFFA5D6A7)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF2E7D32)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${uiState.savedFormatLabel} Saved!",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = Color(0xFF1B5E20)
                                )
                                Text(
                                    text = "${file.name} (${PdfEngine.formatFileSize(file.length())})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF2E7D32),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (file.name.lowercase().endsWith(".pdf")) {
                                Button(
                                    onClick = { onViewPdf(file) },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("View PDF")
                                }
                            }
                            OutlinedButton(
                                onClick = { onShareFile(file) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Share")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HandwrittenThumbItem(
    page: HandwritingPageThumb,
    pageNumber: Int,
    onRemove: () -> Unit
) {
    Box(
        modifier = Modifier
            .width(96.dp)
            .height(128.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFFF3EDF7))
            .border(1.dp, Color(0xFFCAC4D0), RoundedCornerShape(12.dp))
    ) {
        if (page.thumbnail != null) {
            Image(
                bitmap = page.thumbnail.asImageBitmap(),
                contentDescription = "Handwritten page $pageNumber",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Surface(
            color = Color.Black.copy(alpha = 0.65f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(6.dp)
        ) {
            Text(
                text = "Pg $pageNumber",
                color = Color.White,
                fontSize = 10.sp,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
        IconButton(
            onClick = onRemove,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(28.dp)
                .padding(3.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.6f))
        ) {
            Icon(
                Icons.Default.Close,
                contentDescription = "Remove page $pageNumber",
                tint = Color.White,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Composable
private fun TypedPaperPreviewSheet(
    formattedText: String,
    fontStyle: TypedFontStyle,
    textSize: TypedTextSize
) {
    val blocks = remember(formattedText) { TypedDocumentRenderer.parseBlocks(formattedText) }
    val composeFont = when (fontStyle) {
        TypedFontStyle.MODERN_SANS -> FontFamily.SansSerif
        TypedFontStyle.CLASSIC_SERIF -> FontFamily.Serif
        TypedFontStyle.TYPEWRITER_MONO -> FontFamily.Monospace
    }
    val baseSp = textSize.bodySp + 1.5f

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFFFFFFFF),
        shadowElevation = 3.dp,
        border = BorderStroke(1.dp, Color(0xFFDDD8E2)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            blocks.forEach { block ->
                when (block) {
                    is TypedBlock.Title -> {
                        Text(
                            text = block.text,
                            fontFamily = composeFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = (baseSp + 6f).sp,
                            lineHeight = (baseSp + 11f).sp,
                            color = Color(0xFF1D1B20)
                        )
                        Box(
                            modifier = Modifier
                                .width(72.dp)
                                .height(2.5.dp)
                                .background(Color(0xFF6750A4))
                        )
                    }
                    is TypedBlock.Heading -> {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = block.text,
                            fontFamily = composeFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = (baseSp + 2.5f).sp,
                            lineHeight = (baseSp + 7f).sp,
                            color = Color(0xFF4F378B)
                        )
                    }
                    is TypedBlock.Bullet -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "•",
                                fontFamily = composeFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = baseSp.sp,
                                color = Color(0xFF6750A4)
                            )
                            Text(
                                text = block.text,
                                fontFamily = composeFont,
                                fontSize = baseSp.sp,
                                lineHeight = (baseSp + 6f).sp,
                                color = Color(0xFF1D1B20),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    is TypedBlock.Numbered -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = block.numberLabel,
                                fontFamily = composeFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = baseSp.sp,
                                color = Color(0xFF6750A4)
                            )
                            Text(
                                text = block.text,
                                fontFamily = composeFont,
                                fontSize = baseSp.sp,
                                lineHeight = (baseSp + 6f).sp,
                                color = Color(0xFF1D1B20),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    is TypedBlock.Paragraph -> {
                        Text(
                            text = block.text,
                            fontFamily = composeFont,
                            fontSize = baseSp.sp,
                            lineHeight = (baseSp + 6.5f).sp,
                            color = Color(0xFF1D1B20)
                        )
                    }
                    is TypedBlock.Divider -> {
                        HorizontalDivider(
                            color = Color(0xFFE6E0E9),
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HandwritingCameraCaptureOverlay(
    flashEnabled: Boolean,
    isCapturing: Boolean,
    onToggleFlash: () -> Unit,
    onCaptureStarted: () -> Unit,
    onPhotoCaptured: (Uri) -> Unit,
    onCaptureError: (String) -> Unit,
    onPickGallery: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var bindError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(flashEnabled, boundCamera) {
        try {
            boundCamera?.cameraControl?.enableTorch(flashEnabled)
        } catch (_: Exception) {
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF100E14))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = "Close Camera", tint = Color.White)
                }
                Text(
                    text = "Scan Handwritten Paper",
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            }
            if (bindError == null) {
                IconButton(onClick = onToggleFlash) {
                    Icon(
                        imageVector = if (flashEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                        contentDescription = "Toggle Flash",
                        tint = if (flashEnabled) Color(0xFFFFD54F) else Color.White
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(10.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF1C1922)),
            contentAlignment = Alignment.Center
        ) {
            if (bindError != null) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Camera Unavailable ($bindError)",
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = onPickGallery,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6750A4))
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Import Handwritten Photo")
                    }
                }
            } else {
                val previewView = remember {
                    PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
                }

                DisposableEffect(lifecycleOwner, previewView) {
                    val providerFuture = ProcessCameraProvider.getInstance(context)
                    val mainExecutor = ContextCompat.getMainExecutor(context)
                    val listener = Runnable {
                        try {
                            val provider = providerFuture.get()
                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }
                            val capture = ImageCapture.Builder()
                                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                                .build()
                            provider.unbindAll()
                            val camera = provider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                capture
                            )
                            imageCapture = capture
                            boundCamera = camera
                            bindError = null

                            previewView.setOnTouchListener { v, event ->
                                if (event.action == MotionEvent.ACTION_UP) {
                                    val pt = previewView.meteringPointFactory.createPoint(event.x, event.y)
                                    val act = FocusMeteringAction.Builder(pt, FocusMeteringAction.FLAG_AF)
                                        .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                        .build()
                                    camera.cameraControl.startFocusAndMetering(act)
                                    v.performClick()
                                }
                                true
                            }
                        } catch (e: Exception) {
                            bindError = e.localizedMessage ?: "No camera available"
                        }
                    }
                    providerFuture.addListener(listener, mainExecutor)
                    onDispose {
                        try {
                            if (providerFuture.isDone) providerFuture.get().unbindAll()
                        } catch (_: Exception) {
                        }
                    }
                }

                AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
                ScannerGuideOverlay(documentType = ScanDocumentType.HANDWRITING, activeTwoSidedSlot = 0)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onPickGallery) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = "Pick Gallery", tint = Color.White)
            }

            val canCapture = bindError == null && imageCapture != null && !isCapturing
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .border(3.5.dp, Color.White, CircleShape)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(if (canCapture) Color.White else Color.White.copy(alpha = 0.35f))
                    .clickable(enabled = canCapture) {
                        val cap = imageCapture ?: return@clickable
                        onCaptureStarted()
                        val photoFile = File(context.cacheDir, "hw_cap_${System.currentTimeMillis()}.jpg")
                        val opts = ImageCapture.OutputFileOptions.Builder(photoFile).build()
                        cap.takePicture(
                            opts,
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
                    },
                contentAlignment = Alignment.Center
            ) {
                if (isCapturing) {
                    CircularProgressIndicator(modifier = Modifier.size(26.dp), color = Color(0xFF6750A4))
                } else {
                    Icon(Icons.Default.CameraAlt, contentDescription = "Capture", tint = Color(0xFF21005D))
                }
            }

            Spacer(modifier = Modifier.width(48.dp))
        }
    }
}

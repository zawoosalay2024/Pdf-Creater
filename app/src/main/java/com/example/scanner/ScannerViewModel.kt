package com.example.scanner

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.db.RecentFileRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ScannerUiState(
    val documentType: ScanDocumentType = ScanDocumentType.PAPER,
    val stage: ScannerStage = ScannerStage.CAPTURE,
    val pages: List<ScannedPageItem> = emptyList(),
    val selectedPageIndex: Int = 0,
    val activeTwoSidedSlot: Int = 0, // 0 = Front, 1 = Back
    val combineIdSidesOnOnePage: Boolean = true,
    val pageSize: ScanPageSize = ScanPageSize.A4,
    val outputFileName: String = "",
    val flashEnabled: Boolean = false,
    val isCapturing: Boolean = false,
    val isCropMode: Boolean = false,
    val isExporting: Boolean = false,
    val savedPdfFile: File? = null,
    val savedPageCount: Int = 0,
    val statusBanner: String? = null,
    val errorMessage: String? = null,
    val previewBitmap: Bitmap? = null,
    val uncroppedRotatedBitmap: Bitmap? = null,
    val isPreviewLoading: Boolean = false
)

class ScannerViewModel(application: Application) : AndroidViewModel(application) {

    private val recentFileRepository = RecentFileRepository(application)
    private val decodedCache = mutableMapOf<Uri, Bitmap>()

    private val _uiState = MutableStateFlow(
        ScannerUiState(
            outputFileName = defaultNameFor(ScanDocumentType.PAPER)
        )
    )
    val uiState: StateFlow<ScannerUiState> = _uiState.asStateFlow()

    fun selectDocumentType(type: ScanDocumentType) {
        _uiState.update { state ->
            val currentNameLooksDefault = state.outputFileName.isBlank() ||
                ScanDocumentType.entries.any { state.outputFileName.startsWith(it.defaultFilePrefix) }
            state.copy(
                documentType = type,
                outputFileName = if (currentNameLooksDefault) defaultNameFor(type) else state.outputFileName,
                activeTwoSidedSlot = 0,
                statusBanner = null,
                errorMessage = null
            )
        }
    }

    fun setTwoSidedSlot(slot: Int) {
        _uiState.update { it.copy(activeTwoSidedSlot = slot.coerceIn(0, 1)) }
    }

    fun toggleFlash() {
        _uiState.update { it.copy(flashEnabled = !it.flashEnabled) }
    }

    fun setCapturing(capturing: Boolean) {
        _uiState.update { it.copy(isCapturing = capturing) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun clearStatusBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    fun showError(message: String) {
        _uiState.update { it.copy(errorMessage = message, isCapturing = false, isExporting = false) }
    }

    fun onCameraPhotoCaptured(uri: Uri) {
        val state = _uiState.value
        val docType = state.documentType

        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                getOrDecodeSourceBitmap(uri)
            }
            if (bitmap == null) {
                _uiState.update {
                    it.copy(
                        isCapturing = false,
                        errorMessage = "Could not load captured photo."
                    )
                }
                return@launch
            }

            val guideCrop = ScanImageProcessor.computeGuideCropRect(
                imageWidth = bitmap.width,
                imageHeight = bitmap.height,
                targetAspectRatio = docType.guideAspectRatio,
                fillFraction = 0.88f
            )

            val defaultFilter = if (docType == ScanDocumentType.PAPER || docType == ScanDocumentType.RECEIPT) {
                ScanFilterMode.DOC_SCAN
            } else {
                ScanFilterMode.AUTO_ENHANCE
            }

            addCapturedPages(
                items = listOf(
                    ScannedPageItem(
                        sourceUri = uri,
                        label = labelForNewPage(docType, state.activeTwoSidedSlot, state.pages.size),
                        sideTag = if (docType.isTwoSided) {
                            if (state.activeTwoSidedSlot == 0) "Front Side" else "Back Side"
                        } else null,
                        cropRect = guideCrop,
                        filterMode = defaultFilter
                    )
                ),
                fromCamera = true
            )
        }
    }

    fun onGalleryImagesImported(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val state = _uiState.value
        val docType = state.documentType

        viewModelScope.launch {
            val newItems = mutableListOf<ScannedPageItem>()
            val defaultFilter = if (docType == ScanDocumentType.PAPER || docType == ScanDocumentType.RECEIPT) {
                ScanFilterMode.DOC_SCAN
            } else {
                ScanFilterMode.AUTO_ENHANCE
            }

            withContext(Dispatchers.IO) {
                uris.forEachIndexed { index, uri ->
                    val bmp = getOrDecodeSourceBitmap(uri)
                    if (bmp != null) {
                        val slot = if (docType.isTwoSided) {
                            if (uris.size >= 2) index.coerceAtMost(1) else state.activeTwoSidedSlot
                        } else {
                            state.pages.size + index
                        }
                        newItems.add(
                            ScannedPageItem(
                                sourceUri = uri,
                                label = labelForNewPage(docType, slot, state.pages.size + index),
                                sideTag = if (docType.isTwoSided) {
                                    if (slot == 0) "Front Side" else "Back Side"
                                } else null,
                                cropRect = NormalizedCropRect(), // Full image initially for gallery photos
                                filterMode = defaultFilter
                            )
                        )
                    }
                }
            }

            if (newItems.isEmpty()) {
                _uiState.update { it.copy(errorMessage = "Unable to decode selected image(s).") }
                return@launch
            }

            addCapturedPages(newItems, fromCamera = false)
        }
    }

    private fun addCapturedPages(items: List<ScannedPageItem>, fromCamera: Boolean) {
        _uiState.update { current ->
            val docType = current.documentType
            val updatedList = current.pages.toMutableList()

            if (docType.isTwoSided) {
                for (item in items) {
                    val existingIdx = updatedList.indexOfFirst { it.sideTag == item.sideTag }
                    if (existingIdx >= 0) {
                        updatedList[existingIdx] = item
                    } else {
                        updatedList.add(item)
                    }
                }
                // Keep Front first, Back second
                updatedList.sortBy { if (it.sideTag == "Front Side") 0 else 1 }

                val hasFront = updatedList.any { it.sideTag == "Front Side" }
                val hasBack = updatedList.any { it.sideTag == "Back Side" }

                val nextStage = if (hasFront && hasBack) {
                    ScannerStage.REVIEW
                } else if (!fromCamera) {
                    ScannerStage.REVIEW
                } else {
                    ScannerStage.CAPTURE
                }

                val nextSlot = if (hasFront && !hasBack) 1 else 0
                val banner = if (nextStage == ScannerStage.CAPTURE && hasFront && !hasBack) {
                    "Front side captured! Now align the Back side or tap Review."
                } else null

                current.copy(
                    pages = updatedList,
                    selectedPageIndex = (updatedList.size - 1).coerceAtLeast(0),
                    activeTwoSidedSlot = nextSlot,
                    stage = nextStage,
                    isCapturing = false,
                    isCropMode = false,
                    statusBanner = banner
                )
            } else {
                updatedList.addAll(items)
                current.copy(
                    pages = updatedList,
                    selectedPageIndex = (updatedList.size - 1).coerceAtLeast(0),
                    stage = ScannerStage.REVIEW,
                    isCapturing = false,
                    isCropMode = false,
                    statusBanner = null
                )
            }
        }
        refreshActivePagePreview()
    }

    fun openReviewStage() {
        if (_uiState.value.pages.isEmpty()) return
        _uiState.update {
            it.copy(
                stage = ScannerStage.REVIEW,
                selectedPageIndex = it.selectedPageIndex.coerceIn(0, it.pages.lastIndex),
                isCropMode = false,
                statusBanner = null
            )
        }
        refreshActivePagePreview()
    }

    fun returnToCaptureForMore(twoSidedSlotOverride: Int? = null) {
        _uiState.update { state ->
            state.copy(
                stage = ScannerStage.CAPTURE,
                isCropMode = false,
                activeTwoSidedSlot = twoSidedSlotOverride ?: state.activeTwoSidedSlot,
                statusBanner = null
            )
        }
    }

    fun selectPage(index: Int) {
        val pages = _uiState.value.pages
        if (index !in pages.indices) return
        _uiState.update { it.copy(selectedPageIndex = index) }
        refreshActivePagePreview()
    }

    fun removePage(index: Int) {
        _uiState.update { state ->
            if (index !in state.pages.indices) return@update state
            val updated = state.pages.toMutableList().apply { removeAt(index) }
            if (updated.isEmpty()) {
                state.copy(
                    pages = emptyList(),
                    selectedPageIndex = 0,
                    activeTwoSidedSlot = 0,
                    stage = ScannerStage.CAPTURE,
                    previewBitmap = null,
                    uncroppedRotatedBitmap = null,
                    isCropMode = false
                )
            } else {
                val relabeled = if (!state.documentType.isTwoSided) {
                    updated.mapIndexed { i, item -> item.copy(label = "Page ${i + 1}") }
                } else {
                    updated
                }
                val newSel = index.coerceIn(0, relabeled.lastIndex)
                state.copy(pages = relabeled, selectedPageIndex = newSel)
            }
        }
        refreshActivePagePreview()
    }

    fun rotateSelectedPage(deltaDegrees: Int) {
        updateSelectedPage { page ->
            val nextRot = (((page.rotationDegrees + deltaDegrees) % 360) + 360) % 360
            page.copy(rotationDegrees = nextRot)
        }
    }

    fun setSelectedPageFilter(filter: ScanFilterMode) {
        updateSelectedPage { it.copy(filterMode = filter) }
    }

    fun applyFilterToAllPages(filter: ScanFilterMode) {
        _uiState.update { state ->
            state.copy(
                pages = state.pages.map { it.copy(filterMode = filter) },
                statusBanner = "Applied ${filter.label} to all pages"
            )
        }
        refreshActivePagePreview()
    }

    fun toggleCropMode() {
        _uiState.update { it.copy(isCropMode = !it.isCropMode) }
        refreshActivePagePreview()
    }

    fun updateSelectedPageCrop(cropRect: NormalizedCropRect) {
        val clamped = cropRect.clamped()
        _uiState.update { state ->
            val idx = state.selectedPageIndex
            if (idx !in state.pages.indices) return@update state
            val mutable = state.pages.toMutableList()
            mutable[idx] = mutable[idx].copy(cropRect = clamped)
            state.copy(pages = mutable)
        }
    }

    fun applyCropAndExitCropMode() {
        _uiState.update { it.copy(isCropMode = false) }
        refreshActivePagePreview()
    }

    fun resetCropToFullFrame() {
        updateSelectedPage { it.copy(cropRect = NormalizedCropRect()) }
    }

    fun setCombineIdSidesOnOnePage(combine: Boolean) {
        _uiState.update { it.copy(combineIdSidesOnOnePage = combine) }
    }

    fun setPageSize(size: ScanPageSize) {
        _uiState.update { it.copy(pageSize = size) }
    }

    fun updateOutputFileName(name: String) {
        _uiState.update { it.copy(outputFileName = name) }
    }

    fun exportToPdf() {
        val state = _uiState.value
        if (state.pages.isEmpty() || state.isExporting) return

        _uiState.update { it.copy(isExporting = true, errorMessage = null) }

        viewModelScope.launch {
            try {
                val (pdfFile, finalPageCount) = withContext(Dispatchers.IO) {
                    val file = ScanPdfBuilder.buildPdfFromScannedPages(
                        context = getApplication(),
                        pages = state.pages,
                        docType = state.documentType,
                        pageSize = state.pageSize,
                        combineTwoSidedOnOnePage = state.combineIdSidesOnOnePage,
                        outputFileName = state.outputFileName
                    )
                    val count = if (state.documentType.isTwoSided && state.combineIdSidesOnOnePage && state.pages.size >= 2) {
                        (state.pages.size + 1) / 2
                    } else {
                        state.pages.size
                    }
                    file to count
                }

                recentFileRepository.addRecentFile(pdfFile, state.documentType.toolHistoryLabel, null)

                _uiState.update {
                    it.copy(
                        isExporting = false,
                        stage = ScannerStage.SAVED,
                        savedPdfFile = pdfFile,
                        savedPageCount = finalPageCount
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        errorMessage = e.localizedMessage ?: "Failed to create scanned PDF."
                    )
                }
            }
        }
    }

    fun startNewScan() {
        val currentType = _uiState.value.documentType
        _uiState.update {
            ScannerUiState(
                documentType = currentType,
                outputFileName = defaultNameFor(currentType)
            )
        }
    }

    private fun updateSelectedPage(transform: (ScannedPageItem) -> ScannedPageItem) {
        _uiState.update { state ->
            val idx = state.selectedPageIndex
            if (idx !in state.pages.indices) return@update state
            val mutable = state.pages.toMutableList()
            mutable[idx] = transform(mutable[idx])
            state.copy(pages = mutable)
        }
        refreshActivePagePreview()
    }

    private fun refreshActivePagePreview() {
        val state = _uiState.value
        val page = state.pages.getOrNull(state.selectedPageIndex) ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isPreviewLoading = true) }
            val result = withContext(Dispatchers.Default) {
                val base = getOrDecodeSourceBitmap(page.sourceUri) ?: return@withContext null
                val uncroppedRotated = ScanImageProcessor.processPageBitmap(
                    source = base,
                    cropRect = NormalizedCropRect(),
                    rotationDegrees = page.rotationDegrees,
                    filterMode = ScanFilterMode.ORIGINAL
                )
                val croppedFiltered = ScanImageProcessor.processPageBitmap(
                    source = base,
                    cropRect = page.cropRect,
                    rotationDegrees = page.rotationDegrees,
                    filterMode = page.filterMode
                )
                uncroppedRotated to croppedFiltered
            }
            if (result != null) {
                _uiState.update {
                    it.copy(
                        uncroppedRotatedBitmap = result.first,
                        previewBitmap = result.second,
                        isPreviewLoading = false
                    )
                }
            } else {
                _uiState.update { it.copy(isPreviewLoading = false) }
            }
        }
    }

    private fun getOrDecodeSourceBitmap(uri: Uri): Bitmap? {
        synchronized(decodedCache) {
            decodedCache[uri]?.let { cached ->
                if (!cached.isRecycled) return cached
            }
        }
        val decoded = ScanImageProcessor.decodeCorrectedBitmap(getApplication(), uri, 1600)
        if (decoded != null) {
            synchronized(decodedCache) {
                if (decodedCache.size > 12) {
                    val firstKey = decodedCache.keys.firstOrNull()
                    firstKey?.let { decodedCache.remove(it) }
                }
                decodedCache[uri] = decoded
            }
        }
        return decoded
    }

    private fun labelForNewPage(type: ScanDocumentType, slotOrIndex: Int, currentCount: Int): String {
        return if (type.isTwoSided) {
            if (slotOrIndex == 0) "Front" else "Back"
        } else {
            "Page ${currentCount + 1}"
        }
    }

    private fun defaultNameFor(type: ScanDocumentType): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        return "${type.defaultFilePrefix}_$stamp"
    }

    override fun onCleared() {
        super.onCleared()
        synchronized(decodedCache) {
            decodedCache.clear()
        }
    }
}

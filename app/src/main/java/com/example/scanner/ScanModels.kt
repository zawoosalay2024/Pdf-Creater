package com.example.scanner

import android.net.Uri
import java.util.UUID

enum class ScanDocumentType(
    val title: String,
    val shortLabel: String,
    val subtitle: String,
    val guideAspectRatio: Float, // width / height
    val isTwoSided: Boolean,
    val defaultFilePrefix: String,
    val toolHistoryLabel: String
) {
    PAPER(
        title = "Paper / Document",
        shortLabel = "Paper",
        subtitle = "Standard A4 or Letter page",
        guideAspectRatio = 0.707f,
        isTwoSided = false,
        defaultFilePrefix = "Scan_Paper",
        toolHistoryLabel = "Scan Paper"
    ),
    HANDWRITING(
        title = "Handwriting",
        shortLabel = "Handwriting",
        subtitle = "Convert handwritten paper to typed text",
        guideAspectRatio = 0.707f,
        isTwoSided = false,
        defaultFilePrefix = "Scan_Handwriting",
        toolHistoryLabel = "Scan Handwriting"
    ),
    ID_CARD(
        title = "ID Card",
        shortLabel = "ID Card",
        subtitle = "National, work, or student ID (Front & Back)",
        guideAspectRatio = 1.586f,
        isTwoSided = true,
        defaultFilePrefix = "Scan_ID_Card",
        toolHistoryLabel = "Scan ID Card"
    ),
    DRIVER_LICENSE(
        title = "Driver's License",
        shortLabel = "Driver License",
        subtitle = "Driving permit or license (Front & Back)",
        guideAspectRatio = 1.586f,
        isTwoSided = true,
        defaultFilePrefix = "Scan_License",
        toolHistoryLabel = "Scan Driver's License"
    ),
    PASSPORT(
        title = "Passport",
        shortLabel = "Passport",
        subtitle = "Photo & MRZ booklet spread",
        guideAspectRatio = 1.42f,
        isTwoSided = false,
        defaultFilePrefix = "Scan_Passport",
        toolHistoryLabel = "Scan Passport"
    ),
    RECEIPT(
        title = "Receipt / Note",
        shortLabel = "Receipt",
        subtitle = "Bills, invoices, or tall receipts",
        guideAspectRatio = 0.52f,
        isTwoSided = false,
        defaultFilePrefix = "Scan_Receipt",
        toolHistoryLabel = "Scan Receipt"
    )
}

enum class ScanFilterMode(val label: String) {
    ORIGINAL("Original"),
    AUTO_ENHANCE("Auto Enhance"),
    DOC_SCAN("Magic Color"),
    BW_HIGH_CONTRAST("B&W Doc"),
    GRAYSCALE("Grayscale")
}

enum class ScanPageSize(val label: String, val widthPt: Int, val heightPt: Int) {
    A4("A4", 595, 842),
    LETTER("US Letter", 612, 792),
    FIT_IMAGE("Fit Image", 0, 0)
}

data class NormalizedCropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f
) {
    fun clamped(minSpan: Float = 0.12f): NormalizedCropRect {
        val l = left.coerceIn(0f, 1f - minSpan)
        val t = top.coerceIn(0f, 1f - minSpan)
        val r = right.coerceIn(l + minSpan, 1f)
        val b = bottom.coerceIn(t + minSpan, 1f)
        return NormalizedCropRect(l, t, r, b)
    }

    val isFullFrame: Boolean
        get() = left <= 0.005f && top <= 0.005f && right >= 0.995f && bottom >= 0.995f
}

data class ScannedPageItem(
    val id: String = UUID.randomUUID().toString(),
    val sourceUri: Uri,
    val label: String,
    val sideTag: String? = null, // e.g., "Front" or "Back" for ID/License
    val rotationDegrees: Int = 0,
    val cropRect: NormalizedCropRect = NormalizedCropRect(),
    val filterMode: ScanFilterMode = ScanFilterMode.AUTO_ENHANCE
)

enum class ScannerStage {
    CAPTURE,
    REVIEW,
    SAVED
}

package com.example.scanner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

interface ScanPdfPageWriter : AutoCloseable {
    fun beginPage(widthPt: Int, heightPt: Int, pageNumber: Int): Canvas
    fun endPage()
    fun writeToFile(outputFile: File)
}

private class AndroidPdfPageWriter : ScanPdfPageWriter {
    private val document = PdfDocument()
    private var currentPage: PdfDocument.Page? = null

    override fun beginPage(widthPt: Int, heightPt: Int, pageNumber: Int): Canvas {
        val pageInfo = PdfDocument.PageInfo.Builder(widthPt, heightPt, pageNumber).create()
        val page = document.startPage(pageInfo)
        currentPage = page
        return page.canvas
    }

    override fun endPage() {
        currentPage?.let { document.finishPage(it) }
        currentPage = null
    }

    override fun writeToFile(outputFile: File) {
        FileOutputStream(outputFile).use { fos ->
            document.writeTo(fos)
        }
    }

    override fun close() {
        document.close()
    }
}

object ScanPdfBuilder {

    /**
     * Builds a multi-page or dual-sided ID PDF document from scanned pages and writes it to PDF2Go_Documents.
     */
    fun buildPdfFromScannedPages(
        context: Context,
        pages: List<ScannedPageItem>,
        docType: ScanDocumentType,
        pageSize: ScanPageSize,
        combineTwoSidedOnOnePage: Boolean,
        outputFileName: String,
        writerFactory: () -> ScanPdfPageWriter = { AndroidPdfPageWriter() }
    ): File {
        require(pages.isNotEmpty()) { "At least one scanned page is required." }

        val outDir = File(context.getExternalFilesDir(null), "PDF2Go_Documents")
        if (!outDir.exists()) outDir.mkdirs()

        val safeName = sanitizePdfName(outputFileName, docType.defaultFilePrefix)
        val outputFile = File(outDir, safeName)

        val writer = writerFactory()
        var pdfPageNum = 0

        try {
            if (docType.isTwoSided && combineTwoSidedOnOnePage && pages.size >= 2) {
                // Pair Front & Back onto a single crisp sheet (e.g. ID Card or Driver's License)
                var index = 0
                while (index < pages.size) {
                    val frontItem = pages[index]
                    val backItem = if (index + 1 < pages.size) pages[index + 1] else null

                    val frontBmp = renderProcessedPage(context, frontItem)
                    val backBmp = backItem?.let { renderProcessedPage(context, it) }

                    if (frontBmp != null && backBmp != null) {
                        pdfPageNum++
                        val targetW = if (pageSize == ScanPageSize.FIT_IMAGE) ScanPageSize.A4.widthPt else pageSize.widthPt
                        val targetH = if (pageSize == ScanPageSize.FIT_IMAGE) ScanPageSize.A4.heightPt else pageSize.heightPt

                        val canvas = writer.beginPage(targetW, targetH, pdfPageNum)
                        canvas.drawColor(Color.WHITE)

                        drawTwoSidedCardSheet(
                            canvas = canvas,
                            pageW = targetW,
                            pageH = targetH,
                            frontBitmap = frontBmp,
                            backBitmap = backBmp,
                            frontLabel = frontItem.sideTag ?: "Front Side",
                            backLabel = backItem.sideTag ?: "Back Side",
                            headerTitle = docType.title
                        )

                        writer.endPage()
                        frontBmp.recycle()
                        backBmp.recycle()
                        index += 2
                    } else {
                        if (frontBmp != null) {
                            pdfPageNum++
                            writeSingleBitmapPage(writer, pdfPageNum, frontBmp, pageSize)
                            frontBmp.recycle()
                        }
                        if (backBmp != null) {
                            pdfPageNum++
                            writeSingleBitmapPage(writer, pdfPageNum, backBmp, pageSize)
                            backBmp.recycle()
                        }
                        index += 2
                    }
                }
            } else {
                for (item in pages) {
                    val processed = renderProcessedPage(context, item) ?: continue
                    pdfPageNum++
                    writeSingleBitmapPage(writer, pdfPageNum, processed, pageSize)
                    processed.recycle()
                }
            }

            if (pdfPageNum == 0) {
                throw IllegalStateException("Unable to decode any scanned pages into PDF.")
            }

            writer.writeToFile(outputFile)
        } finally {
            writer.close()
        }

        return outputFile
    }

    private fun renderProcessedPage(context: Context, item: ScannedPageItem): Bitmap? {
        val raw = ScanImageProcessor.decodeCorrectedBitmap(context, item.sourceUri, 2048) ?: return null
        val processed = ScanImageProcessor.processPageBitmap(
            source = raw,
            cropRect = item.cropRect,
            rotationDegrees = item.rotationDegrees,
            filterMode = item.filterMode
        )
        if (processed !== raw) {
            raw.recycle()
        }
        return processed
    }

    private fun writeSingleBitmapPage(
        writer: ScanPdfPageWriter,
        pageNumber: Int,
        bitmap: Bitmap,
        pageSize: ScanPageSize
    ) {
        val (pageW, pageH, margin) = when (pageSize) {
            ScanPageSize.A4 -> Triple(ScanPageSize.A4.widthPt, ScanPageSize.A4.heightPt, 24)
            ScanPageSize.LETTER -> Triple(ScanPageSize.LETTER.widthPt, ScanPageSize.LETTER.heightPt, 24)
            ScanPageSize.FIT_IMAGE -> {
                // Normalize fit-to-image within reasonable PDF point dimensions
                val maxPt = 1200f
                val scale = min(1f, maxPt / max(bitmap.width, bitmap.height).toFloat())
                val w = max(200, (bitmap.width * scale).roundToInt())
                val h = max(200, (bitmap.height * scale).roundToInt())
                Triple(w, h, 0)
            }
        }

        val canvas = writer.beginPage(pageW, pageH, pageNumber)
        canvas.drawColor(Color.WHITE)

        val usableW = (pageW - margin * 2).toFloat()
        val usableH = (pageH - margin * 2).toFloat()
        val scale = min(usableW / bitmap.width.toFloat(), usableH / bitmap.height.toFloat())
        val drawW = bitmap.width * scale
        val drawH = bitmap.height * scale
        val left = (pageW - drawW) / 2f
        val top = (pageH - drawH) / 2f

        val dstRect = RectF(left, top, left + drawW, top + drawH)
        canvas.drawBitmap(bitmap, null, dstRect, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))

        writer.endPage()
    }

    private fun drawTwoSidedCardSheet(
        canvas: Canvas,
        pageW: Int,
        pageH: Int,
        frontBitmap: Bitmap,
        backBitmap: Bitmap,
        frontLabel: String,
        backLabel: String,
        headerTitle: String
    ) {
        val marginX = 48f
        val topHeaderY = 46f

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#49454F")
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(headerTitle.uppercase(), marginX, topHeaderY, headerPaint)

        val dividerPaint = Paint().apply {
            color = Color.parseColor("#E0DCE5")
            strokeWidth = 1f
        }
        canvas.drawLine(marginX, topHeaderY + 10f, pageW - marginX, topHeaderY + 10f, dividerPaint)

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6750A4")
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CAC4D0")
            style = Paint.Style.STROKE
            strokeWidth = 1.2f
        }

        val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

        val slotWidth = pageW - (marginX * 2f)
        val availableHeight = pageH - 120f
        val slotMaxHeight = (availableHeight - 60f) / 2f

        // Top Slot: Front Side
        val frontLabelY = 82f
        canvas.drawText(frontLabel, marginX, frontLabelY, labelPaint)
        val frontTopY = frontLabelY + 10f
        val frontScale = min(slotWidth / frontBitmap.width, slotMaxHeight / frontBitmap.height)
        val fW = frontBitmap.width * frontScale
        val fH = frontBitmap.height * frontScale
        val fLeft = (pageW - fW) / 2f
        val fRect = RectF(fLeft, frontTopY, fLeft + fW, frontTopY + fH)
        canvas.drawBitmap(frontBitmap, null, fRect, bmpPaint)
        canvas.drawRoundRect(fRect, 6f, 6f, borderPaint)

        // Subtle center fold / cut guide
        val midY = pageH / 2f + 10f
        canvas.drawLine(marginX, midY, pageW - marginX, midY, dividerPaint)

        // Bottom Slot: Back Side
        val backLabelY = midY + 26f
        canvas.drawText(backLabel, marginX, backLabelY, labelPaint)
        val backTopY = backLabelY + 10f
        val backScale = min(slotWidth / backBitmap.width, slotMaxHeight / backBitmap.height)
        val bW = backBitmap.width * backScale
        val bH = backBitmap.height * backScale
        val bLeft = (pageW - bW) / 2f
        val bRect = RectF(bLeft, backTopY, bLeft + bW, backTopY + bH)
        canvas.drawBitmap(backBitmap, null, bRect, bmpPaint)
        canvas.drawRoundRect(bRect, 6f, 6f, borderPaint)
    }

    fun sanitizePdfName(rawName: String, fallbackPrefix: String): String {
        val cleaned = rawName.trim()
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .trim('_')
        val base = if (cleaned.isEmpty()) "${fallbackPrefix}_${System.currentTimeMillis()}" else cleaned
        return if (base.lowercase().endsWith(".pdf")) base else "$base.pdf"
    }
}

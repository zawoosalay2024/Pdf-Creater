package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.scanner.NormalizedCropRect
import com.example.scanner.ScanDocumentType
import com.example.scanner.ScanFilterMode
import com.example.scanner.ScanImageProcessor
import com.example.scanner.ScanPageSize
import com.example.scanner.ScanPdfBuilder
import com.example.scanner.ScanPdfPageWriter
import com.example.scanner.ScannedPageItem
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DocumentScannerRobolectricTest {

    private lateinit var context: Context
    private lateinit var tempDir: File

    data class RecordedPage(val widthPt: Int, val heightPt: Int, val pageNumber: Int)

    private class FakePdfPageWriter : ScanPdfPageWriter {
        val recordedPages = mutableListOf<RecordedPage>()
        private var currentBitmap: Bitmap? = null

        override fun beginPage(widthPt: Int, heightPt: Int, pageNumber: Int): Canvas {
            recordedPages.add(RecordedPage(widthPt, heightPt, pageNumber))
            val bmp = Bitmap.createBitmap(widthPt, heightPt, Bitmap.Config.ARGB_8888)
            currentBitmap = bmp
            return Canvas(bmp)
        }

        override fun endPage() {
            currentBitmap?.recycle()
            currentBitmap = null
        }

        override fun writeToFile(outputFile: File) {
            FileOutputStream(outputFile).use { fos ->
                fos.write("%PDF-1.4\n% Recorded ${recordedPages.size} page(s)\n".toByteArray())
            }
        }

        override fun close() {
            currentBitmap?.recycle()
            currentBitmap = null
        }
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        tempDir = context.cacheDir
    }

    private fun createTempImageUri(fileName: String, width: Int, height: Int, bgColor: Int): Uri {
        val file = File(tempDir, fileName)
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(bgColor)
        val paint = Paint().apply {
            color = Color.BLACK
            textSize = 24f
        }
        canvas.drawText(fileName, 20f, height / 2f, paint)
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bmp.recycle()
        return Uri.fromFile(file)
    }

    @Test
    fun testProcessPageBitmap_cropRotationAndFilters() {
        val src = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888)
        val crop = NormalizedCropRect(0.25f, 0.25f, 0.75f, 0.75f)

        val rotatedAndCropped = ScanImageProcessor.processPageBitmap(
            source = src,
            cropRect = crop,
            rotationDegrees = 90,
            filterMode = ScanFilterMode.DOC_SCAN
        )

        Assert.assertEquals(100, rotatedAndCropped.width)
        Assert.assertEquals(200, rotatedAndCropped.height)

        val bw = ScanImageProcessor.applyColorFilter(rotatedAndCropped, ScanFilterMode.BW_HIGH_CONTRAST)
        Assert.assertEquals(100, bw.width)
        Assert.assertEquals(200, bw.height)
    }

    @Test
    fun testComputeGuideCropRect_matchesAspectRatio() {
        val rect = ScanImageProcessor.computeGuideCropRect(
            imageWidth = 1000,
            imageHeight = 2000,
            targetAspectRatio = ScanDocumentType.DRIVER_LICENSE.guideAspectRatio,
            fillFraction = 0.85f
        )
        Assert.assertTrue(rect.left >= 0f && rect.right <= 1f)
        Assert.assertTrue(rect.top >= 0f && rect.bottom <= 1f)
        Assert.assertTrue(rect.right - rect.left > 0.5f)
    }

    @Test
    fun testBuildPdf_twoSidedDriverLicenseCombinedOnSinglePage() {
        val frontUri = createTempImageUri("license_front.png", 640, 400, Color.parseColor("#E3F2FD"))
        val backUri = createTempImageUri("license_back.png", 640, 400, Color.parseColor("#FFF8E1"))
        val fakeWriter = FakePdfPageWriter()

        val pages = listOf(
            ScannedPageItem(
                sourceUri = frontUri,
                label = "Front",
                sideTag = "Front Side",
                filterMode = ScanFilterMode.AUTO_ENHANCE
            ),
            ScannedPageItem(
                sourceUri = backUri,
                label = "Back",
                sideTag = "Back Side",
                filterMode = ScanFilterMode.AUTO_ENHANCE
            )
        )

        val pdfFile = ScanPdfBuilder.buildPdfFromScannedPages(
            context = context,
            pages = pages,
            docType = ScanDocumentType.DRIVER_LICENSE,
            pageSize = ScanPageSize.A4,
            combineTwoSidedOnOnePage = true,
            outputFileName = "My_Driver_License",
            writerFactory = { fakeWriter }
        )

        Assert.assertTrue(pdfFile.exists())
        Assert.assertEquals("My_Driver_License.pdf", pdfFile.name)
        Assert.assertEquals(1, fakeWriter.recordedPages.size)
        Assert.assertEquals(ScanPageSize.A4.widthPt, fakeWriter.recordedPages[0].widthPt)
        Assert.assertEquals(ScanPageSize.A4.heightPt, fakeWriter.recordedPages[0].heightPt)
    }

    @Test
    fun testBuildPdf_idCardSeparatePagesWhenCombineDisabled() {
        val frontUri = createTempImageUri("id_front.png", 640, 400, Color.WHITE)
        val backUri = createTempImageUri("id_back.png", 640, 400, Color.WHITE)
        val fakeWriter = FakePdfPageWriter()

        val pages = listOf(
            ScannedPageItem(sourceUri = frontUri, label = "Front", sideTag = "Front Side"),
            ScannedPageItem(sourceUri = backUri, label = "Back", sideTag = "Back Side")
        )

        val pdfFile = ScanPdfBuilder.buildPdfFromScannedPages(
            context = context,
            pages = pages,
            docType = ScanDocumentType.ID_CARD,
            pageSize = ScanPageSize.A4,
            combineTwoSidedOnOnePage = false,
            outputFileName = "Work ID",
            writerFactory = { fakeWriter }
        )

        Assert.assertEquals("Work_ID.pdf", pdfFile.name)
        Assert.assertEquals(2, fakeWriter.recordedPages.size)
    }

    @Test
    fun testBuildPdf_multiPagePaperSeparatePages() {
        val page1 = createTempImageUri("paper_1.png", 600, 850, Color.WHITE)
        val page2 = createTempImageUri("paper_2.png", 600, 850, Color.WHITE)
        val fakeWriter = FakePdfPageWriter()

        val pages = listOf(
            ScannedPageItem(sourceUri = page1, label = "Page 1", filterMode = ScanFilterMode.DOC_SCAN),
            ScannedPageItem(sourceUri = page2, label = "Page 2", filterMode = ScanFilterMode.BW_HIGH_CONTRAST)
        )

        val pdfFile = ScanPdfBuilder.buildPdfFromScannedPages(
            context = context,
            pages = pages,
            docType = ScanDocumentType.PAPER,
            pageSize = ScanPageSize.LETTER,
            combineTwoSidedOnOnePage = false,
            outputFileName = "Contract Scan 2026",
            writerFactory = { fakeWriter }
        )

        Assert.assertTrue(pdfFile.exists())
        Assert.assertEquals("Contract_Scan_2026.pdf", pdfFile.name)
        Assert.assertEquals(2, fakeWriter.recordedPages.size)
        Assert.assertEquals(ScanPageSize.LETTER.widthPt, fakeWriter.recordedPages[0].widthPt)
        Assert.assertEquals(ScanPageSize.LETTER.heightPt, fakeWriter.recordedPages[0].heightPt)
    }
}

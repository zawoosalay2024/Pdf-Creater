package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.scanner.HandwritingDigitizer
import com.example.scanner.HandwritingLanguage
import com.example.scanner.HandwritingResult
import com.example.scanner.HandwritingStyle
import com.example.scanner.ScanPdfPageWriter
import com.example.scanner.TypedBlock
import com.example.scanner.TypedDocumentRenderer
import com.example.scanner.TypedFontStyle
import com.example.scanner.TypedTextSize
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
class HandwritingToTypedRobolectricTest {

    private lateinit var context: Context

    data class RecordedPage(val widthPt: Int, val heightPt: Int, val pageNumber: Int)

    private class FakeTypedPdfWriter : ScanPdfPageWriter {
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
                fos.write("%PDF-1.4\n% Typed ${recordedPages.size} page(s)\n".toByteArray())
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
    }

    @Test
    fun testParseBlocks_parsesMixedBurmeseAndEnglishStructuredContent() {
        val input = """
            # အစည်းအဝေး မှတ်တမ်း (Meeting Notes)
            ## ၁။ ဆွေးနွေးချက်များ
            - စီမံကိန်း အချိန်ဇယားကို အတည်ပြုခဲ့သည်
            - Budget review complete for Q2
            1. Prepare final typed report
            2. Share PDF with team
            ---
            This is a multi-line handwritten paragraph
            that should join cleanly into one block.
        """.trimIndent()

        val blocks = TypedDocumentRenderer.parseBlocks(input)

        Assert.assertEquals(8, blocks.size)
        Assert.assertTrue(blocks[0] is TypedBlock.Title)
        Assert.assertEquals("အစည်းအဝေး မှတ်တမ်း (Meeting Notes)", (blocks[0] as TypedBlock.Title).text)
        Assert.assertTrue(blocks[1] is TypedBlock.Heading)
        Assert.assertTrue(blocks[2] is TypedBlock.Bullet)
        Assert.assertTrue(blocks[3] is TypedBlock.Bullet)
        Assert.assertTrue(blocks[4] is TypedBlock.Numbered)
        Assert.assertEquals("1.", (blocks[4] as TypedBlock.Numbered).numberLabel)
        Assert.assertTrue(blocks[5] is TypedBlock.Numbered)
        Assert.assertTrue(blocks[6] is TypedBlock.Divider)
        Assert.assertTrue(blocks[7] is TypedBlock.Paragraph)
        Assert.assertEquals(
            "This is a multi-line handwritten paragraph that should join cleanly into one block.",
            (blocks[7] as TypedBlock.Paragraph).text
        )
    }

    @Test
    fun testRenderToTypedPdf_singleAndMultiPagePagination() {
        val fakeWriter = FakeTypedPdfWriter()
        val repeatedParagraphs = buildString {
            append("# Computer Typed Note\n\n")
            repeat(45) { idx ->
                append("## Section ${idx + 1}\n")
                append("လက်ရေးဖြင့် ရေးထားသော စာကြောင်းကို ကွန်ပျူတာစာစီပုံစံသို့ ပြောင်းလဲထားပါသည်။ Line number ${idx + 1} with enough detail to span vertically across multiple pages.\n\n")
            }
        }

        val outFile = TypedDocumentRenderer.renderToTypedPdf(
            context = context,
            formattedText = repeatedParagraphs,
            docTitle = "Meeting Note",
            fontStyle = TypedFontStyle.MODERN_SANS,
            textSize = TypedTextSize.STANDARD,
            outputFileName = "Typed_Meeting_Note",
            writerFactory = { fakeWriter }
        )

        Assert.assertTrue(outFile.exists())
        Assert.assertEquals("Typed_Meeting_Note.pdf", outFile.name)
        Assert.assertTrue("Expected multi-page pagination", fakeWriter.recordedPages.size > 1)
        Assert.assertEquals(595, fakeWriter.recordedPages[0].widthPt)
        Assert.assertEquals(842, fakeWriter.recordedPages[0].heightPt)
    }

    @Test
    fun testRenderToWordDocAndTextFile_preservesUtf8AndHtmlStructure() {
        val sampleText = """
            # မင်္ဂလာပါ Project Plan
            ## Tasks
            - Verify layout & formatting
            1. Export Word document
            Clean paragraph content.
        """.trimIndent()

        val docFile = TypedDocumentRenderer.renderToWordDoc(
            context = context,
            formattedText = sampleText,
            docTitle = "Project Plan",
            fontStyle = TypedFontStyle.CLASSIC_SERIF,
            outputFileName = "Typed_Project_Plan"
        )
        val txtFile = TypedDocumentRenderer.renderToTextFile(
            context = context,
            formattedText = sampleText,
            outputFileName = "Typed_Project_Plan"
        )

        Assert.assertTrue(docFile.exists())
        Assert.assertEquals("Typed_Project_Plan.doc", docFile.name)
        val docHtml = docFile.readText(Charsets.UTF_8)
        Assert.assertTrue(docHtml.contains("<h1>မင်္ဂလာပါ Project Plan</h1>"))
        Assert.assertTrue(docHtml.contains("<h2>Tasks</h2>"))
        Assert.assertTrue(docHtml.contains("<ul>"))
        Assert.assertTrue(docHtml.contains("<ol>"))

        Assert.assertTrue(txtFile.exists())
        Assert.assertEquals("Typed_Project_Plan.txt", txtFile.name)
        Assert.assertTrue(txtFile.readText(Charsets.UTF_8).contains("မင်္ဂလာပါ Project Plan"))
    }

    @Test
    fun testBuildHandwritingPrompt_includesStyleLanguageAndSpellingRules() {
        val smartPrompt = HandwritingDigitizer.buildHandwritingPrompt(
            style = HandwritingStyle.SMART_DOCUMENT,
            language = HandwritingLanguage.MYANMAR_ENGLISH,
            fixSpelling = true,
            pageNumber = 1,
            totalPages = 2
        )
        Assert.assertTrue(smartPrompt.contains("Burmese"))
        Assert.assertTrue(smartPrompt.contains("# Title"))
        Assert.assertTrue(smartPrompt.contains("page 1 of 2"))
        Assert.assertTrue(smartPrompt.contains("correct obvious handwritten spelling mistakes"))

        val exactPrompt = HandwritingDigitizer.buildHandwritingPrompt(
            style = HandwritingStyle.EXACT_TRANSCRIPTION,
            language = HandwritingLanguage.ENGLISH,
            fixSpelling = false,
            pageNumber = 1,
            totalPages = 1
        )
        Assert.assertTrue(exactPrompt.contains("line-by-line"))
        Assert.assertTrue(exactPrompt.contains("Preserve the exact wording"))
    }

    @Test
    fun testDigitizeHandwrittenImages_returnsClearErrorOnEmptyOrMissingKey() {
        val emptyResult = HandwritingDigitizer.digitizeHandwrittenImages(
            context = context,
            imageUris = emptyList(),
            style = HandwritingStyle.SMART_DOCUMENT,
            language = HandwritingLanguage.AUTO,
            fixSpelling = true,
            onProgress = { _, _, _ -> }
        )
        Assert.assertTrue(emptyResult is HandwritingResult.Error)

        if (!HandwritingDigitizer.isApiKeyConfigured()) {
            val missingKeyResult = HandwritingDigitizer.digitizeHandwrittenImages(
                context = context,
                imageUris = listOf(Uri.parse("file:///nonexistent.jpg")),
                style = HandwritingStyle.SMART_DOCUMENT,
                language = HandwritingLanguage.AUTO,
                fixSpelling = true,
                onProgress = { _, _, _ -> }
            )
            Assert.assertTrue(missingKeyResult is HandwritingResult.Error)
            Assert.assertTrue((missingKeyResult as HandwritingResult.Error).isMissingApiKey)
        }
    }
}

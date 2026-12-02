package com.example;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {34})
public class GeminiOcrRobolectricTest {

    private Context context;
    private File tempDir;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        tempDir = context.getCacheDir();
    }

    @Test
    public void testCreateTextFile_writesExpectedContent() throws Exception {
        File txtFile = new File(tempDir, "test_ocr_output.txt");
        String sampleText = "ACME INVOICE #10042\nTotal Due: $540.00\nDate: 2026-09-06";

        GeminiOcrEngine.createTextFile(sampleText, txtFile);

        Assert.assertTrue(txtFile.exists());
        Assert.assertTrue(txtFile.length() > 0);

        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new FileReader(txtFile))) {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append("\n");
            }
        }
        Assert.assertTrue(sb.toString().contains("ACME INVOICE #10042"));
        Assert.assertTrue(sb.toString().contains("$540.00"));
    }

    @Test
    public void testCreateWordDocFromText_writesHtmlDocument() throws Exception {
        File docFile = new File(tempDir, "test_ocr_doc.doc");
        String sampleText = "Statement of Account\nLine 1: Item description\nLine 2: Quantity 5";

        GeminiOcrEngine.createWordDocFromText(sampleText, "Scanned Document", docFile);

        Assert.assertTrue(docFile.exists());
        Assert.assertTrue(docFile.length() > 0);

        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new FileReader(docFile))) {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append("\n");
            }
        }
        String docContent = sb.toString();
        Assert.assertTrue(docContent.contains("<html"));
        Assert.assertTrue(docContent.contains("Statement of Account"));
        Assert.assertTrue(docContent.contains("Quantity 5"));
    }

    @Test
    public void testCreateSearchablePdfFromText_generatesValidPdf() throws Exception {
        File pdfFile = new File(tempDir, "test_searchable_pdf.pdf");
        String longText = "OCR EXTRACTED REPORT\n\n" +
                "Paragraph 1: Optical character recognition enables digital conversion of printed documents.\n" +
                "Paragraph 2: Gemini 3.5 Flash processes document images with high accuracy.\n" +
                "Paragraph 3: Searchable PDF documents can be selected, indexed, and copied.";

        GeminiOcrEngine.createSearchablePdfFromText(longText, "OCR Document", pdfFile);

        Assert.assertTrue(pdfFile.exists());
        Assert.assertTrue(pdfFile.length() > 100);
    }

    @Test
    public void testCreateSampleScannedImagePdf_generatesImagePdf() throws Exception {
        File samplePdf = GeminiOcrEngine.createSampleScannedImagePdf(context, "Sample_Invoice_Test.pdf");

        Assert.assertTrue(samplePdf.exists());
        Assert.assertTrue(samplePdf.length() > 500);
    }

    @Test
    public void testOcrResult_stateFields() {
        GeminiOcrEngine.OcrResult result = new GeminiOcrEngine.OcrResult();
        result.fullExtractedText = "Hello world from Gemini OCR test";
        result.pagesProcessed = 2;
        result.usedGeminiApi = true;
        result.totalWords = 6;
        result.totalCharacters = 32;

        Assert.assertEquals(6, result.totalWords);
        Assert.assertEquals(32, result.totalCharacters);
        Assert.assertEquals(2, result.pagesProcessed);
        Assert.assertTrue(result.usedGeminiApi);
        Assert.assertNull(result.errorMessage);
    }
}

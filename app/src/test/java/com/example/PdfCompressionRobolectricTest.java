package com.example;

import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.File;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {34})
public class PdfCompressionRobolectricTest {

    @Test
    public void testFormatFileSize() {
        Assert.assertEquals("0 B", PdfEngine.formatFileSize(0));
        Assert.assertEquals("500.0 B", PdfEngine.formatFileSize(500));
        Assert.assertEquals("1.0 KB", PdfEngine.formatFileSize(1024));
        Assert.assertEquals("2.5 MB", PdfEngine.formatFileSize((long) (2.5 * 1024 * 1024)));
    }

    @Test
    public void testCompressionResultCalculation() {
        File dummyFile = new File("/tmp/compressed.pdf");
        long originalBytes = 1_000_000;
        long compressedBytes = 350_000;

        PdfEngine.CompressionResult result = new PdfEngine.CompressionResult(
                dummyFile,
                originalBytes,
                compressedBytes,
                5
        );

        Assert.assertEquals(65, result.reductionPercent);
        Assert.assertEquals(5, result.pageCount);
        Assert.assertEquals("2.9x", result.compressionRatioText);
    }

    @Test
    public void testCompressionResultNoOriginalSize() {
        File dummyFile = new File("/tmp/compressed.pdf");
        PdfEngine.CompressionResult result = new PdfEngine.CompressionResult(
                dummyFile,
                0,
                200_000,
                2
        );

        Assert.assertEquals(0, result.reductionPercent);
        Assert.assertEquals(2, result.pageCount);
        Assert.assertEquals("1.0x", result.compressionRatioText);
    }
}

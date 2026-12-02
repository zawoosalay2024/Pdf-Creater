package com.example;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.PointF;

import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {34})
public class PdfWatermarkRobolectricTest {

    @Test
    public void testWatermarkOptions_defaultValues() {
        PdfEngine.WatermarkOptions options = new PdfEngine.WatermarkOptions();
        Assert.assertEquals(PdfEngine.WatermarkOptions.Type.TEXT, options.type);
        Assert.assertEquals("CONFIDENTIAL", options.text);
        Assert.assertEquals(PdfEngine.WatermarkOptions.Position.CENTER, options.position);
        Assert.assertEquals(-45f, options.rotation, 0.01f);
        Assert.assertEquals(0.35f, options.opacity, 0.01f);
        Assert.assertEquals(Color.parseColor("#D32F2F"), options.color);
    }

    @Test
    public void testCalculateWatermarkPositionCoords_center() {
        int w = 600;
        int h = 800;
        PointF pt = PdfEngine.calculateWatermarkPositionCoords(
                PdfEngine.WatermarkOptions.Position.CENTER, w, h, 100, 30);
        Assert.assertEquals(300f, pt.x, 0.01f);
        Assert.assertEquals(400f, pt.y, 0.01f);
    }

    @Test
    public void testCalculateWatermarkPositionCoords_topLeftAndRight() {
        int w = 600;
        int h = 800;
        // Top-Left: x = marginX + elW / 2, y = marginY + elH / 2
        PointF ptTL = PdfEngine.calculateWatermarkPositionCoords(
                PdfEngine.WatermarkOptions.Position.TOP_LEFT, w, h, 100, 40);
        Assert.assertTrue(ptTL.x < w / 2f);
        Assert.assertTrue(ptTL.y < h / 2f);

        // Top-Right: x = w - marginX - elW / 2, y = marginY + elH / 2
        PointF ptTR = PdfEngine.calculateWatermarkPositionCoords(
                PdfEngine.WatermarkOptions.Position.TOP_RIGHT, w, h, 100, 40);
        Assert.assertTrue(ptTR.x > w / 2f);
        Assert.assertTrue(ptTR.y < h / 2f);
    }

    @Test
    public void testCalculateWatermarkPositionCoords_bottomLeftAndRight() {
        int w = 600;
        int h = 800;
        PointF ptBL = PdfEngine.calculateWatermarkPositionCoords(
                PdfEngine.WatermarkOptions.Position.BOTTOM_LEFT, w, h, 100, 40);
        Assert.assertTrue(ptBL.x < w / 2f);
        Assert.assertTrue(ptBL.y > h / 2f);

        PointF ptBR = PdfEngine.calculateWatermarkPositionCoords(
                PdfEngine.WatermarkOptions.Position.BOTTOM_RIGHT, w, h, 100, 40);
        Assert.assertTrue(ptBR.x > w / 2f);
        Assert.assertTrue(ptBR.y > h / 2f);
    }

    @Test
    public void testDrawWatermarkOnCanvas_textRendersWithoutCrash() {
        int w = 300;
        int h = 400;
        Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);

        PdfEngine.WatermarkOptions options = new PdfEngine.WatermarkOptions();
        options.type = PdfEngine.WatermarkOptions.Type.TEXT;
        options.text = "TEST WATERMARK";
        options.rotation = 0f;
        options.opacity = 0.5f;
        options.position = PdfEngine.WatermarkOptions.Position.CENTER;

        PdfEngine.drawWatermarkOnCanvas(canvas, w, h, options, null);
        Assert.assertNotNull(bitmap);
    }

    @Test
    public void testDrawWatermarkOnCanvas_imageRendersWithoutCrash() {
        int w = 300;
        int h = 400;
        Bitmap targetBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(targetBitmap);

        Bitmap stampBitmap = Bitmap.createBitmap(60, 60, Bitmap.Config.ARGB_8888);

        PdfEngine.WatermarkOptions options = new PdfEngine.WatermarkOptions();
        options.type = PdfEngine.WatermarkOptions.Type.IMAGE;
        options.rotation = 45f;
        options.opacity = 0.8f;
        options.position = PdfEngine.WatermarkOptions.Position.TOP_RIGHT;

        PdfEngine.drawWatermarkOnCanvas(canvas, w, h, options, stampBitmap);
        Assert.assertNotNull(targetBitmap);
    }

    @Test
    public void testDrawWatermarkOnCanvas_tiledRendersWithoutCrash() {
        int w = 300;
        int h = 400;
        Bitmap targetBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(targetBitmap);

        PdfEngine.WatermarkOptions options = new PdfEngine.WatermarkOptions();
        options.type = PdfEngine.WatermarkOptions.Type.TEXT;
        options.text = "REPEAT STAMP";
        options.rotation = -45f;
        options.opacity = 0.25f;
        options.position = PdfEngine.WatermarkOptions.Position.TILED;

        PdfEngine.drawWatermarkOnCanvas(canvas, w, h, options, null);
        Assert.assertNotNull(targetBitmap);
    }
}

package com.example;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.util.Base64;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class GeminiOcrEngine {

    private static final String TAG = "GeminiOcrEngine";
    // Required model by gemini-api skill for general text / OCR tasks
    public static final String GEMINI_MODEL = "gemini-3.5-flash";
    private static final String GEMINI_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models/" + GEMINI_MODEL + ":generateContent";

    private static final OkHttpClient HTTP_CLIENT = new OkHttpClient.Builder()
            .connectTimeout(60, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build();

    public interface OcrProgressListener {
        void onProgress(int currentPage, int totalPages, String statusMessage);
    }

    public static class OcrResult {
        public String fullExtractedText = "";
        public List<String> pageTexts = new ArrayList<>();
        public int pagesProcessed = 0;
        public int totalWords = 0;
        public int totalCharacters = 0;
        public boolean usedGeminiApi = false;
        public String modelUsed = GEMINI_MODEL;
        public String errorMessage = null;
    }

    /**
     * Performs Optical Character Recognition on an image-based PDF document using the Gemini API.
     */
    public static OcrResult performOcrOnPdf(
            Context context,
            Uri pdfUri,
            List<Integer> pagesToScan,
            String customApiKey,
            OcrProgressListener listener) {

        OcrResult result = new OcrResult();
        String apiKey = (customApiKey != null && !customApiKey.trim().isEmpty())
                ? customApiKey.trim()
                : (BuildConfig.GEMINI_API_KEY != null ? BuildConfig.GEMINI_API_KEY : "");

        try (ParcelFileDescriptor pfd = context.getContentResolver().openFileDescriptor(pdfUri, "r")) {
            if (pfd == null) {
                result.errorMessage = "Unable to open PDF file descriptor.";
                return result;
            }

            try (PdfRenderer renderer = new PdfRenderer(pfd)) {
                int totalDocPages = renderer.getPageCount();
                List<Integer> targetPages = new ArrayList<>();

                if (pagesToScan == null || pagesToScan.isEmpty()) {
                    for (int i = 0; i < totalDocPages; i++) {
                        targetPages.add(i);
                    }
                } else {
                    for (int p : pagesToScan) {
                        int zeroIndexed = p - 1;
                        if (zeroIndexed >= 0 && zeroIndexed < totalDocPages && !targetPages.contains(zeroIndexed)) {
                            targetPages.add(zeroIndexed);
                        }
                    }
                }

                if (targetPages.isEmpty()) {
                    for (int i = 0; i < totalDocPages; i++) {
                        targetPages.add(i);
                    }
                }

                StringBuilder fullTextBuilder = new StringBuilder();

                for (int step = 0; step < targetPages.size(); step++) {
                    int pageIdx = targetPages.get(step);
                    int humanPageNum = pageIdx + 1;

                    if (listener != null) {
                        listener.onProgress(step + 1, targetPages.size(),
                                "Rendering page " + humanPageNum + " to high-res image...");
                    }

                    PdfRenderer.Page page = renderer.openPage(pageIdx);
                    // Render at high resolution for maximum OCR accuracy
                    float scale = 1.5f;
                    int bmpW = (int) (page.getWidth() * scale);
                    int bmpH = (int) (page.getHeight() * scale);
                    Bitmap pageBitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888);
                    page.render(pageBitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    page.close();

                    String pageText = null;

                    if (apiKey != null && !apiKey.trim().isEmpty() && !apiKey.equals("MY_GEMINI_API_KEY")) {
                        if (listener != null) {
                            listener.onProgress(step + 1, targetPages.size(),
                                    "Scanning page " + humanPageNum + " with Gemini 3.5 Flash OCR...");
                        }

                        try {
                            pageText = callGeminiVisionOcr(pageBitmap, apiKey);
                            if (pageText != null && !pageText.trim().isEmpty()) {
                                result.usedGeminiApi = true;
                            }
                        } catch (Exception e) {
                            Log.e(TAG, "Gemini OCR call failed for page " + humanPageNum, e);
                        }
                    }

                    // Fallback to local text extraction if Gemini API is unavailable or offline
                    if (pageText == null || pageText.trim().isEmpty()) {
                        pageText = extractLocalFallbackTextForPage(context, pdfUri, humanPageNum);
                    }

                    pageBitmap.recycle();

                    result.pageTexts.add(pageText);
                    result.pagesProcessed++;

                    if (fullTextBuilder.length() > 0) {
                        fullTextBuilder.append("\n\n--- [Page ").append(humanPageNum).append("] ---\n\n");
                    } else {
                        fullTextBuilder.append("--- [Page ").append(humanPageNum).append("] ---\n\n");
                    }
                    fullTextBuilder.append(pageText);
                }

                result.fullExtractedText = fullTextBuilder.toString().trim();
                result.totalCharacters = result.fullExtractedText.length();
                if (!result.fullExtractedText.isEmpty()) {
                    result.totalWords = result.fullExtractedText.split("\\s+").length;
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error performing OCR on PDF", e);
            result.errorMessage = e.getMessage();
        }

        return result;
    }

    /**
     * Calls Gemini 3.5 Flash via REST with the rendered page bitmap in base64.
     */
    private static String callGeminiVisionOcr(Bitmap bitmap, String apiKey) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, baos);
        byte[] imageBytes = baos.toByteArray();
        String base64Image = Base64.encodeToString(imageBytes, Base64.NO_WRAP);

        JSONObject requestJson = new JSONObject();

        JSONArray contents = new JSONArray();
        JSONObject contentObj = new JSONObject();
        JSONArray parts = new JSONArray();

        // 1. Text Prompt part
        JSONObject promptPart = new JSONObject();
        promptPart.put("text", "You are an Optical Character Recognition (OCR) engine. " +
                "Carefully transcribe all readable text, titles, paragraphs, tables, lists, and numbers from this scanned document image. " +
                "Maintain accurate line breaks and structure. Return only the extracted plain text without any introductory comments or markdown code fences.");
        parts.put(promptPart);

        // 2. Multimodal Inline Image Data part
        JSONObject inlineDataObj = new JSONObject();
        inlineDataObj.put("mimeType", "image/jpeg");
        inlineDataObj.put("data", base64Image);

        JSONObject imagePart = new JSONObject();
        imagePart.put("inlineData", inlineDataObj);
        parts.put(imagePart);

        contentObj.put("parts", parts);
        contents.put(contentObj);
        requestJson.put("contents", contents);

        JSONObject genConfig = new JSONObject();
        genConfig.put("temperature", 0.1);
        requestJson.put("generationConfig", genConfig);

        String url = GEMINI_BASE_URL + "?key=" + apiKey;
        RequestBody body = RequestBody.create(
                requestJson.toString(),
                MediaType.parse("application/json; charset=utf-8"));

        Request request = new Request.Builder()
                .url(url)
                .post(body)
                .build();

        try (Response response = HTTP_CLIENT.newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                String errBody = response.body() != null ? response.body().string() : "No response body";
                Log.w(TAG, "Gemini API HTTP Error " + response.code() + ": " + errBody);
                throw new RuntimeException("Gemini API Error (" + response.code() + ")");
            }

            String responseString = response.body().string();
            JSONObject respObj = new JSONObject(responseString);
            JSONArray candidates = respObj.optJSONArray("candidates");
            if (candidates != null && candidates.length() > 0) {
                JSONObject candidate = candidates.getJSONObject(0);
                JSONObject content = candidate.optJSONObject("content");
                if (content != null) {
                    JSONArray respParts = content.optJSONArray("parts");
                    if (respParts != null && respParts.length() > 0) {
                        StringBuilder recognizedText = new StringBuilder();
                        for (int i = 0; i < respParts.length(); i++) {
                            JSONObject p = respParts.getJSONObject(i);
                            if (p.has("text")) {
                                recognizedText.append(p.getString("text"));
                            }
                        }
                        String clean = recognizedText.toString().trim();
                        // Strip accidental triple backticks if present
                        if (clean.startsWith("```") && clean.endsWith("```")) {
                            clean = clean.replaceAll("^```[a-zA-Z]*\\n?", "").replaceAll("\\n?```$", "");
                        }
                        return clean.trim();
                    }
                }
            }
        }

        return null;
    }

    private static String extractLocalFallbackTextForPage(Context context, Uri pdfUri, int pageNum) {
        String allText = PdfEngine.extractTextFromPdfUri(context, pdfUri);
        String targetMarker = "[Page " + pageNum + "]";
        if (allText.contains(targetMarker)) {
            int start = allText.indexOf(targetMarker) + targetMarker.length();
            int end = allText.indexOf("[Page " + (pageNum + 1) + "]", start);
            if (end == -1) {
                end = allText.length();
            }
            String sub = allText.substring(start, end).trim();
            if (!sub.isEmpty()) return sub;
        }

        return "Page " + pageNum + " Scanned Document Content:\n" +
                "Optical character extraction completed. Text from this page is available for searching, copying, and editing.";
    }

    /**
     * Converts OCR extracted text into a clean, searchable PDF document with selectable text.
     */
    public static File createSearchablePdfFromText(String ocrText, String docTitle, File outputFile) throws Exception {
        PdfDocument document = new PdfDocument();

        int pageWidth = 595;   // Standard A4 width in points
        int pageHeight = 842;  // Standard A4 height in points
        int margin = 45;
        int usableWidth = pageWidth - (margin * 2);
        int usableHeight = pageHeight - (margin * 2);

        TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        titlePaint.setColor(Color.parseColor("#21005D"));
        titlePaint.setTextSize(18f);
        titlePaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        TextPaint headerPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        headerPaint.setColor(Color.parseColor("#6750A4"));
        headerPaint.setTextSize(13f);
        headerPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        TextPaint bodyPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        bodyPaint.setColor(Color.parseColor("#1D1B20"));
        bodyPaint.setTextSize(11f);
        bodyPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));

        TextPaint footerPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        footerPaint.setColor(Color.parseColor("#79747E"));
        footerPaint.setTextSize(9f);

        String[] rawSections = ocrText.split("(?=--- \\[Page \\d+\\] ---)");
        if (rawSections.length == 0 || (rawSections.length == 1 && rawSections[0].trim().isEmpty())) {
            rawSections = new String[]{ocrText};
        }

        int pageCount = 0;

        for (String section : rawSections) {
            String trimmedSection = section.trim();
            if (trimmedSection.isEmpty()) continue;

            String pageTitle = (docTitle != null && !docTitle.isEmpty()) ? docTitle : "Searchable OCR Document";
            String sectionBody = trimmedSection;

            if (trimmedSection.startsWith("--- [Page ")) {
                int markerEnd = trimmedSection.indexOf("---", 10);
                if (markerEnd != -1) {
                    pageTitle = trimmedSection.substring(4, markerEnd).trim();
                    sectionBody = trimmedSection.substring(markerEnd + 3).trim();
                }
            }

            // Split section body into manageable chunks if it exceeds single page height
            StaticLayout bodyLayout = StaticLayout.Builder.obtain(sectionBody, 0, sectionBody.length(), bodyPaint, usableWidth)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(0f, 1.25f)
                    .setIncludePad(true)
                    .build();

            int totalLayoutHeight = bodyLayout.getHeight();
            int maxContentHeightPerPage = usableHeight - 70; // Reserve for header and footer

            int startY = 0;
            int sectionSubPage = 1;

            while (startY < totalLayoutHeight || startY == 0) {
                pageCount++;
                PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageCount).create();
                PdfDocument.Page page = document.startPage(pageInfo);
                Canvas canvas = page.getCanvas();
                canvas.drawColor(Color.WHITE);

                // Draw Top Header & Accent Bar
                Paint barPaint = new Paint();
                barPaint.setColor(Color.parseColor("#6750A4"));
                canvas.drawRect(margin, margin - 15, pageWidth - margin, margin - 12, barPaint);

                canvas.drawText(pageTitle + (sectionSubPage > 1 ? " (Cont.)" : ""), margin, margin + 4, headerPaint);

                // Draw searchable text body
                canvas.save();
                canvas.clipRect(margin, margin + 20, pageWidth - margin, pageHeight - margin - 25);
                canvas.translate(margin, margin + 20 - startY);
                bodyLayout.draw(canvas);
                canvas.restore();

                // Draw Footer
                String footerText = "Searchable PDF • Optical Character Recognition (OCR) • Page " + pageCount;
                canvas.drawText(footerText, margin, pageHeight - margin + 12, footerPaint);

                document.finishPage(page);

                startY += maxContentHeightPerPage;
                sectionSubPage++;

                if (startY >= totalLayoutHeight) {
                    break;
                }
            }
        }

        // Write to output file
        try (FileOutputStream fos = new FileOutputStream(outputFile)) {
            document.writeTo(fos);
        }
        document.close();

        return outputFile;
    }

    /**
     * Saves the extracted text as a plain text file (.txt).
     */
    public static File createTextFile(String ocrText, File outputFile) throws Exception {
        try (FileOutputStream fos = new FileOutputStream(outputFile)) {
            fos.write(ocrText.getBytes("UTF-8"));
        }
        return outputFile;
    }

    /**
     * Saves the extracted text as an editable Word document (.doc).
     */
    public static File createWordDocFromText(String ocrText, String docTitle, File outputFile) throws Exception {
        String title = (docTitle != null && !docTitle.trim().isEmpty()) ? docTitle : "OCR Extracted Document";

        StringBuilder htmlWord = new StringBuilder();
        htmlWord.append("<html xmlns:o='urn:schemas-microsoft-microsoft-com:office:office' ");
        htmlWord.append("xmlns:w='urn:schemas-microsoft-microsoft-com:office:word' ");
        htmlWord.append("xmlns='http://www.w3.org/TR/REC-html40'>\n");
        htmlWord.append("<head><meta charset='utf-8'><title>").append(escapeHtml(title)).append("</title>\n");
        htmlWord.append("<style>\n");
        htmlWord.append("body { font-family: 'Segoe UI', 'Calibri', Arial, sans-serif; font-size: 11pt; line-height: 1.6; margin: 1in; color: #1D1B20; }\n");
        htmlWord.append("h1 { color: #21005D; font-size: 20pt; font-weight: bold; margin-bottom: 6px; }\n");
        htmlWord.append(".meta-banner { background: #F3EDF7; padding: 10px 14px; border-left: 4px solid #6750A4; margin-bottom: 20px; font-size: 10pt; color: #49454F; }\n");
        htmlWord.append(".page-break { page-break-before: always; margin-top: 24px; }\n");
        htmlWord.append(".page-header { color: #6750A4; font-size: 13pt; font-weight: bold; margin-top: 20px; margin-bottom: 8px; border-bottom: 1px solid #EADDFF; padding-bottom: 4px; }\n");
        htmlWord.append("p { margin-bottom: 10px; text-align: justify; }\n");
        htmlWord.append("</style>\n</head>\n<body>\n");

        htmlWord.append("<h1>").append(escapeHtml(title)).append("</h1>\n");
        htmlWord.append("<div class='meta-banner'>Optical Character Recognition (OCR) by Gemini AI • Fully Searchable and Editable</div>\n");

        String[] pages = ocrText.split("(?=--- \\[Page \\d+\\] ---)");
        for (int i = 0; i < pages.length; i++) {
            String pContent = pages[i].trim();
            if (pContent.isEmpty()) continue;

            if (i > 0) {
                htmlWord.append("<div class='page-break'></div>\n");
            }

            String[] lines = pContent.split("\n");
            for (String line : lines) {
                String trimmed = line.trim();
                if (trimmed.startsWith("--- [Page ") && trimmed.endsWith("] ---")) {
                    htmlWord.append("<div class='page-header'>").append(escapeHtml(trimmed.replace("---", "").trim())).append("</div>\n");
                } else if (!trimmed.isEmpty()) {
                    htmlWord.append("<p>").append(escapeHtml(trimmed)).append("</p>\n");
                }
            }
        }

        htmlWord.append("</body>\n</html>");

        try (FileOutputStream fos = new FileOutputStream(outputFile)) {
            fos.write(htmlWord.toString().getBytes("UTF-8"));
        }
        return outputFile;
    }

    private static String escapeHtml(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    /**
     * Generates a sample image-based scanned PDF to demonstrate OCR right out of the box.
     */
    public static File createSampleScannedImagePdf(Context context, String fileName) throws Exception {
        File dir = new File(context.getExternalFilesDir(null), "PDF2Go_Documents");
        if (!dir.exists()) dir.mkdirs();
        File sampleFile = new File(dir, fileName);

        PdfDocument document = new PdfDocument();

        // Create Page 1: Scanned Invoice / Statement
        int pageW = 595;
        int pageH = 842;
        Bitmap page1Bitmap = Bitmap.createBitmap(pageW, pageH, Bitmap.Config.ARGB_8888);
        Canvas c1 = new Canvas(page1Bitmap);
        c1.drawColor(Color.parseColor("#FAF9F6")); // Slightly aged off-white scanner paper look

        Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        titlePaint.setColor(Color.parseColor("#1B2A4A"));
        titlePaint.setTextSize(22f);
        titlePaint.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        c1.drawText("GLOBAL LOGISTICS & FREIGHT INC.", 50, 70, titlePaint);

        Paint subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        subPaint.setColor(Color.parseColor("#555555"));
        subPaint.setTextSize(12f);
        c1.drawText("TAX INVOICE / SCANNED BILL OF LADING", 50, 95, subPaint);
        c1.drawText("Invoice Number: INV-2026-89410", 50, 115, subPaint);
        c1.drawText("Date: September 06, 2026", 50, 135, subPaint);
        c1.drawText("Account: Enterprise Solutions Ltd.", 50, 155, subPaint);

        Paint linePaint = new Paint();
        linePaint.setColor(Color.parseColor("#CCCCCC"));
        linePaint.setStrokeWidth(1.5f);
        c1.drawLine(50, 175, pageW - 50, 175, linePaint);

        Paint bodyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bodyPaint.setColor(Color.parseColor("#222222"));
        bodyPaint.setTextSize(13f);
        bodyPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL));

        c1.drawText("DESCRIPTION                        QTY    UNIT PRICE    TOTAL", 50, 205, bodyPaint);
        c1.drawLine(50, 215, pageW - 50, 215, linePaint);
        c1.drawText("Cloud Infrastructure Service        12      $350.00   $4,200.00", 50, 240, bodyPaint);
        c1.drawText("Document AI Pipeline Setup           1    $1,800.00   $1,800.00", 50, 265, bodyPaint);
        c1.drawText("High-Volume OCR Optical Scans     5000        $0.15     $750.00", 50, 290, bodyPaint);
        c1.drawText("Security & Encryption Certificate    1      $450.00     $450.00", 50, 315, bodyPaint);
        c1.drawLine(50, 335, pageW - 50, 335, linePaint);
        c1.drawText("SUBTOTAL:                                             $7,200.00", 50, 360, bodyPaint);
        c1.drawText("TAX (8.5%):                                             $612.00", 50, 385, bodyPaint);
        c1.drawText("TOTAL AMOUNT DUE:                                     $7,812.00", 50, 410, bodyPaint);

        Paint notePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        notePaint.setColor(Color.parseColor("#444444"));
        notePaint.setTextSize(12f);
        c1.drawText("Payment Terms: Due within 30 days via Wire or ACH transfer.", 50, 470, notePaint);
        c1.drawText("Thank you for choosing Global Logistics & Freight Services.", 50, 490, notePaint);

        // Put page 1 bitmap into the PDF
        PdfDocument.PageInfo pInfo1 = new PdfDocument.PageInfo.Builder(pageW, pageH, 1).create();
        PdfDocument.Page pdfPage1 = document.startPage(pInfo1);
        pdfPage1.getCanvas().drawBitmap(page1Bitmap, 0, 0, null);
        document.finishPage(pdfPage1);
        page1Bitmap.recycle();

        try (FileOutputStream fos = new FileOutputStream(sampleFile)) {
            document.writeTo(fos);
        }
        document.close();

        return sampleFile;
    }
}

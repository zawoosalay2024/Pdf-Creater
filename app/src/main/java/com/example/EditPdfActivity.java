package com.example;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import com.example.db.RecentFileRepository;
import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

public class EditPdfActivity extends AppCompatActivity {

    private Toolbar editToolbar;
    private ImageButton btnPrevPage, btnNextPage;
    private TextView txtPageIndicator;
    private MaterialButton btnSaveEditedPdf;

    private ImageView imgPdfPageBackground;
    private DrawingCanvasView drawingCanvas;

    private View colorRed, colorBlue, colorGreen, colorYellow, colorBlack, colorWhite;
    private ImageButton btnPenTool, btnEraserTool;
    private SeekBar seekBrushSize;
    private MaterialButton btnClearPage;

    private Uri pdfUri;
    private ParcelFileDescriptor pfd;
    private PdfRenderer pdfRenderer;
    private int currentPageIndex = 0;
    private int totalPagesCount = 1;

    private Map<Integer, Bitmap> pageAnnotationsMap = new HashMap<>();

    private ActivityResultLauncher<Intent> pickerLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_edit_pdf);

        initViews();
        setupColorPalette();
        setupPicker();

        // Prompt user to select PDF or create sample PDF
        openPdfFilePicker();
    }

    private void initViews() {
        editToolbar = findViewById(R.id.editToolbar);
        setSupportActionBar(editToolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle("Edit & Draw on PDF");
        }
        editToolbar.setNavigationOnClickListener(v -> finish());

        btnPrevPage = findViewById(R.id.btnPrevPage);
        btnNextPage = findViewById(R.id.btnNextPage);
        txtPageIndicator = findViewById(R.id.txtPageIndicator);
        btnSaveEditedPdf = findViewById(R.id.btnSaveEditedPdf);

        imgPdfPageBackground = findViewById(R.id.imgPdfPageBackground);
        drawingCanvas = findViewById(R.id.drawingCanvas);

        colorRed = findViewById(R.id.colorRed);
        colorBlue = findViewById(R.id.colorBlue);
        colorGreen = findViewById(R.id.colorGreen);
        colorYellow = findViewById(R.id.colorYellow);
        colorBlack = findViewById(R.id.colorBlack);
        colorWhite = findViewById(R.id.colorWhite);

        btnPenTool = findViewById(R.id.btnPenTool);
        btnEraserTool = findViewById(R.id.btnEraserTool);
        seekBrushSize = findViewById(R.id.seekBrushSize);
        btnClearPage = findViewById(R.id.btnClearPage);

        btnPrevPage.setOnClickListener(v -> navigatePage(-1));
        btnNextPage.setOnClickListener(v -> navigatePage(1));
        btnSaveEditedPdf.setOnClickListener(v -> saveEditedDocument());

        btnPenTool.setOnClickListener(v -> drawingCanvas.setEraserMode(false));
        btnEraserTool.setOnClickListener(v -> drawingCanvas.setEraserMode(true));
        btnClearPage.setOnClickListener(v -> drawingCanvas.clearCanvas());

        seekBrushSize.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                drawingCanvas.setStrokeWidth(Math.max(progress, 4));
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
    }

    private void setupColorPalette() {
        colorRed.setOnClickListener(v -> drawingCanvas.setColor(Color.RED));
        colorBlue.setOnClickListener(v -> drawingCanvas.setColor(Color.parseColor("#1976D2")));
        colorGreen.setOnClickListener(v -> drawingCanvas.setColor(Color.parseColor("#388E3C")));
        colorYellow.setOnClickListener(v -> drawingCanvas.setColor(Color.parseColor("#FBC02D")));
        colorBlack.setOnClickListener(v -> drawingCanvas.setColor(Color.BLACK));
        colorWhite.setOnClickListener(v -> drawingCanvas.setColor(Color.WHITE));
    }

    private void setupPicker() {
        pickerLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        pdfUri = result.getData().getData();
                        loadPdfDocument();
                    } else {
                        // Use sample PDF if user cancels file picker
                        useSamplePdf();
                    }
                });
    }

    private void openPdfFilePicker() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("application/pdf");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        pickerLauncher.launch(Intent.createChooser(intent, "Select PDF to Edit"));
    }

    private void useSamplePdf() {
        try {
            File sample = PdfEngine.createSamplePdf(this, "Edit_Sample.pdf");
            pdfUri = Uri.fromFile(sample);
            loadPdfDocument();
        } catch (Exception e) {
            Toast.makeText(this, "Failed to load document", Toast.LENGTH_SHORT).show();
        }
    }

    private void loadPdfDocument() {
        try {
            if (pfd != null) pfd.close();
            if (pdfRenderer != null) pdfRenderer.close();

            pfd = getContentResolver().openFileDescriptor(pdfUri, "r");
            if (pfd != null) {
                pdfRenderer = new PdfRenderer(pfd);
                totalPagesCount = pdfRenderer.getPageCount();
                currentPageIndex = 0;
                renderCurrentPage();
            }
        } catch (Exception e) {
            Toast.makeText(this, "Error loading PDF: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void renderCurrentPage() {
        if (pdfRenderer == null || currentPageIndex < 0 || currentPageIndex >= totalPagesCount) return;

        // Save current annotations overlay
        Bitmap overlay = drawingCanvas.getBitmapOverlay();
        if (overlay != null) {
            pageAnnotationsMap.put(currentPageIndex, Bitmap.createBitmap(overlay));
        }

        txtPageIndicator.setText("Page " + (currentPageIndex + 1) + " / " + totalPagesCount);

        PdfRenderer.Page page = pdfRenderer.openPage(currentPageIndex);
        Bitmap bitmap = Bitmap.createBitmap(page.getWidth() * 2, page.getHeight() * 2, Bitmap.Config.ARGB_8888);
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
        page.close();

        imgPdfPageBackground.setImageBitmap(bitmap);

        // Load existing annotations if present
        if (pageAnnotationsMap.containsKey(currentPageIndex)) {
            drawingCanvas.setBitmapOverlay(pageAnnotationsMap.get(currentPageIndex));
        } else {
            drawingCanvas.clearCanvas();
        }
    }

    private void navigatePage(int direction) {
        int nextIndex = currentPageIndex + direction;
        if (nextIndex >= 0 && nextIndex < totalPagesCount) {
            currentPageIndex = nextIndex;
            renderCurrentPage();
        }
    }

    private void saveEditedDocument() {
        // Save active drawing
        Bitmap overlay = drawingCanvas.getBitmapOverlay();
        if (overlay != null) {
            pageAnnotationsMap.put(currentPageIndex, Bitmap.createBitmap(overlay));
        }

        try {
            File outDir = new File(getExternalFilesDir(null), "PDF2Go_Documents");
            if (!outDir.exists()) outDir.mkdirs();

            File outFile = new File(outDir, "Edited_PDF_" + System.currentTimeMillis() + ".pdf");
            PdfEngine.saveAnnotatedPdf(this, pdfUri, pageAnnotationsMap, outFile);

            new RecentFileRepository(this).addRecentFile(outFile, "Edit & Annotate", null);

            Toast.makeText(this, "Saved Annotated PDF: " + outFile.getName(), Toast.LENGTH_SHORT).show();

            Intent intent = new Intent(this, PdfViewerActivity.class);
            intent.putExtra("FILE_PATH", outFile.getAbsolutePath());
            startActivity(intent);
            finish();

        } catch (Exception e) {
            Toast.makeText(this, "Error saving document: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try {
            if (pdfRenderer != null) pdfRenderer.close();
            if (pfd != null) pfd.close();
        } catch (Exception ignored) {}
    }
}

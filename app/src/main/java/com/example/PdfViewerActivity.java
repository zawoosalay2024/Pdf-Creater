package com.example;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.FileProvider;

import java.io.File;

public class PdfViewerActivity extends AppCompatActivity {

    private Toolbar viewerToolbar;
    private ImageButton btnShareFromViewer;
    private ImageButton btnViewerPrev, btnViewerNext;
    private TextView txtViewerPageNumber;
    private ImageView imgPdfPage;

    private File pdfFile;
    private ParcelFileDescriptor pfd;
    private PdfRenderer pdfRenderer;
    private int currentPageIndex = 0;
    private int totalPages = 1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_pdf_viewer);

        String filePath = getIntent().getStringExtra("FILE_PATH");
        if (filePath != null) {
            pdfFile = new File(filePath);
        }

        initViews();
        loadPdf();
    }

    private void initViews() {
        viewerToolbar = findViewById(R.id.viewerToolbar);
        setSupportActionBar(viewerToolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle(pdfFile != null ? pdfFile.getName() : "PDF Reader");
        }
        viewerToolbar.setNavigationOnClickListener(v -> finish());

        btnShareFromViewer = findViewById(R.id.btnShareFromViewer);
        btnViewerPrev = findViewById(R.id.btnViewerPrev);
        btnViewerNext = findViewById(R.id.btnViewerNext);
        txtViewerPageNumber = findViewById(R.id.txtViewerPageNumber);
        imgPdfPage = findViewById(R.id.imgPdfPage);

        btnViewerPrev.setOnClickListener(v -> navigatePage(-1));
        btnViewerNext.setOnClickListener(v -> navigatePage(1));

        btnShareFromViewer.setOnClickListener(v -> shareFile());
    }

    private void loadPdf() {
        if (pdfFile == null || !pdfFile.exists()) {
            Toast.makeText(this, "File not found", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        try {
            pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY);
            pdfRenderer = new PdfRenderer(pfd);
            totalPages = pdfRenderer.getPageCount();
            currentPageIndex = 0;
            renderPage();
        } catch (Exception e) {
            Toast.makeText(this, "Error opening PDF: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void renderPage() {
        if (pdfRenderer == null || currentPageIndex < 0 || currentPageIndex >= totalPages) return;

        txtViewerPageNumber.setText("Page " + (currentPageIndex + 1) + " of " + totalPages);

        PdfRenderer.Page page = pdfRenderer.openPage(currentPageIndex);
        Bitmap bitmap = Bitmap.createBitmap(page.getWidth() * 2, page.getHeight() * 2, Bitmap.Config.ARGB_8888);
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
        page.close();

        imgPdfPage.setImageBitmap(bitmap);
    }

    private void navigatePage(int direction) {
        int target = currentPageIndex + direction;
        if (target >= 0 && target < totalPages) {
            currentPageIndex = target;
            renderPage();
        }
    }

    private void shareFile() {
        if (pdfFile == null || !pdfFile.exists()) return;
        try {
            Uri fileUri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", pdfFile);
            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType(pdfFile.getName().endsWith(".png") ? "image/png" : "application/pdf");
            shareIntent.putExtra(Intent.EXTRA_STREAM, fileUri);
            shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(shareIntent, "Share PDF Document"));
        } catch (Exception e) {
            Toast.makeText(this, "Unable to share document", Toast.LENGTH_SHORT).show();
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

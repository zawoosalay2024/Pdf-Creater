package com.example;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.db.RecentFileRepository;
import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ReorderPagesActivity extends AppCompatActivity implements PagesAdapter.OnPageActionListener {

    private Toolbar reorderToolbar;
    private MaterialButton btnSaveReorderedPdf;
    private RecyclerView recyclerPages;

    private PagesAdapter pagesAdapter;
    private List<PagesAdapter.PageItem> pageItemList = new ArrayList<>();

    private Uri pdfUri;
    private ActivityResultLauncher<Intent> pickerLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_reorder_pages);

        initViews();
        setupPicker();

        openPdfPicker();
    }

    private void initViews() {
        reorderToolbar = findViewById(R.id.reorderToolbar);
        setSupportActionBar(reorderToolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle("Reorder & Delete Pages");
        }
        reorderToolbar.setNavigationOnClickListener(v -> finish());

        btnSaveReorderedPdf = findViewById(R.id.btnSaveReorderedPdf);
        recyclerPages = findViewById(R.id.recyclerPages);

        recyclerPages.setLayoutManager(new GridLayoutManager(this, 2));
        pagesAdapter = new PagesAdapter(pageItemList, this);
        recyclerPages.setAdapter(pagesAdapter);

        btnSaveReorderedPdf.setOnClickListener(v -> saveReorderedDocument());
    }

    private void setupPicker() {
        pickerLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        pdfUri = result.getData().getData();
                        loadPdfPages();
                    } else {
                        useSamplePdf();
                    }
                });
    }

    private void openPdfPicker() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("application/pdf");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        pickerLauncher.launch(Intent.createChooser(intent, "Select PDF to Reorder Pages"));
    }

    private void useSamplePdf() {
        try {
            File sample = PdfEngine.createSamplePdf(this, "Reorder_Sample.pdf");
            pdfUri = Uri.fromFile(sample);
            loadPdfPages();
        } catch (Exception e) {
            Toast.makeText(this, "Error loading document", Toast.LENGTH_SHORT).show();
        }
    }

    private void loadPdfPages() {
        pageItemList.clear();
        try {
            ParcelFileDescriptor pfd = getContentResolver().openFileDescriptor(pdfUri, "r");
            if (pfd != null) {
                PdfRenderer renderer = new PdfRenderer(pfd);
                for (int i = 0; i < renderer.getPageCount(); i++) {
                    PdfRenderer.Page page = renderer.openPage(i);
                    Bitmap bitmap = Bitmap.createBitmap(page.getWidth() / 2, page.getHeight() / 2, Bitmap.Config.ARGB_8888);
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    page.close();

                    pageItemList.add(new PagesAdapter.PageItem(i, bitmap));
                }
                renderer.close();
                pfd.close();

                pagesAdapter.notifyDataSetChanged();
            }
        } catch (Exception e) {
            Toast.makeText(this, "Error loading pages: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onDeletePage(int position) {
        if (position >= 0 && position < pageItemList.size()) {
            if (pageItemList.size() <= 1) {
                Toast.makeText(this, "Document must have at least 1 page", Toast.LENGTH_SHORT).show();
                return;
            }
            pageItemList.remove(position);
            pagesAdapter.notifyItemRemoved(position);
            pagesAdapter.notifyItemRangeChanged(position, pageItemList.size());
        }
    }

    @Override
    public void onMoveLeft(int position) {
        if (position > 0) {
            Collections.swap(pageItemList, position, position - 1);
            pagesAdapter.notifyItemMoved(position, position - 1);
            pagesAdapter.notifyItemRangeChanged(0, pageItemList.size());
        }
    }

    @Override
    public void onMoveRight(int position) {
        if (position < pageItemList.size() - 1) {
            Collections.swap(pageItemList, position, position + 1);
            pagesAdapter.notifyItemMoved(position, position + 1);
            pagesAdapter.notifyItemRangeChanged(0, pageItemList.size());
        }
    }

    private void saveReorderedDocument() {
        if (pageItemList.isEmpty()) {
            Toast.makeText(this, "No pages to save", Toast.LENGTH_SHORT).show();
            return;
        }

        try {
            List<Integer> newOrder = new ArrayList<>();
            for (PagesAdapter.PageItem item : pageItemList) {
                newOrder.add(item.originalPageIndex);
            }

            File outDir = new File(getExternalFilesDir(null), "PDF2Go_Documents");
            if (!outDir.exists()) outDir.mkdirs();

            File outFile = new File(outDir, "Reordered_PDF_" + System.currentTimeMillis() + ".pdf");
            PdfEngine.reorderPages(this, pdfUri, newOrder, outFile);

            new RecentFileRepository(this).addRecentFile(outFile, "Reorder Pages", null);

            Toast.makeText(this, "Reordered PDF Saved!", Toast.LENGTH_SHORT).show();

            Intent intent = new Intent(this, PdfViewerActivity.class);
            intent.putExtra("FILE_PATH", outFile.getAbsolutePath());
            startActivity(intent);
            finish();

        } catch (Exception e) {
            Toast.makeText(this, "Error saving reordered document: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }
}

package com.example;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.compose.ui.platform.ComposeView;
import androidx.core.content.FileProvider;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.db.RecentFileEntity;
import com.example.db.RecentFileRepository;
import com.example.ui.PdfPreviewHelper;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity implements ToolsAdapter.OnToolClickListener, RecentFilesAdapter.OnFileActionListener {

    private RecyclerView recyclerTools;
    private RecyclerView recyclerRecentFiles;
    private TextView txtEmptyRecent;
    private TextView txtClearHistory;
    private MaterialButton btnGenerateDemo;

    private ToolsAdapter toolsAdapter;
    private RecentFilesAdapter recentFilesAdapter;
    private RecentFileRepository recentFileRepository;
    private List<PdfTool> allToolsList = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        recentFileRepository = new RecentFileRepository(this);

        initViews();
        setupToolsList();
        setupRecentFiles();
    }

    private void initViews() {
        recyclerTools = findViewById(R.id.recyclerTools);
        recyclerRecentFiles = findViewById(R.id.recyclerRecentFiles);
        txtEmptyRecent = findViewById(R.id.txtEmptyRecent);
        txtClearHistory = findViewById(R.id.txtClearHistory);
        btnGenerateDemo = findViewById(R.id.btnGenerateDemo);

        recyclerTools.setLayoutManager(new GridLayoutManager(this, 2));
        recyclerRecentFiles.setLayoutManager(new LinearLayoutManager(this));

        btnGenerateDemo.setOnClickListener(v -> generateDemoPdf());

        ExtendedFloatingActionButton fabScanDocument = findViewById(R.id.fabScanDocument);
        if (fabScanDocument != null) {
            fabScanDocument.setOnClickListener(v -> startActivity(new Intent(this, DocumentScannerActivity.class)));
        }

        txtClearHistory.setOnClickListener(v -> clearRecentFiles());

        ChipGroup chipGroupCategory = findViewById(R.id.chipGroupCategory);
        chipGroupCategory.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == R.id.chipEdit) {
                filterToolsByCategory("Edit & Organize");
            } else if (checkedId == R.id.chipConvert) {
                filterToolsByCategory("Convert & Compress");
            } else if (checkedId == R.id.chipSecurity) {
                filterToolsByCategory("Security & Tools");
            } else {
                toolsAdapter.setTools(allToolsList);
            }
        });
    }

    private void setupToolsList() {
        allToolsList.clear();
        allToolsList.add(new PdfTool("SCAN_DOC", "Scan Paper & ID", "Scan paper, ID card, driver's license & receipts to PDF", "Convert & Compress", R.drawable.ic_tool_scan, "NEW"));
        allToolsList.add(new PdfTool("HANDWRITING_TO_DOC", "Handwriting to Typed", "Scan handwritten paper & convert into computer-typed PDF & Word", "Convert & Compress", R.drawable.ic_tool_handwriting, "AI"));
        allToolsList.add(new PdfTool("MERGE", "Merge PDF", "Combine multiple PDFs into a single file", "Edit & Organize", R.drawable.ic_tool_merge, "POPULAR"));
        allToolsList.add(new PdfTool("SPLIT", "Split PDF", "Extract pages or split into smaller PDFs", "Edit & Organize", R.drawable.ic_tool_split, null));
        allToolsList.add(new PdfTool("EDIT", "Edit & Annotate", "Draw, write, signature & mark pages", "Edit & Organize", R.drawable.ic_tool_edit, "NEW"));
        allToolsList.add(new PdfTool("REORDER", "Reorder Pages", "Rearrange or delete individual pages", "Edit & Organize", R.drawable.ic_tool_reorder, null));
        allToolsList.add(new PdfTool("ROTATE", "Rotate PDF", "Rotate pages 90°, 180° or 270°", "Edit & Organize", R.drawable.ic_tool_rotate, null));

        allToolsList.add(new PdfTool("COMPRESS", "Compress PDF", "Reduce PDF file size with custom quality", "Convert & Compress", R.drawable.ic_tool_compress, "POPULAR"));
        allToolsList.add(new PdfTool("OCR", "OCR Text Extract", "Scan image-based PDFs with Gemini AI into searchable & editable text", "Convert & Compress", R.drawable.ic_tool_ocr, "AI"));
        allToolsList.add(new PdfTool("PDF_TO_TXT", "PDF to Text", "Extract text content into .txt file", "Convert & Compress", R.drawable.ic_tool_text, "NEW"));
        allToolsList.add(new PdfTool("PDF_TO_WORD", "PDF to Word", "Convert PDF to editable Word document", "Convert & Compress", R.drawable.ic_tool_text, "NEW"));
        allToolsList.add(new PdfTool("IMG_TO_PDF", "Image to PDF", "Convert JPG / PNG images into PDF", "Convert & Compress", R.drawable.ic_tool_image, null));
        allToolsList.add(new PdfTool("TXT_TO_PDF", "Text to PDF", "Convert document text into styled PDF", "Convert & Compress", R.drawable.ic_tool_text, null));
        allToolsList.add(new PdfTool("PDF_TO_IMG", "PDF to Image", "Extract PDF pages as PNG images", "Convert & Compress", R.drawable.ic_tool_image, null));

        allToolsList.add(new PdfTool("WATERMARK", "Watermark PDF", "Add custom text/image watermarks", "Security & Tools", R.drawable.ic_tool_watermark, null));
        allToolsList.add(new PdfTool("PROTECT", "Protect PDF", "Encrypt & add password security", "Security & Tools", R.drawable.ic_tool_lock, null));
        allToolsList.add(new PdfTool("UNLOCK", "Unlock PDF", "Remove password restrictions", "Security & Tools", R.drawable.ic_tool_unlock, null));

        Chip chipAll = findViewById(R.id.chipAll);
        if (chipAll != null) {
            chipAll.setText("All Tools (" + allToolsList.size() + ")");
        }

        toolsAdapter = new ToolsAdapter(allToolsList, this);
        recyclerTools.setAdapter(toolsAdapter);
    }

    private void filterToolsByCategory(String category) {
        List<PdfTool> filtered = new ArrayList<>();
        for (PdfTool tool : allToolsList) {
            if (tool.getCategory().equalsIgnoreCase(category)) {
                filtered.add(tool);
            }
        }
        toolsAdapter.setTools(filtered);
    }

    private void setupRecentFiles() {
        File folder = new File(getExternalFilesDir(null), "PDF2Go_Documents");
        if (!folder.exists()) folder.mkdirs();

        recentFileRepository.syncWithDirectory(folder, list -> runOnUiThread(() -> {
            ComposeView composeMainPdfPreview = findViewById(R.id.composeMainPdfPreview);
            if (list != null && !list.isEmpty()) {
                txtEmptyRecent.setVisibility(View.GONE);
                recyclerRecentFiles.setVisibility(View.VISIBLE);
                txtClearHistory.setVisibility(View.VISIBLE);

                if (recentFilesAdapter == null) {
                    recentFilesAdapter = new RecentFilesAdapter(list, MainActivity.this);
                    recyclerRecentFiles.setAdapter(recentFilesAdapter);
                } else {
                    recentFilesAdapter.setRecentFiles(list);
                }

                if (composeMainPdfPreview != null) {
                    RecentFileEntity latestPdf = null;
                    for (RecentFileEntity entity : list) {
                        if (entity.getFilePath() != null && entity.getFilePath().toLowerCase().endsWith(".pdf")) {
                            latestPdf = entity;
                            break;
                        }
                    }
                    if (latestPdf != null) {
                        composeMainPdfPreview.setVisibility(View.VISIBLE);
                        List<Uri> topUri = new ArrayList<>();
                        topUri.add(Uri.fromFile(new File(latestPdf.getFilePath())));
                        PdfPreviewHelper.renderPreview(composeMainPdfPreview, topUri, "Latest Processed Document Preview");
                    } else {
                        composeMainPdfPreview.setVisibility(View.GONE);
                    }
                }
            } else {
                txtEmptyRecent.setVisibility(View.VISIBLE);
                recyclerRecentFiles.setVisibility(View.GONE);
                txtClearHistory.setVisibility(View.GONE);
                if (composeMainPdfPreview != null) {
                    composeMainPdfPreview.setVisibility(View.GONE);
                }
            }
        }));
    }

    private void generateDemoPdf() {
        try {
            File sample = PdfEngine.createSamplePdf(this, "PDF2Go_Sample_" + System.currentTimeMillis() + ".pdf");
            Toast.makeText(this, "Sample PDF Created: " + sample.getName(), Toast.LENGTH_SHORT).show();
            recentFileRepository.addRecentFile(sample, "Sample Demo", res -> runOnUiThread(this::setupRecentFiles));
            openPdfViewer(sample);
        } catch (Exception e) {
            Toast.makeText(this, "Error creating demo PDF: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void clearRecentFiles() {
        recentFileRepository.clearAllRecentFiles(true, res -> runOnUiThread(() -> {
            setupRecentFiles();
            Toast.makeText(this, "Cleared recent processed files", Toast.LENGTH_SHORT).show();
        }));
    }

    @Override
    public void onToolClick(PdfTool tool) {
        Intent intent;
        if ("SCAN_DOC".equals(tool.getId())) {
            intent = new Intent(this, DocumentScannerActivity.class);
        } else if ("HANDWRITING_TO_DOC".equals(tool.getId())) {
            intent = new Intent(this, HandwritingToTypedActivity.class);
        } else if ("EDIT".equals(tool.getId())) {
            intent = new Intent(this, EditPdfActivity.class);
        } else if ("REORDER".equals(tool.getId())) {
            intent = new Intent(this, ReorderPagesActivity.class);
        } else {
            intent = new Intent(this, ToolActivity.class);
            intent.putExtra("TOOL_ID", tool.getId());
            intent.putExtra("TOOL_TITLE", tool.getTitle());
            intent.putExtra("TOOL_DESC", tool.getDescription());
        }
        startActivity(intent);
    }

    @Override
    public void onFileClick(File file) {
        if (file == null || !file.exists()) return;
        String name = file.getName().toLowerCase();
        if (name.endsWith(".pdf")) {
            openPdfViewer(file);
        } else {
            try {
                Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", file);
                String mimeType = "text/plain";
                if (name.endsWith(".doc") || name.endsWith(".docx")) {
                    mimeType = "application/msword";
                } else if (name.endsWith(".png") || name.endsWith(".jpg")) {
                    mimeType = "image/*";
                }
                Intent viewIntent = new Intent(Intent.ACTION_VIEW);
                viewIntent.setDataAndType(uri, mimeType);
                viewIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(Intent.createChooser(viewIntent, "Open " + file.getName()));
            } catch (Exception e) {
                Toast.makeText(this, "Opened " + file.getName(), Toast.LENGTH_SHORT).show();
            }
        }
    }

    @Override
    public void onShareClick(File file) {
        if (file == null || !file.exists()) return;
        try {
            Uri fileUri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", file);
            String name = file.getName().toLowerCase();
            String mimeType = "application/pdf";
            if (name.endsWith(".txt")) mimeType = "text/plain";
            else if (name.endsWith(".doc") || name.endsWith(".docx")) mimeType = "application/msword";
            else if (name.endsWith(".png") || name.endsWith(".jpg")) mimeType = "image/png";

            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType(mimeType);
            shareIntent.putExtra(Intent.EXTRA_STREAM, fileUri);
            shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(shareIntent, "Share Document"));
        } catch (Exception e) {
            Toast.makeText(this, "Unable to share file", Toast.LENGTH_SHORT).show();
        }
    }

    private void openPdfViewer(File file) {
        Intent intent = new Intent(this, PdfViewerActivity.class);
        intent.putExtra("FILE_PATH", file.getAbsolutePath());
        startActivity(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        setupRecentFiles();
    }
}

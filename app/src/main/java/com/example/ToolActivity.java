package com.example;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.TextWatcher;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.util.Log;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.compose.ui.platform.ComposeView;
import androidx.core.content.FileProvider;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.db.RecentFileRepository;
import com.example.ui.PdfPreviewHelper;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.slider.Slider;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

public class ToolActivity extends AppCompatActivity {

    private String toolId;
    private String toolTitle;
    private String toolDesc;

    private Toolbar toolToolbar;
    private ImageView imgToolHeaderIcon;
    private TextView txtToolHeaderTitle;
    private TextView txtToolHeaderDesc;

    private MaterialCardView cardPickFile;
    private TextView txtPickFileLabel;
    private TextView txtSelectedFilesSummary;

    // Merge Reorder Views
    private MaterialCardView layoutMergeReorder;
    private TextView txtMergeFilesCount;
    private MaterialButton btnAddMorePdfs;
    private RecyclerView recyclerMergeFiles;
    private MergeFilesAdapter mergeFilesAdapter;
    private List<MergeFilesAdapter.MergePdfItem> mergePdfItemList = new ArrayList<>();
    private boolean isAppendMode = false;

    private LinearLayout containerOptions;
    private View inputLayoutPages;
    private EditText editPages;
    // Watermark Views & State
    private View layoutWatermarkOptions;
    private RadioGroup radioGroupWatermarkType;
    private RadioButton radioWatermarkText;
    private RadioButton radioWatermarkImage;
    private View layoutWatermarkTextSection;
    private View layoutWatermarkImageSection;
    private View inputLayoutWatermark;
    private EditText editWatermark;
    private View chipWmConfidential, chipWmDraft, chipWmDoNotCopy, chipWmApproved, chipWmTopSecret;
    private ChipGroup chipGroupWmColor;
    private MaterialButton btnSelectWatermarkImage;
    private View cardWatermarkImageSelected;
    private ImageView imgWatermarkThumb;
    private TextView txtWatermarkImageName;
    private View btnRemoveWatermarkImage;
    private TextView txtWmOpacityLabel;
    private Slider sliderWmOpacity;
    private ChipGroup chipGroupWmPosition;
    private ChipGroup chipGroupWmRotation;
    private ImageView imgWatermarkLiveCanvas;

    private PdfEngine.WatermarkOptions.Type watermarkType = PdfEngine.WatermarkOptions.Type.TEXT;
    private int watermarkColor = Color.parseColor("#D32F2F");
    private float watermarkOpacity = 0.35f;
    private PdfEngine.WatermarkOptions.Position watermarkPosition = PdfEngine.WatermarkOptions.Position.CENTER;
    private float watermarkRotation = -45f;
    private Uri selectedWatermarkImageUri = null;
    private Bitmap selectedWatermarkBitmap = null;
    private ActivityResultLauncher<Intent> watermarkImagePickerLauncher;
    private View inputLayoutTextToPdf;
    private EditText editTextToPdf;
    private View inputLayoutPassword;
    private EditText editPassword;
    private LinearLayout layoutCompression;
    private RadioGroup radioGroupCompress;
    private LinearLayout layoutRotation;
    private RadioGroup radioGroupRotate;

    // Split Options Views
    private LinearLayout layoutSplitOptions;
    private RadioGroup radioGroupSplitMode;
    private RadioButton radioSplitIndividual;
    private RadioButton radioSplitCustomRanges;
    private TextView txtSplitModeDescription;
    private LinearLayout layoutRangeSuggestions;
    private TextView chipRangeExample1;
    private TextView chipRangeExample2;

    // Optical Character Recognition (OCR) Views & State
    private LinearLayout layoutOcrOptions;
    private RadioGroup radioGroupOcrFormat;
    private RadioButton radioOcrSearchablePdf;
    private RadioButton radioOcrPlainText;
    private RadioButton radioOcrWord;
    private ChipGroup chipGroupOcrPages;
    private Chip chipOcrAllPages;
    private Chip chipOcrCustomPages;

    private MaterialCardView cardOcrEditor;
    private TextView txtOcrStatsBadge;
    private EditText editOcrSearch;
    private TextView txtOcrSearchCount;
    private EditText editOcrContent;
    private MaterialButton btnOcrCopy;
    private MaterialButton btnOcrSavePdf;
    private MaterialButton btnOcrSaveTxt;
    private MaterialButton btnOcrSaveWord;
    private MaterialButton btnOcrShareText;
    private GeminiOcrEngine.OcrResult lastOcrResult;

    private ProgressBar progressProcessing;
    private MaterialButton btnProcess;
    private MaterialCardView cardResult;
    private TextView txtResultStatus;
    private TextView txtResultDetails;
    private TextView txtResultFilesList;
    private MaterialButton btnViewResult;
    private MaterialButton btnShareResult;

    private List<Uri> selectedFileUris = new ArrayList<>();
    private File resultFile;
    private List<File> resultFilesList = new ArrayList<>();
    private PdfEngine.CompressionResult lastCompressionResult;
    private RecentFileRepository recentFileRepository;

    private ActivityResultLauncher<Intent> filePickerLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_tool);

        recentFileRepository = new RecentFileRepository(this);

        toolId = getIntent().getStringExtra("TOOL_ID");
        toolTitle = getIntent().getStringExtra("TOOL_TITLE");
        toolDesc = getIntent().getStringExtra("TOOL_DESC");

        if (toolId == null) toolId = "MERGE";

        initViews();
        setupPicker();
        configureToolUI();

        String preloadedUriStr = getIntent().getStringExtra("EXTRA_FILE_URI");
        if (preloadedUriStr != null && !preloadedUriStr.isEmpty()) {
            try {
                Uri preloadedUri = Uri.parse(preloadedUriStr);
                selectedFileUris.clear();
                mergePdfItemList.clear();
                selectedFileUris.add(preloadedUri);
                mergePdfItemList.add(MergeFilesAdapter.createItemFromUri(this, preloadedUri));
                mergeFilesAdapter.notifyDataSetChanged();
                updateMergeSummary();
                updatePdfPreviewComponent();
            } catch (Exception ignored) {
            }
        }
    }

    private void initViews() {
        toolToolbar = findViewById(R.id.toolToolbar);
        setSupportActionBar(toolToolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle(toolTitle != null ? toolTitle : "PDF Tool");
        }
        toolToolbar.setNavigationOnClickListener(v -> finish());

        imgToolHeaderIcon = findViewById(R.id.imgToolHeaderIcon);
        txtToolHeaderTitle = findViewById(R.id.txtToolHeaderTitle);
        txtToolHeaderDesc = findViewById(R.id.txtToolHeaderDesc);

        txtToolHeaderTitle.setText(toolTitle);
        txtToolHeaderDesc.setText(toolDesc);

        cardPickFile = findViewById(R.id.cardPickFile);
        txtPickFileLabel = findViewById(R.id.txtPickFileLabel);
        txtSelectedFilesSummary = findViewById(R.id.txtSelectedFilesSummary);

        // Merge Reorder UI Setup
        layoutMergeReorder = findViewById(R.id.layoutMergeReorder);
        txtMergeFilesCount = findViewById(R.id.txtMergeFilesCount);
        btnAddMorePdfs = findViewById(R.id.btnAddMorePdfs);
        recyclerMergeFiles = findViewById(R.id.recyclerMergeFiles);

        recyclerMergeFiles.setLayoutManager(new LinearLayoutManager(this));
        mergeFilesAdapter = new MergeFilesAdapter(mergePdfItemList, items -> {
            syncSelectedUrisFromItemList();
            updateMergeSummary();
            updatePdfPreviewComponent();
        });
        recyclerMergeFiles.setAdapter(mergeFilesAdapter);

        ItemTouchHelper itemTouchHelper = new ItemTouchHelper(new ItemTouchHelper.SimpleCallback(
                ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0) {
            @Override
            public boolean onMove(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder, @NonNull RecyclerView.ViewHolder target) {
                int fromPos = viewHolder.getAdapterPosition();
                int toPos = target.getAdapterPosition();
                mergeFilesAdapter.onItemMove(fromPos, toPos);
                return true;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
            }
        });
        itemTouchHelper.attachToRecyclerView(recyclerMergeFiles);

        btnAddMorePdfs.setOnClickListener(v -> openFilePicker(true));

        containerOptions = findViewById(R.id.containerOptions);
        inputLayoutPages = findViewById(R.id.inputLayoutPages);
        editPages = findViewById(R.id.editPages);

        layoutWatermarkOptions = findViewById(R.id.layoutWatermarkOptions);
        radioGroupWatermarkType = findViewById(R.id.radioGroupWatermarkType);
        radioWatermarkText = findViewById(R.id.radioWatermarkText);
        radioWatermarkImage = findViewById(R.id.radioWatermarkImage);
        layoutWatermarkTextSection = findViewById(R.id.layoutWatermarkTextSection);
        layoutWatermarkImageSection = findViewById(R.id.layoutWatermarkImageSection);
        inputLayoutWatermark = findViewById(R.id.inputLayoutWatermark);
        editWatermark = findViewById(R.id.editWatermark);

        chipWmConfidential = findViewById(R.id.chipWmConfidential);
        chipWmDraft = findViewById(R.id.chipWmDraft);
        chipWmDoNotCopy = findViewById(R.id.chipWmDoNotCopy);
        chipWmApproved = findViewById(R.id.chipWmApproved);
        chipWmTopSecret = findViewById(R.id.chipWmTopSecret);
        chipGroupWmColor = findViewById(R.id.chipGroupWmColor);

        btnSelectWatermarkImage = findViewById(R.id.btnSelectWatermarkImage);
        cardWatermarkImageSelected = findViewById(R.id.cardWatermarkImageSelected);
        imgWatermarkThumb = findViewById(R.id.imgWatermarkThumb);
        txtWatermarkImageName = findViewById(R.id.txtWatermarkImageName);
        btnRemoveWatermarkImage = findViewById(R.id.btnRemoveWatermarkImage);

        txtWmOpacityLabel = findViewById(R.id.txtWmOpacityLabel);
        sliderWmOpacity = findViewById(R.id.sliderWmOpacity);
        chipGroupWmPosition = findViewById(R.id.chipGroupWmPosition);
        chipGroupWmRotation = findViewById(R.id.chipGroupWmRotation);
        imgWatermarkLiveCanvas = findViewById(R.id.imgWatermarkLiveCanvas);

        setupWatermarkListeners();

        inputLayoutTextToPdf = findViewById(R.id.inputLayoutTextToPdf);
        editTextToPdf = findViewById(R.id.editTextToPdf);
        inputLayoutPassword = findViewById(R.id.inputLayoutPassword);
        editPassword = findViewById(R.id.editPassword);
        layoutCompression = findViewById(R.id.layoutCompression);
        radioGroupCompress = findViewById(R.id.radioGroupCompress);
        layoutRotation = findViewById(R.id.layoutRotation);
        radioGroupRotate = findViewById(R.id.radioGroupRotate);

        layoutSplitOptions = findViewById(R.id.layoutSplitOptions);
        radioGroupSplitMode = findViewById(R.id.radioGroupSplitMode);
        radioSplitIndividual = findViewById(R.id.radioSplitIndividual);
        radioSplitCustomRanges = findViewById(R.id.radioSplitCustomRanges);
        txtSplitModeDescription = findViewById(R.id.txtSplitModeDescription);
        layoutRangeSuggestions = findViewById(R.id.layoutRangeSuggestions);
        chipRangeExample1 = findViewById(R.id.chipRangeExample1);
        chipRangeExample2 = findViewById(R.id.chipRangeExample2);

        if (radioGroupSplitMode != null) {
            radioGroupSplitMode.setOnCheckedChangeListener((group, checkedId) -> updateSplitModeUI());
        }
        if (chipRangeExample1 != null) {
            chipRangeExample1.setOnClickListener(v -> {
                if (radioSplitCustomRanges != null) radioSplitCustomRanges.setChecked(true);
                editPages.setText("1-2, 3-4");
            });
        }
        if (chipRangeExample2 != null) {
            chipRangeExample2.setOnClickListener(v -> {
                if (radioSplitCustomRanges != null) radioSplitCustomRanges.setChecked(true);
                editPages.setText("1, 2-3");
            });
        }

        // OCR Views
        layoutOcrOptions = findViewById(R.id.layoutOcrOptions);
        radioGroupOcrFormat = findViewById(R.id.radioGroupOcrFormat);
        radioOcrSearchablePdf = findViewById(R.id.radioOcrSearchablePdf);
        radioOcrPlainText = findViewById(R.id.radioOcrPlainText);
        radioOcrWord = findViewById(R.id.radioOcrWord);
        chipGroupOcrPages = findViewById(R.id.chipGroupOcrPages);
        chipOcrAllPages = findViewById(R.id.chipOcrAllPages);
        chipOcrCustomPages = findViewById(R.id.chipOcrCustomPages);

        if (chipGroupOcrPages != null) {
            chipGroupOcrPages.setOnCheckedChangeListener((group, checkedId) -> {
                if (checkedId == R.id.chipOcrCustomPages) {
                    inputLayoutPages.setVisibility(View.VISIBLE);
                    editPages.setHint("Pages to scan (e.g. 1, 2 or leave empty for ALL)");
                } else {
                    inputLayoutPages.setVisibility(View.GONE);
                }
            });
        }

        // OCR Searchable & Editable Workspace Views
        cardOcrEditor = findViewById(R.id.cardOcrEditor);
        txtOcrStatsBadge = findViewById(R.id.txtOcrStatsBadge);
        editOcrSearch = findViewById(R.id.editOcrSearch);
        txtOcrSearchCount = findViewById(R.id.txtOcrSearchCount);
        editOcrContent = findViewById(R.id.editOcrContent);
        btnOcrCopy = findViewById(R.id.btnOcrCopy);
        btnOcrSavePdf = findViewById(R.id.btnOcrSavePdf);
        btnOcrSaveTxt = findViewById(R.id.btnOcrSaveTxt);
        btnOcrSaveWord = findViewById(R.id.btnOcrSaveWord);
        btnOcrShareText = findViewById(R.id.btnOcrShareText);

        setupOcrEditorListeners();

        progressProcessing = findViewById(R.id.progressProcessing);
        btnProcess = findViewById(R.id.btnProcess);
        cardResult = findViewById(R.id.cardResult);
        txtResultStatus = findViewById(R.id.txtResultStatus);
        txtResultDetails = findViewById(R.id.txtResultDetails);
        txtResultFilesList = findViewById(R.id.txtResultFilesList);
        btnViewResult = findViewById(R.id.btnViewResult);
        btnShareResult = findViewById(R.id.btnShareResult);

        cardPickFile.setOnClickListener(v -> openFilePicker(false));
        btnProcess.setOnClickListener(v -> executeToolProcessing());

        btnViewResult.setOnClickListener(v -> {
            if (resultFilesList != null && resultFilesList.size() > 1) {
                String[] fileNames = new String[resultFilesList.size()];
                for (int i = 0; i < resultFilesList.size(); i++) {
                    File f = resultFilesList.get(i);
                    fileNames[i] = (i + 1) + ". " + f.getName() + " (" + (f.length() / 1024) + " KB)";
                }
                new AlertDialog.Builder(this)
                        .setTitle("Choose Split PDF to View (" + resultFilesList.size() + " files)")
                        .setItems(fileNames, (dialog, which) -> {
                            File chosen = resultFilesList.get(which);
                            Intent intent = new Intent(this, PdfViewerActivity.class);
                            intent.putExtra("FILE_PATH", chosen.getAbsolutePath());
                            startActivity(intent);
                        })
                        .setNegativeButton("Close", null)
                        .show();
                return;
            }

            if (resultFile != null && resultFile.exists()) {
                String name = resultFile.getName().toLowerCase();
                if (name.endsWith(".pdf")) {
                    Intent intent = new Intent(this, PdfViewerActivity.class);
                    intent.putExtra("FILE_PATH", resultFile.getAbsolutePath());
                    startActivity(intent);
                } else {
                    try {
                        Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", resultFile);
                        String mimeType = "text/plain";
                        if (name.endsWith(".doc") || name.endsWith(".docx")) {
                            mimeType = "application/msword";
                        } else if (name.endsWith(".png") || name.endsWith(".jpg")) {
                            mimeType = "image/*";
                        }
                        Intent viewIntent = new Intent(Intent.ACTION_VIEW);
                        viewIntent.setDataAndType(uri, mimeType);
                        viewIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        startActivity(Intent.createChooser(viewIntent, "Open " + resultFile.getName()));
                    } catch (Exception e) {
                        Toast.makeText(this, "File created: " + resultFile.getName(), Toast.LENGTH_SHORT).show();
                    }
                }
            }
        });

        btnShareResult.setOnClickListener(v -> {
            if (resultFilesList != null && resultFilesList.size() > 1) {
                try {
                    ArrayList<Uri> uris = new ArrayList<>();
                    for (File f : resultFilesList) {
                        uris.add(FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", f));
                    }
                    Intent shareIntent = new Intent(Intent.ACTION_SEND_MULTIPLE);
                    shareIntent.setType("application/pdf");
                    shareIntent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
                    shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(Intent.createChooser(shareIntent, "Share " + resultFilesList.size() + " Split PDF Files"));
                } catch (Exception e) {
                    Toast.makeText(this, "Unable to share split files: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                }
                return;
            }

            if (resultFile != null && resultFile.exists()) {
                try {
                    Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", resultFile);
                    String name = resultFile.getName().toLowerCase();
                    String mimeType = "application/pdf";
                    if (name.endsWith(".txt")) mimeType = "text/plain";
                    else if (name.endsWith(".doc") || name.endsWith(".docx")) mimeType = "application/msword";
                    else if (name.endsWith(".png") || name.endsWith(".jpg")) mimeType = "image/png";

                    Intent shareIntent = new Intent(Intent.ACTION_SEND);
                    shareIntent.setType(mimeType);
                    shareIntent.putExtra(Intent.EXTRA_STREAM, uri);
                    shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(Intent.createChooser(shareIntent, "Share Document"));
                } catch (Exception e) {
                    Toast.makeText(this, "Unable to share file", Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    private void syncSelectedUrisFromItemList() {
        selectedFileUris.clear();
        for (MergeFilesAdapter.MergePdfItem item : mergePdfItemList) {
            selectedFileUris.add(item.uri);
        }
    }

    private void updateMergeSummary() {
        int count = mergePdfItemList.size();
        if (count == 0) {
            txtSelectedFilesSummary.setText("No file chosen yet");
            if (layoutMergeReorder != null) layoutMergeReorder.setVisibility(View.GONE);
        } else {
            if ("SPLIT".equals(toolId)) {
                MergeFilesAdapter.MergePdfItem item = mergePdfItemList.get(0);
                String pageInfo = item.pageCount > 0 ? " • " + item.pageCount + " page" + (item.pageCount > 1 ? "s" : "") : "";
                txtSelectedFilesSummary.setText("Selected: " + item.fileName + pageInfo);
                if (item.pageCount > 1 && txtSplitModeDescription != null) {
                    txtSplitModeDescription.setText("Selected document has " + item.pageCount + " pages. Choose individual pages or enter ranges up to " + item.pageCount + ".");
                }
                if (layoutMergeReorder != null) layoutMergeReorder.setVisibility(View.GONE);
                return;
            }

            if ("COMPRESS".equals(toolId)) {
                MergeFilesAdapter.MergePdfItem item = mergePdfItemList.get(0);
                String pageInfo = item.pageCount > 0 ? " • " + item.pageCount + " page" + (item.pageCount > 1 ? "s" : "") : "";
                String sizeInfo = !item.getFormattedSize().isEmpty() ? " (" + item.getFormattedSize() + ")" : "";
                txtSelectedFilesSummary.setText("Ready to compress: " + item.fileName + sizeInfo + pageInfo);
                if (layoutMergeReorder != null) layoutMergeReorder.setVisibility(View.GONE);
                return;
            }

            if ("OCR".equals(toolId)) {
                MergeFilesAdapter.MergePdfItem item = mergePdfItemList.get(0);
                String pageInfo = item.pageCount > 0 ? " • " + item.pageCount + " page" + (item.pageCount > 1 ? "s" : "") : "";
                String sizeInfo = !item.getFormattedSize().isEmpty() ? " (" + item.getFormattedSize() + ")" : "";
                txtSelectedFilesSummary.setText("Ready to OCR scan: " + item.fileName + sizeInfo + pageInfo);
                if (layoutMergeReorder != null) layoutMergeReorder.setVisibility(View.GONE);
                return;
            }

            txtSelectedFilesSummary.setText(count + " PDF file" + (count > 1 ? "s" : "") + " queued to merge");
            if ("MERGE".equals(toolId) || "IMG_TO_PDF".equals(toolId)) {
                if (layoutMergeReorder != null) layoutMergeReorder.setVisibility(View.VISIBLE);
                if (txtMergeFilesCount != null) {
                    int totalPages = 0;
                    for (MergeFilesAdapter.MergePdfItem item : mergePdfItemList) {
                        totalPages += item.pageCount;
                    }
                    if (totalPages > 0) {
                        txtMergeFilesCount.setText(count + " files (" + totalPages + " total pages) • Top to bottom order");
                    } else {
                        txtMergeFilesCount.setText(count + " files • Top to bottom order");
                    }
                }
            }
        }
    }

    private void updateSplitModeUI() {
        if (radioSplitIndividual == null || radioSplitCustomRanges == null) return;
        if (radioSplitIndividual.isChecked()) {
            if (layoutRangeSuggestions != null) layoutRangeSuggestions.setVisibility(View.GONE);
            if (editPages != null) {
                editPages.setHint("Specific pages (optional, e.g. 1, 3 or leave empty for ALL)");
            }
            if (txtSplitModeDescription != null) {
                txtSplitModeDescription.setText("Every page of the selected PDF will be extracted and saved as its own standalone PDF file.");
            }
        } else {
            if (layoutRangeSuggestions != null) layoutRangeSuggestions.setVisibility(View.VISIBLE);
            if (editPages != null) {
                editPages.setHint("Custom ranges separated by comma (e.g. 1-2, 3-4)");
            }
            if (txtSplitModeDescription != null) {
                txtSplitModeDescription.setText("Each range group separated by comma will be saved as an independent PDF file (e.g. Document_part1_pages_1-2.pdf).");
            }
        }
    }

    private void configureToolUI() {
        // Reset all dynamic option fields
        inputLayoutPages.setVisibility(View.GONE);
        if (inputLayoutWatermark != null) inputLayoutWatermark.setVisibility(View.GONE);
        if (layoutWatermarkOptions != null) layoutWatermarkOptions.setVisibility(View.GONE);
        inputLayoutTextToPdf.setVisibility(View.GONE);
        inputLayoutPassword.setVisibility(View.GONE);
        layoutCompression.setVisibility(View.GONE);
        layoutRotation.setVisibility(View.GONE);
        if (layoutSplitOptions != null) layoutSplitOptions.setVisibility(View.GONE);
        if (layoutOcrOptions != null) layoutOcrOptions.setVisibility(View.GONE);
        if (cardOcrEditor != null) cardOcrEditor.setVisibility(View.GONE);

        switch (toolId) {
            case "MERGE":
                txtPickFileLabel.setText("Select 2 or More PDF Files");
                btnProcess.setText("Merge PDFs");
                break;
            case "SPLIT":
                txtPickFileLabel.setText("Select PDF to Split");
                if (layoutSplitOptions != null) layoutSplitOptions.setVisibility(View.VISIBLE);
                inputLayoutPages.setVisibility(View.VISIBLE);
                btnProcess.setText("Split PDF");
                updateSplitModeUI();
                break;
            case "COMPRESS":
                txtPickFileLabel.setText("Select PDF to Compress");
                layoutCompression.setVisibility(View.VISIBLE);
                btnProcess.setText("Compress PDF");
                break;
            case "OCR":
                txtPickFileLabel.setText("Select PDF File to Scan & Extract Text");
                if (layoutOcrOptions != null) layoutOcrOptions.setVisibility(View.VISIBLE);
                btnProcess.setText("Scan & Extract Text (Gemini AI)");
                break;
            case "IMG_TO_PDF":
                txtPickFileLabel.setText("Select 1 or More Images");
                btnProcess.setText("Convert Images to PDF");
                break;
            case "TXT_TO_PDF":
                txtPickFileLabel.setText("Select Text File or Type Below");
                inputLayoutTextToPdf.setVisibility(View.VISIBLE);
                btnProcess.setText("Generate Text PDF");
                break;
            case "PDF_TO_IMG":
                txtPickFileLabel.setText("Select PDF File");
                btnProcess.setText("Export PDF Pages as Images");
                break;
            case "PDF_TO_TXT":
                txtPickFileLabel.setText("Select PDF File to Extract Text");
                btnProcess.setText("Convert PDF to Text (.txt)");
                break;
            case "PDF_TO_WORD":
                txtPickFileLabel.setText("Select PDF File to Convert to Word");
                btnProcess.setText("Convert PDF to Word (.doc)");
                break;
            case "ROTATE":
                txtPickFileLabel.setText("Select PDF to Rotate");
                layoutRotation.setVisibility(View.VISIBLE);
                inputLayoutPages.setVisibility(View.VISIBLE);
                editPages.setHint("Pages to Rotate (e.g. 1, 3-5 or leave empty for ALL)");
                btnProcess.setText("Rotate PDF Pages");
                break;
            case "WATERMARK":
                txtPickFileLabel.setText("Select PDF File to Watermark");
                if (layoutWatermarkOptions != null) layoutWatermarkOptions.setVisibility(View.VISIBLE);
                btnProcess.setText("Apply Watermark & Save PDF");
                if (editWatermark != null && editWatermark.getText().toString().isEmpty()) {
                    editWatermark.setText("CONFIDENTIAL");
                }
                updateLiveWatermarkPreview();
                break;
            case "PROTECT":
                txtPickFileLabel.setText("Select PDF to Protect");
                inputLayoutPassword.setVisibility(View.VISIBLE);
                btnProcess.setText("Protect & Encrypt PDF");
                break;
            case "UNLOCK":
                txtPickFileLabel.setText("Select Protected PDF");
                inputLayoutPassword.setVisibility(View.VISIBLE);
                btnProcess.setText("Unlock PDF Security");
                break;
        }
    }

    private void updatePdfPreviewComponent() {
        ComposeView composePdfPreview = findViewById(R.id.composePdfPreview);
        if (composePdfPreview != null) {
            if (!selectedFileUris.isEmpty()) {
                composePdfPreview.setVisibility(View.VISIBLE);
                PdfPreviewHelper.renderPreview(composePdfPreview, selectedFileUris, "Input File Preview");
            } else {
                composePdfPreview.setVisibility(View.GONE);
            }
        }
    }

    private void setupPicker() {
        filePickerLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        if (!isAppendMode) {
                            selectedFileUris.clear();
                            mergePdfItemList.clear();
                        }

                        Intent data = result.getData();
                        List<Uri> newUris = new ArrayList<>();
                        if (data.getClipData() != null) {
                            int count = data.getClipData().getItemCount();
                            for (int i = 0; i < count; i++) {
                                newUris.add(data.getClipData().getItemAt(i).getUri());
                            }
                        } else if (data.getData() != null) {
                            newUris.add(data.getData());
                        }

                        for (Uri u : newUris) {
                            selectedFileUris.add(u);
                            mergePdfItemList.add(MergeFilesAdapter.createItemFromUri(this, u));
                        }

                        mergeFilesAdapter.notifyDataSetChanged();
                        updateMergeSummary();
                        updatePdfPreviewComponent();
                    }
                });

        watermarkImagePickerLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        Intent data = result.getData();
                        if (data.getData() != null) {
                            selectedWatermarkImageUri = data.getData();
                            try (InputStream is = getContentResolver().openInputStream(selectedWatermarkImageUri)) {
                                if (is != null) {
                                    selectedWatermarkBitmap = BitmapFactory.decodeStream(is);
                                }
                                String displayName = "Watermark Image";
                                try (Cursor cursor = getContentResolver().query(selectedWatermarkImageUri, null, null, null, null)) {
                                    if (cursor != null && cursor.moveToFirst()) {
                                        int nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                                        if (nameIdx != -1) {
                                            displayName = cursor.getString(nameIdx);
                                        }
                                    }
                                } catch (Exception ignored) {}

                                if (cardWatermarkImageSelected != null) {
                                    cardWatermarkImageSelected.setVisibility(View.VISIBLE);
                                    if (imgWatermarkThumb != null && selectedWatermarkBitmap != null) {
                                        imgWatermarkThumb.setImageBitmap(selectedWatermarkBitmap);
                                    }
                                    if (txtWatermarkImageName != null) {
                                        txtWatermarkImageName.setText(displayName);
                                    }
                                }
                            } catch (Exception e) {
                                Toast.makeText(this, "Could not load watermark image", Toast.LENGTH_SHORT).show();
                            }
                            updateLiveWatermarkPreview();
                        }
                    }
                });
    }

    private void setupWatermarkListeners() {
        if (radioGroupWatermarkType != null) {
            radioGroupWatermarkType.setOnCheckedChangeListener((group, checkedId) -> {
                if (checkedId == R.id.radioWatermarkImage) {
                    watermarkType = PdfEngine.WatermarkOptions.Type.IMAGE;
                    if (layoutWatermarkTextSection != null) layoutWatermarkTextSection.setVisibility(View.GONE);
                    if (layoutWatermarkImageSection != null) layoutWatermarkImageSection.setVisibility(View.VISIBLE);
                    if (selectedWatermarkBitmap == null) {
                        openWatermarkImagePicker();
                    }
                } else {
                    watermarkType = PdfEngine.WatermarkOptions.Type.TEXT;
                    if (layoutWatermarkTextSection != null) layoutWatermarkTextSection.setVisibility(View.VISIBLE);
                    if (layoutWatermarkImageSection != null) layoutWatermarkImageSection.setVisibility(View.GONE);
                }
                updateLiveWatermarkPreview();
            });
        }

        if (editWatermark != null) {
            editWatermark.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    updateLiveWatermarkPreview();
                }

                @Override
                public void afterTextChanged(Editable s) {}
            });
        }

        View.OnClickListener presetListener = v -> {
            if (editWatermark == null) return;
            int id = v.getId();
            if (id == R.id.chipWmConfidential) editWatermark.setText("CONFIDENTIAL");
            else if (id == R.id.chipWmDraft) editWatermark.setText("DRAFT");
            else if (id == R.id.chipWmDoNotCopy) editWatermark.setText("DO NOT COPY");
            else if (id == R.id.chipWmApproved) editWatermark.setText("APPROVED");
            else if (id == R.id.chipWmTopSecret) editWatermark.setText("TOP SECRET");
            updateLiveWatermarkPreview();
        };

        if (chipWmConfidential != null) chipWmConfidential.setOnClickListener(presetListener);
        if (chipWmDraft != null) chipWmDraft.setOnClickListener(presetListener);
        if (chipWmDoNotCopy != null) chipWmDoNotCopy.setOnClickListener(presetListener);
        if (chipWmApproved != null) chipWmApproved.setOnClickListener(presetListener);
        if (chipWmTopSecret != null) chipWmTopSecret.setOnClickListener(presetListener);

        if (chipGroupWmColor != null) {
            chipGroupWmColor.setOnCheckedChangeListener((group, checkedId) -> {
                if (checkedId == R.id.chipColorGray) watermarkColor = Color.parseColor("#757575");
                else if (checkedId == R.id.chipColorBlue) watermarkColor = Color.parseColor("#1976D2");
                else if (checkedId == R.id.chipColorBlack) watermarkColor = Color.parseColor("#212121");
                else watermarkColor = Color.parseColor("#D32F2F"); // Red default
                updateLiveWatermarkPreview();
            });
        }

        if (btnSelectWatermarkImage != null) {
            btnSelectWatermarkImage.setOnClickListener(v -> openWatermarkImagePicker());
        }

        if (btnRemoveWatermarkImage != null) {
            btnRemoveWatermarkImage.setOnClickListener(v -> {
                selectedWatermarkImageUri = null;
                selectedWatermarkBitmap = null;
                if (cardWatermarkImageSelected != null) cardWatermarkImageSelected.setVisibility(View.GONE);
                updateLiveWatermarkPreview();
            });
        }

        if (sliderWmOpacity != null) {
            sliderWmOpacity.addOnChangeListener((slider, value, fromUser) -> {
                watermarkOpacity = value / 100f;
                if (txtWmOpacityLabel != null) {
                    txtWmOpacityLabel.setText("Opacity: " + (int) value + "%");
                }
                updateLiveWatermarkPreview();
            });
        }

        if (chipGroupWmPosition != null) {
            chipGroupWmPosition.setOnCheckedChangeListener((group, checkedId) -> {
                if (checkedId == R.id.chipPosTopLeft) watermarkPosition = PdfEngine.WatermarkOptions.Position.TOP_LEFT;
                else if (checkedId == R.id.chipPosTopRight) watermarkPosition = PdfEngine.WatermarkOptions.Position.TOP_RIGHT;
                else if (checkedId == R.id.chipPosBottomLeft) watermarkPosition = PdfEngine.WatermarkOptions.Position.BOTTOM_LEFT;
                else if (checkedId == R.id.chipPosBottomRight) watermarkPosition = PdfEngine.WatermarkOptions.Position.BOTTOM_RIGHT;
                else if (checkedId == R.id.chipPosTiled) watermarkPosition = PdfEngine.WatermarkOptions.Position.TILED;
                else watermarkPosition = PdfEngine.WatermarkOptions.Position.CENTER;
                updateLiveWatermarkPreview();
            });
        }

        if (chipGroupWmRotation != null) {
            chipGroupWmRotation.setOnCheckedChangeListener((group, checkedId) -> {
                if (checkedId == R.id.chipRotHorizontal) watermarkRotation = 0f;
                else if (checkedId == R.id.chipRotDiagUp) watermarkRotation = 45f;
                else if (checkedId == R.id.chipRotVertical) watermarkRotation = 90f;
                else watermarkRotation = -45f;
                updateLiveWatermarkPreview();
            });
        }
    }

    private void openWatermarkImagePicker() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("image/*");
        if (watermarkImagePickerLauncher != null) {
            watermarkImagePickerLauncher.launch(Intent.createChooser(intent, "Select Watermark Image / Logo"));
        }
    }

    private void updateLiveWatermarkPreview() {
        if (imgWatermarkLiveCanvas == null) return;
        int previewWidth = 480;
        int previewHeight = 300;
        Bitmap previewBitmap = Bitmap.createBitmap(previewWidth, previewHeight, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(previewBitmap);

        // Draw clean simulated document sheet
        Paint sheetPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        sheetPaint.setColor(Color.WHITE);
        canvas.drawRect(0, 0, previewWidth, previewHeight, sheetPaint);

        // Draw document sheet outline
        Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        borderPaint.setColor(Color.parseColor("#E0E0E0"));
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(2f);
        canvas.drawRect(1, 1, previewWidth - 1, previewHeight - 1, borderPaint);

        // Draw subtle simulated document text lines
        Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        linePaint.setColor(Color.parseColor("#ECEFF1"));
        linePaint.setStrokeWidth(6f);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        for (int y = 40; y < previewHeight - 30; y += 24) {
            float endX = (y % 48 == 0) ? previewWidth - 100 : previewWidth - 50;
            canvas.drawLine(40, y, endX, y, linePaint);
        }

        // Draw the watermark preview on top
        PdfEngine.WatermarkOptions options = new PdfEngine.WatermarkOptions();
        options.type = watermarkType;
        String text = editWatermark != null ? editWatermark.getText().toString() : "CONFIDENTIAL";
        options.text = (text.trim().isEmpty()) ? "CONFIDENTIAL" : text.trim();
        options.color = watermarkColor;
        options.opacity = watermarkOpacity;
        options.position = watermarkPosition;
        options.rotation = watermarkRotation;
        options.textSize = 28f;

        PdfEngine.drawWatermarkOnCanvas(canvas, previewWidth, previewHeight, options, selectedWatermarkBitmap);

        imgWatermarkLiveCanvas.setImageBitmap(previewBitmap);
    }

    private void openFilePicker(boolean append) {
        this.isAppendMode = append;
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);

        if ("IMG_TO_PDF".equals(toolId)) {
            intent.setType("image/*");
        } else {
            intent.setType("*/*");
            String[] mimetypes = {"application/pdf", "text/plain"};
            intent.putExtra(Intent.EXTRA_MIME_TYPES, mimetypes);
        }

        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, "MERGE".equals(toolId) || "IMG_TO_PDF".equals(toolId));
        filePickerLauncher.launch(Intent.createChooser(intent, append ? "Add PDF Files to Merge" : "Choose Document"));
    }

    private void executeToolProcessing() {
        if ("MERGE".equals(toolId)) {
            if (selectedFileUris.isEmpty()) {
                try {
                    File s1 = PdfEngine.createCustomSamplePdf(this, "Sample_Report_Part1.pdf", "Quarterly Report Part 1", "Section A: Executive Summary", "#6750A4");
                    File s2 = PdfEngine.createCustomSamplePdf(this, "Sample_Report_Part2.pdf", "Quarterly Report Part 2", "Section B: Financial Metrics", "#006A6A");
                    selectedFileUris.add(Uri.fromFile(s1));
                    selectedFileUris.add(Uri.fromFile(s2));
                    mergePdfItemList.add(MergeFilesAdapter.createItemFromUri(this, Uri.fromFile(s1)));
                    mergePdfItemList.add(MergeFilesAdapter.createItemFromUri(this, Uri.fromFile(s2)));
                    mergeFilesAdapter.notifyDataSetChanged();
                    updateMergeSummary();
                    updatePdfPreviewComponent();
                    Toast.makeText(this, "Loaded 2 sample PDF files to merge", Toast.LENGTH_SHORT).show();
                } catch (Exception e) {
                    Toast.makeText(this, "Please select at least 2 PDF files to merge!", Toast.LENGTH_SHORT).show();
                    return;
                }
            } else if (selectedFileUris.size() == 1) {
                try {
                    File s2 = PdfEngine.createCustomSamplePdf(this, "Companion_Document.pdf", "Companion Document", "Annex & Supporting Pages", "#006A6A");
                    selectedFileUris.add(Uri.fromFile(s2));
                    mergePdfItemList.add(MergeFilesAdapter.createItemFromUri(this, Uri.fromFile(s2)));
                    mergeFilesAdapter.notifyDataSetChanged();
                    updateMergeSummary();
                    updatePdfPreviewComponent();
                    Toast.makeText(this, "Added companion document to complete merge pair", Toast.LENGTH_SHORT).show();
                } catch (Exception ignored) {}
            }
        } else if (selectedFileUris.isEmpty() && !"TXT_TO_PDF".equals(toolId)) {
            // Auto use Sample PDF if none picked
            try {
                File sample;
                if ("OCR".equals(toolId)) {
                    sample = GeminiOcrEngine.createSampleScannedImagePdf(this, "Sample_Scanned_Invoice.pdf");
                    txtSelectedFilesSummary.setText("Using Demo Scanned Invoice PDF (Image-based)");
                } else {
                    sample = PdfEngine.createSamplePdf(this, "Sample_Input.pdf");
                    txtSelectedFilesSummary.setText("Using Demo Sample PDF");
                }
                selectedFileUris.add(Uri.fromFile(sample));
                updatePdfPreviewComponent();
            } catch (Exception e) {
                Toast.makeText(this, "Please select an input file first!", Toast.LENGTH_SHORT).show();
                return;
            }
        }

        progressProcessing.setVisibility(View.VISIBLE);
        btnProcess.setEnabled(false);

        new Thread(() -> {
            try {
                File outDir = new File(getExternalFilesDir(null), "PDF2Go_Documents");
                if (!outDir.exists()) outDir.mkdirs();

                String timestamp = String.valueOf(System.currentTimeMillis());

                switch (toolId) {
                    case "MERGE":
                        resultFile = new File(outDir, "Merged_" + timestamp + ".pdf");
                        PdfEngine.mergePdfs(this, selectedFileUris, resultFile);
                        break;
                    case "SPLIT":
                        Uri pdfUri = selectedFileUris.get(0);
                        String baseName = getFileNameFromUri(pdfUri);
                        if (baseName == null || baseName.isEmpty()) baseName = "SplitDoc";
                        if (baseName.toLowerCase().endsWith(".pdf")) {
                            baseName = baseName.substring(0, baseName.length() - 4);
                        }

                        resultFilesList.clear();
                        boolean isIndividual = radioSplitIndividual != null && radioSplitIndividual.isChecked();
                        String pagesText = editPages.getText() != null ? editPages.getText().toString().trim() : "";

                        if (isIndividual) {
                            List<Integer> targetPages = parsePagesString(pagesText);
                            resultFilesList = PdfEngine.splitPdfToIndividualPages(this, pdfUri, targetPages, outDir, baseName);
                        } else {
                            if (pagesText.isEmpty()) {
                                pagesText = "1-2, 3-4";
                            }
                            resultFilesList = PdfEngine.splitPdfByCustomRanges(this, pdfUri, pagesText, outDir, baseName);
                        }

                        if (!resultFilesList.isEmpty()) {
                            resultFile = resultFilesList.get(0);
                            for (File f : resultFilesList) {
                                recentFileRepository.addRecentFile(f, "Split PDF", null);
                            }
                        } else {
                            throw new IllegalStateException("Split operation did not generate any files.");
                        }
                        break;
                    case "COMPRESS":
                        resultFile = new File(outDir, "Compressed_" + timestamp + ".pdf");
                        float scale = 0.70f;
                        int quality = 70;
                        int id = radioGroupCompress.getCheckedRadioButtonId();
                        if (id == R.id.radioHighQuality) {
                            scale = 0.85f;
                            quality = 85;
                        } else if (id == R.id.radioLowQuality) {
                            scale = 0.50f;
                            quality = 55;
                        }
                        lastCompressionResult = PdfEngine.compressPdfWithStats(this, selectedFileUris.get(0), scale, quality, resultFile);
                        resultFile = lastCompressionResult.file;
                        break;
                    case "OCR":
                        List<Integer> ocrPages = null;
                        if (chipOcrCustomPages != null && chipOcrCustomPages.isChecked()) {
                            ocrPages = parsePagesString(editPages.getText().toString());
                        }
                        lastOcrResult = GeminiOcrEngine.performOcrOnPdf(
                                this,
                                selectedFileUris.get(0),
                                ocrPages,
                                null,
                                (current, total, status) -> runOnUiThread(() -> {
                                    if (txtResultDetails != null) {
                                        txtResultDetails.setText(status);
                                    }
                                })
                        );

                        if (lastOcrResult == null || (lastOcrResult.errorMessage != null && (lastOcrResult.fullExtractedText == null || lastOcrResult.fullExtractedText.isEmpty()))) {
                            String err = (lastOcrResult != null && lastOcrResult.errorMessage != null) ? lastOcrResult.errorMessage : "Unknown OCR error";
                            throw new Exception("OCR Processing failed: " + err);
                        }

                        int ocrFormatId = (radioGroupOcrFormat != null) ? radioGroupOcrFormat.getCheckedRadioButtonId() : R.id.radioOcrSearchablePdf;
                        if (ocrFormatId == R.id.radioOcrPlainText) {
                            resultFile = new File(outDir, "OCR_Text_" + timestamp + ".txt");
                            GeminiOcrEngine.createTextFile(lastOcrResult.fullExtractedText, resultFile);
                        } else if (ocrFormatId == R.id.radioOcrWord) {
                            resultFile = new File(outDir, "OCR_Document_" + timestamp + ".doc");
                            GeminiOcrEngine.createWordDocFromText(lastOcrResult.fullExtractedText, "OCR Scanned Document", resultFile);
                        } else {
                            // Default: Searchable PDF document
                            resultFile = new File(outDir, "Searchable_OCR_" + timestamp + ".pdf");
                            GeminiOcrEngine.createSearchablePdfFromText(lastOcrResult.fullExtractedText, "Searchable OCR Document", resultFile);
                        }
                        break;
                    case "IMG_TO_PDF":
                        resultFile = new File(outDir, "ImageDoc_" + timestamp + ".pdf");
                        PdfEngine.imagesToPdf(this, selectedFileUris, resultFile);
                        break;
                    case "TXT_TO_PDF":
                        resultFile = new File(outDir, "TextDoc_" + timestamp + ".pdf");
                        String bodyText = editTextToPdf.getText().toString();
                        if (bodyText.trim().isEmpty() && !selectedFileUris.isEmpty()) {
                            bodyText = PdfEngine.readTextFromUri(this, selectedFileUris.get(0));
                        }
                        if (bodyText.trim().isEmpty()) bodyText = "PDF2Go Generated Text Document.";
                        PdfEngine.textToPdf(this, "PDF2Go Exported Document", bodyText, resultFile);
                        break;
                    case "PDF_TO_IMG":
                        List<File> images = PdfEngine.pdfToImages(this, selectedFileUris.get(0), outDir);
                        if (!images.isEmpty()) resultFile = images.get(0);
                        break;
                    case "PDF_TO_TXT":
                        resultFile = new File(outDir, "Text_" + timestamp + ".txt");
                        PdfEngine.pdfToText(this, selectedFileUris.get(0), resultFile);
                        break;
                    case "PDF_TO_WORD":
                        resultFile = new File(outDir, "WordDoc_" + timestamp + ".doc");
                        String docName = selectedFileUris.get(0).getLastPathSegment();
                        if (docName == null || docName.isEmpty()) docName = "Converted Document";
                        PdfEngine.pdfToWord(this, selectedFileUris.get(0), docName, resultFile);
                        break;
                    case "ROTATE":
                        resultFile = new File(outDir, "Rotated_" + timestamp + ".pdf");
                        int degrees = 90;
                        int rotId = radioGroupRotate.getCheckedRadioButtonId();
                        if (rotId == R.id.radioRotate180) degrees = 180;
                        else if (rotId == R.id.radioRotate270) degrees = 270;
                        List<Integer> pagesToRotate = parsePagesString(editPages.getText().toString());
                        PdfEngine.rotatePdf(this, selectedFileUris.get(0), degrees, pagesToRotate, resultFile);
                        break;
                    case "WATERMARK":
                        resultFile = new File(outDir, "Watermarked_" + timestamp + ".pdf");
                        PdfEngine.WatermarkOptions wmOptions = new PdfEngine.WatermarkOptions();
                        wmOptions.type = watermarkType;
                        String wmInputText = (editWatermark != null && editWatermark.getText() != null)
                                ? editWatermark.getText().toString().trim() : "CONFIDENTIAL";
                        if (wmInputText.isEmpty()) wmInputText = "CONFIDENTIAL";
                        wmOptions.text = wmInputText;
                        wmOptions.color = watermarkColor;
                        wmOptions.opacity = watermarkOpacity;
                        wmOptions.position = watermarkPosition;
                        wmOptions.rotation = watermarkRotation;
                        wmOptions.imageUri = selectedWatermarkImageUri;
                        wmOptions.imageBitmap = selectedWatermarkBitmap;

                        PdfEngine.watermarkPdfWithOptions(this, selectedFileUris.get(0), wmOptions, resultFile);
                        break;
                    case "PROTECT":
                        resultFile = new File(outDir, "Protected_" + timestamp + ".pdf");
                        String pwd = editPassword.getText().toString();
                        if (pwd.isEmpty()) pwd = "1234";
                        PdfEngine.protectPdf(this, selectedFileUris.get(0), pwd, resultFile);
                        break;
                    case "UNLOCK":
                        resultFile = new File(outDir, "Unlocked_" + timestamp + ".pdf");
                        String unlockPwd = editPassword.getText().toString();
                        PdfEngine.protectPdf(this, selectedFileUris.get(0), unlockPwd, resultFile);
                        break;
                }

                runOnUiThread(() -> {
                    progressProcessing.setVisibility(View.GONE);
                    btnProcess.setEnabled(true);
                    if (resultFilesList != null && !resultFilesList.isEmpty()) {
                        cardResult.setVisibility(View.VISIBLE);
                        if (resultFilesList.size() > 1) {
                            txtResultStatus.setText("✓ Split Completed! (" + resultFilesList.size() + " files generated)");
                            txtResultDetails.setText("Created " + resultFilesList.size() + " separate PDF files in PDF2Go_Documents.");
                            if (txtResultFilesList != null) {
                                txtResultFilesList.setVisibility(View.VISIBLE);
                                StringBuilder sb = new StringBuilder();
                                for (int i = 0; i < resultFilesList.size(); i++) {
                                    File f = resultFilesList.get(i);
                                    sb.append(i + 1).append(". ").append(f.getName())
                                            .append(" (").append(f.length() / 1024).append(" KB)\n");
                                }
                                txtResultFilesList.setText(sb.toString().trim());
                            }
                            btnViewResult.setText("View Files (" + resultFilesList.size() + ")");
                            btnShareResult.setText("Share All (" + resultFilesList.size() + ")");
                        } else {
                            resultFile = resultFilesList.get(0);
                            txtResultStatus.setText("✓ Split Completed!");
                            txtResultDetails.setText("Saved as: " + resultFile.getName());
                            if (txtResultFilesList != null) txtResultFilesList.setVisibility(View.GONE);
                            btnViewResult.setText("View PDF");
                            btnShareResult.setText("Share");
                        }
                        Toast.makeText(this, "Split Completed Successfully!", Toast.LENGTH_SHORT).show();
                    } else if (resultFile != null && resultFile.exists()) {
                        recentFileRepository.addRecentFile(resultFile, toolTitle != null ? toolTitle : "PDF Tool", null);
                        cardResult.setVisibility(View.VISIBLE);
                        txtResultStatus.setText("✓ " + toolTitle + " Completed!");
                        if ("COMPRESS".equals(toolId) && lastCompressionResult != null) {
                            String origStr = PdfEngine.formatFileSize(lastCompressionResult.originalSizeBytes);
                            String compStr = PdfEngine.formatFileSize(lastCompressionResult.compressedSizeBytes);
                            int savedPercent = lastCompressionResult.reductionPercent;
                            StringBuilder compDetails = new StringBuilder();
                            compDetails.append("Saved as: ").append(resultFile.getName()).append("\n");
                            if (lastCompressionResult.originalSizeBytes > 0) {
                                compDetails.append("Original: ").append(origStr)
                                        .append(" → Compressed: ").append(compStr)
                                        .append(" (").append(savedPercent).append("% reduction, ")
                                        .append(lastCompressionResult.compressionRatioText).append(")");
                            } else {
                                compDetails.append("Compressed file size: ").append(compStr);
                            }
                            txtResultDetails.setText(compDetails.toString());
                        } else if ("WATERMARK".equals(toolId)) {
                            String typeDesc = (watermarkType == PdfEngine.WatermarkOptions.Type.TEXT)
                                    ? "Text: \"" + (editWatermark != null ? editWatermark.getText().toString() : "CONFIDENTIAL") + "\""
                                    : "Image Stamp";
                            String details = "Watermark: " + typeDesc + "\n" +
                                    "Position: " + watermarkPosition.name() +
                                    " | Rotation: " + (int) watermarkRotation + "°" +
                                    " | Opacity: " + (int) (watermarkOpacity * 100) + "%\n" +
                                    "Saved as: " + resultFile.getName() + " (" + PdfEngine.formatFileSize(resultFile.length()) + ")";
                            txtResultDetails.setText(details);
                        } else if ("OCR".equals(toolId) && lastOcrResult != null) {
                            String engineInfo = lastOcrResult.usedGeminiApi ? "Gemini 3.5 Flash Vision AI" : "Local Engine";
                            txtResultStatus.setText("✓ OCR Extraction Completed!");
                            String details = "Engine: " + engineInfo + "\n" +
                                    "Extracted: " + lastOcrResult.totalWords + " words across " + lastOcrResult.pagesProcessed + " page(s)\n" +
                                    "Saved as: " + resultFile.getName() + " (" + PdfEngine.formatFileSize(resultFile.length()) + ")";
                            txtResultDetails.setText(details);
                            showOcrWorkspace(lastOcrResult.fullExtractedText, lastOcrResult.totalWords, lastOcrResult.totalCharacters);
                        } else {
                            txtResultDetails.setText("Saved as: " + resultFile.getName());
                        }
                        if (txtResultFilesList != null) txtResultFilesList.setVisibility(View.GONE);
                        btnViewResult.setText("View PDF");
                        btnShareResult.setText("Share");
                        Toast.makeText(this, "Processing Successful!", Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(this, "Operation completed", Toast.LENGTH_SHORT).show();
                    }
                });

            } catch (Exception e) {
                runOnUiThread(() -> {
                    progressProcessing.setVisibility(View.GONE);
                    btnProcess.setEnabled(true);
                    Toast.makeText(this, "Processing error: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }

    private List<Integer> parsePagesString(String input) {
        List<Integer> list = new ArrayList<>();
        if (input == null || input.trim().isEmpty()) {
            return list;
        }

        String[] parts = input.split(",");
        for (String part : parts) {
            part = part.trim();
            if (part.contains("-")) {
                String[] range = part.split("-");
                if (range.length == 2) {
                    try {
                        int start = Integer.parseInt(range[0].trim());
                        int end = Integer.parseInt(range[1].trim());
                        for (int i = start; i <= end; i++) list.add(i);
                    } catch (Exception ignored) {}
                }
            } else {
                try {
                    list.add(Integer.parseInt(part));
                } catch (Exception ignored) {}
            }
        }

        return list;
    }

    private String getFileNameFromUri(Uri uri) {
        if (uri == null) return "Document";
        if ("file".equalsIgnoreCase(uri.getScheme())) {
            return uri.getLastPathSegment();
        }
        try (Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (nameIndex != -1) {
                    return cursor.getString(nameIndex);
                }
            }
        } catch (Exception ignored) {}
        return uri.getLastPathSegment() != null ? uri.getLastPathSegment() : "Document";
    }

    private void setupOcrEditorListeners() {
        if (editOcrSearch != null) {
            editOcrSearch.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
                @Override
                public void afterTextChanged(Editable s) {
                    performOcrSearch(s != null ? s.toString() : "");
                }
            });
        }

        if (btnOcrCopy != null) {
            btnOcrCopy.setOnClickListener(v -> {
                if (editOcrContent != null) {
                    String txt = editOcrContent.getText().toString();
                    ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    ClipData clip = ClipData.newPlainText("OCR Extracted Text", txt);
                    if (clipboard != null) {
                        clipboard.setPrimaryClip(clip);
                        Toast.makeText(this, "Copied text to clipboard!", Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }

        if (btnOcrSavePdf != null) {
            btnOcrSavePdf.setOnClickListener(v -> {
                if (editOcrContent != null) {
                    try {
                        String txt = editOcrContent.getText().toString();
                        File outDir = new File(getExternalFilesDir(null), "PDF2Go_Documents");
                        if (!outDir.exists()) outDir.mkdirs();
                        File pdfFile = new File(outDir, "Searchable_OCR_" + System.currentTimeMillis() + ".pdf");
                        GeminiOcrEngine.createSearchablePdfFromText(txt, "Searchable OCR Document", pdfFile);
                        recentFileRepository.addRecentFile(pdfFile, "Searchable PDF (OCR)", null);
                        resultFile = pdfFile;
                        txtResultDetails.setText("Saved searchable PDF: " + pdfFile.getName());
                        Toast.makeText(this, "Saved searchable PDF: " + pdfFile.getName(), Toast.LENGTH_LONG).show();
                    } catch (Exception e) {
                        Toast.makeText(this, "Error saving PDF: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }

        if (btnOcrSaveTxt != null) {
            btnOcrSaveTxt.setOnClickListener(v -> {
                if (editOcrContent != null) {
                    try {
                        String txt = editOcrContent.getText().toString();
                        File outDir = new File(getExternalFilesDir(null), "PDF2Go_Documents");
                        if (!outDir.exists()) outDir.mkdirs();
                        File txtFile = new File(outDir, "OCR_Extracted_" + System.currentTimeMillis() + ".txt");
                        GeminiOcrEngine.createTextFile(txt, txtFile);
                        recentFileRepository.addRecentFile(txtFile, "OCR Text (.txt)", null);
                        resultFile = txtFile;
                        txtResultDetails.setText("Saved text file: " + txtFile.getName());
                        Toast.makeText(this, "Saved text document: " + txtFile.getName(), Toast.LENGTH_LONG).show();
                    } catch (Exception e) {
                        Toast.makeText(this, "Error saving .txt: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }

        if (btnOcrSaveWord != null) {
            btnOcrSaveWord.setOnClickListener(v -> {
                if (editOcrContent != null) {
                    try {
                        String txt = editOcrContent.getText().toString();
                        File outDir = new File(getExternalFilesDir(null), "PDF2Go_Documents");
                        if (!outDir.exists()) outDir.mkdirs();
                        File docFile = new File(outDir, "OCR_Document_" + System.currentTimeMillis() + ".doc");
                        GeminiOcrEngine.createWordDocFromText(txt, "OCR Scanned Document", docFile);
                        recentFileRepository.addRecentFile(docFile, "OCR Word (.doc)", null);
                        resultFile = docFile;
                        txtResultDetails.setText("Saved Word document: " + docFile.getName());
                        Toast.makeText(this, "Saved Word document: " + docFile.getName(), Toast.LENGTH_LONG).show();
                    } catch (Exception e) {
                        Toast.makeText(this, "Error saving .doc: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }

        if (btnOcrShareText != null) {
            btnOcrShareText.setOnClickListener(v -> {
                if (editOcrContent != null) {
                    Intent shareIntent = new Intent(Intent.ACTION_SEND);
                    shareIntent.setType("text/plain");
                    shareIntent.putExtra(Intent.EXTRA_TEXT, editOcrContent.getText().toString());
                    startActivity(Intent.createChooser(shareIntent, "Share Extracted Text"));
                }
            });
        }
    }

    private void showOcrWorkspace(String text, int words, int chars) {
        if (cardOcrEditor == null) return;
        cardOcrEditor.setVisibility(View.VISIBLE);
        if (editOcrContent != null) {
            editOcrContent.setText(text != null ? text : "");
        }
        if (txtOcrStatsBadge != null) {
            txtOcrStatsBadge.setText(words + " words • " + chars + " chars");
        }
        if (editOcrSearch != null) {
            editOcrSearch.setText("");
        }
        if (txtOcrSearchCount != null) {
            txtOcrSearchCount.setVisibility(View.GONE);
        }
    }

    private void performOcrSearch(String query) {
        if (editOcrContent == null) return;
        String fullText = editOcrContent.getText().toString();
        if (query == null || query.trim().isEmpty()) {
            if (txtOcrSearchCount != null) txtOcrSearchCount.setVisibility(View.GONE);
            return;
        }

        String lowerText = fullText.toLowerCase();
        String lowerQuery = query.toLowerCase().trim();
        SpannableStringBuilder ssb = new SpannableStringBuilder(fullText);

        int count = 0;
        int idx = 0;
        int firstPos = -1;

        while ((idx = lowerText.indexOf(lowerQuery, idx)) != -1) {
            int end = idx + lowerQuery.length();
            ssb.setSpan(new BackgroundColorSpan(Color.parseColor("#FFF59D")), idx, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            ssb.setSpan(new ForegroundColorSpan(Color.parseColor("#000000")), idx, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (firstPos == -1) firstPos = idx;
            count++;
            idx = end;
        }

        editOcrContent.setText(ssb);
        if (firstPos != -1 && firstPos <= editOcrContent.length()) {
            editOcrContent.setSelection(firstPos);
        }

        if (txtOcrSearchCount != null) {
            txtOcrSearchCount.setVisibility(View.VISIBLE);
            txtOcrSearchCount.setText(count == 0 ? "No matches found" : count + " match" + (count == 1 ? "" : "es") + " found");
        }
    }
}

package com.example;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.util.Collections;
import java.util.List;

public class MergeFilesAdapter extends RecyclerView.Adapter<MergeFilesAdapter.ViewHolder> {

    public interface OnMergeListChangeListener {
        void onListChanged(List<MergePdfItem> items);
    }

    public static class MergePdfItem {
        public Uri uri;
        public String fileName;
        public int pageCount;
        public long sizeBytes;

        public MergePdfItem(Uri uri, String fileName, int pageCount, long sizeBytes) {
            this.uri = uri;
            this.fileName = fileName;
            this.pageCount = pageCount;
            this.sizeBytes = sizeBytes;
        }

        public String getFormattedSize() {
            if (sizeBytes <= 0) return "";
            if (sizeBytes < 1024) return sizeBytes + " B";
            if (sizeBytes < 1024 * 1024) return String.format("%.1f KB", sizeBytes / 1024f);
            return String.format("%.1f MB", sizeBytes / (1024f * 1024f));
        }

        public String getDetailsText() {
            StringBuilder sb = new StringBuilder();
            if (pageCount > 0) {
                sb.append(pageCount).append(pageCount == 1 ? " page" : " pages");
            }
            String size = getFormattedSize();
            if (!size.isEmpty()) {
                if (sb.length() > 0) sb.append(" • ");
                sb.append(size);
            }
            return sb.length() > 0 ? sb.toString() : "PDF Document";
        }
    }

    private final List<MergePdfItem> itemList;
    private final OnMergeListChangeListener listener;

    public MergeFilesAdapter(List<MergePdfItem> itemList, OnMergeListChangeListener listener) {
        this.itemList = itemList;
        this.listener = listener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_merge_pdf_file, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        MergePdfItem item = itemList.get(position);

        holder.txtItemIndex.setText(String.valueOf(position + 1));
        holder.txtFileName.setText(item.fileName);
        holder.txtFileDetails.setText(item.getDetailsText());

        // Enable/disable move buttons based on position
        holder.btnMoveUp.setEnabled(position > 0);
        holder.btnMoveUp.setAlpha(position > 0 ? 1.0f : 0.3f);

        holder.btnMoveDown.setEnabled(position < itemList.size() - 1);
        holder.btnMoveDown.setAlpha(position < itemList.size() - 1 ? 1.0f : 0.3f);

        holder.btnMoveUp.setOnClickListener(v -> {
            int currentPos = holder.getAdapterPosition();
            if (currentPos > 0) {
                Collections.swap(itemList, currentPos, currentPos - 1);
                notifyItemMoved(currentPos, currentPos - 1);
                notifyItemRangeChanged(currentPos - 1, 2);
                if (listener != null) listener.onListChanged(itemList);
            }
        });

        holder.btnMoveDown.setOnClickListener(v -> {
            int currentPos = holder.getAdapterPosition();
            if (currentPos < itemList.size() - 1 && currentPos >= 0) {
                Collections.swap(itemList, currentPos, currentPos + 1);
                notifyItemMoved(currentPos, currentPos + 1);
                notifyItemRangeChanged(currentPos, 2);
                if (listener != null) listener.onListChanged(itemList);
            }
        });

        holder.btnRemoveItem.setOnClickListener(v -> {
            int currentPos = holder.getAdapterPosition();
            if (currentPos >= 0 && currentPos < itemList.size()) {
                itemList.remove(currentPos);
                notifyItemRemoved(currentPos);
                notifyItemRangeChanged(currentPos, itemList.size() - currentPos);
                if (listener != null) listener.onListChanged(itemList);
            }
        });
    }

    public void onItemMove(int fromPosition, int toPosition) {
        if (fromPosition < toPosition) {
            for (int i = fromPosition; i < toPosition; i++) {
                Collections.swap(itemList, i, i + 1);
            }
        } else {
            for (int i = fromPosition; i > toPosition; i--) {
                Collections.swap(itemList, i, i - 1);
            }
        }
        notifyItemMoved(fromPosition, toPosition);
        notifyItemRangeChanged(Math.min(fromPosition, toPosition), Math.abs(fromPosition - toPosition) + 1);
        if (listener != null) listener.onListChanged(itemList);
    }

    @Override
    public int getItemCount() {
        return itemList.size();
    }

    public static MergePdfItem createItemFromUri(Context context, Uri uri) {
        String displayName = "Document.pdf";
        long size = 0;
        int pages = 0;

        try {
            ContentResolver resolver = context.getContentResolver();
            try (Cursor cursor = resolver.query(uri, null, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    int nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if (nameIndex != -1) {
                        displayName = cursor.getString(nameIndex);
                    }
                    int sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE);
                    if (sizeIndex != -1) {
                        size = cursor.getLong(sizeIndex);
                    }
                }
            }

            if (displayName == null || displayName.isEmpty()) {
                displayName = uri.getLastPathSegment();
            }

            // Estimate / count pages
            try (ParcelFileDescriptor pfd = resolver.openFileDescriptor(uri, "r")) {
                if (pfd != null) {
                    try (PdfRenderer renderer = new PdfRenderer(pfd)) {
                        pages = renderer.getPageCount();
                    }
                }
            } catch (Exception ignored) {}

        } catch (Exception e) {
            if (displayName == null) displayName = "Document.pdf";
        }

        return new MergePdfItem(uri, displayName != null ? displayName : "Document.pdf", pages, size);
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView txtItemIndex;
        TextView txtFileName;
        TextView txtFileDetails;
        ImageButton btnMoveUp;
        ImageButton btnMoveDown;
        ImageButton btnRemoveItem;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            txtItemIndex = itemView.findViewById(R.id.txtItemIndex);
            txtFileName = itemView.findViewById(R.id.txtFileName);
            txtFileDetails = itemView.findViewById(R.id.txtFileDetails);
            btnMoveUp = itemView.findViewById(R.id.btnMoveUp);
            btnMoveDown = itemView.findViewById(R.id.btnMoveDown);
            btnRemoveItem = itemView.findViewById(R.id.btnRemoveItem);
        }
    }
}

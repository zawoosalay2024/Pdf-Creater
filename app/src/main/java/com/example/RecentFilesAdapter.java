package com.example;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.db.RecentFileEntity;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class RecentFilesAdapter extends RecyclerView.Adapter<RecentFilesAdapter.FileViewHolder> {

    public interface OnFileActionListener {
        void onFileClick(File file);
        void onShareClick(File file);
    }

    private List<RecentFileEntity> recentList;
    private OnFileActionListener listener;

    public RecentFilesAdapter(List<RecentFileEntity> recentList, OnFileActionListener listener) {
        this.recentList = recentList;
        this.listener = listener;
    }

    public void setRecentFiles(List<RecentFileEntity> newEntities) {
        this.recentList = newEntities;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public FileViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_recent_file, parent, false);
        return new FileViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull FileViewHolder holder, int position) {
        RecentFileEntity entity = recentList.get(position);
        File file = new File(entity.getFilePath());

        holder.txtName.setText(entity.getFileName());

        long sizeKb = entity.getFileSize() / 1024;
        String sizeStr = sizeKb > 1024 ? String.format(Locale.US, "%.1f MB", sizeKb / 1024.0) : sizeKb + " KB";
        String dateStr = new SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault()).format(new Date(entity.getTimestamp()));

        String toolInfo = (entity.getToolName() != null && !entity.getToolName().isEmpty())
                ? " • " + entity.getToolName()
                : "";

        holder.txtDetails.setText(sizeStr + " • " + dateStr + toolInfo);

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onFileClick(file);
        });

        holder.btnShare.setOnClickListener(v -> {
            if (listener != null) listener.onShareClick(file);
        });
    }

    @Override
    public int getItemCount() {
        return recentList != null ? recentList.size() : 0;
    }

    static class FileViewHolder extends RecyclerView.ViewHolder {
        TextView txtName, txtDetails;
        ImageButton btnShare;

        public FileViewHolder(@NonNull View itemView) {
            super(itemView);
            txtName = itemView.findViewById(R.id.txtFileName);
            txtDetails = itemView.findViewById(R.id.txtFileDetails);
            btnShare = itemView.findViewById(R.id.btnShareFile);
        }
    }
}


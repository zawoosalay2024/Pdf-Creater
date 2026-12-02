package com.example.db;

import android.content.Context;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class RecentFileRepository {

    private final RecentFileDao dao;
    private final ExecutorService executor;

    public interface Callback<T> {
        void onResult(T result);
    }

    public RecentFileRepository(Context context) {
        AppDatabase db = AppDatabase.getInstance(context);
        this.dao = db.recentFileDao();
        this.executor = Executors.newSingleThreadExecutor();
    }

    public void getAllRecentFiles(Callback<List<RecentFileEntity>> callback) {
        executor.execute(() -> {
            List<RecentFileEntity> list = dao.getAllRecentFilesSync();
            if (callback != null) {
                callback.onResult(list);
            }
        });
    }

    public void addRecentFile(File file, String toolName, Callback<Boolean> callback) {
        if (file == null || !file.exists()) {
            if (callback != null) callback.onResult(false);
            return;
        }

        executor.execute(() -> {
            RecentFileEntity existing = dao.getRecentFileByPath(file.getAbsolutePath());
            String lowerName = file.getName().toLowerCase();
            String fileType = "PDF";
            if (lowerName.endsWith(".png")) fileType = "PNG";
            else if (lowerName.endsWith(".doc") || lowerName.endsWith(".docx")) fileType = "DOC";
            else if (lowerName.endsWith(".txt")) fileType = "TXT";
            long id = existing != null ? existing.getId() : 0;

            RecentFileEntity entity = new RecentFileEntity(
                    id,
                    file.getAbsolutePath(),
                    file.getName(),
                    file.length(),
                    fileType,
                    toolName,
                    System.currentTimeMillis()
            );

            dao.insertSync(entity);
            if (callback != null) callback.onResult(true);
        });
    }

    public void deleteRecentFile(String filePath, Callback<Boolean> callback) {
        executor.execute(() -> {
            dao.deleteByPathSync(filePath);
            File file = new File(filePath);
            if (file.exists()) {
                file.delete();
            }
            if (callback != null) callback.onResult(true);
        });
    }

    public void clearAllRecentFiles(boolean deleteFilesFromDisk, Callback<Boolean> callback) {
        executor.execute(() -> {
            if (deleteFilesFromDisk) {
                List<RecentFileEntity> allFiles = dao.getAllRecentFilesSync();
                for (RecentFileEntity entity : allFiles) {
                    File file = new File(entity.getFilePath());
                    if (file.exists()) {
                        file.delete();
                    }
                }
            }
            dao.clearAllSync();
            if (callback != null) callback.onResult(true);
        });
    }

    public void syncWithDirectory(File directory, Callback<List<RecentFileEntity>> callback) {
        executor.execute(() -> {
            if (directory != null && directory.exists() && directory.isDirectory()) {
                File[] files = directory.listFiles((dir, name) -> {
                    String lower = name.toLowerCase();
                    return lower.endsWith(".pdf") || lower.endsWith(".png") || lower.endsWith(".doc") || lower.endsWith(".txt");
                });
                if (files != null) {
                    for (File file : files) {
                        RecentFileEntity existing = dao.getRecentFileByPath(file.getAbsolutePath());
                        if (existing == null) {
                            String lowerName = file.getName().toLowerCase();
                            String fileType = "PDF";
                            if (lowerName.endsWith(".png")) fileType = "PNG";
                            else if (lowerName.endsWith(".doc") || lowerName.endsWith(".docx")) fileType = "DOC";
                            else if (lowerName.endsWith(".txt")) fileType = "TXT";
                            String toolName = "Processed File";
                            if (file.getName().startsWith("Merged_")) toolName = "Merge PDF";
                            else if (file.getName().startsWith("Split_")) toolName = "Split PDF";
                            else if (file.getName().startsWith("Compressed_")) toolName = "Compress PDF";
                            else if (file.getName().startsWith("Edited_")) toolName = "Edit PDF";
                            else if (file.getName().startsWith("Reordered_")) toolName = "Reorder Pages";
                            else if (file.getName().startsWith("Watermarked_")) toolName = "Watermark PDF";
                            else if (file.getName().startsWith("Protected_")) toolName = "Protect PDF";
                            else if (file.getName().startsWith("Unlocked_")) toolName = "Unlock PDF";
                            else if (file.getName().startsWith("Rotated_")) toolName = "Rotate PDF";
                            else if (file.getName().startsWith("Scan_")) toolName = "Document Scan";
                            else if (file.getName().startsWith("Typed_")) toolName = "Handwriting to Typed";

                            dao.insertSync(new RecentFileEntity(
                                    0,
                                    file.getAbsolutePath(),
                                    file.getName(),
                                    file.length(),
                                    fileType,
                                    toolName,
                                    file.lastModified()
                            ));
                        }
                    }
                }
            }
            List<RecentFileEntity> list = dao.getAllRecentFilesSync();
            if (callback != null) callback.onResult(list);
        });
    }
}

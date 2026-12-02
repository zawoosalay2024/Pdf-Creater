package com.example.db;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "recent_files")
public class RecentFileEntity {

    @PrimaryKey(autoGenerate = true)
    private long id;

    private String filePath;
    private String fileName;
    private long fileSize;
    private String fileType;
    private String toolName;
    private long timestamp;

    public RecentFileEntity(long id, String filePath, String fileName, long fileSize, String fileType, String toolName, long timestamp) {
        this.id = id;
        this.filePath = filePath;
        this.fileName = fileName;
        this.fileSize = fileSize;
        this.fileType = fileType;
        this.toolName = toolName != null ? toolName : "";
        this.timestamp = timestamp;
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getFilePath() {
        return filePath;
    }

    public void setFilePath(String filePath) {
        this.filePath = filePath;
    }

    public String getFileName() {
        return fileName;
    }

    public void setFileName(String fileName) {
        this.fileName = fileName;
    }

    public long getFileSize() {
        return fileSize;
    }

    public void setFileSize(long fileSize) {
        this.fileSize = fileSize;
    }

    public String getFileType() {
        return fileType;
    }

    public void setFileType(String fileType) {
        this.fileType = fileType;
    }

    public String getToolName() {
        return toolName;
    }

    public void setToolName(String toolName) {
        this.toolName = toolName;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }
}

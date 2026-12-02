package com.example.db;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface RecentFileDao {

    @Query("SELECT * FROM recent_files ORDER BY timestamp DESC")
    List<RecentFileEntity> getAllRecentFilesSync();

    @Query("SELECT * FROM recent_files WHERE filePath = :path LIMIT 1")
    RecentFileEntity getRecentFileByPath(String path);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertSync(RecentFileEntity recentFile);

    @Query("DELETE FROM recent_files WHERE filePath = :path")
    void deleteByPathSync(String path);

    @Query("DELETE FROM recent_files")
    void clearAllSync();
}

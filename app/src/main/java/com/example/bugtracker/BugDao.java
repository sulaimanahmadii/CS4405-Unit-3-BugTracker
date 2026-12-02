package com.example.bugtracker;
import androidx.room.*;
import androidx.lifecycle.LiveData;
import java.util.List;
@Dao
public interface BugDao {
 @Query("SELECT * FROM bugs WHERE deleted = 0 ORDER BY dirty DESC, title COLLATE NOCASE") LiveData<List<Bug>> observe();
 @Query("SELECT COUNT(*) FROM bugs WHERE dirty = 1") LiveData<Integer> pendingCount();
 @Query("SELECT * FROM bugs WHERE id = :id") Bug get(String id);
 @Query("SELECT * FROM bugs WHERE dirty = 1") List<Bug> pending();
 @Insert(onConflict = OnConflictStrategy.REPLACE) void put(Bug bug);
 @Query("UPDATE bugs SET dirty = 0, version = :version WHERE id = :id AND revision = :revision") int acknowledge(String id, String revision, long version);
}

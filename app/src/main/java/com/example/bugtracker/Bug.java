package com.example.bugtracker;
import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ColumnInfo;
import androidx.room.PrimaryKey;
@Entity(tableName = "bugs")
public class Bug {
    @PrimaryKey @NonNull public String id = "";
    @NonNull public String title = "";
    @NonNull public String description = "";
    @NonNull public String status = "Open";
    @NonNull public String priority = "Medium";
    @NonNull public String revision = "";
    @ColumnInfo(defaultValue = "0") public long createdAt = System.currentTimeMillis();
    public long version = 0;
    public boolean deleted = false;
    public boolean dirty = true;
}

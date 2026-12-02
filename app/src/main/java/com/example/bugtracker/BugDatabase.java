package com.example.bugtracker;
import android.content.Context;
import androidx.room.*;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.annotation.NonNull;
@Database(entities = {Bug.class}, version = 2, exportSchema = false)
public abstract class BugDatabase extends RoomDatabase {
 public abstract BugDao bugs();
 public static final Migration MIGRATION_1_2 = new Migration(1, 2) {
  @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
   db.execSQL("ALTER TABLE bugs ADD COLUMN createdAt INTEGER NOT NULL DEFAULT 0");
  }
 };
 private static volatile BugDatabase instance;
 public static BugDatabase get(Context context) {
  if (instance == null) synchronized (BugDatabase.class) {
   if (instance == null) instance = Room.databaseBuilder(context.getApplicationContext(), BugDatabase.class, "bugtracker.db").addMigrations(MIGRATION_1_2).build();
  }
  return instance;
 }
}

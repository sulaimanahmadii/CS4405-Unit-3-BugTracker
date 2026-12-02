package com.example.bugtracker;
import android.content.Context;
import androidx.room.*;
@Database(entities = {Bug.class}, version = 1, exportSchema = false)
public abstract class BugDatabase extends RoomDatabase {
 public abstract BugDao bugs();
 private static volatile BugDatabase instance;
 public static BugDatabase get(Context context) {
  if (instance == null) synchronized (BugDatabase.class) {
   if (instance == null) instance = Room.databaseBuilder(context.getApplicationContext(), BugDatabase.class, "bugtracker.db").build();
  }
  return instance;
 }
}

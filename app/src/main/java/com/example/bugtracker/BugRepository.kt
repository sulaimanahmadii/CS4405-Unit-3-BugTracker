package com.example.bugtracker

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

class BugRepository(context: Context) {
    private val db = BugDatabase.get(context)
    val bugs = db.bugs().observe()
    val pendingCount = db.bugs().pendingCount()
    suspend fun save(id: String?, title: String, description: String, status: String, priority: String) = withContext(Dispatchers.IO) {
        require(title.isNotBlank()) { "Enter a title" }
        db.runInTransaction {
            val bug = id?.let { db.bugs().get(it) } ?: Bug().apply { this.id = UUID.randomUUID().toString() }
            bug.title = title.trim(); bug.description = description.trim()
            bug.status = status; bug.priority = priority
            bug.revision = UUID.randomUUID().toString(); bug.dirty = true; bug.deleted = false
            db.bugs().put(bug)
        }
    }
    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        db.runInTransaction {
            db.bugs().get(id)?.let {
                it.deleted = true; it.dirty = true; it.revision = UUID.randomUUID().toString()
                db.bugs().put(it)
            }
        }
    }
}

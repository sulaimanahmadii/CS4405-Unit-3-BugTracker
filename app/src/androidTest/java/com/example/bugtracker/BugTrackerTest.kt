package com.example.bugtracker

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import android.content.Context
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class BugTrackerTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    @Test fun roomCrudAndStaleAcknowledgement() {
        val db = Room.inMemoryDatabaseBuilder(context, BugDatabase::class.java).build()
        try {
            val bug = Bug().apply { id = "test"; title = "Crash"; revision = "one" }
            db.bugs().put(bug)
            assertEquals("Crash", db.bugs().get("test").title)
            assertTrue(db.bugs().get("test").createdAt > 0)
            val created = db.bugs().get("test").createdAt
            bug.title = "Updated"; bug.revision = "two"; db.bugs().put(bug)
            assertEquals(created, db.bugs().get("test").createdAt)
            assertEquals(0, db.bugs().acknowledge("test", "one", 1))
            assertTrue(db.bugs().get("test").dirty)
            assertEquals(1, db.bugs().acknowledge("test", "two", 2))
            assertFalse(db.bugs().get("test").dirty)
            bug.deleted = true; bug.dirty = true; bug.revision = "three"; db.bugs().put(bug)
            assertTrue(db.bugs().get("test").deleted)
            assertEquals(1, db.bugs().pending().size)
        } finally { db.close() }
    }
    @Test fun retrofitRealServerBidirectionalSync() = runBlocking {
        val db = BugDatabase.get(context)
        val repo = BugRepository(context)
        val id = UUID.randomUUID().toString()
        val bug = Bug().apply { this.id = id; title = "Integration test"; revision = UUID.randomUUID().toString() }
        db.bugs().put(bug)
        Sync.run(context)
        assertFalse(db.bugs().get(id).dirty)
        assertEquals(bug.createdAt, Sync.api.list().first { it.id == id }.createdAt)
        assertTrue(Sync.api.list().any { it.id == id && it.title == "Integration test" })
        val remote = Sync.api.list().first { it.id == id }
        remote.title = "Changed on backend"; remote.revision = UUID.randomUUID().toString()
        Sync.api.put(id, remote)
        Sync.run(context)
        assertEquals("Changed on backend", db.bugs().get(id).title)
        repo.save(id, "Updated locally", "steps", "Closed", "High")
        Sync.run(context)
        assertEquals("Updated locally", Sync.api.list().first { it.id == id }.title)
        repo.delete(id)
        assertTrue(db.bugs().get(id).dirty)
        Sync.run(context)
        assertTrue(Sync.api.list().first { it.id == id }.deleted)
        assertFalse(db.bugs().get(id).dirty)
    }
    @Test fun pendingLocalEditWinsDuringDownload() = runBlocking {
        val id = UUID.randomUUID().toString()
        val db = BugDatabase.get(context)
        val original = Bug().apply { this.id = id; title = "Original"; revision = "first" }
        db.bugs().put(original)
        val fake = object : BugApi {
            override suspend fun put(id: String, bug: Bug): Bug {
                val newer = Bug().apply { this.id = id; title = "New local edit"; revision = "second" }
                db.bugs().put(newer)
                return bug.apply { version = 1 }
            }
            override suspend fun list() = listOf(Bug().apply { this.id = id; title = "Remote old edit"; version = 1 })
        }
        Sync.run(context, fake)
        assertEquals("New local edit", db.bugs().get(id).title)
        assertTrue(db.bugs().get(id).dirty)
        BugRepository(context).delete(id)
        Sync.run(context)
    }
    @Test fun migratesLegacyDatabaseWithoutLosingBugs() {
        val name = "migration-${UUID.randomUUID()}.db"
        val file = context.getDatabasePath(name)
        file.parentFile!!.mkdirs()
        android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            old.execSQL("CREATE TABLE bugs (id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, description TEXT NOT NULL, status TEXT NOT NULL, priority TEXT NOT NULL, revision TEXT NOT NULL, version INTEGER NOT NULL, deleted INTEGER NOT NULL, dirty INTEGER NOT NULL)")
            old.execSQL("INSERT INTO bugs VALUES ('legacy','Preserved issue','','Open','Medium','old',0,0,1)")
            old.version = 1
        }
        val migrated = Room.databaseBuilder(context, BugDatabase::class.java, name).addMigrations(BugDatabase.MIGRATION_1_2).build()
        try {
            assertEquals("Preserved issue", migrated.bugs().get("legacy").title)
            assertEquals(0L, migrated.bugs().get("legacy").createdAt)
            assertTrue(migrated.bugs().get("legacy").dirty)
        } finally { migrated.close(); context.deleteDatabase(name) }
    }

}

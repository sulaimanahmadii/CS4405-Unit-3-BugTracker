package com.example.bugtracker

import android.content.Context
import android.os.Bundle
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.work.WorkManager
import com.example.bugtracker.ui.theme.BugTrackerTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Sync.periodic(this)
        Sync.enqueue(this)
        setContent { BugTrackerTheme { BugTracker() } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BugTracker() {
    val context = LocalContext.current
    val repo = remember { BugRepository(context) }
    val bugs by repo.bugs.observeAsState(emptyList())
    val work by WorkManager.getInstance(context).getWorkInfosForUniqueWorkLiveData("bug-sync").observeAsState(emptyList())
    val drafts = remember { context.getSharedPreferences("draft", Context.MODE_PRIVATE) }
    var title by rememberSaveable { mutableStateOf(drafts.getString("title", "") ?: "") }
    var description by rememberSaveable { mutableStateOf(drafts.getString("description", "") ?: "") }
    var status by rememberSaveable { mutableStateOf(drafts.getString("status", "Open") ?: "Open") }
    var priority by rememberSaveable { mutableStateOf(drafts.getString("priority", "Medium") ?: "Medium") }
    var editId by rememberSaveable { mutableStateOf(drafts.getString("id", null)) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var deleteId by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    fun persist() { drafts.edit().putString("title", title).putString("description", description)
        .putString("status", status).putString("priority", priority).putString("id", editId).apply() }
    fun reset() { title = ""; description = ""; editId = null; status = "Open"; priority = "Medium"; persist() }
    val pending by repo.pendingCount.observeAsState(0)
    Scaffold(topBar = { TopAppBar(title = { Text("CS4405 - Unit 3 - BugTracker") }, actions = {
        TextButton(onClick = { Sync.enqueue(context) }) { Text("Sync now") }
    }) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Text("Offline first · $pending pending", style = MaterialTheme.typography.titleMedium)
                val active = work.any { !it.state.isFinished }
                Text(if (active && work.any { it.runAttemptCount > 0 }) "Server unavailable — automatic retry queued" else if (active) "Sync queued / running — retries automatically" else context.getSharedPreferences("sync", Context.MODE_PRIVATE).getString("message", "Ready to sync") ?: "Ready", style = MaterialTheme.typography.bodySmall)
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (editId == null) "Report a bug" else "Edit bug", style = MaterialTheme.typography.titleLarge)
                        OutlinedTextField(title, { title = it; persist() }, label = { Text("Title") }, modifier = Modifier.fillMaxWidth(), enabled = !busy, singleLine = true)
                        OutlinedTextField(description, { description = it; persist() }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth(), enabled = !busy, minLines = 2)
                        Text("Status")
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Open", "In progress", "Closed").forEach { value ->
                                FilterChip(status == value, { status = value; persist() }, label = { Text(value) })
                            }
                        }
                        Text("Priority")
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Low", "Medium", "High").forEach { value ->
                                FilterChip(priority == value, { priority = value; persist() }, label = { Text(value) })
                            }
                        }
                        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(enabled = !busy && title.isNotBlank(), onClick = {
                                busy = true; error = null
                                scope.launch {
                                    try { repo.save(editId, title, description, status, priority); reset(); Sync.enqueue(context) }
                                    catch (e: Exception) { error = e.message ?: "Could not save" }
                                    finally { busy = false }
                                }
                            }) { Text(if (editId == null) "Save bug" else "Save changes") }
                            TextButton(onClick = { reset() }) { Text("Clear draft") }
                        }
                        Text("Draft saved on this device", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item { Text("Bugs (${bugs.size})", style = MaterialTheme.typography.titleLarge) }
            if (bugs.isEmpty()) item { Text("No bugs yet. Create one above; it works offline.") }
            items(bugs, key = { it.id }) { bug ->
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(bug.title, style = MaterialTheme.typography.titleMedium)
                        Text(if (bug.createdAt > 0) "Created " + DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(bug.createdAt)) else "Creation date unavailable (legacy record)", style = MaterialTheme.typography.bodySmall)
                        if (bug.description.isNotEmpty()) Text(bug.description)
                        Text("${bug.status} · ${bug.priority} · ${if (bug.dirty) "Pending sync" else "Synced"}", style = MaterialTheme.typography.bodySmall)
                        Row {
                            TextButton(onClick = { editId = bug.id; title = bug.title; description = bug.description; status = bug.status; priority = bug.priority; persist() }) { Text("Edit") }
                            TextButton(onClick = { deleteId = bug.id }) { Text("Delete") }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
    deleteId?.let { id -> AlertDialog(onDismissRequest = { deleteId = null }, title = { Text("Delete this bug?") },
        text = { Text("This deletion will sync when the server is available.") },
        confirmButton = { TextButton(onClick = {
            deleteId = null
            scope.launch { try { repo.delete(id); if (editId == id) reset(); Sync.enqueue(context) } catch (e: Exception) { error = e.message } }
        }) { Text("Delete bug") } }, dismissButton = { TextButton(onClick = { deleteId = null }) { Text("Cancel") } }) }
}

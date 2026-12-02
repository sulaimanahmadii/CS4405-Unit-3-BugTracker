package com.example.bugtracker

import android.content.Context
import androidx.work.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.*
import java.io.IOException
import java.util.concurrent.TimeUnit

interface BugApi {
    @GET("bugs") suspend fun list(): List<Bug>
    @PUT("bugs/{id}") suspend fun put(@Path("id") id: String, @Body bug: Bug): Bug
}

object Sync {
    // adb reverse tcp:8765 tcp:8765 connects the emulator/device to the local demo server.
    val api: BugApi by lazy {
        Retrofit.Builder().baseUrl("http://127.0.0.1:8765/")
            .addConverterFactory(GsonConverterFactory.create()).build().create(BugApi::class.java)
    }
    fun enqueue(context: Context) {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS).build()
        WorkManager.getInstance(context).enqueueUniqueWork("bug-sync", ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }
    fun periodic(context: Context) {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("bug-sync-periodic", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
    }
    suspend fun run(context: Context, api: BugApi = this.api) = withContext(Dispatchers.IO) {
        val db = BugDatabase.get(context)
        for (pending in db.bugs().pending()) {
            val response = api.put(pending.id, pending)
            // A newer edit made during the request must stay pending.
            db.bugs().acknowledge(pending.id, pending.revision, response.version)
        }
        for (remote in api.list()) db.runInTransaction {
            val local = db.bugs().get(remote.id)
            if (local == null || (!local.dirty && remote.version >= local.version)) {
                remote.dirty = false
                db.bugs().put(remote)
            }
        }
    }
}

class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences("sync", Context.MODE_PRIVATE)
        return try {
            Sync.run(applicationContext)
            prefs.edit().putString("message", "Synced successfully").apply()
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            prefs.edit().putString("message", "Server unavailable — retry queued").apply()
            Result.retry()
        } catch (e: HttpException) {
            val retry = e.code() == 408 || e.code() == 429 || e.code() >= 500
            prefs.edit().putString("message", if (retry) "Server error — retry queued" else "Sync rejected (HTTP ${e.code()}). Check server.").apply()
            if (retry) Result.retry() else Result.failure()
        } catch (e: Exception) {
            prefs.edit().putString("message", "Sync failed: ${e.javaClass.simpleName}").apply()
            Result.failure()
        }
    }
}

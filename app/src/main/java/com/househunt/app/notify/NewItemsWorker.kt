package com.househunt.app.notify

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.househunt.app.sync.HuntSync
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

/**
 * Every ~15 minutes, while the app is closed, checks the shared hunt for houses and comments
 * the partner added, and shows a notification. Free: no server needed.
 */
class NewItemsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val prefs = ctx.getSharedPreferences("hunt", Context.MODE_PRIVATE)
        val code = prefs.getString("code", null) ?: return Result.success()
        val me = prefs.getString("name", "").orEmpty()
        val app = HuntSync.firebaseApp(ctx) ?: return Result.success()
        return try {
            val auth = FirebaseAuth.getInstance(app)
            if (auth.currentUser == null) auth.signInAnonymously().await()
            val db = FirebaseFirestore.getInstance(app)
            val hunt = db.collection("hunts").document(code)
            // First run: start from now, so old houses don't all pop up.
            val since = prefs.getLong("bgSince", 0L).takeIf { it > 0 } ?: System.currentTimeMillis().also {
                prefs.edit().putLong("bgSince", it).apply()
                return Result.success()
            }
            var newest = since
            val houses = hunt.collection("houses").whereGreaterThan("createdAt", since).get(Source.SERVER).await()
            for (d in houses.documents) {
                val by = d.getString("addedBy").orEmpty()
                newest = maxOf(newest, d.getLong("createdAt") ?: 0L)
                if (d.getBoolean("deleted") == true || by == me) continue
                val title = d.getString("title").orEmpty().ifBlank { d.getString("address").orEmpty().ifBlank { "בית חדש" } }
                Notify.newHouse(ctx, d.id, by, title)
            }
            val comments = hunt.collection("comments").whereGreaterThan("at", since).get(Source.SERVER).await()
            for (d in comments.documents) {
                val by = d.getString("by").orEmpty()
                newest = maxOf(newest, d.getLong("at") ?: 0L)
                if (by == me) continue
                val houseId = d.getString("house").orEmpty()
                val houseTitle = runCatching {
                    val h = hunt.collection("houses").document(houseId).get().await()
                    h.getString("title").orEmpty().ifBlank { h.getString("address").orEmpty() }
                }.getOrDefault("").ifBlank { "בית" }
                Notify.newComment(ctx, d.id, houseId, by, houseTitle, d.getString("text").orEmpty())
            }
            prefs.edit().putLong("bgSince", newest).apply()
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    companion object {
        fun schedule(context: Context) {
            val req = PeriodicWorkRequestBuilder<NewItemsWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("new-items", ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}

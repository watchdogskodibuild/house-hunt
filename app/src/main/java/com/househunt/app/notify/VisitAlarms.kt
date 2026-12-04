package com.househunt.app.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.househunt.app.data.House
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Reminders an hour before each planned visit. Re-set whenever the houses change and after a restart. */
object VisitAlarms {
    private const val HOUR = 60 * 60 * 1000L

    fun sync(context: Context, houses: List<House>) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val now = System.currentTimeMillis()
        houses.forEach { h ->
            val pi = pending(context, h, PendingIntent.FLAG_UPDATE_CURRENT)
            val at = h.visitAt
            if (at != null && at - HOUR > now) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at - HOUR, pi)
            } else {
                am.cancel(pi)
            }
        }
    }

    private fun pending(context: Context, h: House, flags: Int): PendingIntent {
        val i = Intent(context, VisitReceiver::class.java)
            .putExtra("id", h.id)
            .putExtra("at", h.visitAt ?: 0L)
            .putExtra("title", h.displayName)
            .putExtra("where", h.fullAddress)
        return PendingIntent.getBroadcast(context, h.id.hashCode(), i, flags or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Reads the saved houses directly (used after the phone restarts). */
    fun fromDisk(context: Context): List<House> = runCatching {
        val a = JSONArray(File(context.filesDir, "houses.json").readText())
        (0 until a.length()).map { House.fromJson(a.getJSONObject(it) as JSONObject) }
    }.getOrDefault(emptyList())
}

class VisitReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("id") ?: return
        Notify.visit(context, id, intent.getLongExtra("at", 0L), intent.getStringExtra("title").orEmpty(), intent.getStringExtra("where").orEmpty())
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        VisitAlarms.sync(context, VisitAlarms.fromDisk(context))
        NewItemsWorker.schedule(context)
    }
}

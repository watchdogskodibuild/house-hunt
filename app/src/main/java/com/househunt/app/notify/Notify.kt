package com.househunt.app.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.househunt.app.MainActivity
import com.househunt.app.R

/** Phone notifications: new houses/comments from the partner, and visit reminders. */
object Notify {
    private const val CH_HUNT = "hunt"
    private const val CH_VISITS = "visits"
    const val EXTRA_HOUSE = "open_house"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_HUNT, "חדש בחיפוש המשותף", NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(CH_VISITS, "תזכורות לביקורים", NotificationManager.IMPORTANCE_HIGH))
    }

    fun allowed(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun open(context: Context, houseId: String?): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (houseId != null) putExtra(EXTRA_HOUSE, houseId)
        }
        return PendingIntent.getActivity(
            context, (houseId ?: "app").hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** Shows a notification once per [key], even if both the app and the background check see it. */
    private fun show(context: Context, key: String, channel: String, title: String, text: String, houseId: String?) {
        if (!allowed(context)) return
        val prefs = context.getSharedPreferences("hunt", Context.MODE_PRIVATE)
        val seen = prefs.getStringSet("notified", emptySet())!!
        if (key in seen) return
        prefs.edit().putStringSet("notified", (seen + key).toList().takeLast(300).toSet()).apply()
        ensureChannels(context)
        val n = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(open(context, houseId))
            .build()
        try {
            NotificationManagerCompat.from(context).notify(key.hashCode(), n)
        } catch (e: SecurityException) {
            // Permission was taken away in the meantime.
        }
    }

    fun newHouse(context: Context, houseId: String, by: String, title: String) =
        show(context, "house:$houseId", CH_HUNT, "${by.ifBlank { "מישהו" }} הוסיף/ה בית", title, houseId)

    fun newComment(context: Context, commentId: String, houseId: String, by: String, houseTitle: String, text: String) =
        show(context, "comment:$commentId", CH_HUNT, "${by.ifBlank { "מישהו" }} הגיב/ה על $houseTitle", text, houseId)

    fun visit(context: Context, houseId: String, visitAt: Long, title: String, where: String) =
        show(context, "visit:$houseId:$visitAt", CH_VISITS, "ביקור בעוד שעה: $title", where.ifBlank { "בדקו את הכתובת באפליקציה" }, houseId)
}

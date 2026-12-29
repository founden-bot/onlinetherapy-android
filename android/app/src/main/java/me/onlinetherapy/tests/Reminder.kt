package me.onlinetherapy.tests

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
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime

/** One notification on the day asked for. Its words name no test and no score, since a locked phone shows them. */
object Reminder {
    const val CHANNEL = "check-in"

    fun createChannel(context: Context) = NotificationManagerCompat.from(context)
        .createNotificationChannel(NotificationChannel(CHANNEL, "Check-in reminder", NotificationManager.IMPORTANCE_DEFAULT))

    fun needsAsking(context: Context) = Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

    fun allowed(context: Context) = !needsAsking(context) && NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** At six in the evening of the day that many weeks from now. Setting one takes the place of an earlier one. */
    fun set(context: Context, weeks: Int): LocalDate {
        val now = ZonedDateTime.now()
        val at = now.toLocalDate().plusWeeks(weeks.toLong()).atTime(18, 0).atZone(now.zone)
        val work = OneTimeWorkRequestBuilder<ReminderWorker>().setInitialDelay(Duration.between(now, at)).build()
        WorkManager.getInstance(context).enqueueUniqueWork(CHANNEL, ExistingWorkPolicy.REPLACE, work)
        return at.toLocalDate()
    }

    fun clear(context: Context) { WorkManager.getInstance(context).cancelUniqueWork(CHANNEL) }
}

class ReminderWorker(context: Context, parameters: WorkerParameters) : Worker(context, parameters) {
    override fun doWork(): Result {
        val context = applicationContext
        if (!Reminder.allowed(context)) return Result.success()
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val note = NotificationCompat.Builder(context, Reminder.CHANNEL)
            .setSmallIcon(R.drawable.ic_note)
            .setColor(context.getColor(R.color.azure))
            .setContentTitle("Time for your check-in")
            .setContentText("A few questions, about three minutes.")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(1, note)
        return Result.success()
    }
}

package br.com.readingmax

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import br.com.readingmax.domain.Library
import br.com.readingmax.domain.dueCards
import br.com.readingmax.widget.openReader
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlinx.coroutines.*

private const val CHANNEL = "reading"
private const val NOTICE = 1
private const val REMIND = "br.com.readingmax.REMIND"
private const val SCHEDULED = "scheduled"

private val Context.settings get() = getSharedPreferences("reminders", Context.MODE_PRIVATE)
private val Context.notifications get() = getSystemService(NotificationManager::class.java)!!

internal val Context.reminderTime: LocalTime?
    get() = settings.getInt("minute", -1).takeIf { it in 0..1439 }?.let { LocalTime.of(it / 60, it % 60) }

internal fun Context.remindersAllowed(): Boolean =
    notifications.areNotificationsEnabled() &&
        notifications.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE

internal fun nextReminder(now: ZonedDateTime, time: LocalTime): ZonedDateTime {
    val date = now.toLocalDate()
    val next = date.atTime(time).atZone(now.zone)
    return if (next.isAfter(now)) next else date.plusDays(1).atTime(time).atZone(now.zone)
}

private fun Context.scheduleNext(time: LocalTime?) {
    val alarms = getSystemService(AlarmManager::class.java) ?: return
    val intent = Intent(this, ReadingReminder::class.java).setAction(REMIND)
    val next = time?.let { nextReminder(ZonedDateTime.now(), it).toInstant().toEpochMilli() }
    if (next != null) intent.putExtra(SCHEDULED, next)
    val operation = PendingIntent.getBroadcast(this, 0, intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    if (next == null) alarms.cancel(operation)
    else alarms.setAndAllowWhileIdle(AlarmManager.RTC, next, operation)
}

internal fun Context.setReminder(time: LocalTime?) {
    settings.edit().putInt("minute", time?.let { it.hour * 60 + it.minute } ?: -1).apply()
    notifications.cancel(NOTICE)
    scheduleNext(time)
}

internal fun Context.showReminder(library: Library, date: LocalDate) {
    if (library.timer?.running == true || library.plan == null || reminderTime == null) return
    val reading = library.secondsOn(date) < library.plan.minutesOn(date) * 60L
    val review = library.dueCards(date.toEpochDay()).isNotEmpty()
    val message = when {
        reading && review -> R.string.notice_both
        reading -> R.string.notice_read
        review -> R.string.notice_review
        else -> return
    }
    if (Build.VERSION.SDK_INT >= 33 &&
        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
    notifications.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.reminder_title),
        NotificationManager.IMPORTANCE_DEFAULT))
    if (!remindersAllowed()) return
    val notification = Notification.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.ic_book)
        .setContentTitle(getString(R.string.app_name))
        .setContentText(getString(message))
        .setContentIntent(openReader("today"))
        .setAutoCancel(true)
        .setCategory(Notification.CATEGORY_REMINDER)
        .setVisibility(Notification.VISIBILITY_PRIVATE)
        .setTimeoutAfter(Duration.ofHours(2).toMillis())
        .build()
    notifications.notify(NOTICE, notification)
}

class ReadingReminder : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as ReadingApplication
        val time = app.reminderTime ?: return
        app.scheduleNext(time)
        if (intent.action != REMIND) return
        val now = ZonedDateTime.now()
        val scheduled = java.time.Instant.ofEpochMilli(intent.getLongExtra(SCHEDULED, 0)).atZone(now.zone)
        // Drop delayed deliveries after the reading window, including yesterday's reminders.
        if (scheduled.toLocalDate() != now.toLocalDate() || now.isBefore(scheduled) ||
            now.isAfter(scheduled.plusHours(2))) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val library = app.repository.snapshot()
                withContext(Dispatchers.Main) {
                    if (app.reminderTime == time) app.showReminder(library, now.toLocalDate())
                }
            } catch (exception: Exception) {
                if (exception is CancellationException) throw exception
                android.util.Log.w("ReadingReminder", "Could not deliver reminder")
            } finally {
                pending.finish()
            }
        }
    }
}

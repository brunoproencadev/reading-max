package br.com.readingmax

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import br.com.readingmax.domain.*
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReminderTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val today = LocalDate.of(2026, 12, 21)
    private val day = today.toEpochDay()
    private val book = Book(title = "Título privado")
    private val reading = Reading(bookId = book.id, status = ReadingStatus.READING)
    private val library = Library(listOf(Plan(since = day)), Preferences(), listOf(book), listOf(reading), emptyList(), null)

    @Test fun nextLocalTimeRespectsTheCalendarAndDaylightSaving() {
        val evening = LocalTime.of(20, 0)
        val now = ZonedDateTime.parse("2026-03-07T20:00:00-05:00[America/New_York]")
        assertEquals(now, nextReminder(now.minusMinutes(1), evening))
        assertEquals(now.plusHours(23), nextReminder(now, evening))
        assertEquals(now.plusHours(23), nextReminder(now.plusMinutes(5), evening))
    }

    @Test fun rescheduleAndDisableLeaveOnlyTheRequestedAlarm() {
        val manager = shadowOf(app.getSystemService(AlarmManager::class.java)!!)
        val receiver = ReadingReminder()
        assertNull(app.reminderTime)
        receiver.onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        assertTrue(manager.scheduledAlarms.isEmpty())
        app.setReminder(LocalTime.of(8, 0))
        app.setReminder(LocalTime.of(20, 15))
        receiver.onReceive(app, Intent(Intent.ACTION_TIMEZONE_CHANGED))
        assertEquals(LocalTime.of(20, 15), app.reminderTime)
        assertTrue(manager.scheduledAlarms.single().triggerAtMs > System.currentTimeMillis())
        app.setReminder(null)
        assertNull(app.reminderTime)
        assertTrue(manager.scheduledAlarms.isEmpty())
    }

    @Test fun onlyNotifyForPendingWorkWithPermissionAndNoPrivateContent() {
        val notices = shadowOf(app.getSystemService(NotificationManager::class.java)!!)
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        app.setReminder(LocalTime.NOON)
        app.showReminder(library, today)
        assertTrue(notices.allNotifications.isEmpty())
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        app.showReminder(library, today.plusDays(5))
        val timer = Timer(readingId = reading.id, start = 0, resumedAt = 0, boot = 1, wallAtResume = 0)
        app.showReminder(library.copy(timer = timer), today)
        val session = Session(readingId = reading.id, start = 0, end = 10, seconds = 1800, day = day)
        val complete = library.copy(sessions = listOf(session))
        app.showReminder(complete, today)
        assertTrue(notices.allNotifications.isEmpty())
        val card = Entry(readingId = reading.id, kind = EntryKind.CARD, day = day, question = "Qual?", body = "Minha nota")
        app.showReminder(complete.copy(entries = listOf(card)), today)
        val notice = notices.allNotifications.single()
        assertEquals(app.getString(R.string.notice_review), notice.extras.getCharSequence(Notification.EXTRA_TEXT))
        assertEquals(Notification.VISIBILITY_PRIVATE, notice.visibility)
        assertNotNull(notice.contentIntent)
        app.showReminder(library.copy(entries = listOf(card)), today)
        assertEquals(app.getString(R.string.notice_both),
            notices.allNotifications.single().extras.getCharSequence(Notification.EXTRA_TEXT))
        app.setReminder(null)
        app.showReminder(library, today)
        assertTrue(notices.allNotifications.isEmpty())
    }
}

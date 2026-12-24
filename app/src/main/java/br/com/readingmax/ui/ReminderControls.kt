package br.com.readingmax.ui

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import br.com.readingmax.R
import br.com.readingmax.domain.Shift
import br.com.readingmax.reminderTime
import br.com.readingmax.remindersAllowed
import br.com.readingmax.setReminder
import java.time.LocalTime

@Composable
fun ReminderControls(shift: Shift) {
    val context = LocalContext.current
    var time by remember { mutableStateOf(context.reminderTime) }
    var allowed by remember { mutableStateOf(context.remindersAllowed()) }
    var requested by rememberSaveable { mutableStateOf(false) }
    val suggested = when (shift) {
        Shift.MORNING -> LocalTime.of(8, 0)
        Shift.AFTERNOON -> LocalTime.of(14, 0)
        Shift.EVENING -> LocalTime.of(20, 0)
    }
    fun change(next: LocalTime?) {
        context.setReminder(next)
        time = next
        requested = false
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed = granted && context.remindersAllowed()
        if (allowed) change(suggested) else requested = true
    }
    LifecycleResumeEffect(context) {
        allowed = context.remindersAllowed()
        onPauseOrDispose { }
    }
    Section(stringResource(R.string.reminder_title))
    Hint(stringResource(R.string.reminder_about))
    SwitchRow(stringResource(R.string.reminder_enabled), time != null) { enabled ->
        when {
            !enabled -> change(null)
            Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED -> permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            allowed -> change(suggested)
            else -> requested = true
        }
    }
    time?.let { current ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.reminder_time), Modifier.weight(1f))
            TextButton(onClick = {
                TimePickerDialog(context, { _, hour, minute -> change(LocalTime.of(hour, minute)) },
                    current.hour, current.minute, true).show()
            }) { Text(current.toString()) }
        }
    }
    if (!allowed && (requested || time != null)) {
        Hint(stringResource(R.string.reminder_blocked))
        Secondary(R.string.reminder_settings) {
            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            try {
                context.startActivity(intent)
            } catch (_: android.content.ActivityNotFoundException) {
                context.startActivity(Intent(Settings.ACTION_SETTINGS))
            }
        }
    }
}

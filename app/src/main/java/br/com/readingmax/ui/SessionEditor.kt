package br.com.readingmax.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.com.readingmax.R
import br.com.readingmax.domain.*
import android.app.DatePickerDialog
import androidx.compose.ui.platform.LocalContext
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun SessionEditor(
    library: Library,
    reading: Reading,
    today: LocalDate,
    back: () -> Unit,
    editing: Session? = null,
    timer: Timer? = null,
    remove: (Session) -> Unit,
    save: (Session, Boolean) -> Unit,
) {
    val book = library.byBook.getValue(reading.bookId)
    val logs = library.sessions.filter { it.readingId == reading.id }
    val duration = editing?.seconds?.toLong() ?: timer?.accumulatedMs?.div(1000L) ?: 0L
    val id = rememberSaveable { editing?.id ?: timer?.id ?: newId() }
    var day by rememberSaveable { mutableLongStateOf(editing?.day ?: today.toEpochDay()) }
    var minutes by rememberSaveable { mutableStateOf(if (duration > 0) (duration / 60).toString() else "") }
    var seconds by rememberSaveable { mutableStateOf((duration % 60).toString()) }
    var start by rememberSaveable {
        mutableStateOf((editing?.start ?: timer?.start ?: logs.firstOrNull()?.end ?: reading.initial).toString())
    }
    var end by rememberSaveable { mutableStateOf(editing?.end?.toString().orEmpty()) }
    var note by rememberSaveable { mutableStateOf(editing?.note ?: timer?.note.orEmpty()) }
    var finished by rememberSaveable { mutableStateOf(false) }
    var removing by rememberSaveable { mutableStateOf(false) }
    val first = start.toIntOrNull()
    val last = end.toIntOrNull()
    val limit = book.limit ?: 1_000_000
    val min = minutes.toIntOrNull() ?: 0
    val sec = seconds.toIntOrNull() ?: 0
    val total = min * 60 + sec
    val timeOk = total in 1..86400 && sec < 60
    val valid = timeOk && day in 0..today.toEpochDay() && first in 0..limit && last in 0..limit
    val context = LocalContext.current
    val date = LocalDate.ofEpochDay(day)
    if (removing && editing != null) ConfirmDelete(stringResource(R.string.remove_session),
        stringResource(R.string.remove_session_detail), { removing = false }) {
        removing = false
        remove(editing)
    }
    Page {
        PageHeader(stringResource(when {
            editing != null -> R.string.edit_session
            timer != null -> R.string.confirm_session
            else -> R.string.new_session
        }), back) {
            if (editing != null) ActionIcon(R.drawable.ic_trash, R.string.remove_session) { removing = true }
        }
        Text(book.title, style = MaterialTheme.typography.headlineSmall)
        if (editing != null) Hint(stringResource(if (editing.timed) R.string.session_source_clock else R.string.session_source_manual))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.session_day), Modifier.weight(1f))
            TextButton(onClick = {
                val dialog = DatePickerDialog(context, { _, year, month, dom ->
                    day = LocalDate.of(year, month + 1, dom).toEpochDay()
                }, date.year, date.monthValue - 1, date.dayOfMonth)
                val zone = ZoneId.systemDefault()
                dialog.datePicker.minDate = LocalDate.ofEpochDay(0).atStartOfDay(zone).toInstant().toEpochMilli()
                dialog.datePicker.maxDate = today.atStartOfDay(zone).toInstant().toEpochMilli()
                dialog.show()
            }) {
                Icon(painterResource(R.drawable.ic_calendar), null, Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text(date.label("dd/MM/yyyy"))
            }
        }
        if (day > today.toEpochDay()) Text(stringResource(R.string.session_future), color = MaterialTheme.colorScheme.error)
        Section(stringResource(R.string.duration_text))
        if (timer != null) Hint(stringResource(R.string.timed_note))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Field(minutes, R.string.minutes, Modifier.weight(1f), number = true, max = 5) { minutes = it }
            Field(seconds, R.string.seconds, Modifier.weight(1f), number = true, max = 2) { seconds = it }
        }
        if (!timeOk && (minutes.isNotBlank() || sec > 0 || timer != null)) {
            Text(stringResource(R.string.duration_invalid), color = MaterialTheme.colorScheme.error)
        }
        Section(stringResource(R.string.progress_section))
        Field(start, book.format.initialLabel, number = true, max = 7,
            error = if (first !in 0..limit) stringResource(R.string.position_error, limit) else null) { start = it }
        Field(end, when (book.format) {
            Format.PRINT -> R.string.end_page
            Format.AUDIO -> R.string.end_minute
            Format.DIGITAL -> R.string.end_percent
        }, number = true, max = 7, error = if (end.isNotBlank() && last !in 0..limit) {
            stringResource(R.string.position_error, limit)
        } else null) { end = it }
        if (first != null && last != null && last < first) Hint(stringResource(R.string.correction_notice))
        if (logs.any { it.id != id && (it.day > day || (it.day == day && editing != null && it.createdAt > editing.createdAt)) }) {
            Hint(stringResource(R.string.past_sessions))
        }
        Field(note, R.string.notes, max = 10000, lines = 3) { note = it }
        if (editing == null) {
            if (last != null && last == book.limit) Text(stringResource(R.string.finish_offer))
            SwitchRow(stringResource(R.string.finish_check), finished) { finished = it }
        }
        Primary(R.string.save_session, R.drawable.ic_check, enabled = valid) {
            if (valid && first != null && last != null) {
                val session = Session(
                    id = id, readingId = reading.id, day = day, start = first, end = last,
                    seconds = total, note = note.trim(), timed = editing?.timed ?: (timer != null),
                    createdAt = editing?.createdAt ?: System.currentTimeMillis(),
                )
                save(session, finished)
            }
        }
    }
}

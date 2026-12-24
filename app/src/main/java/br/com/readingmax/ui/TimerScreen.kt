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
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import br.com.readingmax.LibraryViewModel
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
fun TimerScreen(
    timer: Timer,
    volume: Volume,
    model: LibraryViewModel,
    back: () -> Unit,
    confirm: () -> Unit,
) {
    var note by rememberSaveable(timer.id) { mutableStateOf(timer.note) }
    var discarding by rememberSaveable { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val clock by produceState(model.now(), lifecycle, timer.resumedAt) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            do {
                value = model.now()
                delay(1000)
            } while (timer.running)
        }
    }
    val review = timer.needsReview(clock)
    val seconds = timer.elapsed(clock) / 1000L
    val display = String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
    fun pauseOrResume(pause: Boolean, after: () -> Unit = {}) {
        val now = model.now()
        val text = note
        model.save(after) {
            changeTimer(timer.id) { current ->
                val updated = if (pause) current.paused(now) else current.resumed(now)
                updated.copy(note = text)
            }
        }
    }
    fun leave() {
        if (note == timer.note) back()
        else model.save(back) { changeTimer(timer.id) { it.copy(note = note) } }
    }
    BackHandler { leave() }
    LaunchedEffect(note) {
        if (note != timer.note) {
            val text = note
            delay(500)
            model.save(exclusive = false) { changeTimer(timer.id) { it.copy(note = text) } }
        }
    }
    if (discarding) {
        AlertDialog(
            onDismissRequest = { discarding = false },
            title = { Text(stringResource(R.string.discard_title)) },
            text = { Text(stringResource(R.string.discard_message)) },
            confirmButton = {
                TextButton(onClick = { discarding = false; model.save(back) { discardTimer(timer.id) } }) {
                    Text(stringResource(R.string.discard_timer), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { discarding = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    Page {
        PageHeader(stringResource(R.string.timer), ::leave) {
            ActionIcon(R.drawable.ic_trash, R.string.discard_timer) { discarding = true }
        }
        BookLine(volume.book)
        Hint(stringResource(R.string.position_label, positionLabel(volume.book, timer.start)))
        Surface(shape = MaterialTheme.shapes.extraLarge, color = Ink, contentColor = Paper) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(if (!review && timer.running) R.string.timer_running else R.string.timer_paused),
                    color = Sage, textAlign = TextAlign.Center)
                BasicText(display, style = MaterialTheme.typography.displayLarge.copy(color = Paper),
                    autoSize = TextAutoSize.StepBased(18.sp, 52.sp, 1.sp), maxLines = 1)
            }
        }
        when {
            review -> Text(stringResource(R.string.timer_reboot), color = MaterialTheme.colorScheme.error)
            seconds >= 86400 -> Text(stringResource(R.string.timer_over), color = MaterialTheme.colorScheme.error)
            else -> {
                Hint(stringResource(R.string.timer_help))
                Primary(if (timer.running) R.string.pause_timer else R.string.resume_timer,
                    if (timer.running) R.drawable.ic_pause else R.drawable.ic_play,
                    enabled = !model.saving) { pauseOrResume(timer.running) }
            }
        }
        Secondary(if (review) R.string.timer_review else R.string.end_timer) { pauseOrResume(true, confirm) }
        Field(note, R.string.notes, max = 10000, lines = 3) { note = it }
    }
}

@Composable
fun SessionActions(library: Library, volume: Volume, timer: () -> Unit, manual: () -> Unit) {
    val active = library.active
    if (active == null || active.reading.id == volume.reading.id) {
        Primary(if (active != null) R.string.continue_timer else R.string.start_reading,
            if (active == null) R.drawable.ic_play else R.drawable.ic_clock, onClick = timer)
    } else Hint(stringResource(R.string.timer_pending))
    if (active?.reading?.id != volume.reading.id) Secondary(R.string.manual_log, manual)
}

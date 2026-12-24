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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import java.time.LocalDate
import java.time.LocalDateTime

@Composable
fun TodayScreen(
    library: Library,
    time: LocalDateTime,
    openPlan: () -> Unit,
    add: () -> Unit,
    open: (String) -> Unit,
    timer: (String) -> Unit,
    manual: (String) -> Unit,
    review: () -> Unit,
) {
    val today = time.toLocalDate()
    val plan = requireNotNull(library.plan)
    val greeting = stringResource(when {
        Shift.MORNING.forTime(time.toLocalTime()) -> R.string.hello_morning
        Shift.AFTERNOON.forTime(time.toLocalTime()) -> R.string.hello_afternoon
        else -> R.string.hello_evening
    })
    Page {
        Column {
            Hint(today.label("EEEE, d 'de' MMMM").replaceFirstChar { it.uppercase() })
            PageHeader(if (plan.name.isBlank()) greeting else stringResource(R.string.hello_named, greeting, plan.name)) {
                ActionIcon(R.drawable.ic_calendar, R.string.plan, openPlan)
            }
        }
        if (!library.preferences.bookFirst) DailyGoal(library, today, openPlan)
        val next = library.next ?: library.volumes.firstOrNull {
            it.reading.status == ReadingStatus.WISHLIST || it.reading.status == ReadingStatus.PAUSED
        }
        if (next != null) {
            Section(stringResource(if (next in library.current) R.string.current_read else R.string.book_empty))
            BookLine(next.book, next) { open(next.book.id) }
            val goal = plan.goal(next, today, library.secondsOn(today))
            if (goal.units != null && goal.units > 0) {
                Text(stringResource(R.string.goal_units, positionLabel(next.book, next.position + goal.units)))
            }
            goal.completion?.let { Hint(stringResource(R.string.book_end, it.label())) }
            SessionActions(library, next, { timer(next.reading.id) }, { manual(next.reading.id) })
        } else {
            Section(stringResource(R.string.book_empty))
            Hint(stringResource(R.string.book_empty_hint))
            Primary(R.string.add_book, R.drawable.ic_add, onClick = add)
        }
        if (library.preferences.bookFirst) DailyGoal(library, today, openPlan)
        val due = library.dueCards(today.toEpochDay())
        if (due.isNotEmpty()) {
            Section(stringResource(R.string.review_pending))
            Hint(stringResource(R.string.review_due, due.size))
            Primary(R.string.practice_now, R.drawable.ic_cards, onClick = review)
        }
        HorizontalDivider()
        if (library.preferences.showForecast) ForecastBlock(library, today)
        if (library.preferences.showNotes) library.sessions.firstOrNull { it.note.isNotBlank() }?.let { note ->
            HorizontalDivider()
            Section(stringResource(R.string.last_idea))
            Text(note.note, maxLines = 5, overflow = TextOverflow.Ellipsis)
            Hint(library.bookFor(note).title)
        }
    }
}

@Composable
private fun DailyGoal(library: Library, today: LocalDate, openPlan: () -> Unit) {
    val plan = requireNotNull(library.plan)
    val seconds = library.secondsOn(today)
    val goal = plan.minutesOn(today) * 60L
    val remaining = goal - seconds
    val adjustment = remember(library, today) { library.adjustment(today) }
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = Ink, contentColor = Paper,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_clock), null, tint = Sage)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.today_goal), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(plan.shift.label), style = MaterialTheme.typography.bodyMedium, color = Sage)
            }
            Text(
                when {
                    goal == 0L -> duration(seconds)
                    seconds in 1..59 -> stringResource(R.string.goal_progress, duration(seconds), duration(goal))
                    else -> stringResource(R.string.widget_progress, seconds / 60L, goal / 60L)
                },
                style = MaterialTheme.typography.headlineLarge,
            )
            if (goal > 0) LinearProgressIndicator(
                progress = { (seconds.toFloat() / goal).coerceAtMost(1f) },
                modifier = Modifier.fillMaxWidth().height(7.dp),
                color = Color(0xFFE8B985), trackColor = Paper.copy(alpha = .22f),
                strokeCap = StrokeCap.Round, gapSize = 0.dp, drawStopIndicator = {},
            )
            Text(when {
                goal == 0L -> stringResource(R.string.rest_day)
                remaining <= 0 -> stringResource(R.string.target_met)
                else -> stringResource(R.string.left_today, duration(remaining))
            }, color = Sage)
            if (library.preferences.showWeek) {
                HorizontalDivider(color = Paper.copy(alpha = .20f))
                WeekStrip(library, today)
            }
            TextButton(
                onClick = openPlan, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.textButtonColors(contentColor = Paper),
            ) {
                Text(if (adjustment == null) stringResource(R.string.plan)
                    else stringResource(R.string.plan_adjustment, duration(adjustment.missed * 60L)),
                    textAlign = TextAlign.Center)
                Spacer(Modifier.width(8.dp))
                Icon(painterResource(R.drawable.ic_calendar), null, Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun WeekStrip(library: Library, today: LocalDate) {
    val monday = today.minusDays(today.dayOfWeek.value - 1L)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        repeat(7) { offset ->
            val day = monday.plusDays(offset.toLong())
            val target = library.planOn(day)?.minutesOn(day)?.times(60L) ?: 0
            val seconds = library.secondsOn(day)
            val reached = target > 0 && seconds >= target
            val description = stringResource(R.string.week_day_info, day.label("EEEE, d"), duration(seconds),
                if (target > 0) stringResource(R.string.daily_target, duration(target)) else stringResource(R.string.rest_day))
            Column(
                Modifier.weight(1f).clearAndSetSemantics { contentDescription = description },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(day.label("EEEEE").take(1).uppercase(), style = MaterialTheme.typography.labelMedium, color = Sage)
                Box(
                    Modifier.sizeIn(minWidth = 30.dp, minHeight = 30.dp).aspectRatio(1f)
                        .then(if (day == today) Modifier.border(1.dp, Paper, CircleShape) else Modifier)
                        .padding(3.dp).clip(CircleShape)
                        .background(when {
                            reached -> Sage
                            seconds > 0 -> Color(0xFF566F5F)
                            else -> Color.Transparent
                        }),
                    contentAlignment = Alignment.Center,
                ) {
                    if (reached) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(18.dp), tint = Ink)
                    else Text(day.dayOfMonth.toString(), color = if (target > 0) Paper else Sage,
                        style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

package br.com.readingmax.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import br.com.readingmax.R
import br.com.readingmax.domain.*
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle

@Composable
internal fun routineDays(count: Int) = stringResource(when (count) {
    0 -> R.string.routine_none
    1 -> R.string.routine_one_day
    7 -> R.string.routine_all_days
    else -> R.string.routine_days
}, count, 7 - count)

@Composable
internal fun RoutineOverview(plan: Plan, today: LocalDate) {
    val minutes = plan.minutes.filter { it > 0 }
    val gold = Color(0xFFF0C382)
    val title = when (plan.shift) {
        Shift.MORNING -> R.string.routine_morning
        Shift.AFTERNOON -> R.string.routine_afternoon
        Shift.EVENING -> R.string.routine_evening
    }
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = Ink, contentColor = Paper) {
        Column(Modifier.background(Brush.linearGradient(listOf(Color(0xff304e40), Color(0xff192c28)))).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ShiftIllustration(plan.shift, gold)
                Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
            }
            if (minutes.isNotEmpty()) {
                Text(if (minutes.min() == minutes.max()) stringResource(R.string.routine_daily, minutes.first())
                    else stringResource(R.string.routine_range, minutes.min(), minutes.max()),
                    color = gold, style = MaterialTheme.typography.titleMedium)
            }
            Text(stringResource(R.string.week_total, minutes.sum()))
            HorizontalDivider(Modifier.padding(vertical = 4.dp), color = Paper.copy(alpha = .24f))
            RoutineWeek(plan.minutes)
            Text(routineDays(minutes.size), color = Paper, style = MaterialTheme.typography.bodyMedium)
            if ((0L..6L).any { today.plusDays(it).let { day -> plan.minutesOn(day) != plan.minutes[day.dayOfWeek.value - 1] } }) {
                Text(stringResource(R.string.routine_adjusted), color = Sage, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun ShiftIllustration(shift: Shift, light: Color) {
    Canvas(Modifier.size(40.dp)) {
        val u = size.width / 40f
        fun pt(x: Float, y: Float) = Offset(x * u, y * u)
        fun ray(x1: Float, y1: Float, x2: Float, y2: Float) {
            drawLine(light, pt(x1, y1), pt(x2, y2), u * 1.9f, StrokeCap.Round)
        }
        when (shift) {
            Shift.EVENING -> {
                val crescent = Path().apply {
                    moveTo(19*u, 4*u)
                    cubicTo(0f, 7*u, -2*u, 34*u, 20*u, 36*u)
                    cubicTo(26*u, 36*u, 32*u, 32*u, 35*u, 26*u)
                    cubicTo(20*u, 29*u, 12*u, 16*u, 19*u, 4*u)
                    close()
                }
                drawPath(crescent, light)
                ray(28f, 5f, 28f, 14f)
                ray(24f, 9.5f, 32f, 9.5f)
                drawCircle(Paper, u * 1.4f, pt(34f, 18f))
            }
            Shift.MORNING, Shift.AFTERNOON -> {
                val morning = shift == Shift.MORNING
                val cy = if (morning) 24f else 20f
                if (morning) {
                    drawArc(light, 180f, 180f, true, pt(10f, cy - 10f), androidx.compose.ui.geometry.Size(20*u, 20*u))
                    ray(4f, 25f, 36f, 25f)
                    ray(10f, 31f, 30f, 31f)
                } else drawCircle(light, u * 10, pt(20f, cy))
                for (step in 0..(if (morning) 4 else 7)) {
                    val angle = Math.PI * step / 4
                    val x = kotlin.math.cos(angle).toFloat()
                    val y = -kotlin.math.sin(angle).toFloat()
                    ray(20 + 14*x, cy + 14*y, 20 + 18*x, cy + 18*y)
                }
            }
        }
    }
}

@Composable
private fun RoutineWeek(minutes: List<Int>) {
    val varied = minutes.filter { it > 0 }.distinct().size > 1
    val large = LocalDensity.current.fontScale > 1.3f
    val weekdays = DayOfWeek.entries
    val shortNames = weekdays.map { it.getDisplayName(TextStyle.SHORT, ptBR).trimEnd('.').replaceFirstChar(Char::uppercase) }
    if (!large) {
        Row(Modifier.fillMaxWidth()) {
            weekdays.forEachIndexed { index, day ->
                val time = minutes[index]
                val summary = stringResource(R.string.routine_schedule, day.getDisplayName(TextStyle.FULL, ptBR),
                    if (time == 0) stringResource(R.string.rest_day) else duration(time * 60L))
                Column(Modifier.weight(1f).clearAndSetSemantics { contentDescription = summary },
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(shortNames[index], style = MaterialTheme.typography.labelMedium, color = if (time > 0) Paper else Sage)
                    Canvas(Modifier.size(22.dp)) {
                        if (time > 0) drawCircle(Color(0xFFF0C382), 5.dp.toPx())
                        else drawCircle(Sage, 4.dp.toPx(), style = Stroke(1.3.dp.toPx()))
                    }
                }
            }
        }
    }
    if (varied || large) {
        for ((time, indices) in minutes.indices.groupBy { minutes[it] }) {
            if (time == 0 && !large) continue
            Text(stringResource(R.string.routine_schedule, indices.joinToString(", ") { shortNames[it] },
                if (time == 0) stringResource(R.string.rest_day) else duration(time * 60L)),
                style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@androidx.annotation.StringRes
internal fun Library.paceLogLabel(today: LocalDate): Int? {
    val volume = next ?: return null
    if (timer != null || volume.rate(today) != null) return null
    return if (volume.sessions.isEmpty()) R.string.plan_first_log else R.string.manual_log
}

@Composable
internal fun ReadingPace(library: Library, volume: Volume, today: LocalDate) {
    val plan = requireNotNull(library.plan)
    val range = plan.pagesPerDay(volume, today)
    if (range != null) {
        Text(when {
            range.first != range.last -> stringResource(R.string.plan_pages_range, range.first, range.last)
            range.first == 0 -> stringResource(R.string.plan_pages_slow)
            range.first == 1 -> stringResource(R.string.plan_pages_one)
            else -> stringResource(R.string.plan_pages_daily, range.first)
        }, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    }
    if (plan.minutes.any { it > 0 } && library.next == volume) {
        plan.goal(volume, today, library.secondsOn(today)).completion?.let {
            Hint(stringResource(R.string.book_end, it.label()))
        }
    }
}

@Composable
fun ForecastBlock(library: Library, today: LocalDate) {
    val plan = requireNotNull(library.plan)
    val forecast = remember(library, today) { library.forecast(today) }
    val history = library.referenceHistory(today)
    val book = library.next
    Hint(when (history) {
        null -> stringResource(R.string.forecast_history_none)
        1 -> stringResource(R.string.forecast_history_one)
        else -> stringResource(R.string.forecast_history, history)
    })
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Section(stringResource(R.string.forecast))
        when {
            plan.minutes.sum() == 0 -> Text(stringResource(R.string.no_days))
            forecast == null -> Hint(stringResource(when {
                book == null -> R.string.forecast_pick
                book.book.limit != null -> R.string.forecast_unknown
                plan.goal(book, today, 0).rate != null -> R.string.forecast_extent
                else -> R.string.forecast_no_extent
            }))
            else -> {
                Text(stringResource(R.string.forecast_value, forecast.low, forecast.high),
                    style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                Hint(stringResource(if (forecast.measured) R.string.forecast_base else R.string.forecast_initial))
            }
        }
    }
}

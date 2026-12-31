package br.com.readingmax.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import br.com.readingmax.R
import br.com.readingmax.domain.*
import java.time.LocalDate

@Composable
fun PlanScreen(
    library: Library,
    today: LocalDate,
    back: () -> Unit,
    edit: () -> Unit,
    add: () -> Unit,
    detail: (String) -> Unit,
    manual: (String) -> Unit,
    save: (Plan) -> Unit,
) {
    val plan = requireNotNull(library.plan)
    val adjustment = remember(library, today) { library.adjustment(today) }
    val days = (0L..6L).map { today.plusDays(it) }
    var preview by rememberSaveable(plan.id) { mutableStateOf(false) }
    val adjusted = adjustment?.let { plan.copy(since = today.toEpochDay(), catchUp = it.extras) }
    val displayed = if (preview && adjusted != null) adjusted else plan
    val summary = remember(library, displayed) {
        if (displayed == plan) library else library.previewPlan(displayed)
    }
    Page {
        PageHeader(stringResource(R.string.plan), back) { ActionIcon(R.drawable.ic_edit, R.string.edit_plan, edit) }
        if (plan.objective.isNotBlank()) Text(plan.objective, style = MaterialTheme.typography.headlineSmall)
        RoutineOverview(displayed, today)
        val next = summary.next
        Section(stringResource(R.string.plan_next_book))
        if (next == null) {
            Secondary(R.string.add_book, add)
        } else {
            BookLine(next.book, next) { detail(next.book.id) }
            ReadingPace(summary, next, today)
            if (next.sessions.isEmpty() && library.active == null) {
                Secondary(R.string.plan_first_log) { manual(next.reading.id) }
            }
        }
        HorizontalDivider()
        ForecastBlock(summary, today)
        if (adjustment != null && adjusted != null) {
            Surface(shape = MaterialTheme.shapes.large) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.catch_msg, duration(adjustment.missed * 60L)))
                    SwitchRow(stringResource(R.string.catch_up), preview) { preview = it }
                    if (preview) Text(stringResource(R.string.catch_preview, duration(days.sumOf { plan.minutesOn(it) } * 60L),
                        duration(days.sumOf { adjusted.minutesOn(it) } * 60L)))
                }
            }
        }
        Section(stringResource(R.string.next_week))
        days.forEach { day ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(day.label("EEEE, dd").replaceFirstChar { it.uppercase() }, Modifier.weight(1f))
                val target = displayed.minutesOn(day)
                val changed = plan.minutesOn(day) != target
                Text(if (target > 0) duration(target * 60L) else stringResource(R.string.rest_day),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (changed) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface)
            }
        }
        if (preview && adjusted != null) {
            Primary(R.string.catch_apply) { save(adjusted.copy(id = newId())) }
        } else Secondary(R.string.edit_plan, edit)
        if (library.current.size > 1) {
            Section(stringResource(R.string.choose_book))
            Column {
                val selected = library.current.find { it.book.id == plan.preferredBook }
                (listOf(null) + library.current).forEach { book ->
                    Choice(book?.book?.title ?: stringResource(R.string.auto_book), selected == book) {
                        save(plan.copy(id = newId(), since = today.toEpochDay(), preferredBook = book?.book?.id,
                            catchUp = days.map { plan.minutesOn(it) - plan.minutes[it.dayOfWeek.value - 1] }))
                    }
                }
            }
        }
        HorizontalDivider()
        Hint(stringResource(R.string.forecast_rules))
    }
}

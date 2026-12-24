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
import androidx.compose.ui.res.stringArrayResource
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlanEditor(
    existing: Plan?,
    today: LocalDate,
    back: () -> Unit,
    restore: @Composable () -> Unit = {},
    save: (Plan) -> Unit,
) {
    val initial = remember { existing ?: Plan(since = today.toEpochDay()) }
    var step by rememberSaveable { mutableIntStateOf(if (existing == null) 0 else 2) }
    var name by rememberSaveable { mutableStateOf(initial.name) }
    val choices = stringArrayResource(R.array.starter_genres).toList()
    val original = initial.genres.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    var selected by rememberSaveable { mutableStateOf<List<String>>(original.filter { it in choices }) }
    var other by rememberSaveable { mutableStateOf(original.filterNot { it in choices }.joinToString(", ")) }
    var objective by rememberSaveable { mutableStateOf(initial.objective) }
    var formats by rememberSaveable { mutableStateOf<List<Format>>(initial.formats) }
    var history by rememberSaveable { mutableStateOf(initial.previousBooks?.toString().orEmpty()) }
    var minutes by rememberSaveable { mutableStateOf<List<String>>(initial.minutes.map(Int::toString)) }
    var days by rememberSaveable { mutableStateOf<List<Boolean>>(initial.minutes.map { it > 0 }) }
    var typical by rememberSaveable {
        mutableStateOf((initial.minutes.firstOrNull { it > 0 } ?: 30).toString())
    }
    var custom by rememberSaveable { mutableStateOf(initial.minutes.filter { it > 0 }.distinct().size > 1) }
    var shift by rememberSaveable { mutableStateOf(initial.shift) }
    val valid = minutes.all { it.toIntOrNull() in 0..1440 } &&
        (custom || typical.toIntOrNull() in 0..1440)
    val total = minutes.sumOf { it.toIntOrNull() ?: 0 }

    fun previous() {
        if (step > 0) step-- else back()
    }

    BackHandler(enabled = step > 0) { previous() }
    key(step) {
        Page {
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                if (step > 0 || existing != null) ActionIcon(R.drawable.ic_back, R.string.back, ::previous)
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.weight(1f))
                if (existing != null) TextButton(onClick = back) { Text(stringResource(R.string.cancel)) }
                else Hint(stringResource(R.string.step, step + 1))
            }
            Track((step + 1) / 4f)
            when (step) {
                0 -> {
                    Image(painterResource(R.drawable.reading_corner), null,
                        Modifier.fillMaxWidth().aspectRatio(320f / 176f))
                    Text(stringResource(R.string.welcome_head), style = MaterialTheme.typography.headlineLarge)
                    Text(stringResource(R.string.welcome_text))
                    Field(name, R.string.what_name, max = 60) { name = it }
                }
                1 -> {
                    Text(stringResource(R.string.purpose), style = MaterialTheme.typography.headlineLarge)
                    Field(objective, R.string.objective, max = 200) { objective = it }
                    Hint(stringResource(R.string.goals_prompt))
                    Section(stringResource(R.string.interests))
                    Hint(stringResource(R.string.interests_hint))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        choices.forEach { genre ->
                            Choice(genre, genre in selected) {
                                selected = ArrayList(if (genre in selected) selected - genre else selected + genre)
                            }
                        }
                    }
                    Field(other, R.string.other_genres) { other = it }
                    Section(stringResource(R.string.preferred_formats))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Format.entries.forEach { format ->
                            Choice(stringResource(format.label), format in formats) {
                                if (format !in formats) formats = ArrayList(formats + format)
                                else if (formats.size > 1) formats = ArrayList(formats - format)
                            }
                        }
                    }
                }
                2 -> {
                    Text(stringResource(R.string.routine_title), style = MaterialTheme.typography.headlineLarge)
                    Hint(stringResource(R.string.routine_help))
                    if (!custom) {
                        Field(typical, R.string.daily_minutes, number = true, max = 4,
                            error = if (typical.toIntOrNull() in 0..1440) null else stringResource(R.string.routine_error)
                        ) { value ->
                            typical = value
                            minutes = ArrayList(days.map { if (it) value else "0" })
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DayOfWeek.entries.forEachIndexed { index, day ->
                                val label = day.getDisplayName(TextStyle.SHORT, ptBR).removeSuffix(".")
                                Choice(label.replaceFirstChar { it.uppercase() }, days[index]) {
                                    days = ArrayList(days).apply { this[index] = !this[index] }
                                    minutes = ArrayList(minutes).apply {
                                        this[index] = if (days[index]) typical else "0"
                                    }
                                }
                            }
                        }
                    }
                    SwitchRow(stringResource(R.string.days_custom), custom) { enabled ->
                        if (!enabled) {
                            days = ArrayList(minutes.map { (it.toIntOrNull() ?: 0) != 0 })
                            minutes = ArrayList(days.map { if (it) typical else "0" })
                        }
                        custom = enabled
                    }
                    if (custom) {
                        DayOfWeek.entries.forEachIndexed { index, day ->
                            val title = day.getDisplayName(TextStyle.FULL, ptBR)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(title.replaceFirstChar { it.uppercase() }, Modifier.weight(1f))
                                OutlinedTextField(
                                    value = minutes[index],
                                    onValueChange = { value ->
                                        if (value.length <= 4 && value.all(Char::isDigit)) {
                                            minutes = ArrayList(minutes).apply { this[index] = value }
                                        }
                                    },
                                    label = { Text(day.getDisplayName(TextStyle.SHORT, ptBR)) },
                                    suffix = { Text(stringResource(R.string.min_short)) },
                                    isError = minutes[index].toIntOrNull() !in 0..1440,
                                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.width(140.dp),
                                )
                            }
                        }
                    }
                    if (valid) Text(stringResource(R.string.week_total, total), style = MaterialTheme.typography.titleMedium)
                    else Text(stringResource(R.string.routine_error), color = MaterialTheme.colorScheme.error)
                    Section(stringResource(R.string.preferred_shift))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Shift.entries.forEach { value -> Choice(stringResource(value.label), value == shift) { shift = value } }
                    }
                }
                else -> {
                    Text(stringResource(R.string.history_title), style = MaterialTheme.typography.headlineLarge)
                    Text(stringResource(R.string.history_prompt))
                    Field(history, R.string.history_text, number = true, max = 4) { history = it }
                    Hint(stringResource(R.string.history_hint))
                    Surface(shape = MaterialTheme.shapes.large, color = Ink, contentColor = Paper) {
                        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.week_total, total), style = MaterialTheme.typography.headlineSmall)
                            Text(stringResource(shift.label), color = Sage)
                            Text(stringResource(if (total == 0) R.string.no_days else R.string.forecast_help))
                        }
                    }
                }
            }
            Primary(
                when (step) {
                    0 -> R.string.begin_plan
                    3 -> if (existing == null) R.string.use_plan else R.string.save
                    else -> R.string.next
                },
                enabled = step != 2 || valid,
            ) {
                if (step < 3) step++ else {
                    val genres = (selected + other.split(",")).map { it.trim() }.filter { it.isNotBlank() }.distinct()
                    val newMinutes = minutes.map(String::toInt)
                    val newHistory = history.toIntOrNull()
                    val unchangedRoutine = initial.minutes == newMinutes
                    save(initial.copy(
                        id = newId(), name = name.trim(), objective = objective.trim(), formats = formats,
                        genres = genres.joinToString(", "), shift = shift, previousBooks = newHistory,
                        baselineDay = if (newHistory == initial.previousBooks) initial.baselineDay else today.toEpochDay(),
                        since = today.toEpochDay(), minutes = newMinutes,
                        catchUp = if (unchangedRoutine) List(7) { offset ->
                            val date = today.plusDays(offset.toLong())
                            initial.minutesOn(date) - initial.minutes[date.dayOfWeek.value - 1]
                        } else List(7) { 0 },
                    ))
                }
            }
            if (step == 0 && existing == null) restore()
        }
    }
}

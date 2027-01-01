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
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    library: Library,
    today: LocalDate,
    openPlan: () -> Unit,
    editPlan: () -> Unit,
    openSettings: () -> Unit,
    openSession: (String) -> Unit,
) {
    val plan = requireNotNull(library.plan)
    var period by rememberSaveable { mutableStateOf(Period.MONTH) }
    var visible by rememberSaveable(period) { mutableIntStateOf(10) }
    val stats = remember(library, today, period) { library.insights(period, today) }
    Page {
        PageHeader(plan.name.ifBlank { stringResource(R.string.profile) }) {
            ActionIcon(R.drawable.ic_settings, R.string.settings, openSettings)
        }
        if (plan.objective.isNotBlank()) Text(plan.objective)
        if (plan.genres.isNotBlank()) Hint(plan.genres)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_calendar), null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            TextButton(onClick = openPlan) { Text(stringResource(R.string.plan)) }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = editPlan) { Text(stringResource(R.string.edit_plan)) }
        }
        HorizontalDivider()
        Section(stringResource(R.string.my_stats))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Period.entries.forEach { option ->
                Choice(stringResource(when (option) {
                    Period.WEEK -> R.string.period_week
                    Period.MONTH -> R.string.period_month
                    Period.YEAR -> R.string.period_year
                    Period.ALL -> R.string.period_all
                }), option == period) { period = option }
            }
        }
        if (stats.sessions.isEmpty() && stats.readings == 0) Hint(stringResource(R.string.empty_stats))
        else {
            Surface(shape = MaterialTheme.shapes.large) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Hint(stringResource(R.string.duration_total))
                    Text(duration(stats.time), style = MaterialTheme.typography.headlineLarge)
                    HorizontalDivider()
                    Metric(R.string.days_recorded, stats.activeDays.toString())
                    Metric(R.string.finished_total, stats.readings.toString())
                    Metric(R.string.individual_books, stats.uniqueBooks.toString())
                    HorizontalDivider()
                    Metric(R.string.paper_time, duration(stats.printTime))
                    Metric(R.string.paper_progress, stats.pages.toString())
                    Metric(R.string.ebook_time, duration(stats.digitalTime))
                    Metric(R.string.listening_time, duration(stats.listeningTime))
                    Metric(R.string.audio_progress, stats.audio.toString())
                }
            }
            Hint(stringResource(R.string.stats_help))
            if (stats.sessions.isNotEmpty()) {
                Section(stringResource(R.string.last_logs))
                stats.sessions.take(visible).forEach { session ->
                    val book = library.bookFor(session)
                    Column {
                        Text(book.title, style = MaterialTheme.typography.titleLarge)
                        SessionLine(book, session) { openSession(session.id) }
                        HorizontalDivider()
                    }
                }
                if (stats.sessions.size > visible) Secondary(R.string.more_logs) { visible += 10 }
            }
        }
        Secondary(R.string.settings, openSettings)
    }
}

@Composable
private fun Metric(label: Int, value: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(prefs: Preferences, shift: Shift, back: () -> Unit, privateWidgets: Boolean,
    widgetPrivacy: (Boolean) -> Unit, backup: @Composable () -> Unit, update: (Preferences.() -> Preferences) -> Unit) {
    // A private widget links here directly. Keep the switch in place after toggling it.
    val showWidgetsFirst = rememberSaveable { privateWidgets }
    Page {
        PageHeader(stringResource(R.string.settings), back)
        if (showWidgetsFirst) WidgetSettings(privateWidgets, widgetPrivacy)
        Section(stringResource(R.string.app_theme))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Appearance.entries.forEach { mode ->
                Choice(stringResource(when (mode) {
                    Appearance.SYSTEM -> R.string.theme_system
                    Appearance.LIGHT -> R.string.theme_light
                    Appearance.DARK -> R.string.theme_dark
                }), mode == prefs.appearance) { update { copy(appearance = mode) } }
            }
        }
        Section(stringResource(R.string.panel))
        Column {
            SwitchRow(stringResource(R.string.week_option), prefs.showWeek) { update { copy(showWeek = it) } }
            SwitchRow(stringResource(R.string.forecast_option), prefs.showForecast) { update { copy(showForecast = it) } }
            SwitchRow(stringResource(R.string.notes_option), prefs.showNotes) { update { copy(showNotes = it) } }
            SwitchRow(stringResource(R.string.book_first_option), prefs.bookFirst) { update { copy(bookFirst = it) } }
        }
        Secondary(R.string.restore_panel) { update { Preferences(appearance = appearance, shelf = shelf) } }
        ReminderControls(shift)
        if (!showWidgetsFirst) WidgetSettings(privateWidgets, widgetPrivacy)
        Hint(stringResource(R.string.private_profile))
        backup()
    }
}

@Composable
private fun WidgetSettings(hidden: Boolean, onChange: (Boolean) -> Unit) {
    Section(stringResource(R.string.widget_section))
    SwitchRow(stringResource(R.string.widget_private), hidden, onChange)
    Hint(stringResource(if (hidden) R.string.widget_privacy_help else R.string.widget_help))
}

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import java.time.LocalDate

private val EntryKind.label get() = when (this) {
    EntryKind.NOTE -> R.string.note_label
    EntryKind.EXCERPT -> R.string.excerpt_label
    EntryKind.SUMMARY -> R.string.summary_label
    EntryKind.CARD -> R.string.card_label
}

private val Recall.label get() = when (this) {
    Recall.FORGOT -> R.string.review_forgot
    Recall.HARD -> R.string.review_hard
    Recall.EASY -> R.string.review_easy
}

@Composable
fun NotebookScreen(
    library: Library,
    volume: Volume,
    today: LocalDate,
    back: () -> Unit,
    practice: () -> Unit,
    save: (Entry, Boolean, () -> Unit) -> Unit,
    remove: (Entry) -> Unit,
) {
    val book = volume.book
    val entries = library.entries.filter { library.byReading[it.readingId]?.bookId == book.id }
    val due = library.dueCards(today.toEpochDay(), book.id)
    val notes = library.sessions.filter { it.note.isNotEmpty() && library.bookFor(it).id == book.id }
    var editor by rememberSaveable { mutableStateOf(false) }
    var activeId by rememberSaveable { mutableStateOf<String?>(null) }
    var sourceNote by rememberSaveable { mutableStateOf<String?>(null) }
    var kind by rememberSaveable { mutableStateOf(EntryKind.NOTE) }
    fun openEditor(entry: Entry? = null, initial: EntryKind = EntryKind.NOTE, source: String? = null) {
        activeId = entry?.id
        kind = entry?.kind ?: initial
        sourceNote = source
        editor = true
    }
    if (editor) {
        androidx.activity.compose.BackHandler { editor = false }
        val editing = entries.find { it.id == activeId }
        val initialNote = entries.find { it.id == sourceNote } ?: notes.find { it.id == sourceNote }?.let {
            Entry(id = it.id, readingId = it.readingId, kind = EntryKind.NOTE, body = it.note,
                day = it.day, position = it.end)
        }
        EntryForm(volume, today, editing, kind, initialNote, back = { editor = false },
            save = { save(it, editing != null) { editor = false } }, remove = remove)
        LaunchedEffect(entries) {
            if (activeId != null && editing == null) editor = false
        }
        return
    }
    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { PageHeader(stringResource(R.string.notebook), back) }
        item { Text(book.title, style = MaterialTheme.typography.headlineMedium) }
        if (due.isNotEmpty()) item { Primary(R.string.practice_now, R.drawable.ic_cards, onClick = practice) }
        item {
            Secondary(R.string.note_add) { openEditor() }
            Spacer(Modifier.height(8.dp))
            Secondary(R.string.memory_add) { openEditor(initial = EntryKind.CARD) }
        }
        if (entries.isEmpty()) item { Hint(stringResource(R.string.notebook_empty)) }
        items(entries, key = { it.id }) { entry ->
            val last = library.lastAnswers[entry.id]
            Column(Modifier.fillMaxWidth().clickable { openEditor(entry) }.padding(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HorizontalDivider()
                val label = stringResource(entry.kind.label)
                Hint(if (entry.position == null) label else stringResource(R.string.named_field, label,
                    positionLabel(book, entry.position)))
                if (entry.kind == EntryKind.CARD) {
                    Text(entry.question, style = MaterialTheme.typography.titleMedium)
                    Hint(if (entry in due) stringResource(R.string.card_today)
                        else stringResource(R.string.review_next, LocalDate.ofEpochDay(last?.nextDay ?: entry.day).label()))
                } else Text(entry.body, maxLines = 6, overflow = TextOverflow.Ellipsis)
            }
            if (entry.kind != EntryKind.CARD) {
                TextButton(onClick = { openEditor(initial = EntryKind.CARD, source = entry.id) }) {
                    Text(stringResource(R.string.turn_card))
                }
            }
        }
        if (notes.isNotEmpty()) item { Section(stringResource(R.string.all_sessions)) }
        items(notes, key = { it.id }) { note ->
            SessionLine(book, note)
            TextButton(onClick = { openEditor(initial = EntryKind.CARD, source = note.id) }) {
                Text(stringResource(R.string.turn_card))
            }
        }
        val history = library.attempts.filter { answer -> entries.any { it.id == answer.cardId } }
        if (history.isNotEmpty()) item { Section(stringResource(R.string.review_history)) }
        items(history, key = { it.id }) { answer ->
            Column {
                Text(entries.first { it.id == answer.cardId }.question, style = MaterialTheme.typography.titleSmall)
                Hint(stringResource(R.string.after_rating, LocalDate.ofEpochDay(answer.day).label(), stringResource(answer.result.label)))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EntryForm(
    volume: Volume,
    today: LocalDate,
    existing: Entry?,
    initial: EntryKind,
    source: Entry?,
    back: () -> Unit,
    save: (Entry) -> Unit,
    remove: (Entry) -> Unit,
) {
    val book = volume.book
    val id = rememberSaveable { existing?.id ?: newId() }
    var kind by rememberSaveable { mutableStateOf(initial) }
    var body by rememberSaveable { mutableStateOf(existing?.body ?: source?.body.orEmpty()) }
    var question by rememberSaveable { mutableStateOf(existing?.question.orEmpty()) }
    var position by rememberSaveable {
        val origin = existing ?: source
        mutableStateOf(if (origin == null) volume.position.toString() else origin.position?.toString().orEmpty())
    }
    var deleting by rememberSaveable { mutableStateOf(false) }
    val invalid = position.isNotEmpty() && position.toIntOrNull() !in 0..(book.limit ?: 1_000_000)
    val card = kind == EntryKind.CARD
    if (deleting && existing != null) ConfirmDelete(stringResource(R.string.notebook_remove),
        stringResource(R.string.notebook_remove_body), { deleting = false }) {
        deleting = false
        remove(existing)
    }
    Page {
        PageHeader(stringResource(when {
            existing != null -> R.string.edit_entry
            card -> R.string.memory_add
            else -> R.string.note_add
        }), back) {
            if (existing != null) ActionIcon(R.drawable.ic_trash, R.string.notebook_remove) { deleting = true }
        }
        Text(book.title, style = MaterialTheme.typography.titleLarge)
        if (existing == null) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EntryKind.entries.forEach { option ->
                Choice(stringResource(option.label), kind == option) { kind = option }
            }
        }
        Field(position, book.format.unit, number = true, max = 7,
            error = if (invalid) stringResource(R.string.position_error, book.limit ?: 1_000_000) else null) { position = it }
        if (card) {
            Field(question, R.string.question, lines = 2) { question = it }
            if (question.isBlank()) {
                val fiction = book.genre.searchKey() in listOf("fantasia", "romance", "ficcao", "conto",
                    "ficcao cientifica", "contos", "terror", "suspense", "misterio")
                val prompt = stringResource(if (fiction) R.string.candidate_fiction else R.string.candidate_general)
                Column {
                    Hint(stringResource(R.string.prompt_hint))
                    TextButton(onClick = { question = prompt }) { Text(prompt) }
                }
            }
        }
        Field(body, if (card) R.string.answer else kind.label, lines = 5, max = 10000) { body = it }
        Primary(R.string.save, R.drawable.ic_check, enabled = body.isNotBlank() && (!card || question.isNotBlank()) && !invalid) {
            save(Entry(id = id, readingId = existing?.readingId ?: source?.readingId ?: volume.reading.id,
                kind = kind, body = body.trim(), question = if (card) question.trim() else "",
                day = existing?.day ?: today.toEpochDay(), position = position.toIntOrNull()))
        }
    }
}

@Composable
fun PracticeScreen(
    library: Library, today: LocalDate, bookId: String?, back: () -> Unit, grade: (Entry, Recall) -> Unit,
) {
    val cards = library.dueCards(today.toEpochDay(), bookId)
    val current = cards.firstOrNull()
    key(current?.id) {
        var revealed by rememberSaveable { mutableStateOf(false) }
        Page {
            PageHeader(stringResource(R.string.review_pending), back)
            if (current == null) {
                Icon(painterResource(R.drawable.ic_check), null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.review_finished), style = MaterialTheme.typography.headlineMedium)
                Hint(stringResource(R.string.review_finished_hint))
                Primary(R.string.done, onClick = back)
            } else {
                val book = library.byBook.getValue(library.byReading.getValue(current.readingId).bookId)
                Hint(stringResource(R.string.review_due, cards.size))
                BookLine(book)
                current.position?.let { Hint(positionLabel(book, it)) }
                Text(current.question, style = MaterialTheme.typography.headlineMedium)
                if (!revealed) {
                    Hint(stringResource(R.string.review_tip))
                    Primary(R.string.show_answer) { revealed = true }
                } else {
                    HorizontalDivider()
                    Text(current.body)
                    Section(stringResource(R.string.review_grade))
                    for (option in Recall.entries) Secondary(option.label) { grade(current, option) }
                    Hint(stringResource(R.string.answer_delays))
                }
            }
        }
    }
}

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
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

val ptBR: Locale = Locale.forLanguageTag("pt-BR")
fun LocalDate.label(pattern: String = "dd MMM yyyy"): String =
    format(DateTimeFormatter.ofPattern(pattern, ptBR)).removeSuffix(".")

@get:StringRes
val ReadingStatus.label: Int get() = when (this) {
    ReadingStatus.WISHLIST -> R.string.wishlist
    ReadingStatus.READING -> R.string.reading
    ReadingStatus.PAUSED -> R.string.paused
    ReadingStatus.FINISHED -> R.string.finished
    ReadingStatus.DROPPED -> R.string.dropped
}

@get:StringRes
val Format.label: Int get() = when (this) {
    Format.PRINT -> R.string.print
    Format.DIGITAL -> R.string.digital
    Format.AUDIO -> R.string.audio
}

@get:StringRes
val Format.unit: Int get() = when (this) {
    Format.PRINT -> R.string.page_unit
    Format.DIGITAL -> R.string.pct_unit
    Format.AUDIO -> R.string.minute_unit
}

@get:StringRes
val Shift.label: Int get() = when (this) {
    Shift.MORNING -> R.string.morning
    Shift.AFTERNOON -> R.string.afternoon
    Shift.EVENING -> R.string.evening
}

fun android.content.Context.positionText(book: Book, at: Int): String = when (book.format) {
    Format.PRINT -> if (book.length != null) getString(R.string.page_of, at, book.length)
        else getString(R.string.page_at, at)
    Format.DIGITAL -> getString(R.string.percent_value, at)
    Format.AUDIO -> if (book.length != null) getString(R.string.audio_of, at, book.length)
        else getString(R.string.min_value, at)
}

@Composable
fun positionLabel(book: Book, at: Int): String =
    androidx.compose.ui.platform.LocalContext.current.positionText(book, at)

@Composable
fun duration(seconds: Long): String = when {
    seconds >= 3600 -> stringResource(R.string.hours_minutes, seconds / 3600, seconds % 3600 / 60)
    seconds in 1..59 -> stringResource(R.string.sec_value, seconds)
    else -> stringResource(R.string.min_value, seconds / 60)
}

@Composable
fun ActionIcon(@DrawableRes icon: Int, @StringRes description: Int, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(painterResource(icon), stringResource(description), tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun PageHeader(title: String, back: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        if (back != null) ActionIcon(R.drawable.ic_back, R.string.back, back)
        Text(title, Modifier.weight(1f), style = if (back == null) MaterialTheme.typography.headlineLarge
            else MaterialTheme.typography.titleLarge)
        actions()
    }
}

@Composable
fun Page(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = content,
    )
}

@Composable
fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun Section(title: String, action: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        action()
    }
}

@Composable
fun Primary(@StringRes label: Int, @DrawableRes icon: Int? = null, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
    ) {
        if (icon != null) {
            Icon(painterResource(icon), null, Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(stringResource(label), textAlign = TextAlign.Center)
    }
}

@Composable
fun Secondary(@StringRes label: Int, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = MaterialTheme.shapes.medium,
    ) { Text(stringResource(label), textAlign = TextAlign.Center) }
}

@Composable
fun Field(
    value: String,
    @StringRes label: Int,
    modifier: Modifier = Modifier,
    number: Boolean = false,
    max: Int = 500,
    lines: Int = 1,
    error: String? = null,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { next ->
            if (next.length <= max && (!number || next.all { it in '0'..'9' })) onChange(next)
        },
        modifier = modifier.fillMaxWidth(),
        label = { Text(stringResource(label)) },
        shape = MaterialTheme.shapes.medium,
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number)
            else KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        singleLine = lines == 1,
        minLines = lines,
        isError = error != null,
        supportingText = if (error != null) ({ Text(error) }) else null,
    )
}

@Composable
fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected, onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        label = { Text(label) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        leadingIcon = if (selected) ({
            Icon(painterResource(R.drawable.ic_check), null, Modifier.size(16.dp))
        }) else null,
    )
}

@Composable
fun SwitchRow(label: String, selected: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(value = selected, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, Modifier.weight(1f))
        Switch(checked = selected, onCheckedChange = null)
    }
}

@Composable
fun ConfirmDelete(title: String, message: String, dismiss: () -> Unit, confirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = confirm) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun Track(fraction: Float, modifier: Modifier = Modifier) {
    LinearProgressIndicator(
        progress = { fraction.coerceIn(0f, 1f) },
        modifier = modifier.fillMaxWidth().height(7.dp),
        color = MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.outlineVariant,
        gapSize = 0.dp,
        drawStopIndicator = {},
    )
}

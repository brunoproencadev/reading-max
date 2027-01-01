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
import android.content.ContentResolver
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.ui.platform.LocalContext
import br.com.readingmax.LibraryViewModel
import br.com.readingmax.data.Backup
import br.com.readingmax.data.backup
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BackupControls(library: Library, model: LibraryViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<Backup?>(null) }
    var working by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Int?>(null) }
    val onboarding = library.plan == null
    fun access(error: Int, work: suspend () -> Unit) {
        if (working) return
        working = true
        message = null
        scope.launch {
            try {
                work()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                message = error
            } finally {
                working = false
            }
        }
    }
    val export = rememberLauncherForActivityResult(CreateDocument("application/json")) { uri ->
        if (uri != null) access(R.string.archive_write_error) {
            withContext(Dispatchers.IO) {
                require(uri.scheme == ContentResolver.SCHEME_CONTENT)
                val copy = library.backup()
                copy.validate(LocalDate.now())
                val bytes = copy.encode()
                requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
            }
            message = R.string.archive_saved
        }
    }
    val load = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) access(R.string.archive_bad) {
            pending = withContext(Dispatchers.IO) {
                require(uri.scheme == ContentResolver.SCHEME_CONTENT)
                requireNotNull(context.contentResolver.openInputStream(uri)).use { Backup.read(it, LocalDate.now()) }
            }
        }
    }
    if (!onboarding) {
        Section(stringResource(R.string.archive_section))
        Hint(stringResource(R.string.archive_info))
        Text(stringResource(R.string.archive_private))
        if (!working) Secondary(R.string.archive_export) {
            try {
                export.launch("reading-max-${LocalDate.now()}.json")
            } catch (_: android.content.ActivityNotFoundException) {
                message = R.string.archive_write_error
            }
        }
    }
    if (working) LinearProgressIndicator(Modifier.fillMaxWidth())
    else if (library.timer != null) Hint(stringResource(R.string.archive_busy))
    else TextButton(modifier = Modifier.fillMaxWidth(), onClick = {
        try {
            load.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
        } catch (_: android.content.ActivityNotFoundException) {
            message = R.string.archive_bad
        }
    }) { Text(stringResource(R.string.archive_import)) }
    message?.let { Text(stringResource(it)) }

    pending?.let { archive ->
        val fresh = library.books.isEmpty()
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(stringResource(R.string.archive_restore)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.archive_preview, archive.books.size, archive.sessions.size, archive.entries.size))
                    Text(stringResource(when {
                        fresh -> R.string.archive_empty
                        onboarding -> R.string.archive_no_plan
                        else -> R.string.archive_merge
                    }))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pending = null
                    model.save(after = { message = R.string.archive_done }) { restore(archive, fresh) }
                }, enabled = !model.saving) { Text(stringResource(R.string.archive_action)) }
            },
            dismissButton = {
                TextButton(onClick = { pending = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

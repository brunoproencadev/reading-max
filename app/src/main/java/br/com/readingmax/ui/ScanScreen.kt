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
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.TakePicture
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import br.com.readingmax.data.scanBook
import java.io.File
import kotlinx.coroutines.CancellationException

@Composable
fun ScanScreen(back: () -> Unit, useText: (String) -> Unit) {
    BackHandler { back() }
    val context = LocalContext.current
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    var photo by rememberSaveable { mutableStateOf<String?>(null) }
    var error by rememberSaveable { mutableStateOf<Int?>(null) }
    var candidates by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    val directory = remember(context) { File(context.cacheDir, "scans") }
    fun fileUri(file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val camera = rememberLauncherForActivityResult(TakePicture()) { success ->
        val file = pending?.let { File(directory, it) } ?: return@rememberLauncherForActivityResult
        if (success) photo = fileUri(file).toString()
        else {
            file.delete()
            pending = null
        }
    }
    val picker = rememberLauncherForActivityResult(PickVisualMedia()) { result ->
        photo = result?.toString()
    }
    LaunchedEffect(photo) {
        val uri = photo?.let(Uri::parse) ?: return@LaunchedEffect
        candidates = emptyList()
        error = null
        val temporary = pending
        try {
            candidates = scanBook(context.contentResolver, uri)
            if (candidates.isEmpty()) error = R.string.scan_empty
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            error = R.string.scan_fail
        } finally {
            if (temporary != null && !context.isChangingConfigurations()) File(directory, temporary).delete()
            pending = null
            photo = null
        }
    }
    Page {
        PageHeader(stringResource(R.string.scan_book), back)
        Icon(painterResource(R.drawable.ic_camera), null,
            Modifier.align(Alignment.CenterHorizontally).size(64.dp), tint = MaterialTheme.colorScheme.primary)
        Text(stringResource(R.string.scan_instructions))
        Hint(stringResource(R.string.scan_privacy))
        if (photo != null) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(stringResource(R.string.scan_active))
        } else {
            error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
            if (candidates.isNotEmpty()) {
                Section(stringResource(R.string.scan_results))
                Hint(stringResource(R.string.scan_help))
                for (candidate in candidates) {
                    OutlinedButton(onClick = { useText(candidate) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(if (normalizeIsbn(candidate) != null) stringResource(R.string.scan_code, candidate) else candidate)
                    }
                }
            }
            Primary(R.string.camera, R.drawable.ic_camera) {
                try {
                    directory.mkdirs()
                    val file = File.createTempFile("book-", ".jpg", directory)
                    pending = file.name
                    camera.launch(fileUri(file))
                } catch (_: Exception) {
                    pending?.let { File(directory, it).delete() }
                    pending = null
                    error = R.string.scan_camera_error
                }
            }
            Secondary(R.string.select_photo) {
                try {
                    picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                } catch (_: Exception) {
                    error = R.string.scan_fail
                }
            }
            TextButton(onClick = back) { Text(stringResource(R.string.scan_manual)) }
        }
    }
}

private fun android.content.Context.isChangingConfigurations(): Boolean =
    (this as? android.app.Activity)?.isChangingConfigurations == true

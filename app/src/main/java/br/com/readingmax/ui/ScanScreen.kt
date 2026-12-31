package br.com.readingmax.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.TakePicture
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import br.com.readingmax.R
import br.com.readingmax.data.photo
import br.com.readingmax.data.scanBook
import br.com.readingmax.domain.normalizeIsbn
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun ScanScreen(back: () -> Unit, useText: (String, Bitmap?) -> Unit) {
    BackHandler { back() }
    val draft = photoDraft("recognition", clearOnExit = true)
    val image = draft.source
    var retain by rememberSaveable { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }
    var candidates by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    var recognizing by remember { mutableStateOf(false) }
    if (draft.waitForPhoto()) return
    LaunchedEffect(image) {
        val current = image ?: return@LaunchedEffect
        candidates = emptyList()
        error = null
        recognizing = true
        try {
            candidates = scanBook(current)
            if (candidates.isEmpty()) error = R.string.scan_empty
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            error = R.string.scan_fail
        } finally {
            recognizing = false
        }
    }
    Page {
        PageHeader(stringResource(R.string.scan_book), back)
        Icon(painterResource(R.drawable.ic_camera), null,
            Modifier.align(Alignment.CenterHorizontally).size(64.dp), tint = MaterialTheme.colorScheme.primary)
        Text(stringResource(R.string.scan_instructions))
        Hint(stringResource(R.string.scan_privacy))
        if (recognizing) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(stringResource(R.string.scan_active))
        } else {
            error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
            if (candidates.isNotEmpty()) {
                Section(stringResource(R.string.scan_results))
                Hint(stringResource(R.string.scan_help))
                if (image != null) SwitchRow(stringResource(R.string.art_scanned), retain) { retain = it }
                for (candidate in candidates) {
                    OutlinedButton(onClick = { useText(candidate, image.takeIf { retain }) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(if (normalizeIsbn(candidate) != null) stringResource(R.string.scan_code, candidate) else candidate)
                    }
                }
            }
            PhotoInput { draft.start(it); retain = false }
            TextButton(onClick = back) { Text(stringResource(R.string.scan_manual)) }
        }
    }
}

@Composable
internal fun PhotoInput(onPhoto: (Bitmap) -> Unit) {
    val context = LocalContext.current
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    var photo by rememberSaveable { mutableStateOf<String?>(null) }
    var error by rememberSaveable { mutableStateOf<Int?>(null) }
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
        error = null
        val temporary = pending
        try {
            val bitmap = withContext(Dispatchers.IO) { context.contentResolver.photo(uri) }
            onPhoto(bitmap)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            error = R.string.art_error
        } finally {
            if (temporary != null && !context.isChangingConfigurations()) File(directory, temporary).delete()
            pending = null
            photo = null
        }
    }
    if (photo != null) LinearProgressIndicator(Modifier.fillMaxWidth())
    else {
        error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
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
    }
}

private fun android.content.Context.isChangingConfigurations(): Boolean =
    (this as? android.app.Activity)?.isChangingConfigurations == true

package br.com.readingmax.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import br.com.readingmax.R
import br.com.readingmax.LocalArtworkQueue
import br.com.readingmax.data.Artwork
import br.com.readingmax.data.forStory
import br.com.readingmax.data.fetchImage
import br.com.readingmax.domain.*
import android.content.Intent
import android.graphics.Bitmap
import java.io.File
import java.io.IOException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StoryScreen(book: Book, reading: Reading, name: String, back: () -> Unit, addCover: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var night by rememberSaveable { mutableStateOf(true) }
    var opening by rememberSaveable { mutableStateOf(false) }
    var cover by rememberSaveable { mutableStateOf(true) }
    var title by rememberSaveable { mutableStateOf(true) }
    var rating by rememberSaveable { mutableStateOf(true) }
    var signed by rememberSaveable { mutableStateOf(false) }
    var date by rememberSaveable { mutableStateOf(false) }
    var phrase by rememberSaveable { mutableStateOf("") }
    val signature = listOfNotNull(
        name.takeIf { signed && it.isNotBlank() },
        reading.finishedOn?.takeIf { date }?.let { LocalDate.ofEpochDay(it).label() },
    ).joinToString("  ·  ")
    val original = rememberArtwork(book, 1536)
    val offline = LocalArtworkQueue.current?.paused == true
    val art = key(original, offline) {
        produceState<Artwork?>(null) {
            value = original?.forStory(book) { context.fetchImage(it, 1536, offline) }
        }.value
    }
    val hasCover = art?.front != null
    val options = StoryOptions(night, cover && hasCover, title, reading.rating.takeIf { rating }, phrase.trim(), signature, opening)
    val empty = art != null && !options.cover && !options.title
    var message by remember { mutableStateOf<Int?>(null) }
    var working by remember { mutableStateOf(false) }
    var pending by rememberSaveable { mutableStateOf<File?>(null) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var bitmap by remember(book, art, options) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(book, art, options) {
        message = null
        if (art == null || empty) return@LaunchedEffect
        if (options.caption.isNotEmpty()) delay(160)
        try {
            bitmap = withContext(Dispatchers.Default) { context.renderStory(book, art.front, options, art.spine) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            message = R.string.story_error
        }
    }
    fun export(task: suspend () -> Unit) {
        if (working) return
        working = true
        scope.launch {
            try {
                task()
            } catch (e: CancellationException) {
                throw e
            } catch (_: android.content.ActivityNotFoundException) {
                message = R.string.story_share_error
            } catch (_: Exception) {
                message = R.string.story_error
            } finally {
                working = false
            }
        }
    }
    val save = rememberLauncherForActivityResult(CreateDocument("image/png")) { uri ->
        val source = pending
        pending = null
        if (source != null) export {
            withContext(Dispatchers.IO) {
                try {
                    if (uri != null) source.inputStream().use { png ->
                        (context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException()).use { png.copyTo(it) }
                    }
                } finally {
                    source.delete()
                }
            }
            if (uri != null) message = R.string.story_saved
        }
    }
    val image = bitmap
    if (expanded && image != null) Dialog(
        onDismissRequest = { expanded = false },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding(),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Image(image.asImageBitmap(), stringResource(R.string.story_preview),
                Modifier.fillMaxWidth().weight(1f))
            TextButton(onClick = { expanded = false }) {
                Text(stringResource(R.string.story_close), color = Color.White)
            }
        }
    }
    Page {
        PageHeader(stringResource(R.string.story), back)
        val ready = image != null && !working && pending == null
        if (empty) Hint(stringResource(R.string.story_empty))
        else Box(Modifier.widthIn(max = 450.dp).fillMaxWidth(.66f).aspectRatio(9f / 16f).align(Alignment.CenterHorizontally),
            contentAlignment = Alignment.Center) {
            if (image != null) Image(image.asImageBitmap(), stringResource(R.string.story_preview),
                Modifier.fillMaxSize().clickable(onClickLabel = stringResource(R.string.story_expand)) { expanded = true })
            else if (message == null) CircularProgressIndicator()
        }
        TextButton(enabled = image != null, onClick = { expanded = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(stringResource(R.string.story_size))
        }
        if (art != null && !hasCover) {
            Hint(stringResource(if (original?.front != null) R.string.art_display_only else R.string.story_no_cover))
            Secondary(R.string.add_cover, addCover)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Choice(stringResource(R.string.story_night), night) { night = true }
            Choice(stringResource(R.string.story_paper), !night) { night = false }
        }
        Section(stringResource(R.string.story_options))
        Column {
            SwitchRow(stringResource(R.string.story_opening), opening) { opening = it }
            if (hasCover) SwitchRow(stringResource(R.string.story_cover), cover) { cover = it }
            SwitchRow(stringResource(R.string.story_title), title) { title = it }
            if (reading.rating != null) SwitchRow(stringResource(R.string.story_rating), rating) { rating = it }
            if (name.isNotBlank()) SwitchRow(stringResource(R.string.story_name), signed) { signed = it }
            if (reading.finishedOn != null) SwitchRow(stringResource(R.string.story_date), date) { date = it }
        }
        Field(phrase, R.string.story_quote, max = 160, lines = 2) { phrase = it }
        Hint(stringResource(R.string.story_quote_hint))
        message?.let { Text(stringResource(it)) }
        Primary(R.string.story_share, R.drawable.ic_share, enabled = ready) {
            if (image != null) export {
                val uri = withContext(Dispatchers.IO) { context.storyUri(image) }
                context.startActivity(Intent.createChooser(storyIntent(uri), context.getString(R.string.story_export)))
            }
        }
        if (image != null && ready) Secondary(R.string.story_save) {
            export {
                // Keep the exact preview across activity recreation while the system picker is open.
                pending = withContext(Dispatchers.IO) { context.cacheStory(image) }
                try {
                    save.launch("reading-max.png")
                } catch (_: android.content.ActivityNotFoundException) {
                    val file = pending
                    pending = null
                    withContext(Dispatchers.IO) { file?.delete() }
                    message = R.string.story_error
                }
            }
        }
    }
}

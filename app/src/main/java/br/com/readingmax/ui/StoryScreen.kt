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
import android.content.Intent
import android.graphics.Bitmap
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
fun StoryScreen(book: Book, reading: Reading, name: String, back: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var night by rememberSaveable { mutableStateOf(true) }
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
    val options = StoryOptions(night, cover, title, reading.rating.takeIf { rating }, phrase.trim(), signature)
    var message by remember { mutableStateOf<Int?>(null) }
    var working by remember { mutableStateOf(false) }
    var bitmap by remember(options) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(book, options) {
        message = null
        if (!options.cover && !options.title) return@LaunchedEffect
        delay(160)
        try {
            val jacket = if (options.cover) context.catalogCover(book, 560) else null
            bitmap = withContext(Dispatchers.Default) { context.renderStory(book, jacket, options) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            message = R.string.story_error
        }
    }
    fun export(task: suspend (Bitmap) -> Unit) {
        val ready = bitmap ?: return
        if (working) return
        working = true
        scope.launch {
            try {
                task(ready)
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
        if (uri != null) export { image ->
            withContext(Dispatchers.IO) { image.writePng(context.contentResolver.openOutputStream(uri, "wt")) }
            message = R.string.story_saved
        }
    }
    Page {
        PageHeader(stringResource(R.string.story), back)
        val image = bitmap
        if (!cover && !title) Hint(stringResource(R.string.story_empty))
        else Box(Modifier.fillMaxWidth(.66f).aspectRatio(9f / 16f).align(Alignment.CenterHorizontally),
            contentAlignment = Alignment.Center) {
            if (image != null) Image(image.asImageBitmap(), stringResource(R.string.story_preview), Modifier.fillMaxSize())
            else if (message == null) CircularProgressIndicator()
        }
        Hint(stringResource(R.string.story_size), Modifier.align(Alignment.CenterHorizontally))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Choice(stringResource(R.string.story_night), night) { night = true }
            Choice(stringResource(R.string.story_paper), !night) { night = false }
        }
        Section(stringResource(R.string.story_options))
        Column {
            SwitchRow(stringResource(R.string.story_cover), cover) { cover = it }
            SwitchRow(stringResource(R.string.story_title), title) { title = it }
            if (reading.rating != null) SwitchRow(stringResource(R.string.story_rating), rating) { rating = it }
            if (name.isNotBlank()) SwitchRow(stringResource(R.string.story_name), signed) { signed = it }
            SwitchRow(stringResource(R.string.story_date), date) { date = it }
        }
        Field(phrase, R.string.story_quote, max = 160, lines = 2) { phrase = it }
        Hint(stringResource(R.string.story_quote_hint))
        message?.let { Text(stringResource(it)) }
        Primary(R.string.story_share, R.drawable.ic_share, enabled = image != null && !working) {
            export { ready ->
                val uri = withContext(Dispatchers.IO) { context.storyUri(ready) }
                context.startActivity(Intent.createChooser(storyIntent(uri), context.getString(R.string.story_export)))
            }
        }
        if (image != null && !working) Secondary(R.string.story_save) {
            try {
                save.launch("reading-max.png")
            } catch (_: android.content.ActivityNotFoundException) {
                message = R.string.story_error
            }
        }
    }
}

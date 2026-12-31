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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.platform.LocalFocusManager
import br.com.readingmax.data.Catalog
import br.com.readingmax.data.CatalogHit
import br.com.readingmax.data.BookPhoto
import br.com.readingmax.data.Face
import androidx.activity.compose.BackHandler
import kotlinx.serialization.json.Json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun CatalogScreen(
    library: Library,
    catalog: Catalog,
    initial: String,
    back: () -> Unit,
    detail: (String) -> Unit,
    @androidx.annotation.StringRes notice: Int? = null,
    save: (Book, Reading, BookPhoto?) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf(initial.take(200)) }
    var scanning by rememberSaveable { mutableStateOf(false) }
    var scanned by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var approved by remember { mutableStateOf<BookPhoto?>(null) }
    val confirm: (Book, Reading) -> Unit = { book, reading -> save(book, reading, approved) }
    var manual by rememberSaveable { mutableStateOf(false) }
    var selection by rememberSaveable { mutableStateOf<String?>(null) }
    var hits by remember { mutableStateOf<List<CatalogHit>?>(null) }
    var previous by remember { mutableStateOf<List<CatalogHit>?>(null) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val listState = rememberLazyListState()
    val isbn = normalizeIsbn(query)
    if (scanning) {
        ScanScreen(back = { scanning = false }) { text, image ->
            query = text
            approved = null
            scanned = image
            hits = null
            previous = null
            failed = false
            scanning = false
        }
        return
    }
    scanned?.let { image ->
        PhotoCrop(image, null, back = { scanned = null }) { crop ->
            approved = crop
            scanned = null
        }
        return
    }
    val invalid = query.trim().matches(Regex("[0-9 Xx-]{10,}")) && isbn == null
    fun find(edition: CatalogHit? = null) {
        if (loading || invalid || query.isBlank()) return
        focus.clearFocus()
        loading = true
        failed = false
        previous = if (edition == null) null else hits
        hits = null
        val search = query.trim()
        scope.launch {
            try {
                val response = if (edition == null) catalog.search(search) else catalog.otherEditions(edition)
                if (query.trim() == search) hits = response
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (query.trim() == search) failed = true
            } finally {
                loading = false
            }
        }
    }
    if (manual) {
        BackHandler { manual = false }
        val draft = remember(query) {
            when {
                isbn != null -> Book(title = "", isbn = isbn)
                query.isBlank() || invalid -> null
                else -> Book(title = query.trim())
            }
        }
        BookEditor(library, null, { manual = false }, draft, confirm)
        return
    }
    selection?.let { serialized ->
        val hit = remember(serialized) { Json.decodeFromString<CatalogHit>(serialized) }
        LaunchedEffect(serialized) {
            if (hit.edition == null) return@LaunchedEffect
            val book = try {
                catalog.complete(hit)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                hit.book
            }
            if (selection == serialized) selection = Json.encodeToString(hit.copy(book = book, edition = null))
        }
        BackHandler { selection = null }
        EditionConfirmation(library, hit.book, back = { selection = null }, other = {
            selection = null
            if (hit.work != null) find(hit)
            else if (hits == null || (isbn != null && previous == null)) {
                query = hit.book.title.take(200)
                previous = null
                hits = null
            }
        }, photo = approved, loading = hit.edition != null, skip = {
            selection = Json.encodeToString(hit.copy(edition = null))
        }, save = confirm)
        return
    }
    LazyColumn(
        Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { PageHeader(stringResource(R.string.add_book), back) }
        if (notice != null) item { Hint(stringResource(notice)) }
        approved?.let { crop ->
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(if (crop.face == Face.FRONT) R.string.art_scanned_front else R.string.art_scanned_spine),
                        Modifier.weight(1f))
                    ActionIcon(R.drawable.ic_trash, R.string.art_discard) { approved = null }
                }
            }
        }
        item {
            Field(query, R.string.catalog_label, max = 200, error = if (invalid) stringResource(R.string.catalog_invalid) else null) {
                query = it
                hits = null
                previous = null
                failed = false
            }
        }
        item {
            Primary(R.string.catalog_go, R.drawable.ic_search, enabled = !loading && !invalid && query.isNotBlank()) { find() }
        }
        item {
            Secondary(R.string.scan_book) { scanning = true }
        }
        item {
            Secondary(R.string.catalog_manual) { manual = true }
        }
        item { Hint(stringResource(R.string.catalog_note)) }
        if (!loading && previous != null) item {
            Secondary(R.string.catalog_back) { hits = previous; previous = null; failed = false }
        }
        when {
            loading -> item {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Hint(stringResource(R.string.catalog_loading))
            }
            failed -> item { Text(stringResource(R.string.catalog_error), color = MaterialTheme.colorScheme.error) }
            hits?.isEmpty() == true -> item { Text(stringResource(R.string.catalog_none)) }
            hits != null -> {
                item {
                    Section(stringResource(R.string.catalog_results))
                    Hint(stringResource(R.string.catalog_hint))
                }
                items(hits.orEmpty()) { hit ->
                    val book = hit.book
                    val known = library.books.firstOrNull { it.isbn.isNotEmpty() && it.isbn == book.isbn }
                    val open = {
                        if (known != null) detail(known.id)
                        else selection = Json.encodeToString(hit.copy(book = book.copy(id = newId(),
                            addedAt = System.currentTimeMillis())))
                    }
                    HorizontalDivider()
                    BookLine(book, onClick = open)
                    val pages = book.length?.let { stringResource(R.string.catalog_pages, it) }
                    val tags = listOfNotNull(book.publisher, book.year?.toString(), book.language,
                        pages, book.isbn, book.source).filter(String::isNotBlank)
                    Hint(tags.joinToString(" · "))
                    if (isbn != null && isbn == book.isbn) Text(stringResource(R.string.catalog_isbn),
                        color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = open, modifier = Modifier.weight(1f)) {
                            Text(stringResource(if (known == null) R.string.catalog_add else R.string.catalog_library))
                        }
                        if (hit.work != null) TextButton(onClick = { find(hit) }, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.catalog_options))
                        }
                    }
                }
            }
        }
    }
}

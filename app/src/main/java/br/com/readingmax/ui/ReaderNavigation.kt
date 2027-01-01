package br.com.readingmax.ui

import android.net.Uri
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.unit.sp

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
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import br.com.readingmax.LibraryViewModel
import br.com.readingmax.data.BookPhoto
import br.com.readingmax.data.withPublisherCredits
import java.time.LocalDateTime
import kotlinx.serialization.json.Json

private enum class Tab(val route: String, val icon: Int, val label: Int) {
    TODAY("today", R.drawable.ic_today, R.string.today),
    SHELF("shelf", R.drawable.ic_shelf, R.string.shelf),
    EXPLORE("explore", R.drawable.ic_discover, R.string.explore),
    PROFILE("profile", R.drawable.ic_profile, R.string.profile),
}

@Composable
fun ReaderNavigation(library: Library, model: LibraryViewModel, time: LocalDateTime,
    widgetTarget: String?, consumed: () -> Unit) {
    val nav = rememberNavController()
    val plan = requireNotNull(library.plan)
    val today = time.toLocalDate()
    val back: () -> Unit = { nav.navigateUp() }
    val entry by nav.currentBackStackEntryAsState()
    val current = entry?.destination?.route
    fun open(path: String) = nav.navigate(path) { launchSingleTop = true }
    fun catalog(title: String) = open("catalog?query=" + Uri.encode(title))
    val add: () -> Unit = { catalog("") }
    fun choose(book: Book) {
        open("suggestion?book=" + Uri.encode(Json.encodeToString(book.copy(id = newId(), addedAt = System.currentTimeMillis()))))
    }
    fun addBook(book: Book, reading: Reading, photo: BookPhoto? = null) {
        val destination = nav.currentDestination?.route ?: return
        model.save(after = {
            nav.navigate("book/${book.id}") { popUpTo(destination) { inclusive = true } }
        }) { saveBook(book, reading, photo) }
    }
    val detail: (String) -> Unit = { open("book/$it") }
    LaunchedEffect(widgetTarget) {
        if (widgetTarget != null) {
            when {
                widgetTarget == "today" -> open("today")
                widgetTarget == "settings" || model.privateWidgets -> open("settings")
                widgetTarget == "add" -> add()
                widgetTarget in library.byBook -> detail(widgetTarget)
                else -> open("shelf")
            }
            consumed()
        }
    }
    val manual: (String) -> Unit = { open("log/$it") }
    val confirmation = model.confirmedPlan
    LaunchedEffect(confirmation, plan.id) {
        if (confirmation == null || confirmation.planId != plan.id) return@LaunchedEffect
        if (nav.currentDestination?.route == "editPlan") back()
        if (confirmation.logBookId != null && library.timer == null) {
            library.current.firstOrNull { it.book.id == confirmation.logBookId }?.let { manual(it.reading.id) }
        }
        model.planHandled()
    }
    val editSession: (String) -> Unit = { open("session/$it") }
    fun timer(readingId: String) {
        if (library.timer != null) open("timer")
        else {
            val start = model.now()
            model.save(after = { open("timer") }) { startTimer(readingId, start) }
        }
    }
    fun saved(bookId: String, fromTimer: Boolean, finished: Boolean) {
        if (fromTimer) nav.popBackStack("timer", inclusive = true) else nav.popBackStack()
        if (finished) detail(bookId)
    }
    Column {
        NavHost(nav, startDestination = "today", modifier = Modifier.weight(1f)) {
            composable("today") {
                TodayScreen(library, time, { open("plan") }, add, detail, ::timer, manual) { open("review/all") }
            }
            composable("plan") {
                PlanScreen(library, today, back, { open("editPlan") }, add, detail, manual) { updated ->
                    model.save { setPlan(updated) }
                }
            }
            composable("editPlan") {
                PlanEditor(library, model, today, back)
            }
            composable("shelf") {
                ShelfScreen(library, add, detail, { open("images") }) { change ->
                    model.save(exclusive = false) {
                        updatePreferences { copy(shelf = (shelf ?: ShelfSettings()).change()) }
                    }
                }
            }
            composable("images") {
                CoverageScreen(library.books, model.artwork, back, { open("identify/$it") }, { open("artwork/$it") }) {
                    open("capture/${it.name}")
                }
            }
            composable("capture/{filter}") { route ->
                val filter = ImageFilter.entries.find { it.name == route.arguments?.getString("filter") }
                CaptureSequence(library.books, filter ?: ImageFilter.ALL, model, back)
            }
            composable("identify/{id}") { route ->
                val book = library.byBook[route.arguments?.getString("id")]
                if (book != null) IdentifyScreen(book, model.catalog, back) { selected ->
                    model.save(back) { identify(book, selected) }
                } else MissingItem(back)
            }
            composable("explore") {
                ExploreScreen(library, ::catalog, detail, ::choose)
            }
            composable("catalog?query={query}") { route ->
                CatalogScreen(library, model.catalog, route.arguments?.getString("query").orEmpty(), back, detail, save = ::addBook)
            }
            composable("profile") {
                ProfileScreen(library, today, { open("plan") }, { open("editPlan") }, { open("settings") }, editSession)
            }
            composable("settings") {
                SettingsScreen(library.preferences, plan.shift, back, model.privateWidgets, model::setWidgetPrivacy,
                    backup = { BackupControls(library, model) }) { change ->
                    model.save(exclusive = false) { updatePreferences(change) }
                }
            }
            composable("suggestion?book={book}") { route ->
                val book = remember(route) { Json.decodeFromString<Book>(requireNotNull(route.arguments?.getString("book"))) }
                EditionConfirmation(library, book, back, { catalog(book.title) }) { item, reading -> addBook(item, reading) }
            }
            composable("book/{id}") { route ->
                val volume = library.volumes.find { it.book.id == route.arguments?.getString("id") }
                if (volume != null) {
                    BookDetail(library, volume, model, back, edit = { open("editBook/${volume.book.id}") },
                        artwork = { open("artwork/${volume.book.id}") },
                        timer = { timer(volume.reading.id) }, manual = { manual(volume.reading.id) },
                        editSession = editSession, story = { open("story/$it") },
                        notebook = { open("notebook/${volume.book.id}") })
                } else MissingItem(back)
            }
            composable("artwork/{id}") { route ->
                val book = library.byBook[route.arguments?.getString("id")]
                if (book != null) {
                    ArtworkScreen(book, back, model)
                } else MissingItem(back)
            }
            composable("story/{id}") { route ->
                val reading = library.byReading[route.arguments?.getString("id")]
                if (reading != null && reading.status == ReadingStatus.FINISHED) {
                    StoryScreen(library.byBook.getValue(reading.bookId).withPublisherCredits(), reading, plan.name, back) {
                        open("artwork/${reading.bookId}")
                    }
                } else MissingItem(back)
            }
            composable("notebook/{id}") { route ->
                val volume = library.volumes.find { it.book.id == route.arguments?.getString("id") }
                if (volume != null) NotebookScreen(library, volume, today, back,
                    practice = { open("review/${volume.book.id}") },
                    save = { item, editing, close -> model.save(close) { saveEntry(item, editing) } },
                    remove = { item -> model.save { deleteEntry(item.id) } },
                ) else MissingItem(back)
            }
            composable("review/{id}") { route ->
                val id = route.arguments?.getString("id")?.takeUnless { it == "all" }
                PracticeScreen(library, today, id, back) { item, result -> model.save { review(item, result) } }
            }
            composable("editBook/{id}") { route ->
                val volume = library.volumes.find { it.book.id == route.arguments?.getString("id") }
                if (volume != null) {
                    BookEditor(library, volume, back) { book, reading ->
                        model.save(back) { saveBook(book, reading) }
                    }
                } else MissingItem(back)
            }
            composable("timer") {
                val active = library.active
                val timer = library.timer
                if (active != null && timer != null) {
                    TimerScreen(timer, active, model, back) { open("confirm/${timer.id}") }
                } else MissingItem(back)
            }
            composable("confirm/{id}") { route ->
                val timer = library.timer?.takeIf { it.id == route.arguments?.getString("id") }
                val reading = library.active?.reading
                if (timer != null && reading != null && !timer.running) {
                    SessionEditor(library, reading, today, back, timer = timer, remove = {}) { log, finish ->
                        model.save(after = { saved(reading.bookId, true, finish) }) { saveSession(log, finish) }
                    }
                } else MissingItem(back)
            }
            composable("log/{id}") { route ->
                val reading = library.byReading[route.arguments?.getString("id")]
                if (reading != null) {
                    SessionEditor(library, reading, today, back, remove = {}) { log, finish ->
                        model.save(after = { saved(reading.bookId, false, finish) }) { saveSession(log, finish) }
                    }
                } else MissingItem(back)
            }
            composable("session/{id}") { route ->
                val session = library.sessions.find { it.id == route.arguments?.getString("id") }
                if (session != null) {
                    SessionEditor(library, library.byReading.getValue(session.readingId), today, back,
                        editing = session, remove = { model.save(back) { removeSession(it) } }) { log, _ ->
                        model.save(back) { saveSession(log, finish = false, editing = true) }
                    }
                } else MissingItem(back)
            }
        }
        if (Tab.entries.any { it.route == current }) {
            HorizontalDivider()
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface,
                windowInsets = WindowInsets(0, 0, 0, 0)) {
                Tab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = current == tab.route,
                        onClick = {
                            if (current != tab.route) nav.navigate(tab.route) {
                                popUpTo("today") { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(painterResource(tab.icon), null) },
                        label = {
                            BasicText(stringResource(tab.label), maxLines = 1,
                                style = MaterialTheme.typography.labelMedium.copy(color = LocalContentColor.current),
                                autoSize = TextAutoSize.StepBased(11.sp, 14.sp, .5.sp))
                        },
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun MissingItem(back: () -> Unit) {
    Page { PageHeader(stringResource(R.string.outdated), back) }
}

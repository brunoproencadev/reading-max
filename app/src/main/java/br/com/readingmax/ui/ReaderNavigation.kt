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
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import br.com.readingmax.LibraryViewModel
import java.time.LocalDateTime

private enum class Tab(val route: String, val icon: Int, val label: Int) {
    TODAY("today", R.drawable.ic_today, R.string.today),
    SHELF("shelf", R.drawable.ic_shelf, R.string.shelf),
    PROFILE("profile", R.drawable.ic_profile, R.string.profile),
}

@Composable
fun ReaderNavigation(library: Library, model: LibraryViewModel, time: LocalDateTime) {
    val nav = rememberNavController()
    val plan = requireNotNull(library.plan)
    val today = time.toLocalDate()
    val back: () -> Unit = { nav.navigateUp() }
    val entry by nav.currentBackStackEntryAsState()
    val current = entry?.destination?.route
    fun open(path: String) = nav.navigate(path) { launchSingleTop = true }
    val add: () -> Unit = { open("add") }
    val detail: (String) -> Unit = { open("book/$it") }
    Column {
        NavHost(nav, startDestination = "today", modifier = Modifier.weight(1f)) {
            composable("today") {
                TodayScreen(library, time, openPlan = { open("plan") }, add = add, open = detail)
            }
            composable("plan") {
                PlanScreen(library, today, back, edit = { open("editPlan") }) { updated ->
                    model.save { setPlan(updated) }
                }
            }
            composable("editPlan") {
                PlanEditor(plan, today, back) { updated -> model.save(back) { setPlan(updated) } }
            }
            composable("shelf") {
                ShelfScreen(library, add, detail)
            }
            composable("profile") {
                ProfileScreen(library, today, { open("plan") }, { open("editPlan") }, { open("settings") }) { id ->
                    library.sessions.find { it.id == id }?.let { detail(library.bookFor(it).id) }
                }
            }
            composable("settings") {
                SettingsScreen(library.preferences, back) { change ->
                    model.save(exclusive = false) { updatePreferences(change) }
                }
            }
            composable("add") {
                BookEditor(library, null, back) { book, reading ->
                    model.save(after = {
                        nav.navigate("book/${book.id}") { popUpTo("add") { inclusive = true } }
                    }) { saveBook(book, reading) }
                }
            }
            composable("book/{id}") { route ->
                val volume = library.volumes.find { it.book.id == route.arguments?.getString("id") }
                if (volume != null) {
                    BookDetail(library, volume, model, back, edit = { open("editBook/${volume.book.id}") })
                } else MissingItem(back)
            }
            composable("editBook/{id}") { route ->
                val volume = library.volumes.find { it.book.id == route.arguments?.getString("id") }
                if (volume != null) {
                    BookEditor(library, volume, back) { book, reading ->
                        model.save(back) { saveBook(book, reading) }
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
                        label = { Text(stringResource(tab.label), style = MaterialTheme.typography.labelMedium) },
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

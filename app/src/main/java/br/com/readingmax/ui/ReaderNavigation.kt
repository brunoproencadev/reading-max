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
import androidx.navigation.compose.rememberNavController
import br.com.readingmax.LibraryViewModel
import java.time.LocalDateTime

@Composable
fun ReaderNavigation(library: Library, model: LibraryViewModel, time: LocalDateTime) {
    val nav = rememberNavController()
    val plan = requireNotNull(library.plan)
    val today = time.toLocalDate()
    val back: () -> Unit = { nav.navigateUp() }
    NavHost(nav, startDestination = "today") {
        composable("today") {
            TodayScreen(library, time, openPlan = { nav.navigate("plan") })
        }
        composable("plan") {
            PlanScreen(library, today, back, edit = { nav.navigate("editPlan") }) { updated ->
                model.save { setPlan(updated) }
            }
        }
        composable("editPlan") {
            PlanEditor(plan, today, back) { updated ->
                model.save(back) { setPlan(updated) }
            }
        }
    }
}

package br.com.readingmax

import android.os.Bundle
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import br.com.readingmax.domain.Appearance
import br.com.readingmax.ui.PlanEditor
import br.com.readingmax.ui.BackupControls
import br.com.readingmax.ui.ReadingTheme
import br.com.readingmax.ui.ReaderNavigation
import br.com.readingmax.widget.WIDGET_TARGET
import java.time.LocalDateTime
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private var widgetTarget by mutableStateOf<String?>(null)
    private val model by viewModels<LibraryViewModel> {
        viewModelFactory { initializer { LibraryViewModel(application as ReadingApplication) } }
    }

    override fun onStop() {
        model.checkpointTimer()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        widgetTarget = intent.getStringExtra(WIDGET_TARGET)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) widgetTarget = intent.getStringExtra(WIDGET_TARGET)
        enableEdgeToEdge()
        setContent {
            val library by model.library.collectAsStateWithLifecycle()
            val dark = when (library?.preferences?.appearance) {
                Appearance.LIGHT -> false
                Appearance.DARK -> true
                else -> isSystemInDarkTheme()
            }
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            val lifecycle = LocalLifecycleOwner.current.lifecycle
            val time by produceState(LocalDateTime.now(), lifecycle) {
                lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    while (true) {
                        value = LocalDateTime.now()
                        delay(60_000L - value.second * 1000L)
                        model.checkpointTimer()
                    }
                }
            }
            CompositionLocalProvider(LocalArtworkQueue provides model.artwork) {
                ReadingTheme(dark) {
                    Surface(color = MaterialTheme.colorScheme.background) {
                        Box(
                            Modifier.fillMaxSize().safeDrawingPadding(),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            val current = library
                            Box(Modifier.widthIn(max = 680.dp).fillMaxSize()) {
                                when {
                                    current == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                                    current.plan == null -> PlanEditor(current, model, time.toLocalDate(), ::finish) {
                                        BackupControls(current, model)
                                    }
                                    else -> ReaderNavigation(current, model, time, widgetTarget) { widgetTarget = null }
                                }
                            }
                            model.error?.let { message ->
                                val retry = message == R.string.load_error
                                AlertDialog(
                                    onDismissRequest = { if (!retry) model.dismissError() },
                                    title = { Text(stringResource(if (retry) R.string.app_name else R.string.error_title)) },
                                    text = { Text(stringResource(message)) },
                                    confirmButton = {
                                        TextButton(onClick = { if (retry) model.observe() else model.dismissError() }) {
                                            Text(stringResource(if (retry) R.string.retry else R.string.close))
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

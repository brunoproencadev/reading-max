package br.com.readingmax.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import br.com.readingmax.R
import br.com.readingmax.data.BookPhoto
import br.com.readingmax.data.Face
import br.com.readingmax.domain.newId
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Raw photos stay in memory across configuration changes. Only a crop approved for
// a future catalog save may be restored from private cache after process death.
internal class PhotoDraft(private val state: SavedStateHandle, private val folder: File) : ViewModel() {
    var source by mutableStateOf<Bitmap?>(null)
        private set
    var approved by mutableStateOf<BookPhoto?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var missing by mutableStateOf(false)
        private set
    private var io: Job? = null
    private var file: File? = null

    init {
        val name = state.get<String>("photo")
        if (name != null) {
            val face = Face.entries.find { name.startsWith("${it.name}-") }
            if (face == null || File(name).name != name) {
                missing = true
            } else {
                val pending = File(folder, name)
                file = pending
                loading = true
                io = viewModelScope.launch {
                    val image = withContext(Dispatchers.IO) {
                        try { pending.inputStream().use { BitmapFactory.decodeStream(it) } }
                        catch (_: IOException) { null }
                    }
                    approved = image?.let { BookPhoto(face, it) }
                    missing = image == null
                    loading = false
                }
            }
        }
    }

    fun start(image: Bitmap?) {
        clear()
        if (image != null) {
            source = image
            state["photo"] = "unapproved"
        }
    }

    fun approve(crop: BookPhoto) {
        if (loading) return
        source = null
        approved = crop
        loading = true
        val target = File(folder, "${crop.face.name}-${newId()}.png")
        file = target
        io = viewModelScope.launch {
            var saved = false
            try {
                withContext(Dispatchers.IO) {
                    folder.mkdirs()
                    val yesterday = System.currentTimeMillis() - 86_400_000L
                    folder.listFiles()?.filter { it.lastModified() < yesterday }?.forEach { it.delete() }
                    crop.image.writePng(target.outputStream().buffered())
                }
                state["photo"] = target.name
                saved = true
            } catch (_: IOException) {
                // The in-memory crop can still be added. A fresh process will report its loss.
            } finally {
                if (!saved) target.delete()
                if (target == file) loading = false
            }
        }
    }

    fun clear() {
        io?.cancel()
        file?.delete()
        file = null
        state.remove<String>("photo")
        source = null
        approved = null
        missing = false
        loading = false
    }

    override fun onCleared() = clear()
}

@Composable
internal fun photoDraft(key: String, clearOnExit: Boolean = false): PhotoDraft {
    val directory = LocalContext.current.cacheDir
    val draft = viewModel<PhotoDraft>(key = key) {
        PhotoDraft(createSavedStateHandle(), File(directory, "photo-drafts"))
    }
    if (clearOnExit) {
        // Nested pickers can be dismissed without popping the owning navigation entry.
        val activity = LocalActivity.current
        DisposableEffect(draft) {
            onDispose { if (activity?.isChangingConfigurations != true) draft.clear() }
        }
    }
    return draft
}

@Composable
internal fun PhotoDraft.waitForPhoto(): Boolean {
    if (loading) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        return true
    }
    if (missing) {
        Page {
            Text(stringResource(R.string.art_draft_missing))
            Secondary(R.string.art_discard, ::clear)
        }
        return true
    }
    return false
}

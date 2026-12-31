package com.example.playmark.ui

import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import com.example.playmark.*
import java.io.File
import kotlinx.coroutines.*

@Composable
fun NotesScreen(downloads: ModelDownloads, setup: Setup, apiKey: String?, settings: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = setup.prefs
    val model = EmbeddingModels.default
    var link by rememberSaveable { mutableStateOf("") }
    val library = remember { NoteLibrary(File(context.filesDir, "library")) }
    val thumbnails = remember { ThumbnailStore(File(context.filesDir, "thumbs")) }
    var history by remember {
        mutableStateOf(prefs.getString("videoHistory", "").orEmpty().lines().filter { it.isNotBlank() })
    }
    var videos by remember { mutableStateOf<List<SavedVideo>?>(null) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var report by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    // The run lives in the app, not in this screen: it goes on when the app is not on screen.
    val creation = (context.applicationContext as PlaymarkApp).noteCreation
    val running = creation.running
    val outcome = creation.outcome
    var details by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        videos = withContext(Dispatchers.IO) {
            clearLegacyTranscripts(File(context.filesDir, "captions"))
            library.videos()
        }
        val savedIds = videos.orEmpty().mapTo(mutableSetOf()) { it.id }
        withContext(Dispatchers.IO) { thumbnails.prune(savedIds) }
    }

    LaunchedEffect(outcome) {
        if (outcome == null) return@LaunchedEffect
        report = outcome.report
        if (outcome.saved) {
            videos = withContext(Dispatchers.IO) { library.videos() }
            // Stay on the home screen: the new video is at the top of the library.
            status = "Saved in your library."
            link = ""
        } else status = outcome.report
        creation.outcomeShown()
    }

    fun removeFromHistory(id: String) {
        history = history.filterNot { it == id }
        prefs.edit().putString("videoHistory", history.joinToString("\n")).apply()
    }

    fun forget(id: String) {
        videos = videos?.filterNot { it.id == id }
        removeFromHistory(id)
        if (selected == id) selected = null
    }

    val video = videos?.find { it.id == selected }
    if (video != null) {
        VideoReader(
            library, video,
            // The notes may have been changed in the reader: read the library again (its counts).
            close = {
                selected = null
                scope.launch { videos = withContext(Dispatchers.IO) { library.videos() } }
            },
            onEmptied = {
                scope.launch {
                    withContext(Dispatchers.IO) { thumbnails.delete(video.id) }
                    forget(video.id)
                }
            },
        )
        return
    }

    fun create(id: String) {
        history = listOf(id) + history.filterNot { it == id }
        prefs.edit().putString("videoHistory", history.joinToString("\n")).apply()
        report = ""
        details = false
        status = ""
        creation.start(id)
    }

    val id = extractVideoId(link)
    val savedIds = videos.orEmpty().mapTo(mutableSetOf()) { it.id }
    val state = HomeState(
        canCreate = apiKey != null,
        link = link,
        running = running,
        videos = videos,
        alreadySaved = videos?.firstOrNull { it.id == id && it.count > 0 },
        status = if (running) creation.progress else status,
        report = if (running) "" else report,
        showDetails = details,
        unfinished = if (apiKey != null && !running && outcome == null && videos != null) history.filterNot { it in savedIds } else emptyList(),
    )
    val actions = HomeActions(
        onLink = { link = it; status = "" },
        onCreate = {
            if (id == null) status = "Enter a valid YouTube video link."
            else if (apiKey != null) create(id)
        },
        onOpenSaved = { selected = it.id },
        onRecreate = { if (id != null && apiKey != null) create(id) },
        onToggleDetails = { details = !details },
        onCopyReport = { copyToClipboard(context, report) },
        onOpenVideo = { selected = it.id },
        onDeleteVideo = { deleted ->
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        library.delete(deleted.id)
                        thumbnails.delete(deleted.id)
                    }
                    forget(deleted.id)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    status = "Could not delete the notes."
                }
            }
        },
        onRemoveUnfinished = { removedId ->
            removeFromHistory(removedId)
            if (id == removedId) {
                status = ""
                report = ""
            }
        },
        onRetry = { retryId ->
            link = canonicalVideoUrl(retryId)
            if (apiKey != null) create(retryId)
        },
        onSettings = settings,
        loadThumbnail = { videoId -> thumbnails.load(videoId)?.asImageBitmap() },
    )
    NotesHome(state, actions)
}

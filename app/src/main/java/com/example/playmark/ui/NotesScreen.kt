package com.example.playmark.ui

import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import com.example.playmark.*
import java.io.File
import kotlinx.coroutines.*

@Composable
fun NotesScreen(
    downloads: ModelDownloads,
    setup: Setup,
    apiKey: String?,
    settings: () -> Unit,
    sharedText: String? = null,
    onSharedTextTaken: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = setup.prefs
    val model = EmbeddingModels.default
    var link by rememberSaveable { mutableStateOf("") }
    // The video that arrived with "Share", to tell it from a pasted link.
    var sharedId by rememberSaveable { mutableStateOf<String?>(null) }
    val library = remember { NoteLibrary(File(context.filesDir, "library")) }
    val thumbnails = remember { ThumbnailStore(File(context.filesDir, "thumbs")) }
    var history by remember {
        mutableStateOf(prefs.getString("videoHistory", "").orEmpty().lines().filter { it.isNotBlank() })
    }
    var videos by remember { mutableStateOf<List<SavedVideo>?>(null) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("") }
    // The run lives in the app, not in this screen: it goes on when the app is not on screen.
    val creation = (context.applicationContext as PlaymarkApp).noteCreation
    val running = creation.running
    val outcome = creation.outcome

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
        if (outcome.saved) {
            videos = withContext(Dispatchers.IO) { library.videos() }
            // Stay on the home screen: the new video is at the top of the library.
            // A link shared meanwhile stays in the box.
            if (extractVideoId(link) == outcome.videoId) link = ""
            // Leave the finished eclipse on screen for a moment.
            delay(2500)
            status = ""
        } else status = outcome.report
        creation.outcomeShown()
    }

    // Only fills the box: creating the ideas uses the user's Gemini quota, so they press the button.
    LaunchedEffect(sharedText) {
        if (sharedText == null) return@LaunchedEffect
        val shared = extractVideoId(sharedText)
        selected = null
        sharedId = shared
        link = shared?.let { canonicalVideoUrl(it) }.orEmpty()
        status = if (shared == null) "Share a YouTube video link." else ""
        onSharedTextTaken()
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

    fun create(id: String, source: String = if (id == sharedId) "share" else "paste") {
        history = listOf(id) + history.filterNot { it == id }
        prefs.edit().putString("videoHistory", history.joinToString("\n")).apply()
        status = ""
        creation.start(id, source)
    }

    val id = extractVideoId(link)
    val savedIds = videos.orEmpty().mapTo(mutableSetOf()) { it.id }
    val state = HomeState(
        canCreate = apiKey != null,
        link = link,
        running = running,
        progress = when {
            running -> creation.progress
            outcome?.saved == true -> creation.progress.copy(saved = true)
            else -> null
        },
        videos = videos,
        alreadySaved = videos?.firstOrNull { it.id == id && it.count > 0 },
        status = if (running) "" else status,
        unfinished = if (apiKey != null && !running && outcome == null && videos != null) history.filterNot { it in savedIds } else emptyList(),
    )
    val actions = HomeActions(
        onLink = { link = it; status = "" },
        onCreate = {
            if (id == null) status = "Enter a valid YouTube video link."
            else if (apiKey != null) create(id)
        },
        onOpenSaved = { selected = it.id },
        onRecreate = { if (id != null && apiKey != null) create(id, "recreate") },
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
                    status = "Could not delete the ideas."
                }
            }
        },
        onRemoveUnfinished = { removedId ->
            removeFromHistory(removedId)
            AnswerCache(context.cacheDir, removedId).clear()
            if (id == removedId) {
                status = ""
            }
        },
        onRetry = { retryId ->
            link = canonicalVideoUrl(retryId)
            if (apiKey != null) create(retryId, "retry")
        },
        onSettings = settings,
        loadThumbnail = { videoId -> thumbnails.load(videoId)?.asImageBitmap() },
    )
    NotesHome(state, actions)
}

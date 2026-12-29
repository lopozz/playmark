package com.example.playmark.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import com.example.playmark.*
import kotlinx.coroutines.*
import java.io.IOException

/** [onEmptied] is called when the last note of the video was deleted: the video is gone. */
@Composable
internal fun VideoReader(library: NoteLibrary, video: SavedVideo, close: () -> Unit, onEmptied: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var notes by remember { mutableStateOf(emptyList<NoteFile>()) }
    var chapter by rememberSaveable { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf("") }
    LaunchedEffect(video.id) {
        try {
            notes = withContext(Dispatchers.IO) { library.read(video.id) }
        } catch (_: IOException) {
            message = "Could not read the saved notes."
        }
    }
    fun back() {
        if (chapter == null) close() else chapter = null
    }
    BackHandler { back() }

    // Changes the saved notes (see NoteEdits.kt), then shows them again.
    fun change(edit: (List<NoteFile>) -> List<NoteFile>) {
        scope.launch {
            try {
                val left = withContext(Dispatchers.IO) { library.rewrite(video.id, edit) }
                if (left == 0) {
                    onEmptied()
                    return@launch
                }
                notes = withContext(Dispatchers.IO) { library.read(video.id) }
                // The open chapter may be gone, if its last idea was deleted.
                if (notes.none { it.chapterFolder == chapter }) chapter = null
                message = ""
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                message = "Could not save the change. Your notes are as they were."
            }
        }
    }

    val chapters = remember(notes) { notes.groupBy { it.chapterFolder } }
    fun watch(seconds: Int) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(videoLinkAt(video.id, seconds)))
        runCatching { context.startActivity(intent) }.onFailure { message = "Could not open YouTube." }
    }
    val rows = chapters.map { (folder, files) ->
        val marker = files.first().marker
        ChapterRow(folder, marker?.title ?: chapterTitle(folder), files.size, marker?.millis?.div(1000)?.toInt())
    }
    val open = rows.firstOrNull { it.folder == chapter }
    val state = ReaderState(
        videoTitle = video.title,
        chapters = rows,
        openChapter = open,
        notes = chapters[chapter].orEmpty().map(::parseNote),
        message = message,
    )
    val actions = ReaderActions(
        onBack = ::back,
        onOpenChapter = { chapter = it.folder },
        onWatch = ::watch,
        onCopy = { copyToClipboard(context, it.markdown, "Note") },
        onEditNote = { note, title, description ->
            change { withNoteEdited(it, note.folder, note.fileName, title, description) }
        },
        onDeleteNote = { note -> change { withoutNote(it, note.folder, note.fileName) } },
        onRenameChapter = { row, title -> change { withChapterRenamed(it, row.folder, title) } },
        onDeleteChapter = { row -> change { withoutChapter(it, row.folder) } },
    )
    key(chapter) { ReaderScreen(state, actions) }
}

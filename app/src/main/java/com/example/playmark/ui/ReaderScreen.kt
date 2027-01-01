package com.example.playmark.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.example.playmark.clockTime
import com.example.playmark.NoteBlock
import com.example.playmark.ReaderNote
import com.example.playmark.ui.theme.*

/** One chapter in the list of chapters. */
data class ChapterRow(val folder: String, val title: String, val noteCount: Int, val startSeconds: Int? = null)

/** What the reader shows. It only draws: [VideoReader] holds the state and does the work. */
data class ReaderState(
    val videoTitle: String,
    val chapters: List<ChapterRow>,
    /** The chapter being read, or null while the list of chapters is shown. */
    val openChapter: ChapterRow?,
    /** The notes of the open chapter. */
    val notes: List<ReaderNote>,
    val message: String,
    /** False for videos saved before the transcript was kept. */
    val hasTranscript: Boolean = false,
)

class ReaderActions(
    val onBack: () -> Unit,
    val onOpenChapter: (ChapterRow) -> Unit,
    val onWatch: (seconds: Int) -> Unit,
    val onCopy: (ReaderNote) -> Unit,
    val onShare: (ReaderNote) -> Unit,
    /** An idea with a new title and a new description. */
    val onEditNote: (ReaderNote, title: String, description: String) -> Unit,
    val onDeleteNote: (ReaderNote) -> Unit,
    val onRenameChapter: (ChapterRow, title: String) -> Unit,
    val onDeleteChapter: (ChapterRow) -> Unit,
    val onOpenTranscript: () -> Unit = {},
    /** Opens the transcript at the quotes of an idea. */
    val onShowInTranscript: (ReaderNote) -> Unit = {},
    /** The user tapped an idea to see its quotes. */
    val onIdeaOpened: (ReaderNote) -> Unit = {},
)

@Composable
fun ReaderScreen(state: ReaderState, actions: ReaderActions) {
    val chapter = state.openChapter
    // What the user is changing or deleting, while the window that asks is open.
    var editingChapter by remember { mutableStateOf<ChapterRow?>(null) }
    var deletingChapter by remember { mutableStateOf<ChapterRow?>(null) }
    var editingNote by remember { mutableStateOf<ReaderNote?>(null) }
    var deletingNote by remember { mutableStateOf<ReaderNote?>(null) }

    LazyColumn(Modifier.fillMaxSize().systemBarsPadding(), contentPadding = PaddingValues(bottom = Space.xl)) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BackBar(if (chapter == null) "Library" else "Chapters", actions.onBack)
                if (chapter == null) {
                    Spacer(Modifier.weight(1f))
                    PlayButton("Watch on YouTube") { actions.onWatch(0) }
                    if (state.hasTranscript) TranscriptButton("Read transcript", onClick = actions.onOpenTranscript)
                    Spacer(Modifier.width(Space.sm))
                }
            }
            Divider()
            // Inside a chapter the header is only its title: the ideas need the room.
            Column(Modifier.padding(horizontal = Space.screen, vertical = if (chapter == null) Space.lg else Space.base)) {
                SelectionContainer {
                    Text(chapter?.title ?: state.videoTitle, style = SectionHeadingStyle, color = TextPrimary)
                }
                if (chapter == null) {
                    val notes = state.chapters.sumOf { it.noteCount }
                    Text(
                        "${state.chapters.size} chapters · $notes ideas",
                        style = MetadataStyle, color = TextMuted, modifier = Modifier.padding(top = Space.sm),
                    )
                }
            }
            if (state.message.isNotBlank()) StatusLine(state.message)
        }
        if (chapter == null) {
            item {
                SectionLabel("Chapters")
                Divider()
            }
            items(state.chapters.size) { index ->
                val row = state.chapters[index]
                ListRow(
                    row.title, (row.startSeconds?.let(::clockTime) ?: "%02d".format(index + 1)) + " · ${row.noteCount} ideas",
                    trailing = {
                        ActionsMenu(
                            "Actions for the chapter ${row.title}",
                            onEdit = { editingChapter = row },
                            onDelete = { deletingChapter = row },
                        )
                    },
                ) { actions.onOpenChapter(row) }
            }
        } else {
            items(state.notes) { note ->
                NoteView(note, actions, state.hasTranscript, onEdit = { editingNote = note }, onDelete = { deletingNote = note })
                Divider()
            }
        }
    }

    editingChapter?.let { row ->
        EditChapterDialog(
            currentTitle = row.title,
            onSave = { title -> actions.onRenameChapter(row, title); editingChapter = null },
            onDismiss = { editingChapter = null },
        )
    }
    deletingChapter?.let { row ->
        ConfirmDeleteDialog(
            title = "Delete this chapter?",
            message = "\"${row.title}\" and its ${row.noteCount} ideas will be removed from Playmark.",
            onConfirm = { actions.onDeleteChapter(row); deletingChapter = null },
            onDismiss = { deletingChapter = null },
        )
    }
    editingNote?.let { note ->
        EditNoteDialog(
            note = note,
            onSave = { title, description -> actions.onEditNote(note, title, description); editingNote = null },
            onDismiss = { editingNote = null },
        )
    }
    deletingNote?.let { note ->
        ConfirmDeleteDialog(
            title = "Delete this idea?",
            message = "\"${note.title.replaceFirstChar { it.uppercase() }}\" will be removed from Playmark.",
            onConfirm = { actions.onDeleteNote(note); deletingNote = null },
            onDismiss = { deletingNote = null },
        )
    }
}

/**
 * An idea: its title and description are always shown. The quotes from the video (the references)
 * stay hidden until you tap the idea.
 */
@Composable
private fun NoteView(note: ReaderNote, actions: ReaderActions, hasTranscript: Boolean, onEdit: () -> Unit, onDelete: () -> Unit) {
    var open by rememberSaveable(note.title) { mutableStateOf(false) }
    val quotes = note.blocks.filterIsInstance<NoteBlock.Quote>()
    val title = note.title.replaceFirstChar { it.uppercase() }
    SelectionContainer {
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Column(
                    Modifier.weight(1f)
                        .clickable(role = Role.Button, onClickLabel = if (open) "Hide references" else "Show references") {
                            open = !open
                            if (open) actions.onIdeaOpened(note)
                        }
                        .semantics { stateDescription = if (open) "Expanded" else "Collapsed" }
                        .padding(start = Space.screen, top = Space.md, bottom = Space.md),
                ) {
                    Row(verticalAlignment = Alignment.Top) {
                        Text(title, style = IdeaTitleStyle, color = TextPrimary, modifier = Modifier.weight(1f))
                        if (quotes.isNotEmpty()) DisableSelection {
                            Text(
                                if (open) "▴" else "▾",
                                style = MetadataStyle, color = Accent,
                                modifier = Modifier.padding(start = Space.md, top = 2.dp),
                            )
                        }
                    }
                    for (block in note.blocks.filterIsInstance<NoteBlock.Text>()) {
                        Text(block.text, style = IdeaTextStyle, color = TextSecondary,
                            modifier = Modifier.padding(top = Space.xs))
                    }
                }
                DisableSelection {
                    val show = "Show in transcript" to { actions.onShowInTranscript(note) }
                    ActionsMenu(
                        "Actions for the idea $title",
                        first = listOfNotNull(
                            show.takeIf { hasTranscript && quotes.isNotEmpty() },
                            "Copy idea" to { actions.onCopy(note) },
                            "Share idea" to { actions.onShare(note) },
                        ),
                        onEdit = onEdit,
                        onDelete = onDelete,
                    )
                }
            }
            if (open) {
                Column(Modifier.fillMaxWidth().padding(horizontal = Space.screen).padding(bottom = Space.base)) {
                    for (quote in quotes) QuoteView(quote, actions.onWatch)
                }
            }
        }
    }
}

/** A quote from the video: a thin sand line on the left, the time above, the words below. */
@Composable
private fun QuoteView(quote: NoteBlock.Quote, watch: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = Space.base).height(IntrinsicSize.Min)) {
        Box(Modifier.width(2.dp).fillMaxHeight().background(AccentBorder))
        Column(Modifier.padding(start = Space.base)) {
            DisableSelection { TimestampLink(quote.seconds) { watch(quote.seconds) } }
            Text(quote.text, style = BodyStyle.copy(color = TextSecondary))
        }
    }
}

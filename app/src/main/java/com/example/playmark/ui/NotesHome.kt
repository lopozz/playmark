package com.example.playmark.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import com.example.playmark.SavedVideo
import com.example.playmark.canonicalVideoUrl
import com.example.playmark.ui.theme.*

/** What the home screen shows. It only draws: [NotesScreen] holds the state and does the work. */
data class HomeState(
    /** False until the Gemini key is known: without it nothing can be created. */
    val canCreate: Boolean,
    val link: String,
    val running: Boolean,
    /** The library, or null while it is still being read. */
    val videos: List<SavedVideo>?,
    /** The video of the pasted link, if its notes already exist. */
    val alreadySaved: SavedVideo?,
    val status: String,
    val report: String,
    val showDetails: Boolean,
    /** Ids of the videos started but never finished. */
    val unfinished: List<String>,
)

class HomeActions(
    val onLink: (String) -> Unit,
    val onCreate: () -> Unit,
    val onOpenSaved: (SavedVideo) -> Unit,
    val onRecreate: () -> Unit,
    val onToggleDetails: () -> Unit,
    val onCopyReport: () -> Unit,
    val onOpenVideo: (SavedVideo) -> Unit,
    val onDeleteVideo: (SavedVideo) -> Unit,
    val onRemoveUnfinished: (String) -> Unit,
    val onRetry: (String) -> Unit,
    val onSettings: () -> Unit,
    /** Gives the small picture of a video (null if it cannot be had). Called only for the rows on screen. */
    val loadThumbnail: suspend (String) -> ImageBitmap?,
)

@Composable
fun NotesHome(state: HomeState, actions: HomeActions) {
    val libraryEmpty = state.videos?.isEmpty() == true
    // The video the user is asked about, before deleting its notes.
    var toDelete by remember { mutableStateOf<SavedVideo?>(null) }

    // A lazy list builds only the rows that are on screen, so a long library costs no more than a short one.
    LazyColumn(
        Modifier.fillMaxSize().systemBarsPadding().imePadding(),
        contentPadding = PaddingValues(vertical = Space.lg),
    ) {
        item {
            Wordmark(Modifier.padding(horizontal = Space.screen))
            Spacer(Modifier.height(Space.base))
            Divider()
            Spacer(Modifier.height(Space.xl))

            if (state.canCreate) {
                Column(Modifier.padding(horizontal = Space.screen)) {
                    Tagline()
                    Spacer(Modifier.height(Space.md))
                    Text("Your knowledge.\nIn one place.", style = ScreenHeadingStyle, color = TextPrimary)
                    if (libraryEmpty) {
                        Spacer(Modifier.height(Space.md))
                        Text("Turn what you watch into knowledge worth keeping.", style = BodyStyle, color = TextSecondary)
                    }
                }
                Spacer(Modifier.height(Space.lg))
                ConfigTextField(
                    "Paste a YouTube URL…", state.link, actions.onLink,
                    enabled = !state.running, clearLabel = "Clear YouTube URL",
                )
                val saved = state.alreadySaved
                if (saved != null && !state.running) {
                    PrimaryButton("Open saved notes") { actions.onOpenSaved(saved) }
                    ActionButton("Recreate notes", onClick = actions.onRecreate)
                } else {
                    PrimaryButton(
                        if (state.running) "Creating notes…" else "Create notes",
                        enabled = !state.running && state.videos != null && state.link.isNotBlank(),
                        onClick = actions.onCreate,
                    )
                }
            }
            if (state.status.isNotBlank()) StatusLine(state.status)
            if (state.report.isNotEmpty() && state.report != state.status) {
                ActionButton(if (state.showDetails) "Hide details" else "Show details", onClick = actions.onToggleDetails)
                if (state.showDetails) {
                    ActionButton("Copy report", onClick = actions.onCopyReport)
                    ReportBox(state.report)
                }
            }

            Spacer(Modifier.height(Space.xl))
            SectionLabel("Library")
            Divider()
            if (libraryEmpty) {
                Column(Modifier.padding(horizontal = Space.screen, vertical = Space.lg)) {
                    Text("Your library starts here.", style = NoteTitleStyle, color = TextPrimary)
                    Text(
                        "Add your first video to turn it into structured knowledge.",
                        style = SupportingStyle, color = TextSecondary, modifier = Modifier.padding(top = Space.xs),
                    )
                }
            }
        }

        items(state.videos.orEmpty(), key = { it.id }) { video ->
            ListRow(
                video.title, "${video.count} notes",
                leading = { VideoThumbnail(video.id, actions.loadThumbnail) },
                trailing = { MoreButton("Delete the notes of ${video.title}") { toDelete = video } },
            ) { actions.onOpenVideo(video) }
        }

        if (state.unfinished.isNotEmpty()) {
            item {
                Spacer(Modifier.height(Space.lg))
                SectionLabel("Unfinished")
                Divider()
            }
            items(state.unfinished, key = { "unfinished-$it" }) { id ->
                ListRow(
                    canonicalVideoUrl(id), "Try again",
                    trailing = {
                        ClearButton("Remove $id from Unfinished") { actions.onRemoveUnfinished(id) }
                    },
                ) { actions.onRetry(id) }
            }
        }

        item {
            Spacer(Modifier.height(Space.lg))
            ActionButton("Settings", !state.running, TextMuted, actions.onSettings)
        }
    }

    toDelete?.let { video ->
        ConfirmDeleteDialog(
            title = "Delete these notes?",
            message = "The ${video.count} notes of \"${video.title}\" will be removed from Playmark.",
            onConfirm = { toDelete = null; actions.onDeleteVideo(video) },
            onDismiss = { toDelete = null },
        )
    }
}

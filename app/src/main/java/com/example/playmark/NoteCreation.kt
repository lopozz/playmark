package com.example.playmark

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How a run ended: whether the notes were saved, and the report (or the reason it failed). */
data class NotesOutcome(val saved: Boolean, val report: String, val videoId: String? = null)

/**
 * The creation of the notes of one video at a time. It lives as long as the app, not as long as a
 * screen, so that it goes on when the user switches to another app or locks the phone:
 * NotesService keeps Android from stopping the app meanwhile. The screens read the state here.
 */
class NoteCreation(
    private val downloads: ModelDownloads,
    private val scope: CoroutineScope,
    private val context: Context,
) {
    private var job: Job? = null
    private val metrics = Metrics(context)

    var running by mutableStateOf(false)
        private set

    var progress by mutableStateOf(NotesProgress())
        private set

    /** How the last run ended, until a screen has shown it (see [outcomeShown]). */
    var outcome by mutableStateOf<NotesOutcome?>(null)
        private set

    /** Must be called while the app is on screen: Android refuses to start the service otherwise. */
    fun start(videoId: String, source: String) {
        if (running) return
        running = true
        outcome = null
        progress = NotesProgress()
        // The model normally arrived long ago. If not, this asks for it again.
        downloads.start(EmbeddingModels.default)
        try {
            ContextCompat.startForegroundService(context,
                Intent(context, NotesService::class.java).putExtra("video", videoId))
        } catch (_: IllegalStateException) {
            running = false
            outcome = NotesOutcome(false, "Open Playmark and try again.")
            return
        }
        metrics.runStarted(source)
    }

    fun outcomeShown() {
        outcome = null
    }

    internal fun startInService(videoId: String, onIdle: () -> Unit) {
        if (job?.isCompleted == false) return
        running = true
        job = scope.launch {
            var saved = false
            try {
                val key = Setup(context).readKey()
                val model = EmbeddingModels.default
                // The model may still be downloading: the run waits for it.
                while (downloads.statusOf(model) is ModelStatus.Downloading) delay(500)
                if (key == null) metrics.track("run_failed", mapOf("reason" to "no_key"))
                else if (!downloads.isReady(model)) metrics.track("run_failed", mapOf("reason" to "model_not_ready"))
                val report = if (key == null) "Connect Gemini and try again."
                else if (!downloads.isReady(model)) "Playmark could not finish setting up. Check your connection and try again."
                else makeNotes(
                    context, key, canonicalVideoUrl(videoId), model,
                    downloads.fileOf(model), NoteLibrary(File(context.filesDir, "library")),
                    { saved = true },
) { progress = progress.after(it) }
                outcome = NotesOutcome(saved, report, videoId)
            } catch (error: CancellationException) {
                if (!saved) metrics.track("run_cancelled")
                outcome = NotesOutcome(saved, "The creation of the ideas was stopped.", videoId)
                throw error
            } finally {
                metrics.runEnded()
                running = false
                onIdle()
            }
        }
    }

    fun cancel() {
        job?.cancel()
    }
}

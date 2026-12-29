package com.example.playmark

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.compose.runtime.mutableStateMapOf
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where a model is: not on the phone (with how much of it is there), downloading, ready, or its last download failed. */
sealed interface ModelStatus {
    data class NotDownloaded(val partialBytes: Long) : ModelStatus
    data class Downloading(val progress: DownloadProgress) : ModelStatus
    data object Ready : ModelStatus
    data class Failed(val message: String, val partialBytes: Long) : ModelStatus
}

/**
 * What the screens need to know and do about the models: the status of each one (a screen that reads
 * it redraws itself when it changes), and starting, cancelling or deleting a download.
 * The actual work is done by ModelDownloader; this class only keeps the status up to date.
 *
 * `scope` is where the downloads run: they stop when it ends, and what was downloaded is kept.
 */
class ModelDownloads(
    private val downloader: ModelDownloader,
    private val scope: CoroutineScope,
    private val context: Context,
) {
    private val jobs = mutableMapOf<String, Job>()
    private val statuses = mutableStateMapOf<String, ModelStatus>()

    init {
        EmbeddingModels.all.forEach { refresh(it) }
    }

    fun statusOf(model: EmbeddingModel): ModelStatus = statuses[model.id] ?: ModelStatus.NotDownloaded(0L)

    fun isReady(model: EmbeddingModel): Boolean = statusOf(model) is ModelStatus.Ready

    /** The models that are on the phone and can be used. */
    fun readyModels(): List<EmbeddingModel> = EmbeddingModels.all.filter { isReady(it) }

    /** Where the file of the model is. Only meaningful for a model that is ready. */
    fun fileOf(model: EmbeddingModel): File = downloader.fileFor(model)

    fun start(model: EmbeddingModel) {
        if (statusOf(model) is ModelStatus.Downloading || isReady(model)) return
        try {
            ContextCompat.startForegroundService(context,
                Intent(context, DownloadService::class.java).putExtra("model", model.id))
        } catch (_: IllegalStateException) {
            statuses[model.id] = ModelStatus.Failed("Open Playmark and try again.", downloader.partialBytes(model))
        }
    }

    internal fun startInService(model: EmbeddingModel, onIdle: () -> Unit) {
        if (jobs[model.id]?.isCompleted == false) return

        val alreadyThere = downloader.partialBytes(model)
        statuses[model.id] = ModelStatus.Downloading(DownloadProgress(DownloadPhase.DOWNLOADING, alreadyThere, model.sizeBytes))

        jobs[model.id] = scope.launch {
            try {
                downloader.ensureModel(model) { progress -> statuses[model.id] = ModelStatus.Downloading(progress) }
                statuses[model.id] = ModelStatus.Ready
            } catch (error: CancellationException) {
                refresh(model)
                throw error
            } catch (error: ModelDownloadException) {
                statuses[model.id] = ModelStatus.Failed(error.message ?: "The download failed.", downloader.partialBytes(model))
            } catch (error: Exception) {
                statuses[model.id] = ModelStatus.Failed(
                    "The download failed: ${error.javaClass.simpleName}: ${error.message}",
                    downloader.partialBytes(model),
                )
            } finally {
                jobs.remove(model.id)
                if (jobs.isEmpty()) onIdle()
            }
        }
    }

    /** Stops a download. What was downloaded is kept, so that it can be continued later. */
    fun cancel(model: EmbeddingModel) {
        jobs[model.id]?.cancel()
    }

    /** Removes the model from the phone, with any unfinished download of it. */
    fun delete(model: EmbeddingModel) {
        scope.launch {
            jobs[model.id]?.cancelAndJoin()
            withContext(Dispatchers.IO) { downloader.delete(model) }
            refresh(model)
        }
    }

    private fun refresh(model: EmbeddingModel) {
        statuses[model.id] = if (downloader.isDownloaded(model)) {
            ModelStatus.Ready
        } else {
            ModelStatus.NotDownloaded(downloader.partialBytes(model))
        }
    }
}

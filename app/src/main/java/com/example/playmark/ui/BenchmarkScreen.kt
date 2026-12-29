package com.example.playmark.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.playmark.DownloadPhase
import com.example.playmark.EmbeddingModel
import com.example.playmark.EmbeddingModels
import com.example.playmark.LlamaEmbedder
import com.example.playmark.ModelDownloads
import com.example.playmark.ModelStatus
import com.example.playmark.cycle
import com.example.playmark.runBenchmark
import com.example.playmark.ui.theme.Bad
import com.example.playmark.ui.theme.Good
import com.example.playmark.ui.theme.TextMuted
import kotlinx.coroutines.launch

// The video whose transcript is used.
private const val TEST_VIDEO = "https://www.youtube.com/watch?v=ffr7wcQh8os"

private val contextSizeOptions = listOf(128, 256, 512, 1024, 2048)
private val runCountOptions = listOf(1, 2, 3, 5)

/**
 * Compares embedding models on this phone. The model to test is chosen from the catalog and can be
 * downloaded here. The settings (threads, the longest text, how many runs) can be
 * changed, and the report says how fast it was and how much memory it used. The report can be copied.
 *
 * Nothing is downloaded or loaded until a button is tapped.
 */
@Composable
fun BenchmarkScreen(downloads: ModelDownloads) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val cores = remember { Runtime.getRuntime().availableProcessors() }
    val threadOptions = remember { (1..cores).toList() }

    var modelId by rememberSaveable { mutableStateOf(EmbeddingModels.default.id) }
    var threads by rememberSaveable { mutableStateOf(minOf(LlamaEmbedder.DEFAULT_THREADS, cores)) }
    var contextSize by rememberSaveable { mutableStateOf(256) }
    var runs by rememberSaveable { mutableStateOf(1) }
    var videoUrl by rememberSaveable { mutableStateOf(TEST_VIDEO) }
    var report by rememberSaveable { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var isRunning by remember { mutableStateOf(false) }

    val model = EmbeddingModels.byId(modelId) ?: EmbeddingModels.default
    val modelStatus = downloads.statusOf(model)
    val canRun = modelStatus is ModelStatus.Ready && !isRunning

    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState()),
    ) {
        ScreenTitle("embedding benchmark")

        StatusLine(
            when {
                status.isNotEmpty() -> status
                canRun -> "tap run"
                else -> "download the model to run"
            },
        )

        val modelIds = EmbeddingModels.all.map { it.id }
        ConfigRow(
            label = "model",
            value = model.displayName,
            onPrevious = { modelId = cycle(modelIds, model.id, -1) },
            onNext = { modelId = cycle(modelIds, model.id, 1) },
            enabled = !isRunning,
        )
        ModelStatusLines(model, modelStatus)
        ModelAction(model, modelStatus, downloads, enabled = !isRunning)

        Divider()

        ConfigRow(
            label = "threads",
            value = "$threads / $cores",
            onPrevious = { threads = cycle(threadOptions, threads, -1) },
            onNext = { threads = cycle(threadOptions, threads, 1) },
            enabled = !isRunning,
        )
        ConfigRow(
            label = "sentence limit (tokens)",
            value = "$contextSize",
            onPrevious = { contextSize = cycle(contextSizeOptions, contextSize, -1) },
            onNext = { contextSize = cycle(contextSizeOptions, contextSize, 1) },
            enabled = !isRunning,
        )
        StatusLine("Sentence sum · full transcript")
        ConfigRow(
            label = "runs",
            value = "$runs",
            onPrevious = { runs = cycle(runCountOptions, runs, -1) },
            onNext = { runs = cycle(runCountOptions, runs, 1) },
            enabled = !isRunning,
        )
        ConfigTextField(label = "YouTube link (its transcript is used)", value = videoUrl, onValueChange = { videoUrl = it }, enabled = !isRunning)

        ActionButton(text = "▶  run benchmark", enabled = canRun) {
            isRunning = true
            report = ""
            status = "starting..."
            scope.launch {
                report = runBenchmark(
                    context = context.applicationContext,
                    model = model,
                    modelFile = downloads.fileOf(model),
                    threads = threads,
                    contextSize = contextSize,
                    runs = runs,
                    videoUrl = videoUrl.trim(),
                ) { message ->
                    // Called from a background thread; changing a Compose state from there is allowed.
                    status = message
                }
                status = ""
                isRunning = false
            }
        }
        ActionButton(text = "copy report", enabled = report.isNotEmpty()) { copyToClipboard(context, report) }

        Divider()
        ReportBox(report)
    }
}

/** Says where the model is: not downloaded, being downloaded (with a bar), ready, or the problem. */
@Composable
internal fun ModelStatusLines(model: EmbeddingModel, status: ModelStatus) {
    val totalMb = model.sizeBytes / 1_000_000
    when (status) {
        ModelStatus.Ready -> StatusLine("ready · $totalMb MB on this phone", Good)

        is ModelStatus.NotDownloaded -> {
            val alreadyHere = if (status.partialBytes > 0) " · ${status.partialBytes / 1_000_000} MB already here" else ""
            StatusLine("not downloaded · $totalMb MB$alreadyHere", TextMuted)
        }

        is ModelStatus.Downloading -> {
            val progress = status.progress
            val what = if (progress.phase == DownloadPhase.DOWNLOADING) "downloading" else "checking the file"
            val eta = progress.secondsRemaining?.let { seconds ->
                if (seconds < 60) " · about ${seconds}s left"
                else " · about ${(seconds + 59) / 60} min left"
            }.orEmpty()
            StatusLine(
                "$what · ${(progress.fraction * 100).toInt()}% " +
                    "(${progress.bytesDone / 1_000_000} of ${progress.totalBytes / 1_000_000} MB)$eta",
            )
            ProgressBar(progress.fraction.toFloat())
        }

        is ModelStatus.Failed -> StatusLine(status.message, Bad)
    }
}

/** The button that fits the state of the model: download, cancel the download, or delete the model. */
@Composable
private fun ModelAction(model: EmbeddingModel, status: ModelStatus, downloads: ModelDownloads, enabled: Boolean) {
    when (status) {
        ModelStatus.Ready -> ActionButton("delete this model", enabled = enabled, color = TextMuted) { downloads.delete(model) }
        is ModelStatus.Downloading -> ActionButton("cancel the download") { downloads.cancel(model) }
        is ModelStatus.NotDownloaded -> ActionButton("↓  download", enabled = enabled) { downloads.start(model) }
        is ModelStatus.Failed -> ActionButton("↓  try again", enabled = enabled) { downloads.start(model) }
    }
}

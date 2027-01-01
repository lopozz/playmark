package com.example.playmark

import android.content.Context
import android.content.pm.ApplicationInfo
import android.util.Log
import java.io.File
import java.time.LocalDateTime
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TRY_AGAIN = "Couldn't create the ideas. Tap Create ideas to continue where it stopped."

/**
 * Generate fresh chapters and ideas when needed, then match references and build notes.
 * The notes are written to the internal library, and a report is returned (or the
 * reason it could not run). Every run fetches fresh captions.
 *
 * It takes minutes, so it runs in the background. `onProgress` is told each step as it happens.
 */
suspend fun makeNotes(
    context: Context,
    apiKey: String,
    videoUrl: String,
    model: EmbeddingModel,
    modelFile: File,
    library: NoteLibrary,
    onSaved: () -> Unit,
    onProgress: (NotesStep) -> Unit,
): String {
    return withContext(Dispatchers.IO) {
        val metrics = Metrics(context)
        val watch = Stopwatch()
        val startNanos = System.nanoTime()
        fun seconds() = (System.nanoTime() - startNanos) / 1_000_000_000
        var duration: Int? = null
        // The length is rounded, so that it does not point to one video.
        fun failed(reason: String, message: String): String {
            metrics.track("run_failed", mapOf(
                "reason" to reason, "total_seconds" to seconds(), "video_minutes" to duration?.let { (it + 30) / 60 },
            ))
            return message
        }
        try {
            val videoId = extractVideoId(videoUrl)
                ?: return@withContext failed("not_youtube", "That is not a YouTube link.")

            var language = ""
            var markers = emptyList<VideoMarker>()
            var title = ""
            onProgress(NotesStep.GettingTranscript)
            val captions = fetchCaptionsWithInfo(videoUrl, "en") { name, chapters, tag, seconds ->
                // A live video has no length yet.
                duration = seconds.toInt().takeIf { it > 0 }
                language = tag
                title = name
                markers = chapters
            }
            val sentences = parseCaptions(captions)
            if (sentences.isEmpty()) throw CaptionsException("The captions of this video are empty.")
            watch.lap("Captions and sentences")

            val settings = llmSettingsStartingWith(
                context.getSharedPreferences("setup", Context.MODE_PRIVATE).getString(PREF_FIRST_MODEL, null),
            )
            val templates = loadPromptTemplates(context)
            var chapterSource = "gemini"
            val runId = newRecordId()
            val cache = AnswerCache(context.cacheDir, videoId)
            val resumed = !cache.isEmpty
            val debug = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
            val result = prepareReferences(
                sentences, model.prefixes,
                generate = { progress ->
                    // YouTube's chapters if the video has them, otherwise Gemini writes them.
                    progress(NotesStep.FindingChapters)
                    val chapters = youtubeChapters(markers.ifEmpty { fetchApiMarkers(videoId) }, sentences)
                    chapterSource = if (chapters == null) "gemini" else "youtube"
                    val client = LlmClient(apiKey, settings, cache = cache, onBadAnswer = { model, content ->
                        if (debug) Log.w("Playmark", "Unreadable answer of $model: $content")
                    }, onRequest = {
                        metrics.track("llm_request", mapOf(
                            "task" to it.task, "model" to it.model, "result" to it.result, "reason" to it.reason,
                            "seconds" to it.millis / 1000.0, "characters" to it.characters,
                        ))
                    })
                    generateIdeasFromTranscript(sentences, client, templates, progress, chapters)
                },
                load = { LlamaEmbedder(modelFile.path) },
                onProgress = onProgress,
            )
            watch.lap("Chapters and ideas in parallel with transcript embedding, then matching")
            val ideas = result.ideas
            val chapterNotes = result.chapters
            val notes = buildNotes(videoId, chapterNotes, ideas.sentences, LocalDateTime.now())

            if (notes.isEmpty()) return@withContext failed("no_ideas", "No ideas were found for this video.")
            onProgress(NotesStep.Saving)
            val transcript = Transcript(
                ideas.sentences,
                ideas.chapterIdeas.map { ChapterStart(it.chapter.title, it.chapter.start) },
                duration,
            )
            library.save(videoId, title.ifBlank { ideas.chapterIdeas.first().chapter.title }, notes, transcript)
            cache.clear()
            onSaved()
            metrics.track("run_finished", mapOf(
                "video_minutes" to duration?.let { (it + 30) / 60 },
                "chapters" to chapterSource,
                "model" to ideas.chapterIdeas.map { it.model }.distinct().joinToString(","),
                "resumed" to resumed,
                // Chapters come before ideas. Both run while the embedding does, so the times
                // do not add up to the total.
                "chapters_seconds" to ideas.chaptersMillis / 1000,
                "ideas_seconds" to (result.geminiMillis - ideas.chaptersMillis) / 1000,
                "embedding_seconds" to result.modelTime.millis("Transcript embeddings") / 1000,
                "matching_seconds" to result.modelTime.millis("Idea embeddings and matching") / 1000,
                "total_seconds" to seconds(),
            ))
            // Sharing is an extra: if it fails, the ideas are saved anyway.
            runCatching {
                val sharing = DataSharing(context)
                if (sharing.enabled) {
                    sharing.add(runId, uploadPackage(
                        runId, sharing.userId, videoId, title, language, chapterSource, templates, ideas,
                        System.currentTimeMillis(),
                    ))
                }
            }
            watch.lap("Notes: build and write")

            describeNotesRun(result, notes, watch, model)
        } catch (error: CancellationException) {
            throw error
        } catch (error: CaptionsException) {
            failed("captions", error.message ?: "No captions.")
        } catch (error: LlmException) {
            failed("llm", error.message ?: "The LLM did not answer.")
        } catch (_: InvalidAnswerException) {
            failed("bad_ideas_answer", TRY_AGAIN)
        } catch (_: InvalidChaptersException) {
            failed("bad_chapters_answer", TRY_AGAIN)
        } catch (error: Throwable) {
            // Only the kind of error: its message could name the video.
            failed(error.javaClass.simpleName, "Failed: ${error.javaClass.simpleName}: ${error.message}")
        }
    }
}

private fun describeNotesRun(
    result: ReferenceResult,
    notes: List<NoteFile>,
    watch: Stopwatch,
    model: EmbeddingModel,
): String {
    val ideas = result.ideas
    val chapterNotes = result.chapters
    val sentenceCount = ideas.sentences.size
    val groupCounts = chapterNotes.flatMap { chapter -> chapter.ideas.map { it.groups.size } }

    return buildString {
        appendLine("device    ${deviceSummary()}")
        appendLine("model     ${model.displayName}, context ${LlamaEmbedder.DEFAULT_CONTEXT_SIZE}")
        appendLine("chapters  ${ideas.chaptersModel}")
        appendLine("result    ${ideas.sentenceCount} sentences, ${ideas.chapterIdeas.size} chapters, ${notes.size} notes")
        appendLine()
        appendLine("time per step:")
        for ((name, millis) in watch.steps) {
            appendLine("  $name: %.1f s".format(Locale.ROOT, millis / 1000.0))
        }
        appendLine("  total: %.1f s".format(Locale.ROOT, watch.totalMillis() / 1000.0))
        appendLine()
        appendLine("Overlapping work (already included in total):")
        appendLine("  Chapters and ideas: ${result.geminiMillis} ms")
        for ((name, millis) in result.modelTime.steps) appendLine("  $name: $millis ms")
        appendLine(
            "embedding speed: about %d ms per sentence ($sentenceCount sentences), about %d ms per idea (${notes.size} ideas)".format(
                Locale.ROOT,
                result.modelTime.millis("Transcript embeddings") / sentenceCount.coerceAtLeast(1),
                result.modelTime.millis("Idea embeddings and matching") / notes.size.coerceAtLeast(1),
            ),
        )
        appendLine("memory: the app held at most ${peakMemoryMb()} MB")
        appendLine(
            "reference groups per note: most %d, notes with more than one group: %d".format(
                Locale.ROOT, groupCounts.maxOrNull() ?: 0, groupCounts.count { it > 1 },
            ),
        )
        appendLine("Saved in Playmark")
        appendLine()
        for (note in notes.take(2)) {
            appendLine("=== ${note.chapterFolder} / ${note.fileName}")
            appendLine(note.text)
        }
    }.trimEnd()
}

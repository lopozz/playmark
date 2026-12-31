package com.example.playmark

/** One thing that happened while the notes were being created. The pipeline reports these. */
sealed interface NotesStep {
    data object GettingTranscript : NotesStep
    data object FindingChapters : NotesStep
    /** The ideas of `done` chapters out of `total` have arrived. */
    data class ChapterIdeasDone(val done: Int, val total: Int) : NotesStep
    data class IdeasReady(val ideas: Int) : NotesStep
    /** `done` sentences out of `total` have been read by the embedding model. */
    data class SentencesRead(val done: Int, val total: Int) : NotesStep
    /** `done` ideas out of `total` have their quotes. */
    data class IdeasMatched(val done: Int, val total: Int) : NotesStep
    data object Saving : NotesStep
}

// The part of the ideas work given to finding the chapters, before their number is known.
private const val FINDING_CHAPTERS_SHARE = 0.15f

/**
 * Where the creation of the notes is, in numbers only: how it looks is up to the screen.
 * The ideas (from Gemini) and the transcript (on the phone) advance at the same time; the quotes
 * are matched when both are finished.
 */
data class NotesProgress(
    val findingChapters: Boolean = false,
    /** 0 while the number of chapters is not known. */
    val chapterCount: Int = 0,
    val chaptersDone: Int = 0,
    /** Null until all the ideas have arrived. */
    val ideaCount: Int? = null,
    val sentenceCount: Int = 0,
    val sentencesDone: Int = 0,
    val ideasMatched: Int = 0,
    val saving: Boolean = false,
    val saved: Boolean = false,
) {
    fun after(step: NotesStep): NotesProgress = when (step) {
        NotesStep.GettingTranscript -> this
        NotesStep.FindingChapters -> copy(findingChapters = true)
        is NotesStep.ChapterIdeasDone -> copy(chapterCount = step.total, chaptersDone = step.done)
        is NotesStep.IdeasReady -> copy(ideaCount = step.ideas)
        is NotesStep.SentencesRead -> copy(sentenceCount = step.total, sentencesDone = step.done)
        is NotesStep.IdeasMatched -> copy(ideasMatched = step.done)
        NotesStep.Saving -> copy(saving = true)
    }

    /** From 0 to 1. */
    val ideasFraction: Float
        get() = when {
            ideaCount != null -> 1f
            chapterCount > 0 -> FINDING_CHAPTERS_SHARE + (1 - FINDING_CHAPTERS_SHARE) * chaptersDone / chapterCount
            findingChapters -> FINDING_CHAPTERS_SHARE / 3
            else -> 0f
        }

    val transcriptFraction: Float
        get() = if (sentenceCount == 0) 0f else sentencesDone.toFloat() / sentenceCount

    val matchingFraction: Float
        get() = when {
            saving || saved -> 1f
            ideaCount == null || ideaCount == 0 -> 0f
            else -> ideasMatched.toFloat() / ideaCount
        }
}

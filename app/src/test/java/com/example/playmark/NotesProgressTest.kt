package com.example.playmark

import org.junit.Assert.assertEquals
import org.junit.Test

class NotesProgressTest {
    @Test
    fun theTwoJobsAdvanceOnTheirOwnAndMatchingComesAfter() {
        var p = NotesProgress()
            .after(NotesStep.SentencesRead(50, 100))
            .after(NotesStep.FindingChapters)
            .after(NotesStep.ChapterIdeasDone(0, 2))
        assertEquals(0.5f, p.transcriptFraction, 0.001f)
        assertEquals(0.15f, p.ideasFraction, 0.001f)

        p = p.after(NotesStep.ChapterIdeasDone(1, 2))
        assertEquals(0.575f, p.ideasFraction, 0.001f)
        assertEquals(0f, p.matchingFraction, 0.001f)

        p = p.after(NotesStep.IdeasReady(4)).after(NotesStep.IdeasMatched(1, 4))
        assertEquals(1f, p.ideasFraction, 0.001f)
        assertEquals(0.25f, p.matchingFraction, 0.001f)
        assertEquals(1f, p.after(NotesStep.Saving).matchingFraction, 0.001f)
    }
}

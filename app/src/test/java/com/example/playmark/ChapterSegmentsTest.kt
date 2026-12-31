package com.example.playmark

import org.junit.Assert.*
import org.junit.Test

class ChapterSegmentsTest {
    // Sentence 2 was only a filler, so it has no line.
    private val input = "Split this.\n[0] One.\n[1] Two.\n[3] Four.\n[4] Five.\nAnswer like {\"start\": <n>}"

    @Test fun eachChapterEndsBeforeTheNextAndTheLastAtTheEnd() {
        assertEquals(
            """[{"title":"A","start":0,"end":2},{"title":"B","start":3,"end":4}]""",
            chapterSegments(input, """{"chapters":[{"title":"B","start":3},{"title":"A","start":0}]}"""),
        )
    }

    @Test fun unusableAnswersHaveNoSegments() {
        assertNull(chapterSegments(input, "not JSON"))
        assertNull(chapterSegments(input, """{"chapters":[{"title":"A","start":9}]}"""))
        assertNull(chapterSegments(input, """{"chapters":[{"title":"A","start":0},{"title":"B","start":0}]}"""))
    }
}

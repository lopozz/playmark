package com.example.playmark

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AnswerCacheTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun keepsAnAnswerForItsPromptOnlyUntilCleared() {
        val cache = AnswerCache(folder.root, "video")
        cache.put("prompt", "A", "line 1\nline 2")

        val answer = AnswerCache(folder.root, "video").get("prompt")!!
        assertEquals("A", answer.model)
        assertEquals("line 1\nline 2", answer.content)
        assertNull(cache.get("another prompt"))
        cache.clear()
        assertNull(cache.get("prompt"))
    }

    @Test fun forgetsVideosAfterAWeek() {
        val cache = AnswerCache(folder.root, "video")
        cache.put("prompt", "A", "x")
        val written = File(folder.root, "answers/video").listFiles()!!.single().lastModified()
        val day = 24 * 60 * 60 * 1000L

        AnswerCache.prune(folder.root, written + 6 * day)
        assertEquals("x", cache.get("prompt")?.content)
        AnswerCache.prune(folder.root, written + 8 * day)
        assertNull(cache.get("prompt"))
    }
}

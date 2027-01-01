package com.example.playmark

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptsTest {

    // The tests run inside the "app" folder, so the real template files are found like this.
    private fun readTemplate(name: String): String = File("src/main/res/raw/$name").readText()

    private val chaptersTemplate = readTemplate("chapters_prompt.txt")
    private val ideasTemplate = readTemplate("ideas_prompt.txt")

    @Test
    fun theTemplateFilesContainTheirPlaceholdersExactlyOnce() {
        assertEquals(1, Regex("""\{transcript}""").findAll(chaptersTemplate).count())
        assertEquals(0, Regex("""\{title}""").findAll(chaptersTemplate).count())

        assertEquals(1, Regex("""\{transcript}""").findAll(ideasTemplate).count())
        assertEquals(1, Regex("""\{title}""").findAll(ideasTemplate).count())
    }

    @Test
    fun theChaptersPromptContainsTheTranscriptInsideItsTags() {
        val prompt = fillChaptersPrompt(chaptersTemplate, "[0] Hello.\n[1] Bye.")

        assertTrue(prompt.contains("<transcript>\n[0] Hello.\n[1] Bye.\n</transcript>"))
        assertFalse(prompt.contains("{transcript}"))
    }

    @Test
    fun theIdeasPromptContainsTheChapterTitleAndText() {
        val prompt = fillIdeasPrompt(ideasTemplate, "The Golden Rule", "Be kind to yourself.")

        assertTrue(prompt.contains("<chapter title=\"The Golden Rule\">\nBe kind to yourself.\n</chapter>"))
        assertFalse(prompt.contains("{title}"))
        assertFalse(prompt.contains("{transcript}"))
    }

    @Test
    fun theBracesOfTheJsonExampleAreLeftAlone() {
        val chaptersPrompt = fillChaptersPrompt(chaptersTemplate, "x")
        val ideasPrompt = fillIdeasPrompt(ideasTemplate, "t", "x")

        assertTrue(chaptersPrompt.contains("""{"chapters": [{"title": "<short_title>", "start": <n>}]}"""))
        assertTrue(ideasPrompt.contains("""{"ideas": [{"title": "<title>", "description": "<one or two sentences>"}]}"""))
    }

    @Test
    fun valuesThatContainAPlaceholderAreNotReplacedAgain() {
        // A transcript can say anything, even the text "{title}".
        val prompt = fillIdeasPrompt(ideasTemplate, "REAL TITLE", "He said {title} and {transcript}.")

        assertTrue(prompt.contains("<chapter title=\"REAL TITLE\">\nHe said {title} and {transcript}.\n</chapter>"))
    }
}

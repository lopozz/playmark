package com.example.playmark

import org.junit.Assert.assertEquals
import org.junit.Test

class PromptStoreTest {
    @Test
    fun `a prompt with all its placeholders is complete`() {
        val text = "Chapter {title}:\n{transcript}\nAnswer with JSON."
        assertEquals(emptyList<String>(), missingPlaceholders(text, PromptKind.IDEAS.required))
    }

    @Test
    fun `the missing placeholders are reported`() {
        assertEquals(listOf("{title}"), missingPlaceholders("only {transcript}", PromptKind.IDEAS.required))
        assertEquals(listOf("{transcript}"), missingPlaceholders("nothing here", PromptKind.CHAPTERS.required))
    }

    @Test
    fun `each prompt names the key of the answer the app reads`() {
        assertEquals("chapters", PromptKind.CHAPTERS.answerKey)
        assertEquals("ideas", PromptKind.IDEAS.answerKey)
    }
}

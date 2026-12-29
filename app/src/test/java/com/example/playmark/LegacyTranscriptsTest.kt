package com.example.playmark

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LegacyTranscriptsTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun clearsOldResponsesOnly() {
        folder.newFile("0123456789abcdef.json")
        val unrelated = folder.newFile("other.json")
        repeat(2) { clearLegacyAnswers(folder.root) }
        assertEquals(listOf(unrelated), folder.root.listFiles()!!.toList())
    }

    @Test fun clearsAllCaptionLanguagesAndPreservesOtherFiles() {
        folder.newFile("vDpVebZ88_k.en.json3")
        folder.newFile("ffr7wcQh8os.it.json3")
        val title = folder.newFile("vDpVebZ88_k.title")

        repeat(2) { clearLegacyTranscripts(folder.root) }

        assertEquals(listOf(title), folder.root.listFiles()!!.toList())
    }
}

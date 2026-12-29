package com.example.playmark

import org.junit.Assert.assertEquals
import org.junit.Test

class EmbeddingPrefixesTest {

    @Test
    fun theGemmaPrefixesAreTheOnesOfTheGuideAndTheModelReadme() {
        assertEquals("title: none | text: ", EMBEDDING_GEMMA_PREFIXES.document)
        assertEquals("task: search result | query: ", EMBEDDING_GEMMA_PREFIXES.query)
    }

    @Test
    fun aWindowGetsTheDocumentPrefix() {
        assertEquals(
            "title: none | text: One. Two. Three.",
            EMBEDDING_GEMMA_PREFIXES.documentText("One. Two. Three."),
        )
    }

    @Test
    fun anIdeaDescriptionGetsTheQueryPrefix() {
        assertEquals(
            "task: search result | query: Liking yourself matters.",
            EMBEDDING_GEMMA_PREFIXES.queryText("Liking yourself matters."),
        )
    }

    @Test
    fun surroundingSpacesAreRemovedFirst() {
        assertEquals("title: none | text: Hello.", EMBEDDING_GEMMA_PREFIXES.documentText("  Hello. \n"))
        assertEquals("task: search result | query: Hello.", EMBEDDING_GEMMA_PREFIXES.queryText("  Hello. \n"))
    }

    @Test
    fun otherModelsCanUseOtherPrefixesOrNone() {
        val e5Style = EmbeddingPrefixes(document = "passage: ", query = "query: ")
        val noPrefixes = EmbeddingPrefixes(document = "", query = "")

        assertEquals("passage: Hello.", e5Style.documentText("Hello."))
        assertEquals("query: Hello.", e5Style.queryText("Hello."))
        assertEquals("Hello.", noPrefixes.documentText(" Hello. "))
        assertEquals("Hello.", noPrefixes.queryText(" Hello. "))
    }
}

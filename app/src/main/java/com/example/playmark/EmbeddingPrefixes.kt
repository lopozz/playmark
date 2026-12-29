package com.example.playmark

// Many embedding models are trained with a short instruction in front of each text, which tells
// them what the text is for. Without it the vectors still work, but are less precise. The
// instruction is different for every family of models, so each model of the catalog
// (EmbeddingModel.kt) has its own EmbeddingPrefixes.
// See section 9.1 of docs/ANDROID_APP_GUIDE.md.
//
// Finding the sentences that support an idea is a search with two roles:
//  - the "query" is what we search with: the description of an idea;
//  - the "document" is what we search in: a window of transcript sentences.

/**
 * The text put in front of a window of the transcript (`document`) and in front of the
 * description of an idea (`query`) before they are embedded. Either can be empty, for models that
 * use no prefix.
 */
data class EmbeddingPrefixes(val document: String, val query: String) {

    /** The text to embed for a window of the transcript. */
    fun documentText(windowText: String): String = document + windowText.trim()

    /** The text to embed for the description of an idea. */
    fun queryText(ideaDescription: String): String = query + ideaDescription.trim()
}

/**
 * EmbeddingGemma (versions 1 and 2): "title: none" because a window has no title, and the query
 * form for web and document search. From the "Task Instruction Prefixes" of the model's README.
 */
val EMBEDDING_GEMMA_PREFIXES = EmbeddingPrefixes(
    document = "title: none | text: ",
    query = "task: search result | query: ",
)

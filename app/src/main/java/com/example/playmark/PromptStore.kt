package com.example.playmark

import android.content.Context
import java.io.File

/**
 * The two prompts the app sends to the LLM. [required] are the words the app replaces with the video
 * text (see Prompts.kt): a prompt without them would not contain the video at all.
 * [answerKey] is the name in the JSON answer that the app reads (`{"chapters": [...]}`).
 */
enum class PromptKind(val fileName: String, val required: List<String>, val answerKey: String) {
    CHAPTERS("chapters.txt", listOf("{transcript}"), "chapters"),
    IDEAS("ideas.txt", listOf("{title}", "{transcript}"), "ideas"),
}

/** The words from [required] that the text does not contain. */
fun missingPlaceholders(text: String, required: List<String>): List<String> =
    required.filterNot { text.contains(it) }

/**
 * The prompts: the ones that come with the app (text files in res/raw), or the ones the user edited
 * (saved in the app's files). Editing never touches the originals, so they can always be restored.
 */
class PromptStore(private val context: Context) {
    private val folder = File(context.filesDir, "prompts")

    private fun customFile(kind: PromptKind) = File(folder, kind.fileName)

    fun defaultText(kind: PromptKind): String {
        val resource = if (kind == PromptKind.CHAPTERS) R.raw.chapters_prompt else R.raw.ideas_prompt
        return context.resources.openRawResource(resource).bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    fun isCustom(kind: PromptKind): Boolean = customFile(kind).isFile

    /** The prompt in use: the edited one if there is one, otherwise the original. */
    fun text(kind: PromptKind): String =
        if (isCustom(kind)) customFile(kind).readText(Charsets.UTF_8) else defaultText(kind)

    fun save(kind: PromptKind, text: String) {
        folder.mkdirs()
        // An edit equal to the original is not an edit.
        if (text == defaultText(kind)) reset(kind) else customFile(kind).writeText(text, Charsets.UTF_8)
    }

    /** Goes back to the original prompt. */
    fun reset(kind: PromptKind) {
        customFile(kind).delete()
    }
}

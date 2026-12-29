package com.example.playmark

import android.content.Context

/** The two prompt templates (section 10 of docs/ANDROID_APP_GUIDE.md), as read from the text files. */
class PromptTemplates(val chapters: String, val ideas: String)

/**
 * The templates in use: the ones the user edited in the settings, or else the originals from
 * app/src/main/res/raw (see [PromptStore]). This is the only part that needs Android.
 */
fun loadPromptTemplates(context: Context): PromptTemplates {
    val store = PromptStore(context)
    return PromptTemplates(chapters = store.text(PromptKind.CHAPTERS), ideas = store.text(PromptKind.IDEAS))
}

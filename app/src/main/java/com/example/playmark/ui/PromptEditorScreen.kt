package com.example.playmark.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import com.example.playmark.missingPlaceholders
import com.example.playmark.ui.theme.*

/** What the prompt editor shows. It only draws: [AppRoot] saves and restores the prompts. */
data class PromptEditorState(
    val title: String,
    /** What the prompt is for, in a sentence. */
    val purpose: String,
    /** The prompt as it is now. */
    val initialText: String,
    /** True if it is not the original one. */
    val edited: Boolean,
    /** The words the app fills in, like {transcript}. */
    val required: List<String>,
    /** The name the app reads in the JSON answer, like "ideas". */
    val answerKey: String,
)

class PromptEditorActions(
    val onBack: () -> Unit,
    val onSave: (String) -> Unit,
    val onReset: () -> Unit,
)

@Composable
fun PromptEditorScreen(state: PromptEditorState, actions: PromptEditorActions) {
    var text by rememberSaveable(state.initialText) { mutableStateOf(state.initialText) }
    var confirmReset by remember { mutableStateOf(false) }
    val missing = missingPlaceholders(text, state.required)
    val changed = text != state.initialText

    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState())
        .padding(bottom = Space.xl)) {
        BackBar("Settings", actions.onBack)
        Divider()
        Text(state.title, style = ScreenHeadingStyle, color = TextPrimary,
            modifier = Modifier.padding(horizontal = Space.screen, vertical = Space.lg))
        Text(state.purpose, style = SupportingStyle, color = TextSecondary,
            modifier = Modifier.padding(horizontal = Space.screen))
        Spacer(Modifier.height(Space.md))
        Text(
            "Playmark replaces " + state.required.joinToString(" and ") + " with the text of the video. " +
                "Keep the answer format at the end: Playmark reads a JSON answer with \"${state.answerKey}\".",
            style = SupportingStyle, color = TextMuted,
            modifier = Modifier.padding(horizontal = Space.screen),
        )
        Spacer(Modifier.height(Space.base))

        ConfigTextField("Prompt", text, { text = it }, multiline = true)

        if (missing.isNotEmpty()) {
            StatusLine("Missing ${missing.joinToString(" and ")}: the video would not be sent.", Bad)
        } else if (!text.contains("\"${state.answerKey}\"")) {
            StatusLine("The answer format with \"${state.answerKey}\" is missing: the answer may not be understood.", Accent)
        }
        Text(
            "New videos use this prompt. Ideas already saved do not change until you recreate them, " +
                "and recreating asks Gemini again.",
            style = MetadataStyle, color = TextMuted,
            modifier = Modifier.padding(horizontal = Space.screen, vertical = Space.sm),
        )

        PrimaryButton("Save prompt", enabled = changed && missing.isEmpty() && text.isNotBlank()) { actions.onSave(text) }
        if (state.edited) ActionButton("Restore the original prompt") { confirmReset = true }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            containerColor = Surface,
            title = { Text("Restore the original prompt?", style = SubheadingStyle, color = TextPrimary) },
            text = { Text("Your edited version will be lost.", style = BodyStyle, color = TextSecondary) },
            confirmButton = {
                TextButton(onClick = { confirmReset = false; actions.onReset() }) {
                    Text("Restore", style = ButtonStyle, color = Bad)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) {
                    Text("Cancel", style = ButtonStyle, color = TextSecondary)
                }
            },
        )
    }
}

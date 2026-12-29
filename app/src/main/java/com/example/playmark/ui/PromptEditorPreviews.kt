package com.example.playmark.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.runtime.Composable
import com.example.playmark.ui.theme.Background
import com.example.playmark.ui.theme.PlaymarkTheme

// Preview of the prompt editor with a made-up prompt.

@Preview(name = "Prompt editor", widthDp = 400, heightDp = 860)
@Composable
fun PromptEditorPreview() {
    val state = PromptEditorState(
        title = "Ideas prompt",
        purpose = "Asks Gemini for the ideas of one chapter. It is sent once for each chapter.",
        initialText = "You will read one chapter of a video transcript.\n\n<chapter title=\"{title}\">\n{transcript}\n" +
            "</chapter>\n\nTask: list every idea the speaker expresses in this chapter.\n\n" +
            "Exact output format:\n{\"ideas\": [{\"title\": \"<title>\", \"description\": \"<one sentence>\"}]}",
        edited = true,
        required = listOf("{title}", "{transcript}"),
        answerKey = "ideas",
    )
    PlaymarkTheme {
        Surface(color = Background, modifier = Modifier.fillMaxSize()) {
            PromptEditorScreen(state, PromptEditorActions({}, {}, {}))
        }
    }
}

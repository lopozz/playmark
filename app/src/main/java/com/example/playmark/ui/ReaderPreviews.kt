package com.example.playmark.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.example.playmark.NoteBlock
import com.example.playmark.ReaderNote
import com.example.playmark.ui.theme.Background
import com.example.playmark.ui.theme.PlaymarkTheme

// Previews of the reader with made-up data.

private val noActions = ReaderActions({}, {}, {}, {}, {}, { _, _, _ -> }, {}, { _, _ -> }, {})

private val chapters = listOf(
    ChapterRow("1_Questioning_the_Source_of_Thought", "Questioning the Source of Thought", 5),
    ChapterRow("2_Defining_the_Nature_of_Thinking", "Defining the Nature of Thinking", 6),
    ChapterRow("3_The_Interval_Between_Question_and_Answer", "The Interval Between Question and Answer", 6),
)

private val notes = listOf(
    ReaderNote(
        "questioning the source of thought",
        listOf(
            NoteBlock.Text("The speaker presents a question regarding the origin of thought and how to reach that source to silence the thinking process."),
            NoteBlock.Quote(34, "How does one go to the very source of thought, so that there is a possibility of silencing the thinking process itself?"),
        ),
        "", "0_Questioning", "0_questioning.md",
    ),
    ReaderNote(
        "validity of the question",
        listOf(
            NoteBlock.Text("The speaker asserts that asking about the source of thought is a wrong question."),
            NoteBlock.Quote(46, "What is the source of thought? It's a wrong question!"),
            NoteBlock.Quote(112, "Find out if the question itself has any validity."),
        ),
        "", "0_Questioning", "1_validity.md",
    ),
)

private val title = "How does one go to the very source of thought? | J. Krishnamurti"

@Composable
private fun ReaderPage(state: ReaderState) {
    PlaymarkTheme {
        Surface(color = Background, modifier = Modifier.fillMaxSize()) { ReaderScreen(state, noActions) }
    }
}

@Preview(name = "1 Chapters", widthDp = 400, heightDp = 860)
@Composable
fun ReaderChaptersPreview() = ReaderPage(ReaderState(title, chapters, null, emptyList(), ""))

@Preview(name = "2 Notes", widthDp = 400, heightDp = 860)
@Composable
fun ReaderNotesPreview() = ReaderPage(ReaderState(title, chapters, chapters[0], notes, ""))

package com.example.playmark

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.example.playmark.ui.ChapterRow
import com.example.playmark.ui.ReaderActions
import com.example.playmark.ui.ReaderScreen
import com.example.playmark.ui.ReaderState
import com.example.playmark.ui.theme.PlaymarkTheme
import org.junit.Rule
import org.junit.Test

class ReaderSelectionTest {
    @get:Rule val compose = createComposeRule()

    private fun openReader() {
        val chapter = ChapterRow("folder", "Chapter heading", 1)
        val note = ReaderNote("idea heading", listOf(
            NoteBlock.Text("Some useful information"),
            NoteBlock.Quote(34, "Words from the transcript"),
        ), "", "folder", "note.md")
        val state = ReaderState("Video", listOf(chapter), chapter, listOf(note), "")
        val actions = ReaderActions({}, {}, {}, {}, {}, { _, _, _ -> }, {}, { _, _ -> }, {})
        compose.setContent { PlaymarkTheme { ReaderScreen(state, actions) } }
    }

    private fun selectWord(text: String) {
        compose.onNodeWithText(text, useUnmergedTree = true)
            .performTouchInput { longClick(Offset(12f, center.y)) }
        // Android shows a draggable handle on each side of the selection.
        compose.onAllNodes(isPopup()).assertCountEquals(2)
    }

    @Test fun selectChapterTitle() {
        openReader()
        selectWord("Chapter heading")
    }

    @Test fun selectIdeaTitleWithoutExpanding() {
        openReader()
        selectWord("Idea heading")
        compose.onNodeWithText("Words from the transcript").assertDoesNotExist()
    }

    @Test fun selectDescriptionWithoutExpanding() {
        openReader()
        selectWord("Some useful information")
        compose.onNodeWithText("Words from the transcript").assertDoesNotExist()
    }

    @Test fun tapToExpandThenSelectQuote() {
        openReader()
        compose.onNodeWithText("Idea heading", useUnmergedTree = true).performTouchInput { click() }
        compose.onNodeWithText("Words from the transcript").assertIsDisplayed()
        selectWord("Words from the transcript")
    }
}

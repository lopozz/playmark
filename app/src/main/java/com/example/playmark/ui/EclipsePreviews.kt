package com.example.playmark.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.example.playmark.NotesProgress
import com.example.playmark.ui.theme.PlaymarkTheme

// Previews of each stage of the eclipse, with made-up numbers: no video or Gemini key is needed.

private val both = NotesProgress(chapterCount = 6, chaptersDone = 3, sentenceCount = 122, sentencesDone = 45)
private val oneDone = both.copy(chaptersDone = 6, ideaCount = 52, sentencesDone = 98)
private val matching = oneDone.copy(sentencesDone = 122, ideasMatched = 30)

@Composable
private fun Stage(progress: NotesProgress) = PlaymarkTheme { EclipseProgress(progress) }

@Preview(name = "1 Both running", widthDp = 400, showBackground = true, backgroundColor = 0xFF101010)
@Composable
fun EclipseBothPreview() = Stage(both)

@Preview(name = "2 Ideas done", widthDp = 400, showBackground = true, backgroundColor = 0xFF101010)
@Composable
fun EclipseOneDonePreview() = Stage(oneDone)

@Preview(name = "3 Matching", widthDp = 400, showBackground = true, backgroundColor = 0xFF101010)
@Composable
fun EclipseMatchingPreview() = Stage(matching)

@Preview(name = "4 Saved", widthDp = 400, showBackground = true, backgroundColor = 0xFF101010)
@Composable
fun EclipseSavedPreview() = Stage(matching.copy(ideasMatched = 52, saving = true, saved = true))

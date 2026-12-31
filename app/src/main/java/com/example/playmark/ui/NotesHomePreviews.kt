package com.example.playmark.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.example.playmark.NotesProgress
import com.example.playmark.SavedVideo
import com.example.playmark.ui.theme.Background
import com.example.playmark.ui.theme.PlaymarkTheme

// Previews of the home screen with made-up data.

private val noActions = HomeActions({}, {}, {}, {}, {}, {}, {}, {}, {}, { null })

private val emptyHome = HomeState(
    canCreate = true, link = "", running = false, progress = null, videos = emptyList(), alreadySaved = null,
    status = "", unfinished = emptyList(),
)

private val sampleVideos = listOf(
    SavedVideo("LZlkYPlS5s0", "How does one go to the very source of thought? | J. Krishnamurti", 37, 4925),
    SavedVideo("ffr7wcQh8os", "Why the mind needs silence", 22, 612),
    SavedVideo("aaaaaaaaaaa", "A short talk about attention", 9),
)

@Composable
private fun HomePage(state: HomeState) {
    PlaymarkTheme {
        Surface(color = Background, modifier = Modifier.fillMaxSize()) { NotesHome(state, noActions) }
    }
}

@Preview(name = "1 Empty library", widthDp = 400, heightDp = 860)
@Composable
fun HomeEmptyPreview() = HomePage(emptyHome)

@Preview(name = "2 With videos", widthDp = 400, heightDp = 860)
@Composable
fun HomeWithVideosPreview() = HomePage(
    emptyHome.copy(videos = sampleVideos, link = "https://www.youtube.com/watch?v=LZlkYPlS5s0"),
)

@Preview(name = "3 Working", widthDp = 400, heightDp = 860)
@Composable
fun HomeWorkingPreview() = HomePage(
    emptyHome.copy(videos = sampleVideos, link = "https://youtu.be/ffr7wcQh8os", running = true,
        progress = NotesProgress(chapterCount = 6, chaptersDone = 3, sentenceCount = 122, sentencesDone = 45)),
)

@Preview(name = "4 Problem", widthDp = 400, heightDp = 860)
@Composable
fun HomeProblemPreview() = HomePage(
    emptyHome.copy(videos = sampleVideos, link = "https://youtu.be/abc", status = "Enter a valid YouTube video link.",
        unfinished = listOf("bbbbbbbbbbb")),
)

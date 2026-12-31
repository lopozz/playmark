package com.example.playmark.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import com.example.playmark.Transcript
import com.example.playmark.paragraphs
import com.example.playmark.timeToSeconds
import com.example.playmark.ui.theme.*

/** What the transcript screen shows. It only draws: [VideoReader] holds the state. */
data class TranscriptState(
    val transcript: Transcript,
    /** The titles of the chapters of the transcript. */
    val headings: List<String>,
    /** The sentences of the quotes of the idea the user came from. */
    val highlight: Set<Int>,
    val message: String,
)

class TranscriptActions(
    val onBack: () -> Unit,
    val onWatch: (seconds: Int) -> Unit,
    val onCopy: () -> Unit,
)

@Composable
fun TranscriptScreen(state: TranscriptState, actions: TranscriptActions) {
    val transcript = state.transcript
    val paragraphs = remember(transcript) { transcript.paragraphs() }
    // Open on the first quote of the idea the user came from. The first item of the list is the header.
    val start = state.highlight.minOrNull()?.let { first -> paragraphs.indexOfFirst { first in it.sentences } + 1 } ?: 0
    val list = rememberLazyListState(start.coerceAtLeast(0))

    LazyColumn(Modifier.fillMaxSize().systemBarsPadding(), list, PaddingValues(bottom = Space.xl)) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BackBar("Back", actions.onBack)
                Spacer(Modifier.weight(1f))
                CopyButton("Copy transcript", Modifier.padding(end = Space.sm), actions.onCopy)
            }
            Divider()
            if (state.message.isNotBlank()) StatusLine(state.message)
        }
        items(paragraphs) { paragraph ->
            SelectionContainer {
                Column(Modifier.fillMaxWidth().padding(horizontal = Space.screen).padding(top = Space.base)) {
                    paragraph.chapter?.let {
                        Text(state.headings[it], style = SubheadingStyle, color = TextPrimary,
                            modifier = Modifier.padding(top = Space.base, bottom = Space.sm))
                    }
                    val seconds = timeToSeconds(transcript.sentences[paragraph.sentences.first].start)
                    DisableSelection { TimestampLink(seconds) { actions.onWatch(seconds) } }
                    val text = buildAnnotatedString {
                        for (i in paragraph.sentences) {
                            if (i != paragraph.sentences.first) append(" ")
                            val style = if (i in state.highlight) SpanStyle(color = AccentHover, background = AccentSurface)
                            else SpanStyle()
                            withStyle(style) { append(transcript.sentences[i].text) }
                        }
                    }
                    Text(text, style = BodyStyle.copy(color = TextSecondary))
                }
            }
        }
    }
}

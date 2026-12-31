package com.example.playmark.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.playmark.NotesProgress
import com.example.playmark.ui.theme.*

// The picture of the creation of the notes. Only the looks are here: change them freely, the
// numbers come from NotesProgress.
//
// The left half of the ring is the ideas, the right half the transcript; both fill from the bottom.
// When the ring is closed the dark disc slides in while the quotes are matched: saved, it is total.

private val DiscColor = Color(0xFF050505)

/** The sizes are parts of the width of the picture, so that it can be made any size. */
private const val RING_RADIUS = 0.36f
private const val RING_WIDTH = 0.025f
private const val DISC_RADIUS = 0.30f
private const val DISC_START = 0.68f
private const val DISC_END_BEFORE_SAVED = 0.035f

@Composable
fun EclipseProgress(progress: NotesProgress, modifier: Modifier = Modifier) {
    val ideas by animateFloatAsState(progress.ideasFraction, tween(600), label = "ideas")
    val transcript by animateFloatAsState(progress.transcriptFraction, tween(300), label = "transcript")
    val discOffset by animateFloatAsState(
        if (progress.saved) 0f
        else DISC_START - progress.matchingFraction * (DISC_START - DISC_END_BEFORE_SAVED),
        tween(600), label = "disc",
    )
    val glow by animateFloatAsState(if (progress.saved) 1f else 0f, tween(800), label = "glow")
    // A gentle pulse, to show that it is alive while waiting for Gemini.
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        1f, 0.55f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "pulse",
    )

    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(260.dp)) {
            val width = size.minDimension
            val ring = width * RING_RADIUS
            val disc = width * DISC_RADIUS
            if (glow > 0f) {
                drawCircle(
                    Brush.radialGradient(0.55f to AccentHover.copy(alpha = 0.9f), 1f to Color.Transparent,
                        center = center, radius = width / 2),
                    radius = width / 2, alpha = glow,
                )
            }
            val corner = Offset(center.x - ring, center.y - ring)
            val box = Size(ring * 2, ring * 2)
            val stroke = Stroke(width * RING_WIDTH, cap = StrokeCap.Round)
            fun half(start: Float, sweep: Float, color: Color, alpha: Float = 1f) =
                drawArc(color, start, sweep, false, corner, box, alpha = alpha, style = stroke)
            // Angles are clockwise from "3 o'clock": 90 is the bottom.
            half(93f, 174f, Border)
            half(87f, -174f, Border)
            if (ideas > 0f) half(93f, 174f * ideas, Accent, if (ideas < 1f) pulse else 1f)
            if (transcript > 0f) half(87f, -174f * transcript, Accent, if (transcript < 1f) pulse else 1f)

            drawCircle(AccentSurface, disc)
            clipPath(Path().apply { addOval(Rect(center, disc)) }) {
                val shadow = center + Offset(width * discOffset, 0f)
                drawCircle(DiscColor, disc, shadow)
                drawCircle(Accent, disc, shadow, style = Stroke(1.dp.toPx()))
            }
        }
        Text(title(progress), style = SubheadingStyle, color = TextPrimary, textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = Space.screen, vertical = Space.sm))
        Row(Modifier.fillMaxWidth().padding(horizontal = Space.screen)) {
            Side("IDEAS", ideasText(progress), Modifier.weight(1f))
            Side("TRANSCRIPT", transcriptText(progress), Modifier.weight(1f))
        }
    }
}

@Composable
private fun Side(label: String, value: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MetadataStyle, color = TextMuted)
        Text(value, style = MetadataStyle, color = Accent, textAlign = TextAlign.Center)
    }
}

private fun title(p: NotesProgress): String = when {
    p.saved -> "Saved in your library"
    p.saving -> "Saving ideas"
    p.ideaCount != null && p.transcriptFraction == 1f ->
        if (p.ideasMatched == 0) "Matching quotes"
        else "Matching quotes · idea ${p.ideasMatched} of ${p.ideaCount}"
    p.sentenceCount == 0 && p.ideasFraction == 0f -> "Getting the transcript"
    p.ideaCount != null -> "Reading the transcript"
    p.transcriptFraction == 1f -> "Waiting for the ideas"
    else -> "Creating ideas"
}

private fun ideasText(p: NotesProgress): String = when {
    p.ideaCount != null -> "✓ ${p.ideaCount} ideas"
    p.chapterCount > 0 -> "${p.chaptersDone} of ${p.chapterCount} chapters"
    p.findingChapters -> "finding chapters"
    else -> "–"
}

private fun transcriptText(p: NotesProgress): String = when {
    p.sentenceCount == 0 -> "–"
    p.sentencesDone == p.sentenceCount -> "✓ ${p.sentenceCount} sentences"
    else -> "${p.sentencesDone} of ${p.sentenceCount}"
}

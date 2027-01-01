package com.example.playmark.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.playmark.ui.theme.*
import kotlinx.coroutines.launch

private class TutorialStep(val title: String, val text: String, val picture: @Composable () -> Unit)

private val steps = listOf(
    TutorialStep("Share a video", "In YouTube, tap Share and choose Playmark.") { SharePicture() },
    TutorialStep("Create the ideas", "Tap Create ideas. You can leave the app while it works.") { CreatePicture() },
    TutorialStep("Read what matters", "Ideas by chapter, each linked to the moment it is said.") { ReadPicture() },
    TutorialStep("Take them with you", "Share any idea to the notes app you use.") { SendPicture() },
)

/** How the app is used, in four screens to swipe. It only draws and moves between them. */
@Composable
fun TutorialScreen(
    doneLabel: String,
    /** Whether "Help improve Playmark" is on, or null if the user is not asked here. */
    share: Boolean? = null,
    onToggleShare: () -> Unit = {},
    onDone: () -> Unit,
) {
    val pager = rememberPagerState { steps.size }
    val scope = rememberCoroutineScope()
    val last = pager.currentPage == steps.lastIndex
    fun show(page: Int) {
        scope.launch { pager.animateScrollToPage(page) }
    }

    Column(Modifier.fillMaxSize().systemBarsPadding().padding(vertical = Space.base)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Space.screen).heightIn(min = 48.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Wordmark()
            if (!last) Text("Skip", style = ButtonStyle, color = TextMuted,
                modifier = Modifier.clickable { show(steps.lastIndex) }.padding(Space.md))
        }
        HorizontalPager(pager, Modifier.weight(1f)) { page ->
            val step = steps[page]
            BoxWithConstraints(Modifier.fillMaxSize()) {
                // It scrolls only on a small phone or with large text.
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight)
                        .padding(horizontal = Space.screen, vertical = Space.base),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Spacer(Modifier)
                    step.picture()
                    Column(Modifier.padding(top = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                        Text("${page + 1} / ${steps.size}", style = MetadataStyle, color = Accent)
                        Text(step.title, style = ScreenHeadingStyle, color = TextPrimary)
                        Text(step.text, style = BodyStyle, color = TextSecondary, minLines = 2)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            for (i in steps.indices) {
                Box(
                    Modifier.clickable { show(i) }.semantics { contentDescription = "Step ${i + 1}" }
                        .padding(horizontal = Space.xs, vertical = Space.md),
                ) {
                    Box(
                        Modifier.size(width = if (i == pager.currentPage) 24.dp else 6.dp, height = 6.dp)
                            .clip(CircleShape).background(if (i == pager.currentPage) Accent else TextDim),
                    )
                }
            }
        }
        if (last && share != null) {
            // Off until the user turns it on.
            Row(
                Modifier.fillMaxWidth()
                    .toggleable(share, role = Role.Switch, onValueChange = { onToggleShare() })
                    .padding(horizontal = Space.screen, vertical = Space.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(end = Space.md)) {
                    Text("Help improve Playmark", style = BodyStyle, color = TextPrimary)
                    Text("Share how you use the app, and the transcripts and ideas of new videos.", style = SupportingStyle, color = TextMuted)
                }
                Switch(share, onCheckedChange = null)
            }
        }
        PrimaryButton(if (last) doneLabel else "Next") {
            if (last) onDone() else show(pager.currentPage + 1)
        }
    }
}

// The pictures are simplified drawings: they are not copies of other apps.

private val panel = RoundedCornerShape(Corner.sheet)

/** The list of apps that appears after "Share": `first` is the one to choose. */
@Composable
private fun ShareSheet(first: String, firstIcon: @Composable () -> Unit, others: List<Pair<String, String>>) {
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        0.15f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "pulse",
    )
    Column(
        Modifier.fillMaxWidth().clip(panel).background(Surface).padding(Space.base),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Text("SHARE WITH", style = SectionLabelStyle, color = TextMuted)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            AppTile(first, TextPrimary, Modifier.border(2.dp, Accent.copy(alpha = pulse), panel), firstIcon)
            for ((name, letter) in others) {
                AppTile(name, TextMuted, Modifier.border(1.dp, Border, panel)) {
                    Text(letter, style = SubheadingStyle, color = TextSecondary)
                }
            }
        }
    }
}

@Composable
private fun AppTile(name: String, color: androidx.compose.ui.graphics.Color, edge: Modifier, icon: @Composable () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Box(Modifier.size(56.dp).clip(panel).background(Background).then(edge), Alignment.Center) { icon() }
        Text(name, style = MetadataStyle, color = color)
    }
}

@Composable
private fun SharePicture() {
    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        Box(Modifier.fillMaxWidth().height(160.dp).clip(panel).background(Surface), Alignment.Center) {
            Canvas(Modifier.size(28.dp)) {
                val triangle = Path().apply {
                    moveTo(size.width * .2f, 0f); lineTo(size.width, size.height / 2)
                    lineTo(size.width * .2f, size.height); close()
                }
                drawPath(triangle, TextPrimary)
            }
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(.38f).height(4.dp).background(TextSecondary))
        }
        Text(
            "↗  Share", style = ButtonStyle, color = AccentHover,
            modifier = Modifier.align(Alignment.End).clip(CircleShape).background(AccentSurface)
                .border(1.dp, AccentBorder, CircleShape).padding(horizontal = Space.base, vertical = Space.sm),
        )
        ShareSheet("Playmark", { EclipseMark(Modifier.size(34.dp)) }, listOf("Messages" to "✉", "Mail" to "@", "More" to "…"))
    }
}

@Composable
private fun CreatePicture() {
    Column(
        Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.xl),
    ) {
        Canvas(Modifier.size(180.dp).semantics { contentDescription = "Progress eclipse" }) {
            val width = 3.dp.toPx()
            val radius = size.minDimension / 2 - width
            drawCircle(Border, radius, style = Stroke(width))
            drawArc(
                Accent, -90f, 250f, false, Offset(width, width), Size(radius * 2, radius * 2),
                style = Stroke(width, cap = StrokeCap.Round),
            )
            val moon = center + Offset(radius * .23f, 0f)
            drawCircle(Background, radius * .78f, moon)
            drawCircle(AccentBorder, radius * .78f, moon, style = Stroke(1.dp.toPx()))
        }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            ProgressLine("Transcript", "done", Good)
            ProgressLine("Chapters", "done", Good)
            ProgressLine("Ideas and quotes", "4 of 6", Accent)
        }
    }
}

@Composable
private fun ProgressLine(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MetadataStyle, color = TextSecondary)
        Text(value, style = MetadataStyle, color = color)
    }
}

@Composable
private fun IdeaLine(title: String, time: String, quote: String? = null) {
    Column(Modifier.fillMaxWidth().padding(vertical = Space.md), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            Text(title, style = IdeaTitleStyle, color = TextPrimary, modifier = Modifier.weight(1f))
            Text("⋮", style = IdeaTitleStyle, color = TextMuted)
        }
        if (quote != null) {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                Box(Modifier.width(2.dp).fillMaxHeight().background(Accent))
                Column {
                    Text("▶ $time", style = MetadataStyle, color = Accent)
                    Text(quote, style = IdeaTextStyle, color = TextSecondary)
                }
            }
        }
    }
}

@Composable
private fun ReadPicture() {
    Column {
        Text("CHAPTER 2 · BREATHING", style = SectionLabelStyle, color = TextMuted)
        IdeaLine("Long exhales calm the body", "04:12",
            "“If you breathe out slowly, your body takes it as a sign that it can rest.”")
        Box(Modifier.fillMaxWidth().height(1.dp).background(Border))
        IdeaLine("Five minutes a day is enough", "06:40")
        Box(Modifier.fillMaxWidth().height(1.dp).background(Border))
        IdeaLine("Nose breathing filters the air", "09:05")
    }
}

@Composable
private fun SendPicture() {
    Column(verticalArrangement = Arrangement.spacedBy(Space.base)) {
        Column(Modifier.fillMaxWidth().border(1.dp, Border, panel).padding(horizontal = Space.base)) {
            IdeaLine("Long exhales calm the body", "04:12")
            Text("Copy idea", style = SupportingStyle, color = TextSecondary, modifier = Modifier.padding(Space.sm))
            Text(
                "Share idea", style = SupportingStyle, color = AccentHover,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.medium)).background(AccentSurface)
                    .padding(Space.sm),
            )
            Spacer(Modifier.height(Space.md))
        }
        ShareSheet("Obsidian", { Text("O", style = SubheadingStyle, color = AccentHover) },
            listOf("Notion" to "N", "Keep" to "K", "More" to "…"))
    }
}

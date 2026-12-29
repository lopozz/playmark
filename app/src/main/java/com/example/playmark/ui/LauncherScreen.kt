package com.example.playmark.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.playmark.*
import com.example.playmark.ui.theme.*
import kotlinx.coroutines.launch

/**
 * The frame of the setup screens: the name at the top, the steps (if this is a step), a big title,
 * and then the content. It scrolls, so that it still works on a small phone or with large text.
 */
@Composable
internal fun SetupPage(title: String, step: Int? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState())
            .padding(vertical = Space.lg),
    ) {
        Wordmark(Modifier.padding(horizontal = Space.screen))
        Spacer(Modifier.height(Space.lg))
        if (step != null) StepProgress(step, 3)
        Spacer(Modifier.height(Space.xl))
        Text(title, style = ScreenHeadingStyle, color = TextPrimary,
            modifier = Modifier.padding(horizontal = Space.screen, vertical = Space.base))
        content()
    }
}

@Composable
internal fun Body(text: String) {
    Text(text, style = BodyStyle, color = TextSecondary,
        modifier = Modifier.padding(horizontal = Space.screen, vertical = Space.sm))
}

/** A thin sand circle with a dark one in front of it: an eclipse. Decoration only: it can be removed. */
@Composable
internal fun EclipseMark(modifier: Modifier = Modifier) {
    Canvas(modifier.size(72.dp)) {
        val radius = size.minDimension / 2 - 2.dp.toPx()
        val center = Offset(size.width / 2, size.height / 2)
        drawCircle(Accent, radius, center, style = Stroke(1.5.dp.toPx()))
        drawCircle(Background, radius * 0.92f, center + Offset(radius * 0.22f, 0f), style = Fill)
        drawCircle(AccentBorder, radius * 0.92f, center + Offset(radius * 0.22f, 0f), style = Stroke(1.dp.toPx()))
    }
}

@Composable
internal fun Welcome(onStart: () -> Unit, settings: () -> Unit) {
    SetupPage("Turn videos into lasting knowledge.", step = 1) {
        EclipseMark(Modifier.padding(horizontal = Space.screen, vertical = Space.base))
        Body("Playmark organizes a video into chapters and creates a Markdown note for each key idea.")
        Body("Every quote links back to the moment it appears in the video.")
        Spacer(Modifier.height(Space.base))
        OutlinedAccentButton("Get started  →", onClick = onStart)
        ActionButton("Settings", color = TextMuted, onClick = settings)
    }
}

@Composable
internal fun Onboarding(status: ModelStatus, connected: Boolean,
                        onDownload: () -> Unit, onPause: () -> Unit,
                        verifyKey: suspend (String) -> String?, connect: (String) -> Unit, settings: () -> Unit) {
    val model = EmbeddingModels.default
    val needsDownload = status is ModelStatus.NotDownloaded || status is ModelStatus.Failed
    val title = when {
        needsDownload -> "Set up local processing"
        connected -> "Finishing setup"
        else -> "Connect Gemini"
    }
    SetupPage(title, step = if (needsDownload) 2 else 3) {
        if (needsDownload) {
            Body("Download a 176 MB model once. Playmark uses it on your phone to match ideas to quotes.")
            if (status is ModelStatus.Failed) StatusLine(status.message, Bad)
            val partial = when (status) {
                is ModelStatus.NotDownloaded -> status.partialBytes
                is ModelStatus.Failed -> status.partialBytes
                else -> 0L
            }
            PrimaryButton(if (partial > 0) "Resume download" else "Download model", onClick = onDownload)
        } else {
            SectionLabel("Local model")
            if (status is ModelStatus.Downloading) {
                ModelStatusLines(model, status)
                ActionButton("Pause download", onClick = onPause)
            } else StatusLine("Ready on this phone", Good)
            Spacer(Modifier.height(Space.base))
            if (connected) Body("Gemini is connected. Playmark will open when the model is ready.")
            else GeminiForm(verifyKey, connect)
        }
        ActionButton("Settings", color = TextMuted, onClick = settings)
    }
}

@Composable
internal fun GeminiForm(verifyKey: suspend (String) -> String?, connect: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    Body("Playmark sends the transcript to Gemini for chapters and ideas. It matches quotes on your phone.")
    Body("Your API key is encrypted on this device. Your Gemini quota and pricing apply.")
    ConfigTextField("Gemini API key", input, { input = it; error = null }, secret = !visible, enabled = !busy)
    ActionButton(if (visible) "Hide key" else "Show key") { visible = !visible }
    ActionButton("Get a key in Google AI Studio ↗") {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey"))) }
            .onFailure { error = "Open aistudio.google.com/apikey in your browser." }
    }
    error?.let { StatusLine(it, Bad) }
    PrimaryButton(if (busy) "Verifying…" else "Verify and continue", !busy && input.isNotBlank()) {
        busy = true
        val candidate = input.trim()
        scope.launch {
            error = verifyKey(candidate)
            busy = false
            if (error == null) connect(candidate)
        }
    }
}

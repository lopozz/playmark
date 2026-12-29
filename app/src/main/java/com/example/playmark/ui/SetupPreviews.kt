package com.example.playmark.ui

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.foundation.layout.fillMaxSize
import com.example.playmark.DownloadPhase
import com.example.playmark.DownloadProgress
import com.example.playmark.ModelStatus
import com.example.playmark.ui.theme.Background
import com.example.playmark.ui.theme.PlaymarkTheme

// Previews of the first screens, with made-up data, so that the design can be seen without running the app.

@Composable
private fun PreviewPage(content: @Composable () -> Unit) {
    PlaymarkTheme {
        Surface(color = Background, modifier = Modifier.fillMaxSize()) { content() }
    }
}

private val noKeyCheck: suspend (String) -> String? = { null }

@Preview(name = "1 Welcome", showBackground = true, widthDp = 400, heightDp = 800)
@Composable
fun WelcomePreview() = PreviewPage { Welcome(onStart = {}, settings = {}) }

@Preview(name = "2 Model not downloaded", showBackground = true, widthDp = 400, heightDp = 800)
@Composable
fun OnboardingDownloadPreview() = PreviewPage {
    Onboarding(ModelStatus.NotDownloaded(0), false, {}, {}, noKeyCheck, {}, {})
}

@Preview(name = "3 Model downloading", showBackground = true, widthDp = 400, heightDp = 800)
@Composable
fun OnboardingDownloadingPreview() = PreviewPage {
    val progress = DownloadProgress(DownloadPhase.DOWNLOADING, 84_000_000, 176_000_000, secondsRemaining = 95)
    Onboarding(ModelStatus.Downloading(progress), false, {}, {}, noKeyCheck, {}, {})
}

@Preview(name = "4 Connect Gemini", showBackground = true, widthDp = 400, heightDp = 800)
@Composable
fun OnboardingKeyPreview() = PreviewPage {
    Onboarding(ModelStatus.Ready, false, {}, {}, noKeyCheck, {}, {})
}

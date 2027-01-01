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

@Preview(name = "Connect Gemini", showBackground = true, widthDp = 400, heightDp = 800)
@Composable
fun OnboardingKeyPreview() = PreviewPage {
    Onboarding(noKeyCheck, {}, {})
}

@Preview(name = "Setting things up", showBackground = true, widthDp = 400, heightDp = 800)
@Composable
fun SettingUpPreview() = PreviewPage {
    val progress = DownloadProgress(DownloadPhase.DOWNLOADING, 84_000_000, 176_000_000, secondsRemaining = 95)
    SettingUp(ModelStatus.Downloading(progress), {}, {})
}

package com.example.playmark.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.example.playmark.ModelStatus
import com.example.playmark.ui.theme.Background
import com.example.playmark.ui.theme.PlaymarkTheme

// Previews of the settings with made-up data.

private val noActions = SettingsActions({}, {}, {}, {}, {}, {}, {}, {}, {})

private val connected = SettingsState(
    geminiConnected = true, modelStatus = ModelStatus.Ready, modelSizeMb = 176, version = "1.0",
    chaptersPromptEdited = false, ideasPromptEdited = true, showBenchmark = false,
)

@Composable
private fun SettingsPage(state: SettingsState) {
    PlaymarkTheme {
        Surface(color = Background, modifier = Modifier.fillMaxSize()) { SettingsScreen(state, noActions) }
    }
}

@Preview(name = "1 Everything ready", widthDp = 400, heightDp = 860)
@Composable
fun SettingsReadyPreview() = SettingsPage(connected)

@Preview(name = "3 Advanced (debug build)", widthDp = 400, heightDp = 860)
@Composable
fun AdvancedPreview() = PlaymarkTheme {
    Surface(color = Background, modifier = Modifier.fillMaxSize()) {
        AdvancedScreen(connected.copy(showBenchmark = true), noActions)
    }
}

@Preview(name = "2 Nothing set up (debug build)", widthDp = 400, heightDp = 860)
@Composable
fun SettingsEmptyPreview() = SettingsPage(
    connected.copy(geminiConnected = false, modelStatus = ModelStatus.NotDownloaded(0), showBenchmark = true),
)

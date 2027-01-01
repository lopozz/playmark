package com.example.playmark.ui

import com.example.playmark.MODEL_NAMES
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.playmark.ModelStatus
import com.example.playmark.ui.theme.*

/** What the settings show. It only draws: [AppRoot] holds the state and does the work. */
data class SettingsState(
    val geminiConnected: Boolean,
    val modelStatus: ModelStatus,
    val modelSizeMb: Long,
    val version: String,
    /** True if the prompt was edited by the user (otherwise it is the original). */
    val chaptersPromptEdited: Boolean,
    val ideasPromptEdited: Boolean,
    /** The benchmark is a development tool: only debug builds have it. */
    val showBenchmark: Boolean,
    /** Null if this build cannot share data. */
    val shareData: Boolean? = null,
    val showFeedback: Boolean = false,
    /** The model asked first for chapters and ideas. */
    val firstModel: String = MODEL_NAMES.keys.first(),
    val shareWifiOnly: Boolean = true,
)

class SettingsActions(
    val onBack: () -> Unit,
    val onGemini: () -> Unit,
    val onDisconnectGemini: () -> Unit,
    val onDownloadModel: () -> Unit,
    val onCancelDownload: () -> Unit,
    val onChaptersPrompt: () -> Unit,
    val onIdeasPrompt: () -> Unit,
    val onBenchmark: () -> Unit,
    val onAdvanced: () -> Unit = {},
    val onLicenses: () -> Unit = {},
    val onFeedback: () -> Unit = {},
    val onFirstModel: (String) -> Unit = {},
    val onTutorial: () -> Unit = {},
    val onToggleShare: () -> Unit = {},
    val onToggleShareWifiOnly: () -> Unit = {},
)

/** A page of the settings: the way back, a big title and the groups. */
@Composable
internal fun SettingsPage(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(bottom = Space.xl)) {
        BackBar("Back", onBack)
        Text(title, style = ScreenHeadingStyle, color = TextPrimary,
            modifier = Modifier.padding(horizontal = Space.screen, vertical = Space.base))
        content()
    }
}

/** Related rows on a panel, under a small title. */
@Composable
private fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Spacer(Modifier.height(Space.lg))
    SectionLabel(title)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Space.base)
            .clip(RoundedCornerShape(Corner.sheet)).background(Surface),
        content = content,
    )
}

/**
 * A name, what it is for, and its state on the right. It can be tapped if `onClick` is given;
 * `opens` adds the arrow of a row that leads to another page.
 */
@Composable
private fun SettingRow(
    label: String,
    description: String? = null,
    value: String? = null,
    opens: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .heightIn(min = 56.dp).padding(horizontal = Space.base, vertical = Space.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = Space.md)) {
            Text(label, style = BodyStyle, color = TextPrimary)
            if (description != null) Text(description, style = SupportingStyle, color = TextMuted)
        }
        if (value != null) Text(value, style = MetadataStyle, color = TextSecondary)
        if (opens) Text("  ›", style = BodyStyle, color = TextMuted)
    }
}

/** A row that does something, such as downloading or deleting. */
@Composable
private fun ActionRow(label: String, color: Color = Accent, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick)
            .heightIn(min = Size.touchTarget).padding(horizontal = Space.base),
        verticalAlignment = Alignment.CenterVertically,
    ) { Text(label, style = ButtonStyle, color = if (enabled) color else TextDim) }
}

@Composable
fun SettingsScreen(state: SettingsState, actions: SettingsActions) {
    var confirm by remember { mutableStateOf<Confirm?>(null) }
    SettingsPage("Settings", actions.onBack) {
        SettingsGroup("Creating ideas") {
            SettingRow(
                "Gemini API key", "Writes the chapters and ideas",
                value = if (state.geminiConnected) "Connected" else "Not connected",
                opens = true, onClick = actions.onGemini,
            )
            if (state.geminiConnected) ActionRow("Disconnect Gemini", color = Bad) { confirm = Confirm.DISCONNECT }
        }

        val status = state.modelStatus
        SettingsGroup("Offline model") {
            SettingRow(
                "Quote finder", "Matches ideas to quotes on your phone",
                value = when (status) {
                    ModelStatus.Ready -> "${state.modelSizeMb} MB"
                    is ModelStatus.Downloading -> "${(status.progress.fraction * 100).toInt()}%"
                    is ModelStatus.NotDownloaded -> "Not downloaded"
                    is ModelStatus.Failed -> "Failed"
                },
            )
            when (status) {
                ModelStatus.Ready -> Unit
                is ModelStatus.Downloading -> ActionRow("Cancel download", onClick = actions.onCancelDownload)
                is ModelStatus.NotDownloaded -> ActionRow("Download model", onClick = actions.onDownloadModel)
                is ModelStatus.Failed -> {
                    StatusLine(status.message, Bad)
                    ActionRow("Try again", onClick = actions.onDownloadModel)
                }
            }
        }

        if (state.shareData != null) {
            SettingsGroup("Privacy") {
                SettingRow(
                    "Help improve Playmark",
                    value = if (state.shareData) "On" else "Off",
                    onClick = actions.onToggleShare,
                )
                if (state.shareData) {
                    SettingRow(
                        "Wi-Fi only",
                        value = if (state.shareWifiOnly) "On" else "Off",
                        onClick = actions.onToggleShareWifiOnly,
                    )
                }
            }
        }

        SettingsGroup("More") {
            if (state.showFeedback) SettingRow("Send feedback", opens = true, onClick = actions.onFeedback)
            SettingRow(
                "Advanced", if (state.showBenchmark) "Prompts and developer tools" else "Prompts",
                opens = true, onClick = actions.onAdvanced,
            )
        }
        SettingsGroup("About") {
            SettingRow("How it works", opens = true, onClick = actions.onTutorial)
            SettingRow("Licenses", opens = true, onClick = actions.onLicenses)
            SettingRow("Version", value = state.version)
        }
    }

    confirm?.let { what ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            containerColor = Surface,
            title = { Text(what.title, style = SubheadingStyle, color = TextPrimary) },
            text = { Text(what.message, style = BodyStyle, color = TextSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    actions.onDisconnectGemini()
                }) { Text(what.action, style = ButtonStyle, color = Bad) }
            },
            dismissButton = {
                TextButton(onClick = { confirm = null }) { Text("Cancel", style = ButtonStyle, color = TextSecondary) }
            },
        )
    }
}

@Composable
fun AdvancedScreen(state: SettingsState, actions: SettingsActions) {
    var choosing by remember { mutableStateOf(false) }
    SettingsPage("Advanced", actions.onBack) {
        SettingsGroup("Model") {
            SettingRow(
                "First model", "The others follow if it cannot answer",
                value = MODEL_NAMES[state.firstModel].orEmpty().removePrefix("Gemini "),
                opens = true, onClick = { choosing = true },
            )
        }
        SettingsGroup("Prompts") {
            SettingRow("Chapters", value = if (state.chaptersPromptEdited) "Edited" else "Original",
                opens = true, onClick = actions.onChaptersPrompt)
            SettingRow("Ideas", value = if (state.ideasPromptEdited) "Edited" else "Original",
                opens = true, onClick = actions.onIdeasPrompt)
        }
        if (state.showBenchmark) {
            SettingsGroup("Development") {
                SettingRow("Embedding benchmark", "Debug builds only", opens = true, onClick = actions.onBenchmark)
            }
        }
    }

    if (choosing) {
        AlertDialog(
            onDismissRequest = { choosing = false },
            containerColor = Surface,
            title = { Text("First model", style = SubheadingStyle, color = TextPrimary) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    for ((id, name) in MODEL_NAMES) {
                        val choose = {
                            choosing = false
                            actions.onFirstModel(id)
                        }
                        Row(
                            Modifier.fillMaxWidth()
                                .selectable(id == state.firstModel, role = Role.RadioButton, onClick = choose)
                                .heightIn(min = Size.touchTarget),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(id == state.firstModel, onClick = null)
                            Spacer(Modifier.width(Space.md))
                            Text(name, style = BodyStyle, color = TextPrimary)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { choosing = false }) { Text("Cancel", style = ButtonStyle, color = TextSecondary) }
            },
        )
    }
}

// The work of others that the app is built with.
private val components = listOf(
    "llama.cpp" to "MIT License",
    "NewPipe Extractor" to "GNU GPL v3 or later",
    "EmbeddingGemma 2" to "Apache License 2.0",
    "AndroidX and Kotlin libraries" to "Apache License 2.0",
    "Space Grotesk font" to "SIL Open Font License",
    "IBM Plex Mono font" to "SIL Open Font License",
)

@Composable
fun LicensesScreen(onBack: () -> Unit) {
    SettingsPage("Licenses", onBack) {
        SettingsGroup("Open source") {
            for ((name, license) in components) SettingRow(name, license)
        }
    }
}

private enum class Confirm(val title: String, val message: String, val action: String) {
    DISCONNECT(
        "Disconnect Gemini?",
        "Your API key will be removed from this phone. You can add it again later.",
        "Disconnect",
    ),
}

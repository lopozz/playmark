package com.example.playmark.ui

import android.content.Intent
import android.database.sqlite.SQLiteException
import android.text.format.Formatter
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.playmark.ExampleStore
import com.example.playmark.ModelStatus
import com.example.playmark.Setup
import com.example.playmark.clearDatasetExports
import com.example.playmark.datasetShareIntent
import com.example.playmark.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    val forceGemini: Boolean = false,
)

class SettingsActions(
    val onBack: () -> Unit,
    val onGemini: () -> Unit,
    val onDisconnectGemini: () -> Unit,
    val onDownloadModel: () -> Unit,
    val onCancelDownload: () -> Unit,
    val onDeleteModel: () -> Unit,
    val onChaptersPrompt: () -> Unit,
    val onIdeasPrompt: () -> Unit,
    val onBenchmark: () -> Unit,
    val onToggleChapters: () -> Unit = {},
    val onAdvanced: () -> Unit = {},
    val onLicenses: () -> Unit = {},
)

/** A page of the settings: the way back, a big title and the groups. */
@Composable
private fun SettingsPage(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = Space.xl)) {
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
            SettingRow(
                "Chapters",
                if (state.forceGemini) "Always written by Gemini" else "Taken from YouTube when it has them",
                value = if (state.forceGemini) "Gemini" else "YouTube",
                onClick = actions.onToggleChapters,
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
                ModelStatus.Ready -> ActionRow("Delete model", color = Bad) { confirm = Confirm.DELETE_MODEL }
                is ModelStatus.Downloading -> ActionRow("Cancel download", onClick = actions.onCancelDownload)
                is ModelStatus.NotDownloaded -> ActionRow("Download model", onClick = actions.onDownloadModel)
                is ModelStatus.Failed -> {
                    StatusLine(status.message, Bad)
                    ActionRow("Try again", onClick = actions.onDownloadModel)
                }
            }
        }

        SettingsGroup("More") {
            SettingRow(
                "Advanced", if (state.showBenchmark) "Prompts and developer tools" else "Prompts",
                opens = true, onClick = actions.onAdvanced,
            )
        }
        SettingsGroup("About") {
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
                    if (what == Confirm.DISCONNECT) actions.onDisconnectGemini() else actions.onDeleteModel()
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
    SettingsPage("Advanced", actions.onBack) {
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
            DatasetSettings()
        }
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
    DELETE_MODEL(
        "Delete the local model?",
        "It frees the space, but Playmark needs to download it again to create ideas.",
        "Delete",
    ),
}

@Composable
private fun DatasetSettings() {
    val context = LocalContext.current
    val prefs = remember { Setup(context).prefs }
    val store = remember { ExampleStore(context.noBackupFilesDir) }
    var enabled by remember { mutableStateOf(prefs.getBoolean("collectExamples", false)) }
    var busy by remember { mutableStateOf(false) }
    var stats by remember { mutableStateOf<ExampleStore.Stats?>(null) }
    var confirm by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf("") }

    suspend fun refresh(delete: Boolean = false) {
        try {
            stats = withContext(Dispatchers.IO) {
                if (delete) {
                    store.delete()
                    clearDatasetExports(context.cacheDir, all = true)
                }
                store.stats()
            }
            error = ""
        } catch (_: SQLiteException) {
            error = if (delete) "Could not delete the dataset." else "Could not read the dataset."
        }
    }
    LaunchedEffect(Unit) { refresh() }

    SettingsGroup("Dataset") {
        SettingRow("Collect examples", "Keeps model requests and replies", value = if (enabled) "On" else "Off") {
            enabled = !enabled
            prefs.edit().putBoolean("collectExamples", enabled).apply()
        }
        stats?.let {
            SettingRow("Videos", value = it.videos.toString())
            SettingRow("Ideas", value = it.ideas.toString())
            SettingRow("Chapters", value = it.chapters.toString())
            SettingRow("Storage", value = Formatter.formatFileSize(context, it.bytes))
            if (it.videos > 0) ActionRow("Share dataset", enabled = !busy) {
            busy = true
            error = ""
            scope.launch {
                try {
                    val zip = withContext(Dispatchers.IO) { store.export(context.cacheDir) }
                    context.startActivity(Intent.createChooser(datasetShareIntent(context, zip), "Share dataset"))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    error = "Could not share the dataset. Please try again."
                } finally {
                    busy = false
                }
            }
        }
        }
        if ((stats?.videos ?: 0L) > 0 || error.isNotEmpty()) {
            ActionRow("Delete dataset", color = Bad, enabled = !busy) { confirm = true }
        }
    }
    if (error.isNotEmpty()) StatusLine(error, Bad)
    if (confirm) ConfirmDeleteDialog(
        title = "Delete dataset?",
        message = "All collected examples will be removed. Your saved ideas will stay in the library.",
        onConfirm = {
            confirm = false
            busy = true
            scope.launch {
                try { refresh(delete = true) } finally { busy = false }
            }
        },
        onDismiss = { confirm = false },
    )
}

package com.example.playmark.ui

import android.content.Intent
import android.database.sqlite.SQLiteException
import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
)

/** A line of a settings list: the name on the left, its state on the right. */
@Composable
private fun SettingRow(label: String, value: String, onClick: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().let { if (onClick != null) it.clickable(onClick = onClick) else it }) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = Space.screen, vertical = Space.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = BodyStyle, color = TextPrimary, modifier = Modifier.weight(1f))
            Text(value, style = MetadataStyle, color = TextMuted)
            if (onClick != null) Text("  ›", style = BodyStyle, color = TextMuted)
        }
        Divider()
    }
}

@Composable
fun SettingsScreen(state: SettingsState, actions: SettingsActions) {
    var confirm by remember { mutableStateOf<Confirm?>(null) }
    Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = Space.xl)) {
        BackBar("Back", actions.onBack)
        Divider()
        Text("Settings", style = ScreenHeadingStyle, color = TextPrimary,
            modifier = Modifier.padding(horizontal = Space.screen, vertical = Space.lg))

        SectionLabel("Gemini")
        Divider()
        SettingRow(
            "API key", if (state.geminiConnected) "Connected" else "Not connected",
            onClick = actions.onGemini,
        )
        if (state.geminiConnected) ActionButton("Disconnect Gemini", color = Bad) { confirm = Confirm.DISCONNECT }

        Spacer(Modifier.height(Space.lg))
        SectionLabel("Local model")
        Divider()
        val status = state.modelStatus
        SettingRow("Embedding model", when (status) {
            ModelStatus.Ready -> "Ready · ${state.modelSizeMb} MB"
            is ModelStatus.Downloading -> "Downloading · ${(status.progress.fraction * 100).toInt()}%"
            is ModelStatus.NotDownloaded -> "Not downloaded"
            is ModelStatus.Failed -> "Failed"
        })
        when (status) {
            ModelStatus.Ready -> ActionButton("Delete model", color = TextSecondary) { confirm = Confirm.DELETE_MODEL }
            is ModelStatus.Downloading -> ActionButton("Cancel download", onClick = actions.onCancelDownload)
            is ModelStatus.NotDownloaded -> ActionButton("Download model", color = Accent, onClick = actions.onDownloadModel)
            is ModelStatus.Failed -> {
                StatusLine(status.message, Bad)
                ActionButton("Try again", color = Accent, onClick = actions.onDownloadModel)
            }
        }

        Spacer(Modifier.height(Space.lg))
        SectionLabel("Chapters")
        Divider()
        SettingRow("Chapter source", if (state.forceGemini) "Gemini only" else "YouTube first", actions.onToggleChapters)
        Spacer(Modifier.height(Space.lg))
        SectionLabel("Prompts")
        Divider()
        SettingRow("Chapters prompt", if (state.chaptersPromptEdited) "Edited" else "Original", actions.onChaptersPrompt)
        SettingRow("Ideas prompt", if (state.ideasPromptEdited) "Edited" else "Original", actions.onIdeasPrompt)

        if (state.showBenchmark) {
            Spacer(Modifier.height(Space.lg))
            SectionLabel("Development")
            Divider()
            SettingRow("Embedding benchmark", "debug only", actions.onBenchmark)
            DatasetSettings()
        }

        Spacer(Modifier.height(Space.lg))
        SectionLabel("About")
        Divider()
        SettingRow("Playmark", state.version)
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

    SettingRow("Collect examples", if (enabled) "On" else "Off") {
        enabled = !enabled
        prefs.edit().putBoolean("collectExamples", enabled).apply()
    }
    stats?.let {
        SettingRow("Videos", it.videos.toString())
        SettingRow("Ideas", it.ideas.toString())
        SettingRow("Chapters", it.chapters.toString())
        SettingRow("Dataset storage", Formatter.formatFileSize(context, it.bytes))
        ActionButton("Share dataset", enabled = !busy && it.videos > 0, color = Accent) {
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
    if (error.isNotEmpty()) StatusLine(error, Bad)
    if ((stats?.videos ?: 0L) > 0 || error.isNotEmpty()) {
        ActionButton("Delete dataset", enabled = !busy, color = Bad) { confirm = true }
    }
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

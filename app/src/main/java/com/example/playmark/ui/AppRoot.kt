package com.example.playmark.ui

import android.content.pm.ApplicationInfo
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.playmark.*
import com.example.playmark.ui.theme.Background

private enum class Page { MAIN, SETTINGS, KEY, ADVANCED, LICENSES, TUTORIAL, FEEDBACK, BENCHMARK, CHAPTERS_PROMPT, IDEAS_PROMPT }

@Composable
fun AppRoot(sharedText: String? = null, onSharedTextTaken: () -> Unit = {}) {
    val app = LocalContext.current.applicationContext as PlaymarkApp
    val downloads = app.downloads
    val setup = remember { Setup(app) }
    val prefs = setup.prefs
    val sharing = remember { DataSharing(app) }
    val feedback = remember { Feedback(app) }
    val metrics = remember { Metrics(app) }
    var firstModel by remember {
        mutableStateOf(llmSettingsStartingWith(prefs.getString(PREF_FIRST_MODEL, null)).models.first())
    }
    var shareData by remember { mutableStateOf(sharing.enabled) }
    var shareWifiOnly by remember { mutableStateOf(sharing.wifiOnly) }
    // One switch for both: the training data and the usage statistics.
    val toggleShare = {
        val value = !shareData
        sharing.setEnabled(value)
        metrics.setEnabled(value)
        shareData = sharing.enabled
    }
    var loaded by remember { mutableStateOf(false) }
    var key by remember { mutableStateOf<String?>(null) }
    var welcome by remember { mutableStateOf(!prefs.getBoolean("started", false)) }
    var page by rememberSaveable { mutableStateOf(Page.MAIN) }
    val model = EmbeddingModels.default
    val status = downloads.statusOf(model)
    // Once the model has arrived, the app never waits for it on a page again: a run waits if needed.
    var modelArrived by remember { mutableStateOf(prefs.getBoolean("modelArrived", false)) }
    LaunchedEffect(status) {
        if (status == ModelStatus.Ready && !modelArrived) {
            prefs.edit().putBoolean("modelArrived", true).apply()
            modelArrived = true
        }
    }
    val prompts = remember { PromptStore(app) }
    // Goes up each time a prompt is saved or restored, so that the screens read it again.
    var promptsVersion by remember { mutableIntStateOf(0) }
    // The benchmark is a tool for development: it exists only in debug builds.
    val isDebugBuild = (app.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    LaunchedEffect(Unit) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            clearLegacyAnswers(java.io.File(app.filesDir, "llm-answers"))
        }
        key = setup.readKey()
        loaded = true
    }
    // A shared link is for the home page. During the first setup it waits until that is done.
    LaunchedEffect(sharedText) {
        if (sharedText != null) page = Page.MAIN
    }
    fun autoDownload(allowed: Boolean) = prefs.edit().putBoolean("noAutoDownload", !allowed).apply()
    // The model downloads by itself, on any network, but not after the user stopped or deleted it.
    LaunchedEffect(Unit) {
        if (!prefs.getBoolean("noAutoDownload", false)) downloads.start(model)
    }
    BackHandler(page != Page.MAIN) {
        page = when (page) {
            Page.SETTINGS -> Page.MAIN
            Page.BENCHMARK, Page.CHAPTERS_PROMPT, Page.IDEAS_PROMPT -> Page.ADVANCED
            else -> Page.SETTINGS
        }
    }

    Surface(color = Background, modifier = Modifier.fillMaxSize()) {
        val settings = { page = Page.SETTINGS }
        val connect: (String) -> Unit = {
            key = it
            page = Page.MAIN
        }
        when {
            !loaded -> Unit
            page == Page.BENCHMARK && isDebugBuild -> BenchmarkScreen(downloads)
            page == Page.SETTINGS || page == Page.ADVANCED -> {
                val state = SettingsState(
                    geminiConnected = key != null,
                    modelStatus = status,
                    modelSizeMb = model.sizeBytes / 1_000_000,
                    version = app.packageManager.getPackageInfo(app.packageName, 0).versionName.orEmpty(),
                    chaptersPromptEdited = promptsVersion >= 0 && prompts.isCustom(PromptKind.CHAPTERS),
                    ideasPromptEdited = promptsVersion >= 0 && prompts.isCustom(PromptKind.IDEAS),
                    showBenchmark = isDebugBuild,
                    shareData = if (sharing.available) shareData else null,
                    shareWifiOnly = shareWifiOnly,
                    showFeedback = feedback.available,
                    firstModel = firstModel,
                )
                val actions = SettingsActions(
                    onBack = { page = if (page == Page.ADVANCED) Page.SETTINGS else Page.MAIN },
                    onAdvanced = { page = Page.ADVANCED },
                    onLicenses = { page = Page.LICENSES },
                    onTutorial = { page = Page.TUTORIAL },
                    onFeedback = { page = Page.FEEDBACK },
                    onFirstModel = {
                        prefs.edit().putString(PREF_FIRST_MODEL, it).apply()
                        firstModel = it
                    },
                    onToggleShare = toggleShare,
                    onToggleShareWifiOnly = {
                        sharing.setWifiOnly(!shareWifiOnly)
                        shareWifiOnly = sharing.wifiOnly
                        metrics.send(now = true)
                    },
                    onGemini = { page = Page.KEY },
                    onDisconnectGemini = {
                        prefs.edit().remove("key").apply()
                        key = null
                        page = Page.MAIN
                    },
                    onDownloadModel = { autoDownload(true); downloads.start(model) },
                    onCancelDownload = { autoDownload(false); downloads.cancel(model) },
                    onChaptersPrompt = { page = Page.CHAPTERS_PROMPT },
                    onIdeasPrompt = { page = Page.IDEAS_PROMPT },
                    onBenchmark = { page = Page.BENCHMARK },
                )
                if (page == Page.SETTINGS) SettingsScreen(state, actions) else AdvancedScreen(state, actions)
            }
            page == Page.LICENSES -> LicensesScreen { page = Page.SETTINGS }
            page == Page.CHAPTERS_PROMPT || page == Page.IDEAS_PROMPT -> {
                val kind = if (page == Page.CHAPTERS_PROMPT) PromptKind.CHAPTERS else PromptKind.IDEAS
                val text = remember(kind, promptsVersion) { prompts.text(kind) }
                PromptEditorScreen(
                    PromptEditorState(
                        title = if (kind == PromptKind.CHAPTERS) "Chapters prompt" else "Ideas prompt",
                        purpose = if (kind == PromptKind.CHAPTERS) "Asks Gemini to split the whole video into chapters."
                        else "Asks Gemini for the ideas of one chapter. It is sent once for each chapter.",
                        initialText = text,
                        edited = prompts.isCustom(kind),
                        required = kind.required,
                        answerKey = kind.answerKey,
                    ),
                    PromptEditorActions(
                        onBack = { page = Page.ADVANCED },
                        onSave = {
                            prompts.save(kind, it)
                            promptsVersion++
                            page = Page.ADVANCED
                        },
                        onReset = {
                            prompts.reset(kind)
                            promptsVersion++
                            page = Page.ADVANCED
                        },
                    ),
                )
            }
            page == Page.KEY -> SetupPage("Connect Gemini") { GeminiForm(setup::connect, connect) }
            page == Page.FEEDBACK -> FeedbackScreen({ page = Page.SETTINGS }, feedback::add)
            page == Page.TUTORIAL -> TutorialScreen("Done") { page = Page.SETTINGS }
            welcome -> TutorialScreen(
                "Get started",
                share = if (sharing.available) shareData else null,
                onToggleShare = toggleShare,
            ) {
                metrics.setupStarted()
                prefs.edit().putBoolean("started", true).apply()
                welcome = false
            }
            key == null -> Onboarding(verifyKey = setup::connect, connect = connect, settings = settings)
            !modelArrived && status != ModelStatus.Ready -> SettingUp(
                status, onDownload = { autoDownload(true); downloads.start(model) }, settings = settings,
            )
            else -> {
                LaunchedEffect(Unit) { metrics.setupFinished() }
                NotesScreen(downloads, setup, key!!, settings, sharedText, onSharedTextTaken)
            }
        }
    }
}

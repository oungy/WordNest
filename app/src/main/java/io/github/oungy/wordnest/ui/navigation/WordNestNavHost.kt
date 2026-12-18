package io.github.oungy.wordnest.ui.navigation

import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.oungy.wordnest.R
import io.github.oungy.wordnest.data.local.settings.AppearancePreferences
import io.github.oungy.wordnest.data.local.study.StudyMode
import io.github.oungy.wordnest.domain.chat.ContextSelection
import io.github.oungy.wordnest.domain.chat.wordContext
import io.github.oungy.wordnest.ui.chat.ChatScreen
import io.github.oungy.wordnest.ui.chat.ServiceScreen
import io.github.oungy.wordnest.ui.components.*
import io.github.oungy.wordnest.ui.learning.*
import io.github.oungy.wordnest.ui.reading.ReadingScreen
import io.github.oungy.wordnest.ui.reading.PassageEditor
import io.github.oungy.wordnest.ui.library.DefinitionSheet
import io.github.oungy.wordnest.ui.library.StudyBookPicker
import io.github.oungy.wordnest.domain.reading.ReceivedText
import io.github.oungy.wordnest.ui.settings.*
import io.github.oungy.wordnest.ui.theme.*
import java.util.function.Consumer

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WordNestNavHost(
    study: StudyViewModel, saveFailed: Boolean, update: (AppearancePreferences) -> Unit,
) {
    val state by study.state.collectAsStateWithLifecycle()
    val received by study.received.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    val dashboard = state.dashboard
    val tutor by study.tutor.state.collectAsStateWithLifecycle()
    val session = state.session
    val revision by study.catalogRevision.collectAsStateWithLifecycle()
    val restored by study.restoredRevision.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Destination.Today) }
    var settings by rememberSaveable { mutableStateOf<SettingsPage?>(null) }
    var settingsRoot by rememberSaveable { mutableStateOf(false) }
    var asking by rememberSaveable { mutableStateOf(false) }
    var practice by rememberSaveable { mutableStateOf(false) }
    var panel by rememberSaveable { mutableStateOf<TodayAction?>(null) }
    val holder = rememberSaveableStateHolder()
    var lastRestore by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(restored) {
        if (restored > 0 && restored != lastRestore) {
            // The confirmed restore replaced the entire study catalogue. Discard references
            // to notebooks, generated articles and selections from the previous database.
            holder.removeState(Destination.Library.name)
            holder.removeState(Destination.Reading.name)
            holder.removeState("practice")
            holder.removeState("exercise")
        }
        lastRestore = restored
    }
    var returnFocus by remember { mutableStateOf<TodayAction?>(null) }
    val focus = remember { TodayAction.entries.associateWith { FocusRequester() } }
    val tabFocus = remember { Destination.entries.associateWith { FocusRequester() } }
    val glass = windowBlurAvailable() && !LocalOptions.current.reduceTransparency
    var sheetOpen by remember { mutableStateOf(false) }
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val showNav = session == null && !asking && settings == null && !practice
    val currentPage = settings

    fun open(page: SettingsPage) {
        if (settings == null) settingsRoot = page == SettingsPage.Main
        settings = page
    }
    fun closeSettings() {
        if (settings == SettingsPage.Data) {
            if (study.transfers.state.value.busy) return
            study.transfers.dismiss()
        }
        if (settings == SettingsPage.Service) study.tutor.clearError()
        if (settingsRoot && settings != SettingsPage.Main) {
            settings = SettingsPage.Main
        } else {
            if (tab == Destination.Today && settings == SettingsPage.Main) returnFocus = TodayAction.Appearance
            settings = null
            settingsRoot = false
        }
    }
    fun ask(context: ContextSelection) {
        if (!study.tutor.state.value.busy) {
            holder.removeState("question")
            study.tutor.newConversation(context)
            asking = true
        }
    }
    fun dismissPanel() {
        if (tab == Destination.Today && settings == null) returnFocus = panel
        panel = null
    }
    fun endPractice() {
        holder.removeState("practice")
        practice = false
        returnFocus = TodayAction.Practice
    }
    fun endSession() {
        holder.removeState("exercise")
        returnFocus = if (session?.mode == StudyMode.Review) TodayAction.Review else TodayAction.Learn
        study.leaveSession()
    }
    BackHandler(enabled = panel == null && (tab != Destination.Today || !showNav)) {
        when {
            settings != null -> closeSettings()
            asking -> asking = false
            practice -> endPractice()
            session != null -> endSession()
            else -> tab = Destination.Today
        }
    }
    LaunchedEffect(returnFocus, state.busy, windowFocused, showNav, panel, tab) {
        val target = returnFocus ?: return@LaunchedEffect
        if (windowFocused && !state.busy && showNav && panel == null && tab == Destination.Today && dashboard != null) {
            val exists = when (target) {
                TodayAction.Review -> dashboard.dueCount > 0
                TodayAction.Practice -> dashboard.activity.any { it.day == dashboard.day.toEpochDay() }
                else -> true
            }
            focus.getValue(if (exists) target else TodayAction.Books).requestFocus()
            returnFocus = null
        }
    }

    CompositionLocalProvider(LocalGlass provides glass, LocalSheetVisibility provides { sheetOpen = it },
        LocalBookPickerOpen provides (panel == TodayAction.Books)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            val incoming = received
            if (incoming != null && incoming !is ReceivedText.Word) {
                Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
                    val width = Modifier.widthIn(max = 608.dp).fillMaxWidth()
                    if (incoming is ReceivedText.Passage) {
                        LaunchedEffect(tutor.reading) {
                            if (tutor.reading != null) {
                                tab = Destination.Reading
                                study.receive(null)
                            }
                        }
                        PassageEditor(width, study.tutor, incoming.value) { activity?.finish() }
                    } else Column(width.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        PageTitle(stringResource(R.string.reading), back = { activity?.finish() })
                        Notice(stringResource(when (incoming) {
                            ReceivedText.TooLong -> R.string.reading_paste_long
                            ReceivedText.Sensitive -> R.string.ai_sensitive
                            else -> R.string.receive_hint
                        }), true)
                    }
                }
                return@Surface
            }
            if (incoming is ReceivedText.Word) {
                DefinitionSheet(study, incoming.value, dismiss = { activity?.finish() }, ask = {
                    study.receive(null)
                    ask(it)
                })
            }
            val chatVisible = currentPage == null && (asking || (showNav && tab == Destination.Tutor))
            // Chat combines the IME and its measured footer in one place. Consuming the IME
            // here as well would make the tabs move with the keyboard.
            val safeArea = if (chatVisible) WindowInsets.systemBars.union(WindowInsets.displayCutout)
                else WindowInsets.safeDrawing
            val navigation: @Composable (Boolean) -> Unit = { enabled ->
                StudyNavigation(tab, tabFocus, enabled) { next ->
                    if (next != tab) {
                        tab = next
                        returnFocus = null
                    }
                }
            }
            Column(
                Modifier.fillMaxSize().windowInsetsPadding(safeArea)
                    .then(if (sheetOpen && glass) Modifier.blur(10.dp) else Modifier),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    val width = Modifier.widthIn(max = 608.dp).fillMaxWidth()
                    val padding = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)
                    val route = when {
                        currentPage != null -> "settings-" + currentPage.name
                        asking -> "question"
                        practice -> "practice"
                        session != null -> "exercise"
                        else -> tab.name
                    }
                    holder.SaveableStateProvider(route) {
                        val page = width.verticalScroll(rememberScrollState()).then(padding)
                        when {
                            currentPage != null -> when (currentPage) {
                                SettingsPage.Main -> SettingsScreen(page, ::closeSettings, ::open, saveFailed, update)
                                SettingsPage.Display -> AppearanceScreen(page, ::closeSettings, saveFailed, update)
                                SettingsPage.Credits -> CreditsScreen(page, ::closeSettings)
                                SettingsPage.Service -> ServiceScreen(page, study.tutor, ::closeSettings, saveFailed, update)
                                SettingsPage.Data -> {
                                    val ai by study.tutor.state.collectAsStateWithLifecycle()
                                    DataScreen(page, study.transfers, !ai.busy && !ai.loadingReading && !state.busy, ::closeSettings) {
                                        panel = TodayAction.Books
                                    }
                                }
                            }
                            asking -> ChatScreen(width, study, { open(SettingsPage.Service) }, { asking = false })
                            practice -> PracticeScreen(page, study, ::endPractice)
                            session != null && dashboard != null -> {
                                val reviewing = session.mode == StudyMode.Review
                                val word = when {
                                    session.offerBreak -> null
                                    reviewing -> dashboard.nextDueWord
                                    else -> dashboard.nextNewWord
                                }
                                val speech = if (word == null) null else rememberOfflinePronunciation()
                                key(session.mode, session.day, word?.id) {
                                    ExerciseScreen(
                                        modifier = width.fillMaxHeight(),
                                        session = session, word = word, dashboard = dashboard,
                                        busy = state.busy, error = state.error, speech = speech, study = study,
                                        onBack = ::endSession, onAsk = { ask(wordContext(listOf(it))) },
                                        onChooseBooks = {
                                            endSession()
                                            panel = TodayAction.Learn
                                        },
                                    )
                                }
                            }
                            tab == Destination.Library -> {
                                LibraryDestination(width, study, revision, glass, { tab = Destination.Today },
                                    { open(SettingsPage.Data) }, { open(SettingsPage.Main) },
                                    ::ask, { panel = TodayAction.Books })
                            }
                            tab == Destination.Reading -> ReadingScreen(width, study,
                                { open(SettingsPage.Service) }, ::ask, update)
                            tab == Destination.Tutor -> ChatScreen(width, study, { open(SettingsPage.Service) }, null, navigation)
                            else -> TodayScreen(page, state, focus, { action ->
                                when (action) {
                                    TodayAction.Learn -> {
                                        if (dashboard?.canLearn == true) {
                                            study.start(StudyMode.New)
                                        } else panel = TodayAction.Learn
                                    }
                                    TodayAction.Review -> study.start(StudyMode.Review)
                                    TodayAction.Practice -> practice = true
                                    TodayAction.Reading -> if (dashboard != null && tutor.canRead) {
                                        val story = io.github.oungy.wordnest.domain.reading.recommendReading(
                                            dashboard.day, dashboard.todayIds,
                                        )
                                        study.tutor.read(story.article.id)
                                        tab = Destination.Reading
                                    }
                                    TodayAction.Appearance -> open(SettingsPage.Main)
                                    else -> panel = action
                                }
                            }, study::refresh, tutor.canRead)
                        }
                    }
                    if (showNav && state.busy && dashboard != null &&
                        (tab == Destination.Today || tab == Destination.Library)) {
                        var showProgress by remember { mutableStateOf(false) }
                        LaunchedEffect(Unit) {
                            kotlinx.coroutines.delay(220)
                            showProgress = true
                        }
                        if (showProgress) LinearProgressIndicator(width.align(Alignment.TopCenter))
                    }
                }
                if (showNav && !chatVisible && !WindowInsets.isImeVisible) navigation(true)
            }
            if (dashboard != null) {
                when (panel) {
                    TodayAction.Books, TodayAction.Learn -> StudyBookPicker(
                        dashboard = dashboard, canConfirm = !state.busy,
                        onDismiss = ::dismissPanel, onConfirm = { ids ->
                            if (!study.state.value.busy) { study.selectPacks(ids); dismissPanel() }
                        },
                    )
                    TodayAction.Goal -> DailyLimitSheet(
                        limit = dashboard.dailyLimit, canConfirm = !state.busy,
                        onDismiss = ::dismissPanel, onConfirm = { limit ->
                            if (!study.state.value.busy) { study.setDailyLimit(limit); dismissPanel() }
                        },
                    )
                    else -> Unit
                }
            }
        }
    }
}

@Composable
private fun windowBlurAvailable(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
    val context = LocalContext.current
    val windowManager = remember(context) { context.getSystemService(WindowManager::class.java) }
    var enabled by remember(windowManager) { mutableStateOf(false) }
    DisposableEffect(windowManager) {
        val listener = Consumer<Boolean> { enabled = it }
        windowManager?.addCrossWindowBlurEnabledListener(listener)
        onDispose { windowManager?.removeCrossWindowBlurEnabledListener(listener) }
    }
    return enabled
}

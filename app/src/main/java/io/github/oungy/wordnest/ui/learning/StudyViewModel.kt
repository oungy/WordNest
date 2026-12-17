package io.github.oungy.wordnest.ui.learning

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import io.github.oungy.wordnest.data.local.study.LibraryRepository
import io.github.oungy.wordnest.data.local.study.LibrarySnapshot
import io.github.oungy.wordnest.data.local.study.StudyDashboard
import io.github.oungy.wordnest.data.local.study.StudyWord
import io.github.oungy.wordnest.data.wordpacks.OfflineDictionary
import io.github.oungy.wordnest.data.local.study.StudyDatabase
import io.github.oungy.wordnest.data.local.study.StudyMode
import io.github.oungy.wordnest.data.local.study.StudyRepository
import io.github.oungy.wordnest.domain.Rating
import io.github.oungy.wordnest.domain.reading.ReceivedText
import io.github.oungy.wordnest.data.security.ApiKeyStore
import io.github.oungy.wordnest.data.remote.deepseek.DeepSeekClient
import io.github.oungy.wordnest.data.remote.deepseek.TutorService
import io.github.oungy.wordnest.ui.chat.TutorController
import io.github.oungy.wordnest.ui.settings.DataController
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class ExerciseSession(
    val mode: StudyMode,
    val day: LocalDate,
    val reviewTotal: Int = 0,
    val reviewed: Int = 0,
    val offerBreak: Boolean = false,
)

internal data class StudyUiState(
    val dashboard: StudyDashboard? = null,
    val session: ExerciseSession? = null,
    val busy: Boolean = false,
    val error: StudyError? = null,
)

internal enum class StudyError { Load, Save, DayChanged }

internal class StudyViewModel(
    application: Application,
    val database: StudyDatabase,
    keys: ApiKeyStore = ApiKeyStore(application),
    service: TutorService = DeepSeekClient(),
) : AndroidViewModel(application) {
    constructor(application: Application) : this(application, StudyDatabase.open(application))

    private data class LibraryEdit(val id: String, val result: Deferred<LibrarySnapshot>)

    private val repository = StudyRepository(database, application.assets)
    private val library = LibraryRepository(database, application.assets)
    private var lastLibraryEdit: LibraryEdit? = null
    val dictionary = OfflineDictionary(application.assets, database.libraryDao())
    val tutor = TutorController(viewModelScope, database, keys, service)
    private val incoming = MutableStateFlow<ReceivedText?>(null)
    val received = incoming.asStateFlow()
    fun receive(text: ReceivedText?) { incoming.value = text }

    private val revision = MutableStateFlow(0)
    val catalogRevision = revision.asStateFlow()
    private val restoredCatalog = MutableStateFlow(0)
    val restoredRevision = restoredCatalog.asStateFlow()
    val transfers by lazy {
        DataController(application, viewModelScope, database) { restored ->
            if (restored) {
                tutor.resetStudyContext()
                restoredCatalog.update { it + 1 }
                leaveSession()
            }
            lastLibraryEdit = null
            revision.update { it + 1 }
            viewModelScope.launch {
                state.first { !it.busy }
                refresh()
            }
        }
    }

    suspend fun readLibrary(): LibrarySnapshot {
        lastLibraryEdit?.result?.join()
        return library.snapshot()
    }

    // The screen may be recreated between confirmation and commit.
    fun submitLibraryEdit(change: suspend LibraryRepository.() -> Unit): String {
        val id = UUID.randomUUID().toString()
        val result = viewModelScope.async {
            database.withTransaction {
                library.change()
                library.snapshot()
            }
        }
        lastLibraryEdit = LibraryEdit(id, result)
        return id
    }

    suspend fun awaitLibraryEdit(id: String): LibrarySnapshot? {
        val change = lastLibraryEdit?.takeIf { it.id == id } ?: return null
        val updated = change.result.await()
        if (lastLibraryEdit === change) lastLibraryEdit = null
        return updated
    }

    private val mutableState = MutableStateFlow(StudyUiState())
    val state = mutableState.asStateFlow()

    fun refresh() = runAction(StudyError.Load) {
        publish(repository.dashboard(LocalDate.now()))
        // A shared-text Activity may have saved a word while this screen was stopped.
        revision.update { it + 1 }
    }

    fun refreshIfDateChanged() {
        val day = state.value.dashboard?.day ?: return
        if (day != LocalDate.now()) refresh()
    }

    fun addToDictionary(id: String) = runAction(StudyError.Save) {
        repository.addToDictionary(id)
        revision.update { it + 1 }
        publish(repository.dashboard(LocalDate.now()))
    }

    fun selectPacks(ids: Set<String>) = runAction(StudyError.Save) {
        repository.selectPacks(ids)
        revision.update { it + 1 }
        publish(repository.dashboard(LocalDate.now()))
    }

    fun saveWord(word: StudyWord, saved: Boolean) = runAction(StudyError.Save) {
        library.setSaved(word, saved)
        revision.update { it + 1 }
    }

    fun saveWord(id: String, saved: Boolean) = runAction(StudyError.Save) {
        library.setSaved(id, saved)
    }

    fun setDailyLimit(limit: Int) = runAction(StudyError.Save) {
        repository.setDailyLimit(limit)
        publish(repository.dashboard(LocalDate.now()))
    }

    fun start(mode: StudyMode) = runAction(StudyError.Load) {
        val day = LocalDate.now()
        val previous = state.value.session
        if (previous != null && previous.day != day) {
            publish(repository.dashboard(day))
            return@runAction
        }
        val dashboard = when (mode) {
            StudyMode.New -> repository.ensurePlan(day)
            StudyMode.Review -> repository.dashboard(day)
        }
        if (day != dashboard.day) {
            mutableState.update { it.copy(session = null, dashboard = dashboard, error = StudyError.DayChanged) }
            return@runAction
        }
        val available = when (mode) {
            StudyMode.New -> dashboard.nextNewWord != null
            StudyMode.Review -> dashboard.nextDueWord != null
        }
        val reviewTotal = if (mode == StudyMode.Review) dashboard.dueCount else 0
        mutableState.update {
            // Back can close the break screen while a new card is being read.
            val next = if (available && it.session === previous) ExerciseSession(mode, day, reviewTotal) else null
            it.copy(dashboard = dashboard, session = next)
        }
    }

    fun rate(wordId: String, rating: Rating) = runAction(StudyError.Save) {
        val session = state.value.session ?: return@runAction
        if (session.offerBreak) return@runAction
        val day = LocalDate.now()
        if (day != session.day) {
            publish(repository.dashboard(day))
            return@runAction
        }
        val result = repository.rate(day, session.mode, wordId, rating)
        if (result.dashboard.day != session.day) {
            publish(result.dashboard)
            return@runAction
        }
        mutableState.update {
            val next = when {
                !result.accepted || it.session !== session -> it.session
                session.mode == StudyMode.Review -> session.copy(reviewed = session.reviewed + 1)
                result.offerBreak -> session.copy(offerBreak = true)
                else -> session
            }
            it.copy(dashboard = result.dashboard, session = next)
        }
    }

    fun leaveSession() {
        mutableState.update { it.copy(session = null, error = null) }
    }

    private fun publish(dashboard: StudyDashboard) {
        mutableState.update {
            if (it.session != null && it.session.day != dashboard.day) {
                it.copy(dashboard = dashboard, session = null, error = StudyError.DayChanged)
            } else {
                it.copy(dashboard = dashboard)
            }
        }
    }

    private fun runAction(error: StudyError, action: suspend () -> Unit) {
        if (state.value.busy) return
        mutableState.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Log.e("WordNestStudy", "Study operation failed", failure)
                mutableState.update { it.copy(error = error) }
            } finally {
                mutableState.update { it.copy(busy = false) }
            }
        }
    }

    override fun onCleared() {
        database.close()
    }
}

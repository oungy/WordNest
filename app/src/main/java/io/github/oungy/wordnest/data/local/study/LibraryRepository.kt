package io.github.oungy.wordnest.data.local.study

import android.content.res.AssetManager
import androidx.room.withTransaction
import io.github.oungy.wordnest.domain.Rating
import io.github.oungy.wordnest.domain.library.NotebookRules
import java.util.UUID

internal data class LibrarySnapshot(
    val words: List<LibraryWord>,
    val notebooks: List<Notebook>,
    val memberships: List<NotebookWord>,
)

internal class LibraryRepository(private val database: StudyDatabase, private val assets: AssetManager) {
    private val dao = database.libraryDao()

    suspend fun snapshot(): LibrarySnapshot = database.withTransaction {
        database.studyDao().ensureBundledCatalog(assets)
        LibrarySnapshot(
            words = dao.words(Rating.Forgot.name, Rating.Unsure.name, masteryDays = 14),
            notebooks = dao.notebooks(),
            memberships = dao.memberships(),
        )
    }

    suspend fun saveNotebook(id: String?, name: String, firstWord: String? = null) = database.withTransaction {
        require(id == null || firstWord == null)
        require(NotebookRules.isValidName(name))
        val display = NotebookRules.normalizeName(name)
        val key = NotebookRules.nameKey(display)
        if (id == null) {
            val notebook = Notebook(UUID.randomUUID().toString(), display, key)
            dao.create(notebook)
            if (firstWord != null) dao.addMemberships(listOf(NotebookWord(notebook.id, firstWord)))
            Unit
        } else {
            check(dao.rename(id, display, key) == 1)
        }
    }

    suspend fun deleteNotebook(id: String) = dao.deleteNotebook(id)

    suspend fun setWords(notebookId: String, ids: Set<String>) = database.withTransaction {
        dao.clearWords(notebookId)
        dao.addMemberships(ids.map { NotebookWord(notebookId, it) })
    }

    suspend fun setNotebooks(wordId: String, ids: Set<String>) = database.withTransaction {
        dao.clearNotebooks(wordId)
        dao.addMemberships(ids.map { NotebookWord(it, wordId) })
    }

    suspend fun setSaved(word: StudyWord, saved: Boolean) = database.withTransaction {
        if (saved && word.id.startsWith("atlas-") && database.studyDao().word(word.id) == null) {
            database.studyDao().insertWords(listOf(word))
        }
        setSaved(word.id, saved)
    }

    suspend fun setSaved(wordId: String, saved: Boolean) {
        if (saved) dao.saveWord(SavedWord(wordId)) else dao.unsaveWord(wordId)
    }
}

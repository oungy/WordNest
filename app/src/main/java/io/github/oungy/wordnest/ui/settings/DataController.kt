package io.github.oungy.wordnest.ui.settings

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import io.github.oungy.wordnest.data.backup.*
import io.github.oungy.wordnest.data.local.study.StudyDatabase
import io.github.oungy.wordnest.data.wordpacks.*
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class DataMessage {
    Imported, Exported, Restored, Empty, Invalid, Version, Oversize, CannotWrite, CannotRead, CannotRestore,
}

internal data class TransferState(
    val busy: Boolean = false,
    val book: PersonalBook? = null,
    val previous: Int? = null,
    val backup: BackupPreview? = null,
    val message: DataMessage? = null,
    val issue: PackException? = null,
)

internal class DataController(
    private val app: Application,
    private val scope: CoroutineScope,
    database: StudyDatabase,
    private val onChanged: (Boolean) -> Unit,
) {
    val hasBackupContent = database.studyDao().hasBackupContent()
    private val importer = WordPackImporter(database)
    private val repository = BackupRepository(database)
    private val stateFlow = MutableStateFlow(TransferState())
    val state = stateFlow.asStateFlow()
    private val restoreFile = File(app.cacheDir, "restore-preview.json")
    private val exportFile = File(app.cacheDir, "study-export.tmp")
    private val resolver = app.contentResolver

    init {
        restoreFile.delete()
        exportFile.delete()
    }

    fun dismiss() {
        if (state.value.busy) return
        stateFlow.value = TransferState()
        restoreFile.delete()
    }

    private fun transfer(failure: DataMessage, run: suspend () -> TransferState) {
        if (state.value.busy) return
        stateFlow.value = TransferState(busy = true)
        scope.launch {
            val result = try {
                withContext(Dispatchers.IO) { run() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: PackException) {
                TransferState(issue = e)
            } catch (_: EmptyBackup) {
                TransferState(message = DataMessage.Empty)
            } catch (_: IncompatibleBackup) {
                TransferState(message = DataMessage.Version)
            } catch (_: OversizeBackup) {
                TransferState(message = DataMessage.Oversize)
            } catch (_: SecurityException) {
                TransferState(message = DataMessage.CannotRead)
            } catch (_: Exception) {
                TransferState(message = failure)
            }
            if (result.backup == null) restoreFile.delete()
            stateFlow.value = result
            if (result.message == DataMessage.Imported || result.message == DataMessage.Restored) {
                onChanged(result.message == DataMessage.Restored)
            }
        }
    }

    fun inspectBook(uri: Uri) = transfer(DataMessage.CannotRead) {
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: "WordNest.tsv"
        val book = checkNotNull(resolver.openInputStream(uri)).use { parseBook(it, name) }
        TransferState(book = book, previous = importer.checkVersion(book))
    }

    fun importBook() {
        val approved = state.value.book ?: return
        transfer(DataMessage.CannotWrite) {
            importer.install(approved)
            TransferState(message = DataMessage.Imported)
        }
    }

    fun inspectBackup(uri: Uri) = transfer(DataMessage.Invalid) {
        val preview = checkNotNull(resolver.openInputStream(uri)).use { repository.preview(it, restoreFile) }
        TransferState(backup = preview)
    }

    fun restore() {
        val approved = state.value.backup ?: return
        transfer(DataMessage.CannotRestore) {
            repository.restore(restoreFile, approved)
            TransferState(message = DataMessage.Restored)
        }
    }

    fun export(uri: Uri) = transfer(DataMessage.CannotWrite) {
        repository.export(exportFile) { checkNotNull(resolver.openOutputStream(uri, "wt")) }
        TransferState(message = DataMessage.Exported)
    }
}

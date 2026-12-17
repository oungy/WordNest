package io.github.oungy.wordnest.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.oungy.wordnest.R
import io.github.oungy.wordnest.data.wordpacks.ImportProblem
import io.github.oungy.wordnest.ui.components.*
import io.github.oungy.wordnest.ui.theme.LocalGlass
import java.text.DateFormat
import java.time.LocalDate
import java.util.Date

@Composable
internal fun DataScreen(
    modifier: Modifier, controller: DataController, canRestore: Boolean,
    onBack: () -> Unit, onBooks: () -> Unit,
) {
    val state by controller.state.collectAsStateWithLifecycle()
    val hasBackupContent by controller.hasBackupContent.collectAsStateWithLifecycle(initialValue = false)
    val input = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(controller::inspectBook)
    }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(controller::inspectBackup)
    }
    val output = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(controller::export)
    }
    val importFocus = remember { FocusRequester() }
    val backupFocus = remember { FocusRequester() }
    RestoreSheetFocus(state.book != null, importFocus)
    RestoreSheetFocus(state.backup != null, backupFocus)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PageTitle(stringResource(R.string.screen_data), back = onBack)
        if (state.busy) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Caption(stringResource(R.string.data_working))
        }
        state.message?.let { message ->
            Notice(stringResource(when (message) {
                DataMessage.Imported -> R.string.import_success
                DataMessage.Restored -> R.string.backup_restored
                DataMessage.Exported -> R.string.backup_done
                DataMessage.Empty -> R.string.backup_no_content
                DataMessage.Invalid -> R.string.backup_bad
                DataMessage.Version -> R.string.backup_version
                DataMessage.Oversize -> R.string.backup_oversize
                DataMessage.CannotWrite -> R.string.data_write_error
                DataMessage.CannotRead -> R.string.data_read_error
                DataMessage.CannotRestore -> R.string.backup_failed
            }), message !in listOf(DataMessage.Imported, DataMessage.Exported, DataMessage.Restored))
            if (message == DataMessage.Imported) StudyButton(stringResource(R.string.open_books),
                onBooks, Modifier.fillMaxWidth().bookPickerTrigger(), icon = Glyph.Books)
        }
        state.issue?.let { error ->
            val message = stringResource(when (error.issue) {
                ImportProblem.Format -> R.string.import_invalid
                ImportProblem.Duplicate -> R.string.import_conflict
                ImportProblem.TooLarge -> R.string.import_size
                ImportProblem.Same -> R.string.import_same
                ImportProblem.Changed -> R.string.import_changed
                ImportProblem.Older -> R.string.import_older
                ImportProblem.Identity -> R.string.import_identity
            })
            Notice(if (error.line > 0) stringResource(R.string.import_error_line, error.line, message)
                else message, error.issue != ImportProblem.Same)
        }
        Tile {
            Text(stringResource(R.string.import_book), style = MaterialTheme.typography.titleLarge)
            Caption(stringResource(R.string.import_description))
            Text(stringResource(R.string.import_format), style = MaterialTheme.typography.titleSmall)
            Caption(stringResource(R.string.import_tip))
            StudyButton(stringResource(R.string.import_action), { input.launch(arrayOf("*/*")) },
                Modifier.fillMaxWidth().focusRequester(importFocus), enabled = !state.busy, icon = Glyph.Download)
        }
        Tile {
            Text(stringResource(R.string.backup_title), style = MaterialTheme.typography.titleLarge)
            Caption(stringResource(R.string.backup_warning))
            if (!hasBackupContent) Caption(stringResource(R.string.backup_empty))
            StudyButton(stringResource(R.string.backup_export), {
                output.launch("WordNest-" + LocalDate.now() + ".json")
            }, Modifier.fillMaxWidth(), enabled = !state.busy && hasBackupContent)
            StudyButton(stringResource(R.string.backup_import), { file.launch(arrayOf("*/*")) },
                Modifier.fillMaxWidth().focusRequester(backupFocus), enabled = !state.busy && canRestore, primary = false)
        }
    }
    state.book?.let { book ->
        WordNestSheet(stringResource(R.string.import_preview), LocalGlass.current, controller::dismiss) {
            Text(book.name, style = MaterialTheme.typography.titleLarge)
            Caption(stringResource(R.string.import_info, book.words.size, book.skipped, book.version))
            state.previous?.let { Notice(stringResource(R.string.import_revise, it)) }
            book.words.take(4).forEach { Text(it.spelling + "   " + it.chineseDefinition) }
            StudyButton(stringResource(R.string.import_book), controller::importBook, Modifier.fillMaxWidth())
        }
    }
    state.backup?.let { preview ->
        WordNestSheet(stringResource(R.string.backup_preview), LocalGlass.current, controller::dismiss) {
            Text(stringResource(R.string.backup_day, DateFormat.getDateTimeInstance(DateFormat.MEDIUM,
                DateFormat.SHORT, androidx.compose.ui.platform.LocalConfiguration.current.locales[0]).format(Date(preview.created))))
            Caption(stringResource(R.string.backup_books, preview.books, preview.words, preview.learned))
            Caption(stringResource(R.string.backup_counts, preview.notebooks, preview.saved, preview.notes, preview.articles))
            Notice(stringResource(R.string.backup_impact), true)
            StudyButton(stringResource(R.string.backup_replace), controller::restore,
                Modifier.fillMaxWidth(), enabled = canRestore, destructive = true)
        }
    }
}

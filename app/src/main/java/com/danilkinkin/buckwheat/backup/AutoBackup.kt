package com.danilkinkin.buckwheat.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.util.Log
import com.danilkinkin.buckwheat.di.SettingsRepository
import com.danilkinkin.buckwheat.util.dayNow
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate
import java.util.Date
import javax.inject.Inject
import javax.inject.Singleton

/** One file a day, so this is about a month. */
private const val FILES_TO_KEEP = 30

/** Only files with exactly this name are ever replaced or deleted. */
private val FILE_NAME = Regex("""mabele-auto-\d{4}-\d{2}-\d{2}\.json""")

/**
 * Keeps one backup a day in a folder you pick. The day's file is written again every time you leave
 * the app and something changed, so it has everything up to that moment.
 */
@Singleton
class AutoBackup @Inject constructor(
    @ApplicationContext private val context: Context,
    private val backupRepository: BackupRepository,
    private val settingsRepository: SettingsRepository,
) {
    // Outlives the screen, because it runs while the app is closing
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val oneAtATime = Mutex()
    private var last: Triple<Uri, LocalDate, Backup>? = null

    fun runInBackground() {
        scope.launch { run() }
    }

    /** Returns false when it failed. */
    suspend fun run(today: LocalDate = dayNow()): Boolean = oneAtATime.withLock {
        val folder = settingsRepository.getAutoBackup().first()?.folder ?: return true

        try {
            withContext(Dispatchers.IO) {
                val backup = backupRepository.current()

                // A fresh install must not replace a good backup with nothing
                if (backup.isEmpty) return@withContext
                if (last?.first == folder && last?.second == today && backup.hasSameDataAs(last?.third)) {
                    return@withContext
                }

                save(backup, folder, today)
                last = Triple(folder, today, backup)
                settingsRepository.autoBackupRan(savedAt = Date())
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("AutoBackup", "Automatic backup failed", e)
            last = null
            settingsRepository.autoBackupRan(savedAt = null)
            false
        }
    }

    private suspend fun save(backup: Backup, folder: Uri, today: LocalDate) {
        val resolver = context.contentResolver
        val name = "mabele-auto-$today.json"
        val files = filesIn(folder)
        val file = files[name]
            ?: DocumentsContract.createDocument(
                resolver,
                DocumentsContract.buildDocumentUriUsingTree(
                    folder, DocumentsContract.getTreeDocumentId(folder),
                ),
                "application/json",
                name,
            )
            ?: throw IOException()

        backupRepository.save(file, backup)

        // Too many files is no reason to say the backup failed
        runCatching {
            files.filterKeys { it < name }
                .toSortedMap(reverseOrder())
                .values
                .drop(FILES_TO_KEEP - 1)
                .forEach { DocumentsContract.deleteDocument(resolver, it) }
        }
    }

    /** The automatic backups in [folder], by name. */
    private fun filesIn(folder: Uri): Map<String, Uri> {
        val files = context.contentResolver.query(
            DocumentsContract.buildChildDocumentsUriUsingTree(
                folder, DocumentsContract.getTreeDocumentId(folder),
            ),
            arrayOf(Document.COLUMN_DISPLAY_NAME, Document.COLUMN_DOCUMENT_ID),
            null, null, null,
        ) ?: throw IOException()

        return files.use {
            buildMap {
                while (it.moveToNext()) {
                    val name = it.getString(0) ?: continue

                    if (FILE_NAME.matches(name)) {
                        put(name, DocumentsContract.buildDocumentUriUsingTree(folder, it.getString(1)))
                    }
                }
            }
        }
    }
}

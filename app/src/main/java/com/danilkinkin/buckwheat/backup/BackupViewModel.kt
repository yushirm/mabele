package com.danilkinkin.buckwheat.backup

import android.net.Uri
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class BackupProblem { FAILED, NOT_A_BACKUP, NEWER }

@HiltViewModel
class BackupViewModel @Inject constructor(
    private val backupRepository: BackupRepository,
) : ViewModel() {
    /** Read and checked, and waiting for a yes. */
    val toRestore = MutableLiveData<Backup?>(null)

    fun save(uri: Uri, onSaved: () -> Unit, onProblem: (BackupProblem) -> Unit) = run(onProblem) {
        backupRepository.save(uri)
        onSaved()
    }

    fun load(uri: Uri, onProblem: (BackupProblem) -> Unit) = run(onProblem) {
        toRestore.value = backupRepository.load(uri)
    }

    fun restore(
        backup: Backup,
        onRestored: (before: Backup) -> Unit,
        onProblem: (BackupProblem) -> Unit,
    ) = run(onProblem) {
        toRestore.value = null
        onRestored(backupRepository.restore(backup))
    }

    private fun run(onProblem: (BackupProblem) -> Unit, action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: NewerBackupException) {
                onProblem(BackupProblem.NEWER)
            } catch (e: NotABackupException) {
                onProblem(BackupProblem.NOT_A_BACKUP)
            } catch (e: Exception) {
                onProblem(BackupProblem.FAILED)
            }
        }
    }
}

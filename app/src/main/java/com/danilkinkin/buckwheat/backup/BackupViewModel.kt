package com.danilkinkin.buckwheat.backup

import android.net.Uri
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.danilkinkin.buckwheat.di.SettingsRepository

/** [isWrong] is for after the first try. */
data class LockedFile(val uri: Uri, val isWrong: Boolean)

enum class BackupProblem { FAILED, NOT_A_BACKUP, NEWER }

@HiltViewModel
class BackupViewModel @Inject constructor(
    private val backupRepository: BackupRepository,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {
    val isLocking = settingsRepository.isLockingBackups().asLiveData()

    fun setPassword(password: String?) {
        viewModelScope.launch { settingsRepository.setBackupPassword(password) }
    }

    /** One that's locked with a password this phone doesn't know. */
    val toUnlock = MutableLiveData<LockedFile?>(null)

    /** Read and checked, and waiting for a yes. */
    val toRestore = MutableLiveData<Backup?>(null)

    fun save(uri: Uri, onSaved: () -> Unit, onProblem: (BackupProblem) -> Unit) = run(onProblem) {
        backupRepository.save(uri)
        onSaved()
    }

    fun load(uri: Uri, password: String? = null, onProblem: (BackupProblem) -> Unit) = run(onProblem) {
        try {
            toRestore.value = backupRepository.load(uri, password)
            toUnlock.value = null
        } catch (e: LockedBackupException) {
            // The one of this phone not fitting isn't a mistake anyone made
            toUnlock.value = LockedFile(uri, isWrong = password != null)
        }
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

package com.danilkinkin.buckwheat.backup

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.edit
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.danilkinkin.buckwheat.budgetDataStore
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.di.DatabaseModule
import com.danilkinkin.buckwheat.di.FakeGetCurrentDateUseCase
import com.danilkinkin.buckwheat.di.SettingsRepository
import com.danilkinkin.buckwheat.di.SpendsRepository
import com.danilkinkin.buckwheat.settingsDataStore
import com.danilkinkin.buckwheat.util.toDate
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.math.BigDecimal
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class LockedBackupTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val clock = FakeGetCurrentDateUseCase()
    private val dao = Room.inMemoryDatabaseBuilder(context, DatabaseModule::class.java)
        .allowMainThreadQueries()
        .build()
        .transactionDao()
    private val repository = SpendsRepository(context, dao, clock)
    private val settings = SettingsRepository(context)
    private val backups = BackupRepository(context, dao)

    @Before
    fun setUp() {
        clock.value = LocalDate.of(2027, 1, 1).atTime(12, 0).toDate()
        runBlocking {
            context.budgetDataStore.edit { it.clear() }
            context.settingsDataStore.edit { it.clear() }
            repository.setBudget(BigDecimal(1000), LocalDate.of(2027, 1, 10).toDate())
            repository.addSpent(Transaction(TransactionType.SPENT, BigDecimal(45), clock.value, "Secret lunch"))
        }
    }

    private fun wrong(text: String, password: String?) =
        assertThrows(LockedBackupException::class.java) { unlockBackup(text, password) }.isWrong

    @Test
    fun onlyOpensWithThePassword() {
        val locked = lockBackup("""{"app":"mabele"}""", "correct horse")

        assertEquals("""{"app":"mabele"}""", unlockBackup(locked, "correct horse"))
        assertEquals(false, wrong(locked, null))
        assertEquals(true, wrong(locked, "Correct horse"))
        // The same twice would give something away
        assertNotEquals(locked, lockBackup("""{"app":"mabele"}""", "correct horse"))
    }

    @Test
    fun noticesAChangedFile() {
        val locked = JSONObject(lockBackup("""{"app":"mabele"}""", "correct horse"))
        val inside = locked.getJSONObject("locked")
        val data = inside.getString("data")
        inside.put("data", (if (data[0] == 'A') "B" else "A") + data.drop(1))
        assertEquals(true, wrong(locked.toString(), "correct horse"))

        // And one that would keep the phone busy for hours
        inside.put("data", data).put("rounds", Int.MAX_VALUE)
        assertThrows(NotABackupException::class.java) { unlockBackup(locked.toString(), "correct horse") }
    }

    @Test
    fun anOpenOneStaysAsItIs() {
        assertEquals("""{"app":"mabele"}""", unlockBackup("""{"app":"mabele"}""", "whatever"))
        assertEquals("not a backup", unlockBackup("not a backup", null))
    }

    @Test
    fun savesAndReadsALockedOne() = runTest {
        val file = temporary.newFile("backup.json")
        val uri = Uri.fromFile(file)

        backups.save(uri)
        assertEquals(true, "Secret lunch" in file.readText())

        settings.setBackupPassword("correct horse")
        backups.save(uri)
        assertEquals(false, "Secret lunch" in file.readText())
        // This phone knows it
        assertEquals(1, backups.load(uri).spendsCount)

        // Another one doesn't
        settings.setBackupPassword(null)
        assertEquals(false, (runCatching { backups.load(uri) }.exceptionOrNull() as LockedBackupException).isWrong)
        assertEquals(true, (runCatching { backups.load(uri, "nope") }.exceptionOrNull() as LockedBackupException).isWrong)
        assertEquals(1, backups.load(uri, "correct horse").spendsCount)
    }
}

package com.danilkinkin.buckwheat.backup

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import androidx.core.os.bundleOf
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.danilkinkin.buckwheat.budgetDataStore
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.di.DatabaseModule
import com.danilkinkin.buckwheat.di.GetCurrentDateUseCase
import com.danilkinkin.buckwheat.di.SettingsRepository
import com.danilkinkin.buckwheat.di.SpendsRepository
import com.danilkinkin.buckwheat.settingsDataStore
import com.danilkinkin.buckwheat.ui.BuckwheatTheme
import com.danilkinkin.buckwheat.util.toDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Date

private const val AUTHORITY = "test.documents"

/**
 * The part of the phone that owns folders. This one keeps its files in [root]. It isn't a real
 * DocumentsProvider, because Robolectric asks for files in a way those refuse.
 */
class FolderProvider : ContentProvider() {
    lateinit var root: File
    var isBroken = false

    private fun file(uri: Uri) = File(root, DocumentsContract.getDocumentId(uri).substringAfter("/"))

    override fun onCreate() = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor {
        if (isBroken) throw SecurityException()

        return MatrixCursor(projection).also {
            root.list()!!.forEach { name ->
                it.newRow()
                    .add(Document.COLUMN_DOCUMENT_ID, "root/$name")
                    .add(Document.COLUMN_DISPLAY_NAME, name)
            }
        }
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val uri = extras!!.getParcelable<Uri>("uri")!!

        when (method) {
            "android:createDocument" -> {
                val name = extras.getString(Document.COLUMN_DISPLAY_NAME)!!
                check(File(root, name).createNewFile())

                return bundleOf("uri" to DocumentsContract.buildDocumentUriUsingTree(uri, "root/$name"))
            }
            "android:deleteDocument" -> check(file(uri).delete())
            else -> error(method)
        }

        return Bundle()
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor =
        ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.parseMode(mode))

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ) = 0
}

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rZA-w360dp-h733dp-xhdpi")
class AutoBackupTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temporary = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dao = Room.inMemoryDatabaseBuilder(context, DatabaseModule::class.java)
        .allowMainThreadQueries()
        .build()
        .transactionDao()
    private val spends = SpendsRepository(context, dao, GetCurrentDateUseCase())
    private val settings = SettingsRepository(context)
    private val backups = BackupRepository(context, dao)
    private val autoBackup = AutoBackup(context, backups, settings)
    private val folder: Uri = DocumentsContract.buildTreeDocumentUri(AUTHORITY, "root")
    private lateinit var provider: FolderProvider
    private val today = LocalDate.of(2026, 3, 31)

    @Before
    fun setUp() = runBlocking {
        context.budgetDataStore.edit { it.clear() }
        context.settingsDataStore.edit { it.clear() }
        provider = Robolectric.buildContentProvider(FolderProvider::class.java).create(AUTHORITY).get()
        provider.root = temporary.root
    }

    private suspend fun spend(value: Int) {
        if (spends.getFinishPeriodDate().first() == null) {
            spends.setBudget(BigDecimal(1000), LocalDate.now().plusDays(9).toDate())
        }
        spends.addSpent(Transaction(TransactionType.SPENT, BigDecimal(value), Date()))
    }

    private fun files() = temporary.root.list()!!.sorted()

    private suspend fun spendsIn(name: String) =
        backups.load(Uri.fromFile(File(temporary.root, name))).spendsCount

    @Test
    fun keepsOneFileADayUpToDate() = runBlocking {
        settings.setAutoBackupFolder(folder)
        spend(40)
        assertTrue(autoBackup.run(today))
        spend(60)
        assertTrue(autoBackup.run(today))
        assertEquals(listOf("mabele-auto-2026-03-31.json"), files())
        assertEquals(2, spendsIn("mabele-auto-2026-03-31.json"))

        spend(5)
        assertTrue(autoBackup.run(today.plusDays(1)))
        assertEquals(listOf("mabele-auto-2026-03-31.json", "mabele-auto-2026-04-01.json"), files())
        // Yesterday's stays as it was
        assertEquals(2, spendsIn("mabele-auto-2026-03-31.json"))
        assertEquals(3, spendsIn("mabele-auto-2026-04-01.json"))
    }

    @Test
    fun keepsThirtyAndTouchesNothingElse() = runBlocking {
        val mine = listOf("mabele-backup-2020-01-01.json", "mabele-auto-2020-01-01 (copy).json", "photo.jpg")
        (mine + (1..40L).map { "mabele-auto-${today.minusDays(it)}.json" })
            .forEach { File(temporary.root, it).writeText("x") }
        settings.setAutoBackupFolder(folder)
        spend(40)
        assertTrue(autoBackup.run(today))

        assertEquals(
            (mine + (0..29L).map { "mabele-auto-${today.minusDays(it)}.json" }).sorted(),
            files(),
        )
    }

    @Test
    fun aFreshInstallReplacesNothing() = runBlocking {
        File(temporary.root, "mabele-auto-$today.json").writeText("precious")
        settings.setAutoBackupFolder(folder)
        assertTrue(autoBackup.run(today))

        assertEquals("precious", File(temporary.root, "mabele-auto-$today.json").readText())
    }

    @Test
    fun remembersThatItFailedUntilItWorks() = runBlocking {
        settings.setAutoBackupFolder(folder)
        spend(40)
        provider.isBroken = true
        assertFalse(autoBackup.run(today))
        assertTrue(settings.getAutoBackup().first()!!.isFailing)

        provider.isBroken = false
        assertTrue(autoBackup.run(today))
        assertFalse(settings.getAutoBackup().first()!!.isFailing)
        assertEquals(1, files().size)
    }

    @Test
    fun doesNothingWhenOff() = runBlocking {
        spend(40)
        assertTrue(autoBackup.run(today))
        assertEquals(emptyList<String>(), files())
    }

    // Instead of the phone's folder picker
    private val picker = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(
                requestCode: Int,
                contract: ActivityResultContract<I, O>,
                input: I,
                options: ActivityOptionsCompat?,
            ) {
                dispatchResult(requestCode, folder)
            }
        }
    }

    private fun eventually(check: () -> Unit) {
        for (attempt in 1..200) {
            compose.waitForIdle()
            if (runCatching(check).isSuccess) return
            Thread.sleep(25)
        }
        check()
    }

    @Test
    fun turnsOnAndOffInSettings() {
        runBlocking { spend(40) }
        val viewModel = AutoBackupViewModel(context, settings, autoBackup)
        val app = AppViewModel(SavedStateHandle(), settings)
        compose.setContent { BuckwheatTheme { AutoBackupRow(picker, viewModel, app) } }
        eventually { compose.onNode(isToggleable()).assertIsOff() }

        compose.onNode(isToggleable()).performClick()
        eventually {
            compose.onNode(isToggleable()).assertIsOn()
            compose.onNodeWithText("Last saved:", substring = true).assertIsDisplayed()
            assertEquals("Automatic backups are on", app._snackbarHostState.currentSnackbarData?.visuals?.message)
        }
        assertEquals(listOf("mabele-auto-${LocalDate.now()}.json"), files())

        compose.onNode(isToggleable()).performClick()
        eventually { compose.onNode(isToggleable()).assertIsOff() }
    }
}

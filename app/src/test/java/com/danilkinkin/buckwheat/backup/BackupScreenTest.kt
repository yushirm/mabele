package com.danilkinkin.buckwheat.backup

import android.content.Context
import android.net.Uri
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.danilkinkin.buckwheat.await
import com.danilkinkin.buckwheat.budgetDataStore
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.di.DatabaseModule
import com.danilkinkin.buckwheat.di.GetCurrentDateUseCase
import com.danilkinkin.buckwheat.di.SettingsRepository
import com.danilkinkin.buckwheat.di.SpendsRepository
import com.danilkinkin.buckwheat.editor.EditorViewModel
import com.danilkinkin.buckwheat.finishSaving
import com.danilkinkin.buckwheat.onboarding.Onboarding
import com.danilkinkin.buckwheat.ui.BuckwheatTheme
import com.danilkinkin.buckwheat.util.toDate
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-rZA-w360dp-h1000dp-xhdpi")
class BackupScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val folder = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dao = Room.inMemoryDatabaseBuilder(context, DatabaseModule::class.java)
        .allowMainThreadQueries()
        .build()
        .transactionDao()
    private val repository = SpendsRepository(context, dao, GetCurrentDateUseCase())
    private lateinit var spendsViewModel: SpendsViewModel
    private lateinit var appViewModel: AppViewModel
    private val file by lazy { folder.newFile("backup.json") }

    private val owner = object : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }

    // Instead of the phone's file picker: always picks the same file
    private val picker = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(
                requestCode: Int,
                contract: ActivityResultContract<I, O>,
                input: I,
                options: ActivityOptionsCompat?,
            ) {
                dispatchResult(requestCode, Uri.fromFile(file))
            }
        }
    }

    // 1000 for 10 days, 40 of it spent
    @Before
    fun setUp() {
        runBlocking {
            context.budgetDataStore.edit { it.clear() }
            repository.setBudget(BigDecimal(1000), LocalDate.now().plusDays(9).toDate())
            repository.addSpent(Transaction(TransactionType.SPENT, BigDecimal(40), Date(), "Groceries"))
        }
        val provider = ViewModelProvider(owner, viewModelFactory {
            initializer { SpendsViewModel(SavedStateHandle(), repository) }
            initializer { AppViewModel(SavedStateHandle(), SettingsRepository(context)) }
            initializer { EditorViewModel(SavedStateHandle()) }
            initializer { BackupViewModel(BackupRepository(context, dao)) }
        })
        spendsViewModel = provider[SpendsViewModel::class.java]
        appViewModel = provider[AppViewModel::class.java]
        provider[EditorViewModel::class.java]
        provider[BackupViewModel::class.java]
        spendsViewModel.finishPeriodDate.await()
        spendsViewModel.spends.observeForever { }
        spendsViewModel.spentFromDailyBudget.observeForever { }
    }

    @After
    fun tearDown() = finishSaving(context, listOf(spendsViewModel))

    private fun eventually(check: () -> Unit) {
        for (attempt in 1..200) {
            shadowOf(Looper.getMainLooper()).idle()
            compose.waitForIdle()
            if (runCatching(check).isSuccess) return
            Thread.sleep(25)
        }
        check()
    }

    private fun message() = appViewModel._snackbarHostState.currentSnackbarData?.visuals?.message

    private fun spends() = spendsViewModel.spends.value!!.map { it.value.toInt() }

    private val isWelcome = mutableStateOf(false)
    private var onRestoredFromWelcome = {}

    private fun showRows() = compose.setContent {
        CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
            BuckwheatTheme {
                if (isWelcome.value) {
                    Onboarding(picker, onClose = { onRestoredFromWelcome() })
                } else {
                    BackupRows(picker)
                }
            }
        }
    }

    private fun backUpThenSpendMore() {
        compose.onNodeWithText("Back up").performClick()
        eventually { assertEquals("Backup saved", message()) }
        spendsViewModel.addSpent(Transaction(TransactionType.SPENT, BigDecimal(60), Date()))
        eventually { assertEquals(listOf(40, 60), spends()) }
    }

    @Test
    fun backsUpAndRestoresAfterAsking() {
        showRows()
        backUpThenSpendMore()
        com.danilkinkin.buckwheat.analytics.printScreenshot("rows", compose.activity)

        compose.onNodeWithText("Restore a backup").performClick()
        eventually { compose.onNodeWithText("Replace everything?").assertIsDisplayed() }
        compose.onNodeWithText("has 1 spend.", substring = true).assertIsDisplayed()
        // Nothing changes before the yes
        assertEquals(listOf(40, 60), spends())

        compose.onNodeWithText("Replace").performClick()
        eventually {
            assertEquals("Backup restored", message())
            assertEquals(listOf(40), spends())
            assertEquals(BigDecimal("40.00"), spendsViewModel.spentFromDailyBudget.value)
        }

        appViewModel._snackbarHostState.currentSnackbarData!!.performAction()
        eventually { assertEquals(listOf(40, 60), spends()) }
    }

    @Test
    fun cancellingChangesNothing() {
        showRows()
        backUpThenSpendMore()

        compose.onNodeWithText("Restore a backup").performClick()
        eventually { compose.onNodeWithText("Cancel").assertIsDisplayed() }
        compose.onNodeWithText("Cancel").performClick()

        eventually { compose.onNodeWithText("Replace everything?").assertDoesNotExist() }
        assertEquals(listOf(40, 60), spends())
    }

    @Test
    fun saysSoWhenTheFileIsWrong() {
        file.writeText("amount,comment")
        showRows()
        compose.onNodeWithText("Restore a backup").performClick()

        eventually { assertTrue(message()!!.startsWith("That file isn't a Mabele backup")) }
        compose.onNodeWithText("Replace everything?").assertDoesNotExist()
        assertEquals(listOf(40), spends())
    }

    @Test
    fun aNewPhoneCanRestoreFromTheWelcomeScreen() {
        showRows()
        backUpThenSpendMore()
        var closed = false
        onRestoredFromWelcome = { closed = true }
        isWelcome.value = true

        eventually { compose.onNodeWithText("Restore a backup").assertIsDisplayed() }
        com.danilkinkin.buckwheat.analytics.printScreenshot("welcome", compose.activity)
        compose.onNodeWithText("Restore a backup").performClick()
        eventually { compose.onNodeWithText("Replace").assertIsDisplayed() }
        compose.onNodeWithText("Replace").performClick()

        eventually {
            assertEquals(listOf(40), spends())
            assertTrue(closed)
        }
    }
}

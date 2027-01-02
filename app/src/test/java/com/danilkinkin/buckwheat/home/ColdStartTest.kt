package com.danilkinkin.buckwheat.home

import android.content.Context
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
import com.danilkinkin.buckwheat.ai.AiViewModel
import com.danilkinkin.buckwheat.backup.AutoBackup
import com.danilkinkin.buckwheat.backup.AutoBackupViewModel
import com.danilkinkin.buckwheat.backup.BackupRepository
import com.danilkinkin.buckwheat.backup.BackupViewModel
import com.danilkinkin.buckwheat.budgetDataStore
import com.danilkinkin.buckwheat.calories.CaloriesViewModel
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.di.CaloriesRepository
import com.danilkinkin.buckwheat.di.DatabaseModule
import com.danilkinkin.buckwheat.di.FakeGetCurrentDateUseCase
import com.danilkinkin.buckwheat.di.GetCurrentDateUseCase
import com.danilkinkin.buckwheat.di.SettingsRepository
import com.danilkinkin.buckwheat.di.SpendsRepository
import com.danilkinkin.buckwheat.editor.EditorViewModel
import com.danilkinkin.buckwheat.editor.toolbar.restBudgetPill.RestBudgetPillViewModel
import com.danilkinkin.buckwheat.errorForReport
import com.danilkinkin.buckwheat.finishSaving
import com.danilkinkin.buckwheat.keyboard.KeyboardViewModel
import com.danilkinkin.buckwheat.onboarding.ON_BOARDING_SHEET
import com.danilkinkin.buckwheat.recalcBudget.RecalcBudgetViewModel
import com.danilkinkin.buckwheat.ui.BuckwheatTheme
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.util.toLocalDateTime
import com.danilkinkin.buckwheat.waitFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Date

/**
 * The whole main screen, right after the app starts. Unlike in the other tests nothing is loaded
 * beforehand, because loading everything first is what hid a crash on every new day.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rZA-w360dp-h733dp-xhdpi")
class ColdStartTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dao = Room.inMemoryDatabaseBuilder(context, DatabaseModule::class.java)
        .allowMainThreadQueries()
        .build()
        .transactionDao()
    private val settings = SettingsRepository(context)
    private val repository = SpendsRepository(context, dao, GetCurrentDateUseCase())
    private lateinit var spendsViewModel: SpendsViewModel
    private lateinit var appViewModel: AppViewModel

    private lateinit var editorViewModel: EditorViewModel

    private val owner = object : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }

    @Before
    fun setUp() {
        runBlocking { context.budgetDataStore.edit { it.clear() } }
        // Kept for the whole app, so also from one test to the next
        context.errorForReport = null
    }

    @After
    fun tearDown() = finishSaving(context, listOf(spendsViewModel))

    private fun settle() = repeat(15) {
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(20)
        compose.mainClock.advanceTimeBy(200)
    }

    /** R1000 for 10 days, set up yesterday and not opened since. */
    private fun setUpYesterday() = runBlocking {
        val yesterday = FakeGetCurrentDateUseCase().also { it.value = Date().toLocalDateTime().minusDays(1).toDate() }

        SpendsRepository(context, dao, yesterday).run {
            changeDisplayCurrency(ExtendCurrency.getInstance("ZAR"))
            setBudget(BigDecimal(1000), LocalDate.now().plusDays(8).toDate())
        }
    }

    private fun open() {
        val calories = CaloriesRepository(context, dao, GetCurrentDateUseCase())
        val backup = BackupRepository(context, dao)
        val provider = ViewModelProvider(owner, viewModelFactory {
            initializer { SpendsViewModel(SavedStateHandle(), repository) }
            initializer { AppViewModel(SavedStateHandle(), settings) }
            initializer { EditorViewModel(SavedStateHandle()) }
            initializer { KeyboardViewModel(SavedStateHandle()) }
            initializer { CaloriesViewModel(calories) }
            initializer { AiViewModel(context, repository) }
            initializer { RestBudgetPillViewModel(SavedStateHandle(), repository) }
            initializer { RecalcBudgetViewModel(SavedStateHandle(), repository) }
            initializer { BackupViewModel(backup, settings) }
            initializer { AutoBackupViewModel(context, settings, AutoBackup(context, backup, settings)) }
        })
        // Made here because hiltViewModel can't, but nothing waits for what's in them
        spendsViewModel = provider[SpendsViewModel::class.java]
        appViewModel = provider[AppViewModel::class.java]
        editorViewModel = provider[EditorViewModel::class.java]
        provider[KeyboardViewModel::class.java]
        provider[CaloriesViewModel::class.java]
        provider[AiViewModel::class.java]
        provider[RestBudgetPillViewModel::class.java]
        provider[RecalcBudgetViewModel::class.java]
        provider[BackupViewModel::class.java]
        provider[AutoBackupViewModel::class.java]

        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
                BuckwheatTheme { MainScreen(compose.activity) }
            }
        }
        settle()
    }

    @Test
    fun aNewDayAsksWhatToDoWithTheMoneyLeftOver() {
        setUpYesterday()

        open()

        // R1000 over the 9 days left
        compose.onNodeWithText("Get R111", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Split over the days left").performClick()
        settle()
        compose.onNodeWithText("For today").assertIsDisplayed()
    }

    @Test
    fun aFreshInstallSaysHello() {
        open()

        compose.onNodeWithText("Set up a budget").assertIsDisplayed()
        // It said there was something new to who never had the app
        compose.onNodeWithText("Mabele can do more now", substring = true).assertDoesNotExist()
    }

    private fun canGoBack() = compose.activity.onBackPressedDispatcher.hasEnabledCallbacks()

    /** Back closed the welcome. Behind it the keypad worked, but a spend was in the list and never counted. */
    @Test
    fun backDoesNotSkipTheWelcome() {
        open()

        // So Android leaves the app, and the welcome is still there afterwards
        assertFalse(canGoBack())
    }

    @Test
    fun backDoesNotSkipTheQuestionAboutTheMoneyLeftOver() {
        setUpYesterday()

        open()

        compose.onNodeWithText("Split over the days left").assertIsDisplayed()
        assertFalse(canGoBack())
        compose.onNodeWithText("Split over the days left").performClick()
        settle()
        compose.onNodeWithText("For today").assertIsDisplayed()
    }

    /** However someone gets there. */
    @Test
    fun withoutABudgetTheKeypadAsksForOne() {
        open()
        appViewModel.closeSheet(ON_BOARDING_SHEET)
        settle()
        compose.onNodeWithText("Set up a budget").assertDoesNotExist()

        compose.onNodeWithText("4").performClick()
        settle()
        compose.onNodeWithContentDescription("Save").performClick()
        settle()

        compose.onNodeWithText("Set up a budget").assertIsDisplayed()
        // Nothing half saved, and the amount is still there for after the budget
        waitFor { assertEquals(0, withContext(Dispatchers.IO) { dao.count() }) }
        assertEquals(BigDecimal("4"), editorViewModel.currentSpent)
        assertNull(context.errorForReport)
    }
}

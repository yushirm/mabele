package com.danilkinkin.buckwheat.home

import android.content.Context
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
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
import com.danilkinkin.buckwheat.analytics.ANALYTICS_SHEET
import com.danilkinkin.buckwheat.await
import com.danilkinkin.buckwheat.backup.BackupRepository
import com.danilkinkin.buckwheat.backup.BackupViewModel
import com.danilkinkin.buckwheat.budgetDataStore
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.PathState
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.di.DatabaseModule
import com.danilkinkin.buckwheat.di.GetCurrentDateUseCase
import com.danilkinkin.buckwheat.di.SettingsRepository
import com.danilkinkin.buckwheat.di.SpendsRepository
import com.danilkinkin.buckwheat.editor.EditorViewModel
import com.danilkinkin.buckwheat.finishSaving
import com.danilkinkin.buckwheat.onboarding.ON_BOARDING_SHEET
import com.danilkinkin.buckwheat.ui.BuckwheatTheme
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.wallet.FINISH_DATE_SELECTOR_SHEET
import com.danilkinkin.buckwheat.wallet.WALLET_SHEET
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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

/** Opens the real sheets, because a screen that works by itself can still crash inside one. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rZA-w360dp-h733dp-xhdpi")
class SetUpBudgetTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dao = Room.inMemoryDatabaseBuilder(context, DatabaseModule::class.java)
        .allowMainThreadQueries()
        .build()
        .transactionDao()
    private val repository = SpendsRepository(context, dao, GetCurrentDateUseCase())
    private lateinit var spendsViewModel: SpendsViewModel
    private lateinit var appViewModel: AppViewModel

    private val owner = object : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }

    @Before
    fun setUp() {
        runBlocking { context.budgetDataStore.edit { it.clear() } }
    }

    @After
    fun tearDown() = finishSaving(context, listOf(spendsViewModel))

    private fun settle() = repeat(10) {
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(20)
        compose.mainClock.advanceTimeBy(200)
    }

    private fun show(sheet: String) {
        val provider = ViewModelProvider(owner, viewModelFactory {
            initializer { SpendsViewModel(SavedStateHandle(), repository) }
            initializer { AppViewModel(SavedStateHandle(), SettingsRepository(context)) }
            initializer { EditorViewModel(SavedStateHandle()) }
            initializer { BackupViewModel(BackupRepository(context, dao), SettingsRepository(context)) }
        })
        spendsViewModel = provider[SpendsViewModel::class.java]
        appViewModel = provider[AppViewModel::class.java]
        provider[EditorViewModel::class.java]
        provider[BackupViewModel::class.java]
        // The main screen behind the sheets has loaded these. It never needs the top-ups.
        spendsViewModel.currency.await()
        spendsViewModel.spends.await()
        spendsViewModel.budget.await()
        spendsViewModel.startPeriodDate.await()
        spendsViewModel.finishPeriodDate.await()
        spendsViewModel.dailyBudget.observeForever { }
        spendsViewModel.budget.observeForever { }

        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
                BuckwheatTheme { BottomSheets(compose.activity) }
            }
        }
        settle()
        appViewModel.openSheet(PathState(sheet))
        settle()
    }

    private fun pickTheDate() {
        compose.onNodeWithText("Pick a finish date").performScrollTo().performClick()
        settle()
        // Instead of tapping through the calendar
        appViewModel.sheetStates.value!![FINISH_DATE_SELECTOR_SHEET]!!.callback(
            mapOf("finishDate" to LocalDate.now().plusDays(9).toDate())
        )
        appViewModel.closeSheet(FINISH_DATE_SELECTOR_SHEET)
        settle()
    }

    /** 2000 for 10 days, all the way to a saved budget. The last end date is filled in, if there was one. */
    private fun setUpTheBudget(pickDate: Boolean) {
        compose.onNode(hasSetTextAction()).assertIsDisplayed().performTextReplacement("2000")
        settle()
        if (pickDate) pickTheDate()
        compose.onNodeWithText("Apply").performScrollTo().performClick()

        for (attempt in 1..20) {
            settle()
            if (spendsViewModel.dailyBudget.value == BigDecimal("200.00")) break
        }
        assertEquals(BigDecimal("200.00"), spendsViewModel.dailyBudget.value)
        assertEquals(BigDecimal("2000.00"), spendsViewModel.budget.value)
    }

    @Test
    fun onAFreshInstall() {
        show(ON_BOARDING_SHEET)
        compose.onNodeWithText("Set up a budget").performScrollTo().performClick()
        settle()

        setUpTheBudget(pickDate = true)
    }

    private fun goBack() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        settle()
    }

    private fun openSheets() = appViewModel.sheetStates.value!!.keys

    /** One step back, and never to a keypad without a budget. */
    @Test
    fun backFromTheFirstBudgetGoesToTheWelcome() {
        show(ON_BOARDING_SHEET)
        compose.onNodeWithText("Set up a budget").performScrollTo().performClick()
        settle()
        assertEquals(setOf(WALLET_SHEET), openSheets())

        goBack()
        assertEquals(setOf(ON_BOARDING_SHEET), openSheets())
        compose.onNodeWithText("Hello!").performScrollTo().assertIsDisplayed()

        // And it still works the second time
        compose.onNodeWithText("Set up a budget").performScrollTo().performClick()
        settle()
        setUpTheBudget(pickDate = true)
    }

    @Test
    fun backFromTheNextBudgetGoesToTheSummary() {
        runBlocking {
            repository.setBudget(BigDecimal(1000), LocalDate.now().plusDays(9).toDate())
            repository.finishBudget(Date())
        }
        show(ANALYTICS_SHEET)
        compose.onNodeWithText("Set up a new budget").performClick()
        settle()
        assertEquals(setOf(WALLET_SHEET), openSheets())

        goBack()
        assertEquals(setOf(ANALYTICS_SHEET), openSheets())
        compose.onNodeWithText("Set up a new budget").assertIsDisplayed()
    }

    @Test
    fun afterABudgetEnded() {
        runBlocking {
            repository.setBudget(BigDecimal(1000), LocalDate.now().plusDays(9).toDate())
            repository.addSpent(Transaction(TransactionType.SPENT, BigDecimal(40), Date()))
            repository.finishBudget(Date())
        }
        show(ANALYTICS_SHEET)
        compose.onNodeWithText("Set up a new budget").performClick()
        settle()

        setUpTheBudget(pickDate = false)
    }

    @Test
    fun afterABudgetEndedWithNothingSpent() {
        runBlocking {
            repository.setBudget(BigDecimal(1000), LocalDate.now().plusDays(9).toDate())
            repository.finishBudget(Date())
        }
        show(ANALYTICS_SHEET)
        compose.onNodeWithText("Set up a new budget").performClick()
        settle()

        setUpTheBudget(pickDate = false)
    }

    @Test
    fun withoutABudget() {
        show(ON_BOARDING_SHEET)
        // Nothing else watches it before the budget is opened
        spendsViewModel.isJustTracking.observeForever { }
        compose.onNodeWithText("Just track what I spend").performScrollTo().performClick()
        for (attempt in 1..20) {
            settle()
            // The budget of nothing comes a moment after
            if (spendsViewModel.isJustTracking.value == true && spendsViewModel.requireSetBudget.value == false) break
        }
        assertEquals(true, spendsViewModel.isJustTracking.value)
        assertEquals(false, spendsViewModel.requireSetBudget.value)
        assertEquals(BigDecimal("0.00"), spendsViewModel.budget.value)

        appViewModel.openSheet(PathState(WALLET_SHEET))
        settle()
        compose.onNodeWithText("Make it a budget").assertIsDisplayed()
        // There's nothing to divide
        compose.onNodeWithText("Can I buy it?").assertDoesNotExist()

        compose.onNodeWithText("Make it a budget").performClick()
        settle()
        compose.onNode(hasSetTextAction()).assertIsDisplayed().performTextReplacement("2000")
        settle()
        // The end of the month is filled in
        compose.onNodeWithText("Apply").performScrollTo().performClick()
        for (attempt in 1..20) {
            settle()
            if (spendsViewModel.isJustTracking.value == false) break
        }
        assertEquals(false, spendsViewModel.isJustTracking.value)
        assertEquals(BigDecimal("2000.00"), spendsViewModel.budget.value)
    }
}

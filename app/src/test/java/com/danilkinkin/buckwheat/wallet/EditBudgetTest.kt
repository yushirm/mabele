package com.danilkinkin.buckwheat.wallet

import android.content.Context
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.SavedStateHandle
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
import com.danilkinkin.buckwheat.finishSaving
import com.danilkinkin.buckwheat.ui.BuckwheatTheme
import com.danilkinkin.buckwheat.util.toDate
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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

/** What the screen shows must be what gets saved. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h1200dp-xhdpi")
class EditBudgetTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val repository = SpendsRepository(
        context,
        Room.inMemoryDatabaseBuilder(context, DatabaseModule::class.java)
            .allowMainThreadQueries()
            .build()
            .transactionDao(),
        GetCurrentDateUseCase(),
    )
    private val viewModels = mutableListOf<SpendsViewModel>()
    private val appViewModel = AppViewModel(SavedStateHandle(), SettingsRepository(context))

    // 1000 for 10 days, 100 of it spent
    @Before
    fun setUp() = runBlocking {
        context.budgetDataStore.edit { it.clear() }
        repository.setBudget(BigDecimal(1000), LocalDate.now().plusDays(9).toDate())
        repository.addSpent(Transaction(TransactionType.SPENT, BigDecimal(100), Date()))
    }

    @After
    fun tearDown() = finishSaving(context, viewModels)

    private fun loadedViewModel() = SpendsViewModel(SavedStateHandle(), repository).also {
        viewModels += it
        it.budget.await()
        it.spent.await()
        it.spentFromDailyBudget.await()
        it.startPeriodDate.await()
        it.finishPeriodDate.await()
        it.currency.await()
        it.spends.await()
        it.topUps.await()
    }

    private fun shownAmount() = compose.onNode(hasSetTextAction()).fetchSemanticsNode()
        .config.getOrNull(SemanticsProperties.EditableText)!!.text.filter { it.isDigit() }

    @Test
    fun editingShowsTheWholeBudgetNotWhatIsLeft() {
        val spendsViewModel = loadedViewModel()
        compose.setContent {
            BuckwheatTheme {
                BudgetConstructor(appViewModel = appViewModel, spendsViewModel = spendsViewModel)
            }
        }

        assertEquals("1000", shownAmount())
    }

    @Test
    fun newBudgetIsTheAmountOnScreen() {
        runBlocking { repository.finishBudget(Date()) }
        val spendsViewModel = loadedViewModel()
        assertNotNull(spendsViewModel.finishPeriodActualDate.await())
        spendsViewModel.finishPeriodActualDate.observeForever { }
        compose.setContent {
            BuckwheatTheme {
                Wallet(forceChange = true, appViewModel = appViewModel, spendsViewModel = spendsViewModel)
            }
        }
        compose.waitForIdle()

        // Suggests the 900 left over from the last budget
        assertEquals("900", shownAmount())
        compose.onNodeWithText("Apply").performScrollTo().performClick()

        // Read it from LiveData: runBlocking here would block the save itself
        compose.waitUntil(5000) {
            compose.waitForIdle()
            spendsViewModel.finishPeriodActualDate.value == null
        }
        assertEquals(BigDecimal("900.00"), spendsViewModel.budget.value)
    }

    private fun openWallet(spendsViewModel: SpendsViewModel) {
        // The summary animates forever, so the clock never goes idle by itself
        compose.mainClock.autoAdvance = false
        compose.setContent {
            BuckwheatTheme {
                Wallet(appViewModel = appViewModel, spendsViewModel = spendsViewModel)
            }
        }
        compose.mainClock.advanceTimeBy(1000)
    }

    private fun tap(description: String) {
        compose.onNodeWithContentDescription(description).performClick()
        compose.mainClock.advanceTimeBy(1000)
    }

    private fun type(amount: String) {
        compose.onNode(hasSetTextAction()).performTextReplacement(amount)
        compose.mainClock.advanceTimeBy(1000)
    }

    @Test
    fun raisingTheBudgetAddsATopUp() {
        val spendsViewModel = loadedViewModel()
        spendsViewModel.topUps.observeForever { }
        openWallet(spendsViewModel)
        tap("Change budget")
        type("1500")

        compose.onNodeWithText("Top-up: 500").assertIsDisplayed()
        // 1500 / 10 days
        compose.onNodeWithText("per day", substring = true)
            .assertTextContains("150", substring = true)

        compose.onNodeWithText("Change budget").performClick()
        compose.waitUntil(5000) {
            shadowOf(Looper.getMainLooper()).idle()
            spendsViewModel.topUps.value.orEmpty().isNotEmpty()
        }
        assertEquals(BigDecimal("500.00"), spendsViewModel.topUps.value!!.single().value)
        compose.mainClock.advanceTimeBy(1000)
        tap("Cancel editing")
        compose.onNodeWithText("Includes 500 added").assertIsDisplayed()
        // 1500 - 100 spent
        compose.onNodeWithText("1,400", substring = true).assertIsDisplayed()
    }

    @Test
    fun goingBackForgetsWhatWasTyped() {
        openWallet(loadedViewModel())
        tap("Change budget")
        type("7000")
        tap("Cancel editing")
        tap("Change budget")

        assertEquals("1000", shownAmount())
        compose.onNodeWithText("Top-up", substring = true).assertDoesNotExist()
    }

    @Test
    fun changingTheBudgetKeepsMoneyIn() {
        // Nothing spent, so changing the amount would normally start the budget over
        runBlocking {
            repository.setBudget(BigDecimal(1000), LocalDate.now().plusDays(9).toDate())
            repository.setBudget(BigDecimal(1000), LocalDate.now().plusDays(9).toDate())
            repository.addSpent(Transaction(TransactionType.MONEY_IN, BigDecimal(500), Date()))
        }
        val spendsViewModel = loadedViewModel()
        spendsViewModel.topUps.observeForever { }
        openWallet(spendsViewModel)
        tap("Change budget")
        type("1700")
        compose.onNodeWithText("Change budget").performClick()
        compose.waitUntil(5000) {
            shadowOf(Looper.getMainLooper()).idle()
            spendsViewModel.topUps.value.orEmpty().size == 2
        }

        assertEquals(
            listOf(TransactionType.MONEY_IN to 500, TransactionType.TOP_UP to 200),
            spendsViewModel.topUps.value!!.map { it.type to it.value.toInt() },
        )
    }
}

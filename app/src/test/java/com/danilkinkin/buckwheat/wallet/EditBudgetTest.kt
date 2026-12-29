package com.danilkinkin.buckwheat.wallet

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
import com.danilkinkin.buckwheat.ui.BuckwheatTheme
import com.danilkinkin.buckwheat.util.toDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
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
    private val appViewModel = AppViewModel(SavedStateHandle(), SettingsRepository(context))

    // 1000 for 10 days, 100 of it spent
    @Before
    fun setUp() = runBlocking {
        context.budgetDataStore.edit { it.clear() }
        repository.setBudget(BigDecimal(1000), LocalDate.now().plusDays(9).toDate())
        repository.addSpent(Transaction(TransactionType.SPENT, BigDecimal(100), Date()))
    }

    private fun loadedViewModel() = SpendsViewModel(SavedStateHandle(), repository).also {
        it.budget.await()
        it.spent.await()
        it.spentFromDailyBudget.await()
        it.startPeriodDate.await()
        it.finishPeriodDate.await()
        it.currency.await()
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
}

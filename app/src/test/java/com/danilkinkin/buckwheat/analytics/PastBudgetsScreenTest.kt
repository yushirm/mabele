package com.danilkinkin.buckwheat.analytics

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.danilkinkin.buckwheat.await
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.data.entities.BudgetPeriod
import com.danilkinkin.buckwheat.data.entities.PastBudget
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.di.DatabaseModule
import com.danilkinkin.buckwheat.di.GetCurrentDateUseCase
import com.danilkinkin.buckwheat.di.SettingsRepository
import com.danilkinkin.buckwheat.di.SpendsRepository
import com.danilkinkin.buckwheat.ui.BuckwheatTheme
import com.danilkinkin.buckwheat.util.toDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.math.BigDecimal
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-rZA-w360dp-h1600dp-xhdpi")
class PastBudgetsScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun day(day: Int) = LocalDate.of(2025, 3, day).toDate()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dao = Room.inMemoryDatabaseBuilder(context, DatabaseModule::class.java)
        .allowMainThreadQueries()
        .build()
        .transactionDao()
    private val appViewModel = AppViewModel(SavedStateHandle(), SettingsRepository(context))
    private val spendsViewModel by lazy {
        SpendsViewModel(SavedStateHandle(), SpendsRepository(context, dao, GetCurrentDateUseCase()))
    }

    private fun show(vararg spends: Pair<Int, Int>, topUps: List<Transaction> = emptyList()) {
        val budget = PastBudget(
            period = BudgetPeriod(BigDecimal(1000), "ZAR", day(1), day(10), null),
            transactions = (1..10).map {
                Transaction(TransactionType.SET_DAILY_BUDGET, BigDecimal(100), day(it))
            } + spends.map { (day, amount) ->
                Transaction(TransactionType.SPENT, BigDecimal(amount), day(day), "Groceries")
            } + topUps,
        )

        // The cards animate forever, so the clock never goes idle by itself
        compose.mainClock.autoAdvance = false
        compose.setContent {
            BuckwheatTheme {
                PastBudgetDetails(budget, spendsViewModel, appViewModel)
            }
        }
        compose.mainClock.advanceTimeBy(1000)
    }

    @Test
    fun showsABudget() {
        show(1 to 50, 2 to 150, 4 to 25)

        compose.onNodeWithText("1 Mar – 10 Mar 2025").assertIsDisplayed()
        compose.onNodeWithText("Starting budget").assertIsDisplayed()
        // 1 March 2025 is a Saturday, so it's alone in the first week of the calendar
        compose.onNodeWithText("1").assertExists()
        compose.onNodeWithText("Export to CSV").assertExists()
    }

    @Test
    fun showsAnOverspentBudget() {
        show(1 to 1500)

        compose.onNodeWithText("Export to CSV").assertExists()
    }

    @Test
    fun showsABudgetWithoutSpends() {
        show()

        compose.onNodeWithText("You didn't spend anything").assertIsDisplayed()
        compose.onNodeWithText("Export to CSV").assertDoesNotExist()
    }

    @Test
    fun listsPastBudgets() {
        dao.insert(Transaction(TransactionType.SPENT, BigDecimal(225), day(2)))
        dao.closeCurrent(BudgetPeriod(BigDecimal(1000), "ZAR", day(1), day(10), null))
        dao.closeCurrent(BudgetPeriod(BigDecimal(6000), "ZAR", day(11), day(30), day(20)))
        dao.closeCurrent(BudgetPeriod(BigDecimal(6000), "ZAR", day(21), day(30), day(21)))

        compose.setContent {
            BuckwheatTheme { PastBudgets(spendsViewModel, appViewModel) }
        }
        compose.waitUntil(5000) {
            compose.onAllNodesWithText("1 Mar – 10 Mar 2025").fetchSemanticsNodes().isNotEmpty()
        }

        // Ended early, so it shows the day it really ended
        compose.onNodeWithText("11 Mar – 20 Mar 2025").assertIsDisplayed()
        compose.onNodeWithText("21 Mar 2025").assertIsDisplayed()
        compose.onNodeWithText("Spent R225 of R1", substring = true).assertIsDisplayed()
    }

    @Test
    fun putsBudgetsSideBySide() {
        dao.insert(Transaction(TransactionType.SPENT, BigDecimal(500), day(2)))
        dao.closeCurrent(BudgetPeriod(BigDecimal(1000), "ZAR", day(1), day(10), null))
        dao.insert(Transaction(TransactionType.SPENT, BigDecimal(300), day(12)))
        dao.closeCurrent(BudgetPeriod(BigDecimal(1000), "ZAR", day(11), day(30), day(20)))

        compose.setContent {
            BuckwheatTheme { PastBudgets(spendsViewModel, appViewModel) }
        }
        compose.waitUntil(5000) {
            compose.onAllNodesWithText("What you spent a day").fetchSemanticsNodes().isNotEmpty()
        }

        // 500 / 10 days, and 300 / 10 because it ended early
        compose.onNodeWithText("R50").assertIsDisplayed()
        compose.onNodeWithText("R30").assertIsDisplayed()
    }

    @Test
    fun putsTagsNextToTheBudgetBefore() {
        dao.insert(Transaction(TransactionType.SPENT, BigDecimal(300), LocalDate.of(2025, 2, 5).toDate(), "Groceries"))
        dao.closeCurrent(
            BudgetPeriod(
                BigDecimal(1000), "ZAR", LocalDate.of(2025, 2, 1).toDate(), LocalDate.of(2025, 2, 28).toDate(), null,
            )
        )
        spendsViewModel.pastBudgets.await()
        show(1 to 500)

        compose.onNodeWithText("Tag by tag, next to the budget before").assertExists()
        compose.onNodeWithText("R500, was R300").assertExists()
    }

    @Test
    fun showsTopUps() {
        show(
            1 to 50,
            topUps = listOf(
                Transaction(TransactionType.TOP_UP, BigDecimal(300), day(4)),
                Transaction(TransactionType.TOP_UP, BigDecimal(-100), day(6)),
            ),
        )

        // The budget is 1000 in total, so it started at 1000 - 300 + 100
        compose.onNodeWithText("R800 at the start").assertIsDisplayed()
        compose.onNodeWithText("+ R300 on 4 Mar").assertIsDisplayed()
        compose.onNodeWithText("− R100 on 6 Mar").assertIsDisplayed()
    }

    @Test
    fun showsABudgetWhereEverythingWasRefunded() {
        show(
            topUps = listOf(
                Transaction(TransactionType.SPENT, BigDecimal.ZERO, day(2), "Shirt", refunded = BigDecimal(300)),
            ),
        )

        compose.onNodeWithText("You didn't spend anything").assertIsDisplayed()
    }
}

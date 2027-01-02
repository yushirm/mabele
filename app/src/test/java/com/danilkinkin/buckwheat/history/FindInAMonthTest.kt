package com.danilkinkin.buckwheat.history

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.danilkinkin.buckwheat.budgetDataStore
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.data.entities.BudgetPeriod
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.di.DatabaseModule
import com.danilkinkin.buckwheat.di.GetCurrentDateUseCase
import com.danilkinkin.buckwheat.di.SettingsRepository
import com.danilkinkin.buckwheat.di.SpendsRepository
import com.danilkinkin.buckwheat.di.currencyStoreKey
import com.danilkinkin.buckwheat.editor.EditorViewModel
import com.danilkinkin.buckwheat.ui.BuckwheatTheme
import com.danilkinkin.buckwheat.util.toDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.runBlocking

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rZA-w360dp-h733dp-xhdpi")
class FindInAMonthTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dao = Room.inMemoryDatabaseBuilder(context, DatabaseModule::class.java)
        .allowMainThreadQueries()
        .build()
        .transactionDao()

    private fun day(month: Int, day: Int) = LocalDate.of(2025, month, day).toDate()

    private fun spend(amount: Int, tag: String, month: Int) =
        dao.insert(Transaction(TransactionType.SPENT, BigDecimal(amount), day(month, 15), tag))

    private fun waitForText(text: String) = compose.waitUntil(5000) {
        compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun picksOneMonth() {
        // Months are only added up in the currency that's used now
        runBlocking {
            context.budgetDataStore.edit {
                it.clear()
                it[currencyStoreKey] = "ZAR"
            }
        }
        spend(40, "Lunch", month = 3)
        spend(70, "Fuel", month = 3)
        spend(25, "Lunch", month = 4)
        dao.closeCurrent(BudgetPeriod(BigDecimal(1000), "ZAR", day(3, 1), day(4, 30), null))

        val spendsViewModel = SpendsViewModel(
            SavedStateHandle(), SpendsRepository(context, dao, GetCurrentDateUseCase()),
        )
        compose.setContent {
            BuckwheatTheme {
                FindSpends(
                    spendsViewModel,
                    AppViewModel(SavedStateHandle(), SettingsRepository(context)),
                    EditorViewModel(SavedStateHandle()),
                )
            }
        }

        waitForText("April 2025")
        compose.onNodeWithText("R65").assertIsDisplayed()
        compose.onNodeWithText("April 2025").performClick()
        compose.onNodeWithText("R25").assertIsDisplayed()
        compose.onNodeWithText("Fuel").assertDoesNotExist()

        // All months again: 40 in March and 25 in April
        compose.onNodeWithText("Any month").performClick()
        compose.onNodeWithText("Lunch").performClick()
        waitForText("2 spends, R65")
        compose.onNodeWithText("Spent a month").assertIsDisplayed()
        compose.onNodeWithText("Biggest first").performClick()
        compose.onNode(hasSetTextAction()).performTextClearance()

        compose.onNodeWithText("March 2025").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("lun")
        waitForText("1 spend, R40")
    }
}

package com.danilkinkin.buckwheat.wallet

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.ui.BuckwheatTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rZA-w360dp-h733dp-xhdpi")
class BudgetMenuTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun everyWordHasToFit() {
        assertEquals(true, isFoundBy("debit  ORDER", "Bills", "rent debit order"))
        assertEquals(true, isFoundBy("bills rent", "Bills", "rent"))
        assertEquals(false, isFoundBy("bills dog", "Bills", "rent"))
    }

    @Test
    fun searchingLeavesWhatFits() {
        var opened = ""
        compose.setContent {
            BuckwheatTheme {
                BudgetMenu(
                    listOf(
                        MenuGroup(
                            R.string.menu_aside,
                            listOf(
                                MenuRow(R.drawable.ic_bill, R.string.bills, R.string.bills_words, "R300") { opened = "bills" },
                                MenuRow(R.drawable.ic_goal, R.string.goals) { opened = "goals" },
                            ),
                        ),
                        // Nothing in it, so no heading either
                        MenuGroup(R.string.menu_back, emptyList()),
                    )
                )
            }
        }
        compose.onNodeWithText("Not for today").assertIsDisplayed()
        compose.onNodeWithText("Look back").assertDoesNotExist()
        compose.onNodeWithText("R300").assertIsDisplayed()

        compose.onNode(hasSetTextAction()).performTextReplacement("rent")
        compose.onNodeWithText("Savings goals").assertDoesNotExist()
        compose.onNodeWithText("Bills and subscriptions").performClick()
        assertEquals("bills", opened)

        compose.onNode(hasSetTextAction()).performTextReplacement("elephant")
        compose.onNodeWithText("Nothing found").assertIsDisplayed()
        compose.onNodeWithContentDescription("Clear").performClick()
        compose.onNodeWithText("Savings goals").assertIsDisplayed()
    }
}

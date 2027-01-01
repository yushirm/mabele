package com.danilkinkin.buckwheat.editor

import android.content.Context
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTextExactly
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.danilkinkin.buckwheat.await
import com.danilkinkin.buckwheat.budgetDataStore
import com.danilkinkin.buckwheat.calories.CaloriesViewModel
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.data.entities.Calories
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.di.CaloriesRepository
import com.danilkinkin.buckwheat.di.DatabaseModule
import com.danilkinkin.buckwheat.di.GetCurrentDateUseCase
import com.danilkinkin.buckwheat.di.SettingsRepository
import com.danilkinkin.buckwheat.di.SpendsRepository
import com.danilkinkin.buckwheat.di.TUTORIAL_STAGE
import com.danilkinkin.buckwheat.di.TUTORS
import com.danilkinkin.buckwheat.di.startPeriodDateStoreKey
import com.danilkinkin.buckwheat.editor.toolbar.restBudgetPill.RestBudgetPillViewModel
import com.danilkinkin.buckwheat.finishSaving
import com.danilkinkin.buckwheat.history.History
import com.danilkinkin.buckwheat.keyboard.Keyboard
import com.danilkinkin.buckwheat.keyboard.KeyboardViewModel
import com.danilkinkin.buckwheat.settingsDataStore
import com.danilkinkin.buckwheat.ui.BuckwheatTheme
import com.danilkinkin.buckwheat.util.toDate
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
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
import com.danilkinkin.buckwheat.util.toLocalDate
import com.danilkinkin.buckwheat.waitFor

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rZA-w360dp-h733dp-xhdpi")
class MoneyInScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dao = Room.inMemoryDatabaseBuilder(context, DatabaseModule::class.java)
        .allowMainThreadQueries()
        .build()
        .transactionDao()
    private val repository = SpendsRepository(context, dao, GetCurrentDateUseCase())
    private val calories = CaloriesRepository(context, dao, GetCurrentDateUseCase())
    private lateinit var spendsViewModel: SpendsViewModel

    // The screens look their view models up here, instead of asking Hilt
    private val owner = object : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }

    // 1000 for 10 days, 40 of it spent today
    @Before
    fun setUp() {
        runBlocking {
            context.budgetDataStore.edit { it.clear() }
            repository.changeDisplayCurrency(ExtendCurrency.getInstance("ZAR"))
            repository.setBudget(BigDecimal(1000), LocalDate.now().plusDays(9).toDate())
            repository.addSpent(Transaction(TransactionType.SPENT, BigDecimal(40), Date(), "Groceries"))
        }
        val factory = viewModelFactory {
            initializer { SpendsViewModel(SavedStateHandle(), repository) }
            initializer { AppViewModel(SavedStateHandle(), SettingsRepository(context)) }
            initializer { EditorViewModel(SavedStateHandle()) }
            initializer { KeyboardViewModel(SavedStateHandle()) }
            initializer { CaloriesViewModel(calories) }
            initializer { RestBudgetPillViewModel(SavedStateHandle(), repository) }
        }
        val provider = ViewModelProvider(owner, factory)
        spendsViewModel = provider[SpendsViewModel::class.java]
        provider[AppViewModel::class.java]
        provider[EditorViewModel::class.java]
        provider[KeyboardViewModel::class.java]
        provider[CaloriesViewModel::class.java]
        provider[RestBudgetPillViewModel::class.java]
        spendsViewModel.finishPeriodDate.await()
        spendsViewModel.currency.await()
        spendsViewModel.budget.await()
        spendsViewModel.topUps.observeForever { }
        spendsViewModel.dailyBudget.observeForever { }
        spendsViewModel.spends.observeForever { }
    }

    @After
    fun tearDown() = finishSaving(context, listOf(spendsViewModel))

    private fun show(content: @Composable () -> Unit) {
        // The daily amount animates forever, so the clock never goes idle by itself
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
                BuckwheatTheme { content() }
            }
        }
        settle()
    }

    private fun showKeypad() = show {
        Column {
            Editor(Modifier.height(373.dp))
            Keyboard(Modifier.height(360.dp))
        }
    }

    /** Lets loading and saving finish, then draws the result. */
    private fun settle() = repeat(10) {
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(20)
        compose.mainClock.advanceTimeBy(200)
    }

    /** Waits for something to become true, then makes sure it stays true. */
    private fun eventually(check: () -> Unit) {
        for (attempt in 1..20) {
            if (runCatching(check).isSuccess) break
            settle()
        }
        settle()
        check()
    }

    private fun type(keys: String) = keys.forEach {
        compose.onNode(hasTextExactly(it.toString())).performClick()
        settle()
    }

    /** What the pill at the top says is left for today. It draws every character by itself. */
    private fun leftForToday() = compose.onNodeWithText("For today").fetchSemanticsNode()
        .config[SemanticsProperties.Text].joinToString("") { it.text }.substringAfter("today").trim()

    private fun save() {
        compose.onNodeWithContentDescription("Save").performClick()
        settle()
    }

    @Test
    fun logsMoneyIn() {
        showKeypad()
        compose.onNodeWithText("Money in").assertIsNotSelected().performClick()
        settle()
        type("500")

        // 100 + 500 / 10 days - 40 spent, shown before saving
        eventually { assertEquals("R110", leftForToday()) }
        save()

        eventually {
            val moneyIn = spendsViewModel.topUps.value!!.single()
            assertEquals(TransactionType.MONEY_IN to BigDecimal(500), moneyIn.type to moneyIn.value)
            assertEquals(BigDecimal("150.00"), spendsViewModel.dailyBudget.value)
            assertEquals(1, spendsViewModel.spends.value!!.size)
            // The next amount is a spend again
            compose.onNodeWithText("Money in").assertIsNotSelected()
            assertEquals("R110", leftForToday())
        }
    }

    @Test
    fun clearingTheAmountKeepsMoneyInOn() {
        showKeypad()
        compose.onNodeWithText("Money in").performClick()
        settle()
        type("5")
        compose.onNodeWithContentDescription("Delete").performClick()
        settle()
        compose.onNodeWithText("Money in").assertIsSelected()
        type("70")
        save()

        eventually {
            assertEquals(BigDecimal(70), spendsViewModel.topUps.value!!.single().value)
            assertEquals(1, spendsViewModel.spends.value!!.size)
        }
    }

    @Test
    fun aSpendIsStillASpend() {
        showKeypad()
        type("25")
        save()

        eventually {
            assertEquals(2, spendsViewModel.spends.value!!.size)
            assertEquals(0, spendsViewModel.topUps.value!!.size)
        }
    }

    @Test
    fun historyShowsMoneyInApartFromSpending() {
        show { History() }
        spendsViewModel.addSpent(
            Transaction(TransactionType.MONEY_IN, BigDecimal(500), Date(), "Sold a monitor")
        )
        settle()

        eventually { compose.onNodeWithText("+ R500").assertIsDisplayed() }
        compose.onNodeWithText("Sold a monitor").assertIsDisplayed()
        // The day's total is the 40 spent, and the 500 stays out of it
        compose.onNodeWithText("Day total:").assertIsDisplayed()
        compose.onNodeWithText("R460", substring = true).assertDoesNotExist()
        compose.onNodeWithText("R540", substring = true).assertDoesNotExist()
    }

    @Test
    fun dayTotalFollowsNewSpends() {
        show { History() }
        spendsViewModel.addSpent(Transaction(TransactionType.SPENT, BigDecimal(25), Date()))
        settle()

        // 40 + 25
        eventually { compose.onNodeWithText("R65", substring = true).assertIsDisplayed() }
    }

    /** Opens the 40 spent on groceries, the way swiping it in the history does. */
    private fun editGroceries() {
        eventually { assertEquals(1, spendsViewModel.spends.value!!.size) }
        val editor = ViewModelProvider(owner)[EditorViewModel::class.java]
        editor.startEditingSpent(spendsViewModel.spends.value!!.single())
        settle()
    }

    @Test
    fun refundsPartOfASpend() {
        showKeypad()
        editGroceries()
        compose.onNodeWithText("Refund").performClick()
        settle()
        compose.onNodeWithText("Refund from R40").assertIsSelected()
        repeat(2) { compose.onNodeWithContentDescription("Delete").performClick(); settle() }
        type("15")
        save()

        eventually {
            val spend = spendsViewModel.spends.value!!.single()
            // 40 - 15
            assertEquals(BigDecimal(25) to BigDecimal(15), spend.value to spend.refunded)
            // 100 - 25
            assertEquals("R75", leftForToday())
        }
    }

    @Test
    fun aTooBigRefundIsNotSaved() {
        showKeypad()
        editGroceries()
        compose.onNodeWithText("Refund").performClick()
        settle()
        type("0")
        save()

        eventually {
            compose.onNodeWithText("Refund from R40").assertIsSelected()
            assertEquals(BigDecimal(40), spendsViewModel.spends.value!!.single().value)
        }
    }

    @Test
    fun turningRefundOffKeepsThePrice() {
        showKeypad()
        editGroceries()
        compose.onNodeWithText("Refund").performClick()
        settle()
        compose.onNodeWithContentDescription("Delete").performClick()
        settle()
        compose.onNodeWithText("Refund from R40").performClick()
        settle()
        save()

        eventually {
            val spend = spendsViewModel.spends.value!!.single()
            assertEquals(40 to 0, spend.value.toInt() to spend.refunded.toInt())
        }
    }

    @Test
    fun historyShowsTheRefund() {
        show { History() }
        eventually { compose.onNodeWithText("Groceries").assertIsDisplayed() }
        spendsViewModel.refundSpent(spendsViewModel.spends.value!!.single(), BigDecimal(15))

        eventually { compose.onNodeWithText("R15 of R40 refunded").assertIsDisplayed() }
    }

    /** Moves the budget's start back, as if it was set up yesterday. */
    private fun startYesterday() {
        waitFor {
            context.budgetDataStore.edit {
                it[startPeriodDateStoreKey] = LocalDate.now().minusDays(1).toDate().time
            }
        }
        spendsViewModel.startPeriodDate.await()
    }

    @Test
    fun logsASpendForYesterday() {
        startYesterday()
        showKeypad()
        compose.onNodeWithText("Today").assertIsNotSelected()
        ViewModelProvider(owner)[EditorViewModel::class.java].spendDay.value =
            LocalDate.now().minusDays(1)
        settle()
        compose.onNodeWithText("Yesterday").assertIsSelected()
        type("200")
        // 100 - 200 / 10 days - 40 spent today, shown before saving
        eventually { assertEquals("R40", leftForToday()) }
        save()

        eventually {
            val spend = spendsViewModel.spends.value!!.single { it.value.toInt() == 200 }
            assertEquals(LocalDate.now().minusDays(1), spend.date.toLocalDate())
            assertEquals("R40", leftForToday())
            // The next one is for today again
            compose.onNodeWithText("Today").assertIsNotSelected()
        }
    }

    @Test
    fun noOtherDayToPickOnTheFirstDay() {
        showKeypad()
        compose.onNodeWithText("Money in").assertIsDisplayed()
        compose.onNodeWithText("Today").assertDoesNotExist()
    }

    @Test
    fun fillsInAUsualSpend() {
        showKeypad()
        repeat(3) {
            spendsViewModel.addSpent(Transaction(TransactionType.SPENT, BigDecimal(5), Date(), "Bread"))
        }
        // Not often enough
        spendsViewModel.addSpent(Transaction(TransactionType.SPENT, BigDecimal(7), Date(), "Milk"))
        eventually { compose.onNodeWithText("R5 Bread").assertIsDisplayed() }
        compose.onNodeWithText("R7 Milk").assertDoesNotExist()

        compose.onNodeWithText("R5 Bread").performClick()
        settle()
        // Only filled in so far. 100 - 40 - 15 - 7 - 5
        eventually { assertEquals("R33", leftForToday()) }
        assertEquals(5, spendsViewModel.spends.value!!.size)
        save()

        eventually {
            val last = spendsViewModel.spends.value!!.last()
            assertEquals(6, spendsViewModel.spends.value!!.size)
            assertEquals(BigDecimal(5) to "Bread", last.value to last.comment)
        }
    }

    @Test
    fun aTagCanBeTakenOff() {
        showKeypad()
        type("5")
        compose.onNodeWithText("Groceries").performClick()
        settle()
        compose.onNodeWithContentDescription("Remove the tag").performClick()
        settle()
        save()

        eventually {
            assertEquals(listOf("Groceries", ""), spendsViewModel.spends.value!!.map { it.comment })
        }
    }

    @Test
    fun aLongListOfTagsScrolls() {
        showKeypad()
        (10..40).forEach {
            spendsViewModel.addSpent(Transaction(TransactionType.SPENT, BigDecimal(1), Date(), "Tag $it"))
        }
        eventually { assertEquals(32, spendsViewModel.tags.await().size) }
        type("5")
        compose.onNode(hasContentDescription("Pick a tag")).performClick()
        eventually { compose.onAllNodes(hasScrollToIndexAction()).onLast().assertIsDisplayed() }
        val list = compose.onAllNodes(hasScrollToIndexAction()).onLast()
        val before = visibleTags()
        list.performTouchInput { swipeUp() }

        eventually {
            assertTrue(visibleTags().isNotEmpty())
            assertNotEquals(before, visibleTags())
        }
        val tag = visibleTags().last()
        compose.onAllNodesWithText(tag).onLast().performClick()
        settle()
        assertEquals(tag, compose.onNode(hasSetTextAction() and hasText(tag)).fetchSemanticsNode()
            .config[SemanticsProperties.EditableText].text)
    }

    private fun visibleTags() = compose.onAllNodes(hasScrollToIndexAction()).onLast()
        .onChildren().fetchSemanticsNodes()
        .mapNotNull { it.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { text -> text.text } }

    @Test
    fun addsUpOnTheKeypad() {
        showKeypad()
        type("15+20")
        compose.onNodeWithText("15 + 20 = R35").assertIsDisplayed()
        // 100 - 40 - 35, as one spend
        eventually { assertEquals("R25", leftForToday()) }

        // Back to 15, then on to 15 + 5 with nothing after the last plus
        repeat(3) { compose.onNodeWithContentDescription("Delete").performClick(); settle() }
        compose.onNodeWithText("15 +", substring = true).assertDoesNotExist()
        type("+5+")
        compose.onNodeWithText("15 + 5 = R20").assertIsDisplayed()
        save()

        eventually {
            assertEquals(20, spendsViewModel.spends.value!!.last().value.toInt())
            assertEquals(2, spendsViewModel.spends.value!!.size)
            assertEquals(emptyList<BigDecimal>(), ViewModelProvider(owner)[EditorViewModel::class.java].addends.value)
        }
    }

    @Test
    fun addingToAnOldSpendKeepsIt() {
        showKeypad()
        editGroceries()
        type("+")
        // Not the button that deletes it
        compose.onNodeWithContentDescription("Save").assertIsDisplayed()
        type("15")
        save()

        // 40 + 15
        eventually { assertEquals(55, spendsViewModel.spends.value!!.single().value.toInt()) }
    }

    @Test
    fun logsCaloriesApartFromMoney() {
        waitFor { calories.setTarget(2000) }
        // Yesterday doesn't count for today
        dao.insertCalories(Calories(1900, "Cake", LocalDate.now().minusDays(1).toDate()))
        showKeypad()
        compose.onNodeWithText("Calories").assertIsNotSelected().performClick()
        settle()
        compose.onNodeWithText("Money in").assertDoesNotExist()
        type("300+95")
        // 2000 - 395
        eventually { compose.onNodeWithText("605 kcal", substring = true).assertIsDisplayed() }
        save()

        eventually {
            assertEquals(listOf(1900, 395), dao.getAllCalories().map { it.value })
            // The next amount is a spend again, and no money is gone
            compose.onNodeWithText("Calories").assertIsNotSelected()
            assertEquals("R60", leftForToday())
            assertEquals(1, spendsViewModel.spends.value!!.size)
        }
    }

    @Test
    fun fillsInTheUsualFood() {
        waitFor {
            calories.setTarget(2000)
            repeat(3) { calories.log(BigDecimal(95), "Apple") }
        }
        showKeypad()
        compose.onNodeWithText("95 kcal Apple").assertDoesNotExist()
        compose.onNodeWithText("Calories").performClick()
        settle()
        eventually { compose.onNodeWithText("95 kcal Apple").assertIsDisplayed() }
        compose.onNodeWithText("95 kcal Apple").performClick()
        settle()
        // 2000 - 3 * 95 - 95
        eventually { compose.onNodeWithText("620 kcal", substring = true).assertIsDisplayed() }
        save()

        eventually { assertEquals(4, dao.getAllCalories().size) }
    }

    @Test
    fun noCaloriesUnlessAskedFor() {
        showKeypad()
        compose.onNodeWithText("Calories").assertDoesNotExist()
    }

    /** Where the only spend is over the next ten seconds: furthest left, furthest right, and at the end. */
    private fun watchTheSpend(): List<Float> {
        val seen = (1..200).map {
            shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(50)
            compose.onNodeWithText("Groceries", useUnmergedTree = true).getUnclippedBoundsInRoot().left.value
        }

        return listOf(seen.min(), seen.max(), seen.last())
    }

    @Test
    fun theNewestSpendShowsThatItSlides() {
        runBlocking { context.settingsDataStore.edit { it.remove(TUTORS.SWIPE_EDIT_SPENT.key) } }
        show { History() }
        val still = 32f

        // 18% of 360 to both sides, and back. There's only one spend, which the old demo didn't manage.
        val (left, right, end) = watchTheSpend()
        assertEquals(still - 64.8f, left, 1f)
        assertEquals(still + 64.8f, right, 1f)
        assertEquals(still, end, 0.5f)
        // It only shows it, and doesn't do it
        assertEquals(1, spendsViewModel.spends.value!!.size)
    }

    @Test
    fun noDemoForSomeoneWhoHasSwiped() {
        runBlocking {
            context.settingsDataStore.edit { it[TUTORS.SWIPE_EDIT_SPENT.key] = TUTORIAL_STAGE.PASSED.name }
        }
        show { History() }
        settle()

        assertEquals(listOf(32f, 32f, 32f), watchTheSpend())
    }

    @Test
    fun splitsWhatIsTyped() {
        showKeypad()
        compose.onNodeWithText("Split").assertDoesNotExist()
        type("100+20")
        compose.onNodeWithText("Split").performClick()
        settle()
        repeat(3) {
            compose.onNodeWithContentDescription("One person more").performClick()
            settle()
        }
        compose.onNodeWithText("10%").performClick()
        settle()
        // 120 and a tip of 12, for four
        compose.onNodeWithText("R33 for you").assertIsDisplayed()
        compose.onNodeWithText("Use this").performClick()
        settle()
        // Nothing is saved by itself
        assertEquals(1, spendsViewModel.spends.value!!.size)
        save()

        eventually {
            assertEquals(BigDecimal("33.00"), spendsViewModel.spends.value!!.last().value.setScale(2))
        }
    }

    @Test
    fun aScreenReaderCanRemoveASpend() {
        show { History() }
        settle()

        val actions = compose.onNodeWithText("Groceries").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf("Edit", "Delete"), actions.map { it.label })

        compose.runOnUiThread { actions.last().action() }
        eventually { assertTrue(spendsViewModel.spends.value!!.isEmpty()) }
    }

    @Test
    fun swipingEndsTheDemoForGood() {
        runBlocking { context.settingsDataStore.edit { it.remove(TUTORS.SWIPE_EDIT_SPENT.key) } }
        show { History() }

        compose.onNodeWithText("Groceries").performTouchInput { swipeLeft(startX = right, endX = right - 900f) }

        eventually {
            assertTrue(spendsViewModel.spends.value!!.isEmpty())
            val stored = SettingsRepository(context).getTutorialStage(TUTORS.SWIPE_EDIT_SPENT).asLiveData()
            // The list is still open
            assertEquals(TUTORIAL_STAGE.PASSED, stored.await())
        }
    }
}

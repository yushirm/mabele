package com.danilkinkin.buckwheat.home

import android.content.Context
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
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
import com.danilkinkin.buckwheat.ai.AI_SHEET
import com.danilkinkin.buckwheat.ai.AiViewModel
import com.danilkinkin.buckwheat.ai.CHECK_LIST_SHEET
import com.danilkinkin.buckwheat.ai.ListProblem
import com.danilkinkin.buckwheat.analytics.ALL_CARDS
import com.danilkinkin.buckwheat.analytics.ANALYTICS_SHEET
import com.danilkinkin.buckwheat.analytics.SUMMARY_CARDS_SHEET
import com.danilkinkin.buckwheat.analytics.SUMMARY_PICTURE_SHEET
import com.danilkinkin.buckwheat.analytics.SummaryCard
import com.danilkinkin.buckwheat.analytics.WHOLE_PERIOD_SHEET
import com.danilkinkin.buckwheat.await
import com.danilkinkin.buckwheat.backup.AutoBackup
import com.danilkinkin.buckwheat.backup.AutoBackupViewModel
import com.danilkinkin.buckwheat.backup.BackupRepository
import com.danilkinkin.buckwheat.backup.BackupViewModel
import com.danilkinkin.buckwheat.bank.BANK_SHEET
import com.danilkinkin.buckwheat.bills.BILLS_SHEET
import com.danilkinkin.buckwheat.bills.Bill
import com.danilkinkin.buckwheat.bills.HowOften
import com.danilkinkin.buckwheat.budgetDataStore
import com.danilkinkin.buckwheat.budgets.BUDGETS_SHEET
import com.danilkinkin.buckwheat.buy.CAN_I_BUY_SHEET
import com.danilkinkin.buckwheat.buy.Wish
import com.danilkinkin.buckwheat.calendar.CALENDAR_SHEET
import com.danilkinkin.buckwheat.calories.CALORIES_SHEET
import com.danilkinkin.buckwheat.calories.CaloriesViewModel
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.DayShares
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.PathState
import com.danilkinkin.buckwheat.data.Repeat
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.data.entities.Calories
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.di.CaloriesRepository
import com.danilkinkin.buckwheat.di.DatabaseModule
import com.danilkinkin.buckwheat.di.GetCurrentDateUseCase
import com.danilkinkin.buckwheat.di.SettingsRepository
import com.danilkinkin.buckwheat.di.SpendsRepository
import com.danilkinkin.buckwheat.di.finishPeriodDateStoreKey
import com.danilkinkin.buckwheat.di.lastChangeDailyBudgetDateStoreKey
import com.danilkinkin.buckwheat.di.startPeriodDateStoreKey
import com.danilkinkin.buckwheat.editor.EditorViewModel
import com.danilkinkin.buckwheat.finishSaving
import com.danilkinkin.buckwheat.goals.GOALS_SHEET
import com.danilkinkin.buckwheat.goals.Goal
import com.danilkinkin.buckwheat.groups.GROUPS_SHEET
import com.danilkinkin.buckwheat.groups.TagGroup
import com.danilkinkin.buckwheat.history.FIND_SPENDS_SHEET
import com.danilkinkin.buckwheat.lock.AppLock
import com.danilkinkin.buckwheat.lock.LockViewModel
import com.danilkinkin.buckwheat.owed.OWED_SHEET
import com.danilkinkin.buckwheat.payday.PAYDAY_SHEET
import com.danilkinkin.buckwheat.quick.QUICK_SHEET
import com.danilkinkin.buckwheat.quick.ShopTag
import com.danilkinkin.buckwheat.reminder.Reminder
import com.danilkinkin.buckwheat.reminder.ReminderViewModel
import com.danilkinkin.buckwheat.settings.SETTINGS_SHEET
import com.danilkinkin.buckwheat.shop.BASKET_SHEET
import com.danilkinkin.buckwheat.shop.BasketItem
import com.danilkinkin.buckwheat.shop.CHEAPER_SHEET
import com.danilkinkin.buckwheat.swap.SWAP_SHEET
import com.danilkinkin.buckwheat.taglook.TagLook
import com.danilkinkin.buckwheat.ui.BuckwheatTheme
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.util.toLocalDate
import com.danilkinkin.buckwheat.waitFor
import com.danilkinkin.buckwheat.wallet.DAYS_SHEET
import com.danilkinkin.buckwheat.wallet.REPEAT_SHEET
import com.danilkinkin.buckwheat.wallet.WALLET_SHEET
import com.danilkinkin.buckwheat.whatif.WHAT_IF_SHEET
import com.danilkinkin.buckwheat.year.YEAR_SHEET
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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
import java.time.format.DateTimeFormatter
import java.util.Date

/** Opens the real sheets, because a screen that works by itself can still crash inside one. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rZA-w360dp-h733dp-xhdpi")
class SheetsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dao = Room.inMemoryDatabaseBuilder(context, DatabaseModule::class.java)
        .allowMainThreadQueries()
        .build()
        .transactionDao()
    private val repository = SpendsRepository(context, dao, GetCurrentDateUseCase())
    private val settings = SettingsRepository(context)
    private val calories = CaloriesRepository(context, dao, GetCurrentDateUseCase())
    private val lock = AppLock(context, settings)
    private lateinit var spendsViewModel: SpendsViewModel
    private lateinit var appViewModel: AppViewModel
    private lateinit var aiViewModel: AiViewModel

    private val owner = object : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }

    // 1000 for 10 days, and today is the fourth. 90 was spent on each of the days before.
    @Before
    fun setUp() {
        val start = LocalDate.now().minusDays(3)

        runBlocking {
            context.budgetDataStore.edit { it.clear() }
            repository.changeDisplayCurrency(ExtendCurrency.getInstance("ZAR"))
            repository.setBudget(BigDecimal(1000), LocalDate.now().plusDays(6).toDate())
            context.budgetDataStore.edit { it[startPeriodDateStoreKey] = start.toDate().time }
            for (day in 0L..2L) {
                dao.insert(
                    Transaction(TransactionType.SET_DAILY_BUDGET, BigDecimal(100), start.plusDays(day).toDate())
                )
                repository.addSpent(
                    Transaction(TransactionType.SPENT, BigDecimal(90), start.plusDays(day).toDate(), "Lunch")
                )
            }
        }
    }

    @After
    fun tearDown() = finishSaving(context, listOf(spendsViewModel))

    private fun settle() = repeat(10) {
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(20)
        compose.mainClock.advanceTimeBy(200)
    }

    /** Saving takes as long as it takes, and that's longer on a busy machine. */
    private fun settleUntil(done: () -> Boolean) {
        repeat(20) {
            settle()
            if (done()) return
        }
        error("Still not there")
    }

    /** performScrollTo never comes back while the clock is paused, so this swipes. */
    private fun scrollTo(text: String): SemanticsNodeInteraction {
        val node = compose.onNodeWithText(text)

        for (attempt in 1..10) {
            if (runCatching { node.assertIsDisplayed() }.isSuccess) break
            compose.onAllNodes(hasScrollAction()).onLast().performTouchInput {
                swipeUp(startY = height * 0.7f, endY = height * 0.4f)
            }
            settle()
        }

        return node
    }

    private fun show(sheet: String) {
        val provider = ViewModelProvider(owner, viewModelFactory {
            initializer { SpendsViewModel(SavedStateHandle(), repository) }
            initializer { AppViewModel(SavedStateHandle(), SettingsRepository(context)) }
            initializer { EditorViewModel(SavedStateHandle()) }
            initializer { BackupViewModel(BackupRepository(context, dao), SettingsRepository(context)) }
            initializer { CaloriesViewModel(calories) }
            initializer { AiViewModel(context, repository) }
            initializer { LockViewModel(lock) }
            initializer { ReminderViewModel(settings, Reminder(context, settings, repository)) }
            initializer {
                AutoBackupViewModel(context, settings, AutoBackup(context, BackupRepository(context, dao), settings))
            }
        })
        spendsViewModel = provider[SpendsViewModel::class.java]
        appViewModel = provider[AppViewModel::class.java]
        provider[EditorViewModel::class.java]
        provider[BackupViewModel::class.java]
        provider[LockViewModel::class.java]
        provider[ReminderViewModel::class.java]
        provider[CaloriesViewModel::class.java]
        aiViewModel = provider[AiViewModel::class.java]
        provider[AutoBackupViewModel::class.java]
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

    @Test
    fun dayByDay() {
        show(WHOLE_PERIOD_SHEET)

        compose.onNodeWithText("Day by day").assertIsDisplayed()
        compose.onAllNodesWithText("R90 of R100").onFirst().assertIsDisplayed()
        compose.onNodeWithText("Today").assertIsDisplayed()
    }

    @Test
    fun paydayPlan() {
        runBlocking { repository.changeGoals { it + Goal("Laptop", BigDecimal(900)) } }
        show(PAYDAY_SHEET)
        val fields = compose.onAllNodes(hasSetTextAction())

        fields[0].performTextReplacement("900")
        settle()
        fields[1].performTextReplacement("100")
        fields[2].performTextReplacement("1000")
        settle()
        // 900 - 100 - 1000
        scrollTo("That's everything that came in, and R200 more").assertIsDisplayed()
        scrollTo("Start this budget").assertIsNotEnabled()
    }

    @Test
    fun startsFromThePaydayPlan() {
        show(PAYDAY_SHEET)
        compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("930")
        settle()
        scrollTo("R930 is for the days").assertIsDisplayed()

        scrollTo("Start this budget").performClick()

        settleUntil { spendsViewModel.budget.value?.compareTo(BigDecimal(930)) == 0 }
        settleUntil { appViewModel.sheetStates.value!!.isEmpty() }
        assertEquals(LocalDate.now(), spendsViewModel.startPeriodDate.await()!!.toLocalDate())
    }

    @Test
    fun groupsOfTags() {
        show(GROUPS_SHEET)
        settleUntil { compose.onAllNodesWithText("Add a group").fetchSemanticsNodes().isNotEmpty() }

        compose.onNodeWithText("Add a group").performClick()
        settle()
        compose.onNode(hasSetTextAction()).performTextReplacement("Food")
        compose.onNodeWithText("Lunch").performClick()
        settle()
        compose.onNodeWithText("Save").performClick()

        spendsViewModel.tagGroups.observeForever { }
        settleUntil { spendsViewModel.tagGroups.value == listOf(TagGroup("Food", listOf("Lunch"))) }
        compose.onNodeWithText("Food").assertIsDisplayed()
    }

    @Test
    fun pictureOfTheSummary() {
        show(SUMMARY_PICTURE_SHEET)

        // 270 of 1000, and percents until someone asks for more
        compose.onNodeWithText("27%").assertIsDisplayed()
        compose.onNodeWithText("100%").assertIsDisplayed()
        compose.onNodeWithText("R270").assertDoesNotExist()

        compose.onNodeWithText("Show the amounts").performClick()
        settle()
        compose.onNodeWithText("spent of", substring = true).assertIsDisplayed()
        compose.onAllNodesWithText("R270").assertCountEquals(2)
    }

    @Test
    fun calendarOfEverything() {
        val bill = Bill("Rent", BigDecimal(100), LocalDate.now(), HowOften.MONTH)
        runBlocking { repository.addBill(bill) }
        show(CALENDAR_SHEET)
        settleUntil { compose.onAllNodesWithText("Rent").fetchSemanticsNodes().isNotEmpty() }

        // Today is picked, and has only the bill
        compose.onNodeWithText("Bills and savings").assertIsDisplayed()
        compose.onNodeWithContentDescription("The month after").performClick()
        settle()

        // The budget is over by then, and the bill comes again
        val next = LocalDate.now().plusMonths(1)
        compose.onNodeWithText("R0 spent").assertIsDisplayed()
        compose.onNodeWithContentDescription(
            next.format(DateTimeFormatter.ofPattern("d MMMM")) + ", Bills and subscriptions",
        ).assertExists()
    }

    @Test
    fun whatIsInABar() {
        runBlocking { repository.setTagLimit("Lunch", BigDecimal(300)) }
        show(ANALYTICS_SHEET)

        // The bar of the limit
        scrollTo("R270 of R300").performClick()
        settle()

        compose.onNodeWithText("3 spends, R270").assertIsDisplayed()
        compose.onAllNodesWithText("R90").assertCountEquals(3)
    }

    @Test
    fun whatIf() {
        show(WHAT_IF_SHEET)

        // 730 left for 6 days after today: 121, and 730 - 6 * 121 = 4
        compose.onNodeWithText("R121").assertIsDisplayed()
        compose.onNodeWithText("You have R4 left", substring = true).assertIsDisplayed()

        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
            .performSemanticsAction(SemanticsActions.SetProgress) { it(150f) }
        settle()
        // 730 - 6 * 150
        compose.onNodeWithText("You'd need R170 more.", substring = true).assertIsDisplayed()
    }

    @Test
    fun payingInParts() {
        show(CAN_I_BUY_SHEET)
        val (price, name) = compose.onAllNodes(hasSetTextAction()).let { it[0] to it[1] }
        price.performTextReplacement("89.99")
        name.performTextReplacement("Shoes")
        settle()

        scrollTo("Pay for it in parts").performClick()
        settle()
        // 89.99 / 3, rounded up, three times
        compose.onNodeWithText("That's R90 in all").assertExists()
        compose.onNodeWithText("Save").performClick()

        spendsViewModel.bills.observeForever { }
        settleUntil {
            spendsViewModel.bills.value ==
                    listOf(Bill("Shoes", BigDecimal("30.00"), LocalDate.now(), HowOften.MONTH, times = 3))
        }
    }

    @Test
    fun pickingTheSummary() {
        show(SUMMARY_CARDS_SHEET)
        appViewModel.summaryCards.observeForever { }

        compose.onNodeWithContentDescription("Move Habits up").performClick()
        settleUntil { appViewModel.summaryCards.value!![1].card == SummaryCard.HABITS }
        compose.onAllNodes(isToggleable()).onFirst().performClick()
        settleUntil { !appViewModel.summaryCards.value!!.first().isShown }

        scrollTo("Put it back as it was").performClick()
        settleUntil { appViewModel.summaryCards.value == ALL_CARDS }
    }

    @Test
    fun emojiForATag() {
        show(FIND_SPENDS_SHEET)
        compose.onNodeWithText("Lunch").performClick()
        settle()
        compose.onNodeWithContentDescription("Change this tag").performClick()
        settle()

        // The name, two limits and then this
        compose.onAllNodes(hasSetTextAction())[4].performTextReplacement("\uD83C\uDF54")
        compose.onNodeWithContentDescription("Colour 3").performClick()
        settle()
        compose.onNodeWithText("Save").performClick()

        spendsViewModel.tagLooks.observeForever { }
        settleUntil { spendsViewModel.tagLooks.value == listOf(TagLook("Lunch", "\uD83C\uDF54", 2)) }
    }

    @Test
    fun twoPhones() {
        show(SWAP_SHEET)

        compose.onNodeWithText("Send my spends").assertIsDisplayed()
        compose.onNodeWithText("Open the other phone's file").assertIsDisplayed()
    }

    @Test
    fun closesWhenItGoesToTheOtherBudget() {
        runBlocking {
            repository.addBudget("Trip", BigDecimal(500), LocalDate.now().plusDays(3).toDate())
            repository.finishBudget(Date())
        }
        show(ANALYTICS_SHEET)
        settleUntil { spendsViewModel.periodFinished.value == true }

        // It's the first one again, and its summary is a lot longer
        compose.onNodeWithText("Close it and go to Everyday").performClick()
        settleUntil { spendsViewModel.budget.value?.compareTo(BigDecimal(1000)) == 0 }

        settleUntil { appViewModel.sheetStates.value!!.isEmpty() }
        compose.onNodeWithText("Analytics").assertDoesNotExist()
    }

    @Test
    fun findASpend() {
        show(FIND_SPENDS_SHEET)
        // 3 * 90
        compose.onNodeWithText("Lunch").assertIsDisplayed()
        compose.onNodeWithText("R270").assertIsDisplayed()

        compose.onNode(hasSetTextAction()).performTextReplacement("lun")
        settle()

        // 3 * 90
        compose.onNodeWithText("3 spends, R270").assertIsDisplayed()

        compose.onNode(hasSetTextAction()).performTextReplacement("nope")
        settle()
        compose.onNodeWithText("Nothing found").assertIsDisplayed()
    }

    @Test
    fun loggingASpendAgain() {
        show(FIND_SPENDS_SHEET)
        compose.onNode(hasSetTextAction()).performTextReplacement("lun")
        settle()

        compose.onAllNodesWithText("R90", substring = true).onFirst().performClick()
        settle()

        // On the keypad, but not saved
        val editor = ViewModelProvider(owner)[EditorViewModel::class.java]
        assertEquals("90", editor.rawSpentValue.value)
        assertEquals("Lunch", editor.currentComment.value)
        assertEquals(3, spendsViewModel.spends.value!!.size)
        assertEquals(emptyMap<String, PathState>(), appViewModel.sheetStates.value)
    }

    @Test
    fun canIBuyIt() {
        show(CAN_I_BUY_SHEET)
        val (price, name) = compose.onAllNodes(hasSetTextAction()).let { it[0] to it[1] }

        // 730 left. Today got 1000 / 7 = 142.86, and lost 3 * 90 / 7 = 38.58 for the days before.
        price.performTextReplacement("60")
        settle()
        compose.onNodeWithText("Yes").assertIsDisplayed()
        compose.onNodeWithText("left for the rest of the day", substring = true).assertIsDisplayed()

        price.performTextReplacement("800")
        settle()
        // 800 - 730
        compose.onNodeWithText("that's R70 short", substring = true).assertIsDisplayed()

        name.performTextReplacement("Headphones")
        settle()
        compose.onNodeWithText("Keep for later").performClick()
        settleUntil { spendsViewModel.wishes.value == listOf(Wish("Headphones", BigDecimal("800.00"), LocalDate.now())) }
        compose.onNodeWithText("More than you have left").assertIsDisplayed()

        compose.onNodeWithText("Headphones").performClick()
        settle()
        compose.onNodeWithText("Log it").performClick()
        settle()
        val editor = ViewModelProvider(owner)[EditorViewModel::class.java]
        assertEquals("800" to "Headphones", editor.rawSpentValue.value to editor.currentComment.value)
        assertEquals(emptyMap<String, PathState>(), appViewModel.sheetStates.value)
    }

    @Test
    fun checkingAList() {
        show(SETTINGS_SHEET)
        val today = LocalDate.now()
        var problem: ListProblem? = null

        // Yesterday's 90 is there already, and one line is from before the budget
        aiViewModel.readText(
            """
            date,amount,tag,type
            ${today.minusDays(9)},15,Old,spend
            ${today.minusDays(1)},90,lunch,spend
            ${today.minusDays(1)},70,Groceries,spend
            $today,25,Coffee,spend
            $today,500,Salary,money in
            yesterday,1,Oops,spend
            """.trimIndent(),
            onRead = { appViewModel.openSheet(PathState(CHECK_LIST_SHEET)) },
            onProblem = { problem = it },
        )
        settleUntil { aiViewModel.toCheck.value != null }
        settle()

        assertEquals(null, problem)
        compose.onNodeWithText("1 is from before", substring = true).assertIsDisplayed()
        compose.onNodeWithText("yesterday,1,Oops,spend").assertIsDisplayed()
        compose.onNodeWithText("You logged this already").assertIsDisplayed()
        compose.onNodeWithText("Groceries").assertIsDisplayed()
        // 70 + 25
        compose.onNodeWithText("R95 spent").assertIsDisplayed()

        compose.onNodeWithText("Add 2").performClick()
        fun spends() = dao.getAllFromAllBudgets().filter { it.type == TransactionType.SPENT }
        settleUntil { spends().size == 5 }

        assertEquals(listOf("Coffee", "Groceries", "Lunch", "Lunch", "Lunch"), spends().map { it.comment }.sorted())
        settleUntil { appViewModel.sheetStates.value!!.isEmpty() }
        assertEquals(null, aiViewModel.toCheck.value)
    }

    @Test
    fun workingWithAnAI() {
        show(AI_SHEET)

        compose.onNodeWithText("Ask about your budget").assertIsDisplayed()
        // Nothing earlier to add
        compose.onAllNodesWithText("Earlier budgets too").assertCountEquals(0)

        var text: String? = null
        aiViewModel.describe(withEarlier = true, onDone = { text = it }, onProblem = { error(it) })
        settleUntil { text != null }
        // 3 * 90
        assertTrue(text, text!!.contains("- Budget: 1000.00\n- Spent: 270.00\n- Left: 730.00"))
    }

    @Test
    fun listThatIsGone() {
        // Android can forget the list, but not that the sheet was open
        show(CHECK_LIST_SHEET)

        compose.onNodeWithText("Nothing to check here", substring = true).assertIsDisplayed()
    }

    @Test
    fun paceInTheSummary() {
        show(ANALYTICS_SHEET)

        // 270 / 3 finished days = 90 a day. 1000 - 90 * 10 = 100.
        scrollTo("At this pace you'll have about R100 left at the end").assertIsDisplayed()
    }

    @Test
    fun settingsHaveTheSwitches() {
        show(SETTINGS_SHEET)

        scrollTo("Evening reminder").assertIsDisplayed()
        scrollTo("Hide amounts outside the app").assertIsDisplayed()
        scrollTo("Automatic backups").assertIsDisplayed()
    }

    @Test
    fun aboutNamesBothMakers() {
        show(SETTINGS_SHEET)

        scrollTo("Mabele on GitHub").assertIsDisplayed()
        compose.onNodeWithText("Made by @yushirm").assertIsDisplayed()
        compose.onNodeWithText("A fork of Buckwheat by @danilkinkin").assertIsDisplayed()
        scrollTo("Support Mabele").assertIsDisplayed()
        scrollTo("Support Buckwheat").assertIsDisplayed()
    }

    @Test
    fun aPhoneWithoutAPinCannotLockTheApp() {
        show(SETTINGS_SHEET)

        scrollTo("Lock the app").performClick()
        settle()

        assertEquals(false, lock.isOn)
    }

    @Test
    fun repeating() {
        show(REPEAT_SHEET)
        compose.onNodeWithText("Every month").performClick()
        settle()

        compose.onNodeWithText("The next one is R1", substring = true).assertIsDisplayed()
        settleUntil { spendsViewModel.repeat.value == Repeat.monthlyAfter(LocalDate.now().plusDays(6)) }

        compose.onNodeWithText("Every 10 days").performClick()
        settleUntil { spendsViewModel.repeat.value == Repeat.Days(10) }
        compose.onNodeWithText("Never").performClick()
        settleUntil { spendsViewModel.repeat.value == null }
    }

    @Test
    fun theNextBudgetStartsWhenTheAppOpens() {
        // It ended yesterday
        runBlocking {
            context.budgetDataStore.edit {
                it[startPeriodDateStoreKey] = LocalDate.now().minusDays(10).toDate().time
                it[finishPeriodDateStoreKey] = LocalDate.now().toDate().time - 1000
                it[lastChangeDailyBudgetDateStoreKey] = LocalDate.now().minusDays(1).toDate().time
            }
            repository.setRepeat(Repeat.Days(10))
        }
        show(WHOLE_PERIOD_SHEET)

        assertEquals(true, spendsViewModel.nextBudgetStarted.value)
        // 1000 / 10 days, the first of them today
        compose.onNodeWithText("R0 of R100").assertIsDisplayed()
        assertEquals(1, spendsViewModel.pastBudgets.await().size)
    }

    @Test
    fun caloriesOfTodayAndEarlier() {
        runBlocking {
            calories.setTarget(2000)
            calories.log(BigDecimal(300), "Porridge")
            calories.log(BigDecimal("94.6"), "Apple")
        }
        val yesterday = LocalDate.now().minusDays(1).toDate()
        dao.insertCalories(Calories(1000, "Lunch", yesterday), Calories(950, "Supper", yesterday))
        show(CALORIES_SHEET)

        compose.onNodeWithText("395 kcal of 2", substring = true).assertIsDisplayed()
        compose.onNodeWithText("950 kcal", substring = true).assertIsDisplayed()

        compose.onAllNodesWithContentDescription("Delete").onFirst().performClick()
        settle()
        assertEquals(listOf("Porridge", "Lunch", "Supper"), dao.getAllCalories().map { it.note })
        appViewModel._snackbarHostState.currentSnackbarData!!.performAction()
        settle()
        assertEquals(4, dao.getAllCalories().size)
    }

    @Test
    fun turningCaloriesOnAsksForYourNumber() {
        show(SETTINGS_SHEET)
        scrollTo("Calories").performClick()
        settle()

        compose.onNode(hasSetTextAction()).performTextReplacement("800")
        settle()
        compose.onNodeWithText("That's very low", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Save").assertIsNotEnabled()

        compose.onNode(hasSetTextAction()).performTextReplacement("2000")
        settle()
        compose.onNodeWithText("Save").assertIsEnabled().performClick()
        settle()
        compose.onNodeWithText("kcal a day", substring = true).assertIsDisplayed()
    }

    @Test
    fun aBasketAddsUp() {
        runBlocking { settings.changeBasket { emptyList() } }
        show(BASKET_SHEET)
        val (price, name) = compose.onAllNodes(hasSetTextAction()).let { it[0] to it[1] }

        price.performTextReplacement("20")
        name.performTextReplacement("Milk")
        settle()
        compose.onNodeWithText("Add").performClick()
        settleUntil { appViewModel.basket.value == listOf(BasketItem("Milk", BigDecimal("20.00"))) }
        price.performTextReplacement("15")
        settle()
        compose.onNodeWithText("Add").performClick()
        settleUntil { appViewModel.basket.value?.size == 2 }

        compose.onNodeWithContentDescription("One more: Milk", useUnmergedTree = true).performClick()
        settleUntil { appViewModel.basket.value?.first()?.count == 2 }
        settle()
        // 2 * 20 + 15
        scrollTo("3 items, R55").assertIsDisplayed()
        compose.onNodeWithText("Yes").assertExists()

        scrollTo("Log it").performClick()
        settleUntil { appViewModel.basket.value?.isEmpty() == true }
        assertEquals("55", ViewModelProvider(owner)[EditorViewModel::class.java].rawSpentValue.value)
        // On the keypad, and not saved
        assertEquals(3, spendsViewModel.spends.value!!.size)
    }

    @Test
    fun whichIsCheaper() {
        show(CHEAPER_SHEET)
        val fields = compose.onAllNodes(hasSetTextAction())

        listOf("45", "500", "60", "750").forEachIndexed { index, text -> fields[index].performTextReplacement(text) }
        settle()

        // 9 and 8 per 100
        scrollTo("The second is 11% cheaper").assertIsDisplayed()
        compose.onNodeWithText("The first: R9 per 100").assertExists()
    }

    @Test
    fun hoursOfWork() {
        runBlocking { settings.setHourlyPay(null) }
        show(CAN_I_BUY_SHEET)
        compose.onAllNodes(hasSetTextAction()).onFirst().performTextReplacement("225")
        settle()
        scrollTo("How long do I work for that?").performClick()
        settle()

        compose.onAllNodes(hasSetTextAction()).onLast().performTextReplacement("100")
        settle()
        compose.onNodeWithText("Save").performClick()
        settleUntil { appViewModel.hourlyPay.value != null }
        settle()
        compose.onNodeWithText("That's 2 hours and 15 minutes of work").assertExists()
        runBlocking { settings.setHourlyPay(null) }
    }

    @Test
    fun savingForSomething() {
        show(GOALS_SHEET)
        compose.onNodeWithText("Add a goal").performClick()
        settle()
        val fields = compose.onAllNodes(hasSetTextAction())
        fields[0].performTextReplacement("Laptop")
        fields[1].performTextReplacement("2000")
        fields[2].performTextReplacement("500")
        settle()
        compose.onNodeWithText("Save").performClick()
        settleUntil { spendsViewModel.goals.value?.size == 1 }
        settle()
        // 2000 - 500
        compose.onNodeWithText("R500 of R2", substring = true).assertExists()

        // 730 left
        compose.onNodeWithText("Put money in").performClick()
        settle()
        compose.onNode(hasSetTextAction()).performTextReplacement("800")
        settle()
        compose.onNodeWithText("That's more than you have left").assertExists()
        compose.onAllNodesWithText("Put money in").onLast().assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextReplacement("70")
        settle()
        compose.onAllNodesWithText("Put money in").onLast().performClick()

        settleUntil { spendsViewModel.setAside.value?.size == 1 }
        settle()
        compose.onNodeWithText("R570 of R2", substring = true).assertExists()
        // 270 + 70
        settleUntil { spendsViewModel.spent.value?.compareTo(BigDecimal(340)) == 0 }
    }

    @Test
    fun whoOwesWhom() {
        show(OWED_SHEET)
        compose.onNodeWithText("Add someone").performClick()
        settle()
        val fields = compose.onAllNodes(hasSetTextAction())
        fields[0].performTextReplacement("Thabo")
        fields[1].performTextReplacement("150")
        settle()
        compose.onNodeWithText("Save").performClick()
        settleUntil { spendsViewModel.debts.value?.size == 1 }
        settle()
        compose.onNodeWithText("They owe you R150").assertIsDisplayed()

        compose.onNodeWithText("Thabo").performClick()
        settle()
        compose.onNode(hasSetTextAction()).performTextReplacement("200")
        settle()
        compose.onNodeWithText("Paid back").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextReplacement("50")
        settle()
        compose.onNodeWithText("Paid back").performClick()
        // 1000 + 50
        settleUntil { spendsViewModel.budget.value?.compareTo(BigDecimal(1050)) == 0 }
        settle()
        compose.onNodeWithText("They owe you R100").assertIsDisplayed()
    }

    @Test
    fun loggingFaster() {
        show(QUICK_SHEET)
        // Lunch was 90 three times
        compose.onNodeWithText("Add R90 Lunch").performClick()
        settleUntil { spendsViewModel.favourites.value?.size == 1 }
        settle()
        compose.onNodeWithText("R90 Lunch").assertIsDisplayed()
        compose.onAllNodesWithText("Add R90 Lunch").assertCountEquals(0)

        scrollTo("Add a shop").performClick()
        settle()
        val fields = compose.onAllNodes(hasSetTextAction())
        fields[0].performTextReplacement("KAUAI")
        fields[1].performTextReplacement("Lunch")
        settle()
        compose.onNodeWithText("Save").performClick()
        settleUntil { spendsViewModel.shopTags.value == listOf(ShopTag("KAUAI", "Lunch")) }
        settle()
        scrollTo("KAUAI").assertIsDisplayed()
    }

    @Test
    fun aYearInMoney() {
        show(YEAR_SHEET)

        // 3 * 90, and everything is in the last few days, so it can be in two years
        compose.onNodeWithText("Your year").assertIsDisplayed()
        compose.onNodeWithText("Where most of it went").assertExists()
        compose.onNodeWithText("The biggest: R90, Lunch", substring = true).assertExists()
    }

    @Test
    fun weekendsAndABuffer() {
        show(DAYS_SHEET)
        compose.onAllNodes(hasSetTextAction()).onFirst().performTextReplacement("70")
        settle()
        compose.onAllNodesWithText("Save").onFirst().performClick()
        settleUntil { spendsViewModel.kept.value?.size == 1 }
        settle()
        scrollTo("R70 kept back now").assertIsDisplayed()

        compose.onAllNodes(hasSetTextAction())[1].performTextReplacement("71")
        settle()
        compose.onNodeWithText("Use it").assertIsNotEnabled()
        compose.onAllNodes(hasSetTextAction())[1].performTextReplacement("20")
        settle()
        scrollTo("Use it").performClick()
        settleUntil { spendsViewModel.kept.value?.single()?.value?.compareTo(BigDecimal(50)) == 0 }

        compose.onNodeWithText("2 times a weekday").performClick()
        settleUntil { spendsViewModel.dayShares.value == DayShares(BigDecimal(2)) }
    }

    @Test
    fun goingForNoSpendDays() {
        show(DAYS_SHEET)
        scrollTo("How many days")
        compose.onAllNodes(hasSetTextAction()).onLast().performTextReplacement("3")
        settle()
        compose.onAllNodesWithText("Save").onLast().performClick()
        settleUntil { spendsViewModel.noSpendTarget.value == 3 }

        appViewModel.openSheet(PathState(ANALYTICS_SHEET))
        settle()
        // Spent on all three days before today, so six are left and today
        scrollTo("7 days left to do it").assertIsDisplayed()
        compose.onNodeWithText("0 of 3").assertExists()
    }

    @Test
    fun changingSeveralAtOnce() {
        show(FIND_SPENDS_SHEET)
        compose.onNode(hasSetTextAction()).performTextReplacement("lun")
        settle()
        compose.onNodeWithText("Change several").performClick()
        settle()
        compose.onNodeWithText("0 spends picked").assertIsDisplayed()
        compose.onNodeWithText("Delete").assertIsNotEnabled()

        // Picks it, and doesn't put it on the keypad
        compose.onAllNodesWithText("R90", substring = true).onFirst().performClick()
        settle()
        compose.onNodeWithText("1 spend picked").assertIsDisplayed()
        compose.onNodeWithText("All of them").performClick()
        settle()
        compose.onNodeWithText("3 spends picked").assertIsDisplayed()

        compose.onNodeWithText("Delete").performClick()
        settleUntil { dao.getAllFromAllBudgets().none { it.type == TransactionType.SPENT } }
        settle()
        compose.onNodeWithText("Nothing found").assertIsDisplayed()
    }

    @Test
    fun comparingWithTheBank() {
        show(BANK_SHEET)
        // 1000 - 3 * 90
        compose.onNodeWithText("Should be there: R730").assertIsDisplayed()

        fun type(amount: String) {
            compose.onNode(hasSetTextAction()).performTextReplacement(amount)
            settle()
        }
        type("730")
        compose.onNodeWithText("It matches!").assertIsDisplayed()

        // Money that has nothing to do with the budget
        type("930")
        compose.onNodeWithText("Your bank has R200 more").assertIsDisplayed()
        compose.onNodeWithText("Don't count it").performClick()
        settleUntil { spendsViewModel.bankAccount.value!!.notCounted.compareTo(BigDecimal(200)) == 0 }
        compose.onNodeWithText("It matches!").assertIsDisplayed()

        type("885")
        compose.onNodeWithText("Your bank has R45 less").assertIsDisplayed()
        compose.onNodeWithText("Log a spend").performClick()
        settle()

        // On the keypad, to pick a tag
        val editor = ViewModelProvider(owner)[EditorViewModel::class.java]
        assertEquals("45", editor.rawSpentValue.value)
        assertEquals(false, editor.isMoneyIn.value)
        assertEquals(emptyMap<String, PathState>(), appViewModel.sheetStates.value)
    }

    @Test
    fun billsComeOffOnTheDayIfYouLike() {
        val inThreeDays = LocalDate.now().plusDays(3)
        runBlocking {
            settings.setBillsOnTheDay(false)
            repository.addBill(Bill("Rent", BigDecimal(140), inThreeDays, HowOften.ONCE))
        }
        show(WALLET_SHEET)
        val daily = spendsViewModel.dailyBudget.value

        // 1000 - 3 * 90 - 140
        compose.onNodeWithText("590", substring = true).assertIsDisplayed()
        compose.onNodeWithText("is for bills", substring = true).assertDoesNotExist()

        appViewModel.openSheet(PathState(BILLS_SHEET))
        settle()
        scrollTo("Take bills off on the day").performClick()
        settleUntil { appViewModel.isBillsOnTheDay.value == true }
        appViewModel.closeSheet(BILLS_SHEET)
        settle()

        compose.onNodeWithText("730", substring = true).assertIsDisplayed()
        compose.onNodeWithText("R140 of it is for bills").assertIsDisplayed()
        // Only what's shown
        assertEquals(daily, spendsViewModel.dailyBudget.value)
        waitFor { assertEquals(BigDecimal("590.00"), repository.howMuchBudgetRest()) }

        // The same there, and the bank still agrees
        appViewModel.openSheet(PathState(BUDGETS_SHEET))
        settle()
        compose.onNodeWithText("R730 left until", substring = true).assertIsDisplayed()
        appViewModel.closeSheet(BUDGETS_SHEET)
        appViewModel.openSheet(PathState(BANK_SHEET))
        settle()
        compose.onNodeWithText("Should be there: R730").assertIsDisplayed()

        waitFor { settings.setBillsOnTheDay(false) }
    }

    @Test
    fun aSecondBudget() {
        // Opened from there, and it's still open behind it
        show(WALLET_SHEET)
        appViewModel.openSheet(PathState(BUDGETS_SHEET))
        settle()
        // The screen behind it does, in the app
        spendsViewModel.budgetName.observeForever { }
        spendsViewModel.parked.observeForever { }
        // 1000 - 3 * 90
        compose.onNodeWithText("R730 left until", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Add a budget").performClick()
        settle()
        compose.onNode(hasSetTextAction() and hasText("Name")).performTextReplacement("Holiday")
        compose.onNode(hasSetTextAction() and hasText("How much?")).performTextReplacement("700")
        settle()
        compose.onNodeWithText("Save").performClick()
        settleUntil { spendsViewModel.budgetName.value == "Holiday" && spendsViewModel.budget.value == BigDecimal("700.00") }
        // 7 days
        settleUntil { spendsViewModel.dailyBudget.value == BigDecimal("100.00") }
        assertEquals(emptyMap<String, PathState>(), appViewModel.sheetStates.value)

        appViewModel.openSheet(PathState(BUDGETS_SHEET))
        settle()
        compose.onNodeWithText("Everyday").performClick()
        settleUntil { spendsViewModel.budget.value == BigDecimal("1000.00") }
        settleUntil { spendsViewModel.parked.value?.singleOrNull()?.name == "Holiday" }
    }

    @Test
    fun aShoppingList() {
        runBlocking { settings.changeBasket { emptyList() } }
        show(BASKET_SHEET)
        // The sheet is closed by the time these are saved
        spendsViewModel.prices.observeForever { }
        val (price, name) = compose.onAllNodes(hasSetTextAction()).let { it[0] to it[1] }

        name.performTextReplacement("Milk")
        settle()
        scrollTo("Put it on the list for later").performClick()
        settleUntil { spendsViewModel.shoppingList.value == listOf("Milk") }
        settle()

        // In the shop: only the price is left to type
        scrollTo("Tap when it's in your basket").performClick()
        settle()
        price.performTextReplacement("30")
        settle()
        compose.onNodeWithText("Add").performClick()
        settleUntil { appViewModel.basket.value?.singleOrNull()?.name == "Milk" }
        settleUntil { spendsViewModel.shoppingList.value!!.isEmpty() }
        scrollTo("Log it").performClick()
        settleUntil { spendsViewModel.prices.value?.singleOrNull()?.price == BigDecimal("30.00") }
    }
}

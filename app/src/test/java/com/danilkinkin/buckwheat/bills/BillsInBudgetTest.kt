package com.danilkinkin.buckwheat.bills

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.danilkinkin.buckwheat.await
import com.danilkinkin.buckwheat.budgetDataStore
import com.danilkinkin.buckwheat.data.Repeat
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.di.DatabaseModule
import com.danilkinkin.buckwheat.di.FakeGetCurrentDateUseCase
import com.danilkinkin.buckwheat.di.SpendsRepository
import com.danilkinkin.buckwheat.goals.Goal
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.util.toLocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.math.BigDecimal
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class BillsInBudgetTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val clock = FakeGetCurrentDateUseCase()
    private val dao = Room.inMemoryDatabaseBuilder(context, DatabaseModule::class.java)
        .allowMainThreadQueries()
        .build()
        .transactionDao()
    private val repository = SpendsRepository(context, dao, clock)

    private val rent = Bill("Rent", BigDecimal(300), day(5), HowOften.MONTH)
    private val veg = Bill("Veg box", BigDecimal(100), day(2), HowOften.WEEK)

    @Before
    fun setUp() {
        runBlocking { context.budgetDataStore.edit { it.clear() } }
        goTo(day(1))
    }

    private fun day(day: Int, month: Int = 1) = LocalDate.of(2027, month, day)

    private fun goTo(date: LocalDate) {
        clock.value = date.atTime(12, 0).toDate()
    }

    private suspend fun newDay(date: LocalDate) {
        goTo(date)
        repository.setDailyBudget(repository.whatBudgetForDay(applyTodaySpends = true))
    }

    private suspend fun setBudget(amount: Int, lastDay: LocalDate) =
        repository.setBudget(amount.toBigDecimal(), lastDay.toDate())

    private suspend fun spend(amount: Int) =
        repository.addSpent(Transaction(TransactionType.SPENT, amount.toBigDecimal(), clock.value))

    /** What's for today, and what's left of everything. */
    private suspend fun assertAmounts(today: String, left: String) {
        assertEquals(BigDecimal(today), repository.getDailyBudget().first())
        assertEquals(BigDecimal(left), repository.howMuchBudgetRest())
        // Kept twice, so they have to be the same
        assertEquals(0, dao.getLast(TransactionType.SET_DAILY_BUDGET)!!.value.compareTo(BigDecimal(today)))
    }

    private suspend fun setAside() = repository.getSetAside().await().map { it.comment to it.date.toLocalDate() }

    @Test
    fun aNewBudgetSetsThemAside() = runTest {
        repository.addBill(rent)
        setBudget(1000, lastDay = day(10))

        // (1000 - 300) / 10
        assertAmounts(today = "70.00", left = "700.00")
        assertEquals(listOf("Rent" to day(5)), setAside())
        // The budget itself is what was typed
        assertEquals(BigDecimal("1000.00"), repository.getBudget().first())
    }

    @Test
    fun nothingHappensOnTheDayItself() = runTest {
        repository.addBill(rent)
        setBudget(1000, lastDay = day(10))
        spend(70)

        // 700 - 70 over 9, 6 and 5 days
        newDay(day(2))
        assertAmounts(today = "70.00", left = "630.00")
        newDay(day(5))
        assertAmounts(today = "105.00", left = "630.00")
        newDay(day(6))
        assertAmounts(today = "126.00", left = "630.00")
    }

    @Test
    fun addingOneComesOffTheDaysLeft() = runTest {
        setBudget(1000, lastDay = day(10))
        spend(40)
        repository.addBill(veg)

        // On the 2nd and the 9th. 100 - 200 / 10, and 1000 - 200 - 40
        assertAmounts(today = "80.00", left = "760.00")
        assertEquals(BigDecimal("40.00"), repository.getSpentFromDailyBudget().first())
    }

    @Test
    fun aDayThatIsntWorkedOutYetStaysThatWay() = runTest {
        setBudget(1000, lastDay = day(10))
        goTo(day(2))
        repository.addBill(rent)

        assertAmounts(today = "100.00", left = "700.00")
        newDay(day(2))
        // 700 / 9
        assertAmounts(today = "77.78", left = "700.00")
    }

    @Test
    fun notThisTimeGivesItBack() = runTest {
        setBudget(1000, lastDay = day(10))
        repository.addBill(veg)
        newDay(day(2))
        // 800 / 9
        assertAmounts(today = "88.89", left = "800.00")

        val last = repository.getSetAside().await().last()
        repository.skipBill(last.uid)
        // Twice is the same as once
        repository.skipBill(last.uid)
        // 88.89 + 100 / 9
        assertAmounts(today = "100.00", left = "900.00")

        repository.setAside(listOf(last))
        assertAmounts(today = "88.89", left = "800.00")
        assertEquals(listOf("Veg box" to day(2), "Veg box" to day(9)), setAside())
    }

    @Test
    fun removingOneLeavesWhatWentOff() = runTest {
        setBudget(1000, lastDay = day(10))
        repository.addBill(veg)
        newDay(day(3))
        // 800 / 8
        assertAmounts(today = "100.00", left = "800.00")

        val rows = repository.removeBill(veg)
        // Only the one on the 9th: 100 + 100 / 8
        assertAmounts(today = "112.50", left = "900.00")
        assertEquals(listOf("Veg box" to day(2)), setAside())
        assertEquals(emptyList<Bill>(), repository.getBills().first())

        repository.putBackBill(veg, rows)
        assertAmounts(today = "100.00", left = "800.00")
        assertEquals(listOf(veg), repository.getBills().first())
    }

    @Test
    fun changingOneKeepsTheSkippedOnesOut() = runTest {
        setBudget(1000, lastDay = day(10))
        repository.addBill(veg)
        repository.skipBill(repository.getSetAside().await().first().uid)
        assertAmounts(today = "90.00", left = "900.00")

        repository.replaceBill(veg, veg.copy(name = "Fruit box", amount = BigDecimal(150)))
        // Only the 9th: 100 - 150 / 10
        assertAmounts(today = "85.00", left = "850.00")
        assertEquals(listOf("Fruit box" to day(9)), setAside())
    }

    @Test
    fun followsTheLastDay() = runTest {
        repository.addBill(rent)
        setBudget(1000, lastDay = day(10))

        // Ends before the rent: 1000 / 4
        repository.changeBudget(BigDecimal(1000), day(4).toDate())
        assertAmounts(today = "250.00", left = "1000.00")

        // With the rent of January and February: 1000 - 600 over 40 days
        repository.changeBudget(BigDecimal(1000), day(9, month = 2).toDate())
        assertAmounts(today = "10.00", left = "400.00")
        assertEquals(listOf("Rent" to day(5), "Rent" to day(5, month = 2)), setAside())
    }

    @Test
    fun aNewAmountLeavesThemAlone() = runTest {
        repository.addBill(rent)
        setBudget(1000, lastDay = day(10))
        repository.changeBudget(BigDecimal(1200), day(10).toDate())

        // (1200 - 300) / 10
        assertAmounts(today = "90.00", left = "900.00")
        assertEquals(1, setAside().size)
    }

    @Test
    fun finishingEarlyGivesBackWhatIsStillToCome() = runTest {
        setBudget(1000, lastDay = day(10))
        repository.addBill(veg)
        newDay(day(3))
        spend(50)
        repository.finishBudget(clock.value)

        // The one on the 2nd went off: 1000 - 100 - 50
        assertEquals(BigDecimal("850.00"), repository.howMuchBudgetRest())
        setBudget(850, lastDay = day(12))
        // (850 - 100 for the 9th) / 10
        assertAmounts(today = "75.00", left = "750.00")

        val past = repository.getPastBudgets().await().single()
        assertEquals(listOf(day(2)), past.bills.map { it.date.toLocalDate() })
        // 100 for the box and 50
        assertEquals(0, past.spent.compareTo(BigDecimal(150)))
    }

    @Test
    fun fixingATypoDoesntSetThemAsideTwice() = runTest {
        repository.addBill(rent)
        setBudget(100, lastDay = day(10))
        setBudget(1000, lastDay = day(10))

        assertAmounts(today = "70.00", left = "700.00")
        assertEquals(1, setAside().size)
        assertTrue(repository.getPastBudgets().await().isEmpty())
    }

    @Test
    fun aRepeatedBudgetSetsThemAsideAgain() = runTest {
        repository.addBill(rent)
        setBudget(1000, lastDay = day(31))
        repository.setRepeat(Repeat.monthlyAfter(day(31)))
        repository.setRepeatWithRest(true)
        spend(200)

        goTo(day(3, month = 2))
        assertTrue(repository.startNextBudget())

        // 1000, and 1000 - 300 - 200 carried over
        assertEquals(BigDecimal("1500.00"), repository.getBudget().first())
        assertEquals(BigDecimal("1200.00"), repository.howMuchBudgetRest())
        assertEquals(listOf("Rent" to day(5, month = 2)), setAside())
        assertEquals(0, repository.amountToRepeat().compareTo(BigDecimal(1000)))
    }

    @Test
    fun withoutABudgetItOnlyRemembers() = runTest {
        repository.addBill(rent)
        assertEquals(listOf(rent), repository.getBills().first())
        assertTrue(setAside().isEmpty())
        assertEquals(BigDecimal("0.00"), repository.getSpent().first())

        repository.replaceBill(rent, rent.copy(amount = BigDecimal(350)))
        repository.removeBill(rent)
        assertEquals(emptyList<Bill>(), repository.getBills().first())
    }

    @Test
    fun anOldNameCanBeUsedAgain() = runTest {
        repository.addBill(Bill("Deposit", BigDecimal(50), day(2), HowOften.ONCE))
        goTo(day(3))
        val deposit = Bill("deposit", BigDecimal(80), day(20), HowOften.ONCE)
        repository.addBill(deposit)

        assertEquals(listOf(deposit), repository.getBills().first())
    }

    @Test
    fun knowsWhatGoesOffInTheseDays() = runTest {
        setBudget(1000, lastDay = day(10))
        repository.addBill(veg)
        repository.addBill(rent)
        repository.skipBill(repository.getSetAside().await().first().uid)

        // The 2nd is skipped, and the 16th is after this budget
        assertEquals(
            listOf("Rent" to day(5), "Veg box" to day(9), "Veg box" to day(16)),
            repository.billsBetween(day(1), day(16)).map { it.comment to it.date.toLocalDate() },
        )
        assertEquals(1, repository.billsBetween(day(6), day(9)).size)

        // Finished, so only what comes next counts
        repository.finishBudget(clock.value)
        assertEquals(
            listOf(day(5)),
            repository.billsBetween(day(5), day(8)).map { it.date.toLocalDate() },
        )
    }

    @Test
    fun puttingMoneyInAGoal() = runTest {
        setBudget(1000, lastDay = day(10))
        val goal = Goal("Laptop", BigDecimal(5000))
        val uid = repository.putInGoal(goal, BigDecimal(200))

        // 100 - 200 / 10, and not off today alone
        assertAmounts(today = "80.00", left = "800.00")
        assertEquals(BigDecimal("0.00"), repository.getSpentFromDailyBudget().first())

        repository.skipBill(uid)
        assertAmounts(today = "100.00", left = "1000.00")
    }

    @Test
    fun aGoalAndItsBillDontMixUp() = runTest {
        setBudget(1000, lastDay = day(10))
        val bill = Bill("Laptop", BigDecimal(100), day(1), HowOften.MONTH)
        repository.addBill(bill)
        repository.putInGoal(Goal("Laptop", BigDecimal(5000)), BigDecimal(200))
        // 100 - 300 / 10
        assertAmounts(today = "70.00", left = "700.00")

        // Without the bill, only its own 100 comes back
        repository.removeBill(bill)
        assertAmounts(today = "80.00", left = "800.00")

        // It's kept with the budget it came from
        repository.finishBudget(clock.value)
        setBudget(800, lastDay = day(10))
        val past = repository.getPastBudgets().await().single()
        assertEquals(listOf("Laptop"), past.bills.map { it.comment })
    }
}

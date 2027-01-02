package com.danilkinkin.buckwheat.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.danilkinkin.buckwheat.await
import com.danilkinkin.buckwheat.bills.Bill
import com.danilkinkin.buckwheat.bills.HowOften
import com.danilkinkin.buckwheat.budgetDataStore
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.di.DatabaseModule
import com.danilkinkin.buckwheat.di.FakeGetCurrentDateUseCase
import com.danilkinkin.buckwheat.di.SpendsRepository
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.util.toLocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.math.BigDecimal
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class DaySharesTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val clock = FakeGetCurrentDateUseCase()
    private val dao = Room.inMemoryDatabaseBuilder(context, DatabaseModule::class.java)
        .allowMainThreadQueries()
        .build()
        .transactionDao()
    private val repository = SpendsRepository(context, dao, clock)

    // 4 January 2027 is a Monday, and the 9th and 10th are the weekend
    private fun day(day: Int) = LocalDate.of(2027, 1, day)

    private fun goTo(date: LocalDate) {
        clock.value = date.atTime(12, 0).toDate()
    }

    @Before
    fun setUp() {
        runBlocking { context.budgetDataStore.edit { it.clear() } }
        goTo(day(4))
    }

    private suspend fun setBudget(amount: Int, lastDay: Int = 10) =
        repository.setBudget(BigDecimal(amount), day(lastDay).toDate())

    private suspend fun spend(amount: Int) =
        repository.addSpent(Transaction(TransactionType.SPENT, BigDecimal(amount), clock.value))

    private suspend fun newDay(date: Int) {
        goTo(day(date))
        repository.setDailyBudget(repository.whatBudgetForDay(applyTodaySpends = true))
    }

    private suspend fun assertToday(expected: String) {
        assertEquals(BigDecimal(expected), repository.getDailyBudget().first())
        assertEquals(0, dao.getLast(TransactionType.SET_DAILY_BUDGET)!!.value.compareTo(BigDecimal(expected)))
    }

    private suspend fun assertLeft(expected: String) =
        assertEquals(BigDecimal(expected), repository.howMuchBudgetRest())

    @Test
    fun countsShares() {
        val double = DayShares(BigDecimal(2))

        // 5 weekdays and 2 days of 2
        assertEquals(0, double.between(day(4), day(10)).compareTo(BigDecimal(9)))
        assertEquals(0, DayShares().between(day(4), day(10)).compareTo(BigDecimal(7)))
        assertEquals(0, double.between(day(10), day(9)).signum())
        assertEquals(double, DayShares.read("2"))
        assertTrue(DayShares.read(null).isEven)
        assertThrows(Exception::class.java) { DayShares.read("0.5") }
    }

    @Test
    fun aWeekendDayGetsDouble() = runTest {
        repository.setWeekendShare(BigDecimal(2))
        setBudget(900)
        // 900 / 9 shares
        assertToday("100.00")

        for (date in 5..8) {
            spend(100)
            newDay(date)
            assertToday("100.00")
        }
        spend(100)
        // 400 left for 4 shares, and Saturday has 2 of them
        newDay(9)
        assertToday("200.00")
        spend(200)
        newDay(10)
        assertToday("200.00")
    }

    @Test
    fun whatIsLeftOverComesOnTopOfABiggerDay() = runTest {
        repository.setWeekendShare(BigDecimal(2))
        setBudget(900)
        for (date in 5..8) {
            spend(100)
            newDay(date)
        }
        // Friday keeps 60
        spend(40)
        goTo(day(9))

        // 200 for a Saturday and the 60
        assertEquals(BigDecimal("260.00"), repository.howMuchNotSpent(excludeSkippedPart = true))
        assertEquals(BigDecimal("260.00"), repository.howMuchNotSpent())
        assertEquals(BigDecimal("200.00"), repository.nextDayBudget())
        // Or spread: 460 / 4 * 2
        assertEquals(BigDecimal("230.00"), repository.whatBudgetForDay(applyTodaySpends = true))
    }

    @Test
    fun aDaySkippedBeforeTheWeekend() = runTest {
        repository.setWeekendShare(BigDecimal(2))
        setBudget(900)
        // Nothing spent on Monday, and opened again on Saturday
        goTo(day(9))

        // Monday's 100, 400 for Tuesday to Friday and 200 for Saturday
        assertEquals(BigDecimal("700.00"), repository.howMuchNotSpent())
        assertEquals(BigDecimal("450.00"), repository.whatBudgetForDay(applyTodaySpends = true))
    }

    @Test
    fun tomorrowCanGetMoreThanToday() = runTest {
        repository.setWeekendShare(BigDecimal(2))
        setBudget(900)
        newDay(8)
        // Untouched: 900 over Friday, Saturday and Sunday is 180 a share
        assertToday("180.00")
        assertEquals(BigDecimal("450.00"), repository.whatBudgetForDay(excludeCurrentDay = true, applyTodaySpends = true))
        // 900 / 4 shares
        assertEquals(BigDecimal("225.00"), repository.perShareAfterToday())
    }

    @Test
    fun everythingThatIsSpreadFollowsTheShares() = runTest {
        repository.setWeekendShare(BigDecimal(2))
        setBudget(900)
        repository.addSpent(Transaction(TransactionType.MONEY_IN, BigDecimal(90), clock.value))
        // 90 / 9
        assertToday("110.00")
        repository.addSpent(
            Transaction(TransactionType.SPENT, BigDecimal(180), clock.value, isSpread = true)
        )
        assertToday("90.00")
        assertLeft("810.00")
    }

    @Test
    fun changingItWorksOutTodayAgain() = runTest {
        setBudget(900)
        // 900 / 7
        assertToday("128.57")
        repository.setWeekendShare(BigDecimal(2))
        assertToday("100.00")
        repository.setWeekendShare(BigDecimal.ONE)
        assertToday("128.57")
        assertLeft("900.00")
    }

    @Test
    fun keepsSomeBack() = runTest {
        repository.setBuffer(BigDecimal(200))
        setBudget(900)
        // (900 - 200) / 7
        assertToday("100.00")
        assertLeft("700.00")

        // A surprise today
        repository.useBuffer(BigDecimal(50))
        assertToday("150.00")
        assertLeft("750.00")
        assertEquals(150, repository.getKept().await().single().value.toInt())
        // More than there is does nothing
        repository.useBuffer(BigDecimal(151))
        assertLeft("750.00")

        repository.useBuffer(BigDecimal(-50))
        assertToday("100.00")
        assertLeft("700.00")
    }

    @Test
    fun theBufferCanChangeDuringABudget() = runTest {
        setBudget(700)
        repository.setBuffer(BigDecimal(70))
        // 100 - 70 / 7
        assertToday("90.00")
        repository.setBuffer(BigDecimal(140))
        assertToday("80.00")
        repository.setBuffer(null)
        assertToday("100.00")
        assertLeft("700.00")
        assertTrue(repository.getKept().await().isEmpty())
    }

    @Test
    fun theBufferComesBackAtTheEnd() = runTest {
        repository.setBuffer(BigDecimal(200))
        setBudget(900)
        spend(100)
        repository.finishBudget(clock.value)
        // 900 - 100
        assertLeft("800.00")
        // Twice is the same as once
        repository.giveBackBuffer()
        assertLeft("800.00")

        // The next one keeps its own
        goTo(day(5))
        setBudget(800, lastDay = 10)
        assertLeft("600.00")
        val past = repository.getPastBudgets().await().single()
        assertEquals(0, past.spent.compareTo(BigDecimal(100)))
    }

    @Test
    fun aRepeatedBudgetCarriesTheBufferOver() = runTest {
        repository.setBuffer(BigDecimal(200))
        setBudget(900)
        repository.setRepeat(Repeat.Days(7))
        repository.setRepeatWithRest(true)
        spend(100)
        goTo(day(11))
        repository.startNextBudget()

        // 900 and the 800 that was left, 200 of it kept back again
        assertEquals(BigDecimal("1700.00"), repository.getBudget().first())
        assertLeft("1500.00")
    }

    @Test
    fun startsSomeDaysAgo() = runTest {
        goTo(day(7))
        repository.addBill(Bill("Rent", BigDecimal(300), day(7), HowOften.MONTH))
        repository.setBudget(BigDecimal(1000), day(10).toDate(), start = day(4))

        assertEquals(day(4), repository.getStartPeriodDate().first().toLocalDate())
        // (1000 - 300) / 4 days: Thursday to Sunday
        assertToday("175.00")
        assertLeft("700.00")
        assertEquals(BigDecimal("175.00"), repository.leftToday())

        // One of the days before, and it's spread: 40 / 4
        repository.addSpent(Transaction(TransactionType.SPENT, BigDecimal(40), day(5).atTime(9, 0).toDate()))
        assertEquals(BigDecimal("165.00"), repository.getDailyBudget().first())
        assertLeft("660.00")
    }

    @Test
    fun aBillFromBeforeTodayIsInAnEarlierStart() = runTest {
        repository.addBill(Bill("Rent", BigDecimal(300), day(5), HowOften.MONTH))
        goTo(day(7))
        repository.setBudget(BigDecimal(1000), day(10).toDate(), start = day(4))

        // It went off from this money
        assertToday("175.00")
    }
}

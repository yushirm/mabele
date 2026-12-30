package com.danilkinkin.buckwheat.di

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.danilkinkin.buckwheat.await
import com.danilkinkin.buckwheat.budgetDataStore
import com.danilkinkin.buckwheat.data.Repeat
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.util.toLocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.math.BigDecimal
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class RepeatTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val clock = FakeGetCurrentDateUseCase()
    private val dao = Room.inMemoryDatabaseBuilder(context, DatabaseModule::class.java)
        .allowMainThreadQueries()
        .build()
        .transactionDao()
    private val repository = SpendsRepository(context, dao, clock)

    @Before
    fun setUp() {
        runBlocking { context.budgetDataStore.edit { it.clear() } }
    }

    private fun day(month: Int, day: Int) = LocalDate.of(2027, month, day)

    private fun goTo(date: LocalDate) {
        clock.value = date.atTime(12, 0).toDate()
    }

    private suspend fun log(type: TransactionType, value: Int) =
        repository.addSpent(Transaction(type, value.toBigDecimal(), clock.value))

    /** 1000 from the 25th of January up to payday, every month. */
    private suspend fun setUpMonthly() {
        goTo(day(1, 25))
        repository.setBudget(BigDecimal(1000), day(2, 24).toDate())
        repository.setRepeat(Repeat.monthlyAfter(day(2, 24)))
    }

    private suspend fun dates() = repository.getStartPeriodDate().first().toLocalDate() to
            repository.getFinishPeriodDate().first()!!.toLocalDate()

    private suspend fun budget() = repository.getBudget().first().toInt()

    @Test
    fun everyMonthStartsOnTheSameDay() {
        val payday = Repeat.Monthly(25)
        assertEquals(day(2, 24), payday.lastDay(day(1, 25)))
        assertEquals(day(3, 24), payday.lastDay(day(2, 25)))

        // Short months move it, and the next one moves it back
        val last = Repeat.Monthly(31)
        assertEquals(day(2, 27), last.lastDay(day(1, 31)))
        assertEquals(day(3, 30), last.lastDay(day(2, 28)))
        assertEquals(day(4, 29), last.lastDay(day(3, 31)))
        assertEquals(day(5, 30), last.lastDay(day(4, 30)))

        assertEquals(Repeat.Monthly(1), Repeat.monthlyAfter(day(1, 31)))
    }

    @Test
    fun aFixedLengthStaysThatLong() {
        val twoWeeks = Repeat.asLongAs(day(1, 1), day(1, 14))

        assertEquals(Repeat.Days(14), twoWeeks)
        assertEquals(day(1, 28), twoWeeks.lastDay(day(1, 15)))
    }

    @Test
    fun isStoredAsText() {
        listOf(Repeat.Monthly(31), Repeat.Days(7)).forEach {
            assertEquals(it, Repeat.parse(it.toString()))
        }
        assertNull(Repeat.parse(null))
    }

    @Test
    fun startsTheNextOneOnTheRightDay() = runTest {
        setUpMonthly()
        log(TransactionType.SPENT, 100)
        log(TransactionType.MONEY_IN, 50)

        goTo(day(2, 24))
        assertFalse(repository.startNextBudget())

        // Opened two days late
        goTo(day(2, 27))
        assertTrue(repository.startNextBudget())
        assertEquals(day(2, 25) to day(3, 24), dates())
        // The 50 that came in last time isn't repeated
        assertEquals(1000, budget())
        // 1000 / 28 days, as if it was opened on the 25th
        assertEquals(BigDecimal("35.71"), repository.getDailyBudget().first())
        assertEquals(day(2, 25), repository.getLastChangeDailyBudgetDate().first()!!.toLocalDate())
        assertEquals(1000, repository.howMuchBudgetRest().toInt())

        val past = repository.getPastBudgets().await().single()
        assertEquals(1050, past.period.amount.toInt())
        assertNull(past.period.actualFinishDate)
        assertEquals(100, past.spent.toInt())

        // Only once
        assertFalse(repository.startNextBudget())
    }

    @Test
    fun carriesOverWhatIsLeft() = runTest {
        setUpMonthly()
        repository.setRepeatWithRest(true)
        log(TransactionType.SPENT, 700)

        goTo(day(2, 25))
        repository.startNextBudget()
        // 1000 + (1000 - 700)
        assertEquals(1300, budget())
        assertEquals(300, repository.getTopUps().await().single().value.toInt())
        // 1300 / 28
        assertEquals(BigDecimal("46.43"), repository.getDailyBudget().first())
        assertEquals(1000, repository.amountToRepeat().toInt())

        log(TransactionType.SPENT, 1500)
        goTo(day(3, 25))
        repository.startNextBudget()
        // 1000 + (1300 - 1500)
        assertEquals(800, budget())
        assertEquals(-200, repository.getTopUps().await().single().value.toInt())
    }

    @Test
    fun skipsTheOnesThatWereNeverOpened() = runTest {
        setUpMonthly()
        goTo(day(6, 1))
        repository.startNextBudget()

        assertEquals(day(5, 25) to day(6, 24), dates())
        assertEquals(1, repository.getPastBudgets().await().size)
    }

    @Test
    fun asksWhenNothingWouldBeLeft() = runTest {
        setUpMonthly()
        repository.setRepeatWithRest(true)
        log(TransactionType.SPENT, 2000)
        goTo(day(2, 25))

        // 1000 + (1000 - 2000)
        assertFalse(repository.startNextBudget())
        assertEquals(0, repository.getPastBudgets().await().size)
    }

    @Test
    fun aChangedBudgetIsTheOneThatRepeats() = runTest {
        setUpMonthly()
        repository.changeBudget(BigDecimal(1200), day(2, 28).toDate())
        assertEquals(1200, repository.amountToRepeat().toInt())
        assertEquals(Repeat.Monthly(1), repository.getRepeat().first())
    }

    @Test
    fun changingOnlyTheAmountKeepsTheDay() = runTest {
        goTo(day(1, 31))
        repository.setBudget(BigDecimal(1000), day(2, 27).toDate())
        repository.setRepeat(Repeat.Monthly(31))
        repository.changeBudget(BigDecimal(1200), day(2, 27).toDate())

        assertEquals(Repeat.Monthly(31), repository.getRepeat().first())
    }

    @Test
    fun aBudgetEndedEarlyWaitsForItsDay() = runTest {
        setUpMonthly()
        goTo(day(2, 10))
        repository.finishBudget(clock.value)
        assertFalse(repository.startNextBudget())
        assertFalse(repository.nothingSpentToday())

        goTo(day(2, 25))
        assertTrue(repository.nothingSpentToday())
        assertTrue(repository.startNextBudget())
        assertEquals(day(2, 25) to day(3, 24), dates())
        assertNull(repository.getFinishPeriodActualDate().first())
    }

    @Test
    fun doesNothingWhenItDoesNotRepeat() = runTest {
        setUpMonthly()
        repository.setRepeat(null)
        goTo(day(2, 25))

        assertFalse(repository.startNextBudget())
    }
}
